package com.cosmic.livestudio.media

import android.content.Context
import android.graphics.SurfaceTexture
import android.media.MediaCodec
import android.media.MediaFormat
import android.view.Surface
import android.view.TextureView
import java.nio.ByteBuffer

// ------------------------------------------------------------
// H264DecoderView: TextureView + MediaCodec hardware-accelerated decoder.
// Menerima packet H.264 dari scrcpy v2.7.
//
// Penting: packet CONFIG (SPS/PPS) HARUS masuk ke decoder sebelum frame pertama.
// Packet itu dikirim sekali di awal stream, jadi disimpan (configData) walaupun
// decoder/surface belum siap, lalu dipakai sebagai csd-0 saat codec dibuat.
// ------------------------------------------------------------
class H264DecoderView(context: Context) : TextureView(context), TextureView.SurfaceTextureListener {

    private var codec: MediaCodec? = null
    private var surface: Surface? = null
    private val lock = Any()
    private var initialized = false

    private var width = 0
    private var height = 0
    private var configData: ByteArray? = null

    private var submitted = 0L
    @Volatile
    private var rendered = 0L

    var onStatusChanged: ((String) -> Unit)? = null

    init {
        surfaceTextureListener = this
    }

    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
        synchronized(lock) {
            surface?.release()
            surface = Surface(st)
        }
        startCodec()
    }

    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}

    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
        stopCodec()
        synchronized(lock) {
            surface?.release()
            surface = null
        }
        return true
    }

    override fun onSurfaceTextureUpdated(st: SurfaceTexture) {
        val n = ++rendered
        if (n == 1L || n % 120L == 0L) {
            onStatusChanged?.invoke("RENDER: $n frame tampil (input: $submitted)")
        }
    }

    /** Jaga aspect ratio video supaya tidak gepeng di layar HP 2. */
    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val availW = android.view.View.MeasureSpec.getSize(widthSpec)
        val availH = android.view.View.MeasureSpec.getSize(heightSpec)
        if (width in 1..10000 && height in 1..10000 && availW > 0 && availH > 0) {
            val scale = minOf(availW.toFloat() / width, availH.toFloat() / height)
            val w = (width * scale).toInt().coerceAtLeast(1)
            val h = (height * scale).toInt().coerceAtLeast(1)
            setMeasuredDimension(w, h)
            return
        }
        super.onMeasure(widthSpec, heightSpec)
    }

    private fun startCodec() {
        synchronized(lock) {
            if (initialized || width !in 1..10000 || height !in 1..10000) return
            val s = surface ?: return
            try {
                val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height)
                // Keyframe 1080p bisa melebihi 1 MB.
                format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 4 * 1024 * 1024)
                configData?.let { format.setByteBuffer("csd-0", ByteBuffer.wrap(it)) }

                val c = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
                c.configure(format, s, null, 0)
                c.start()
                codec = c
                initialized = true
                onStatusChanged?.invoke("Decoder siap ${width}x${height} (csd: ${if (configData != null) "ada" else "belum"})")
            } catch (e: Exception) {
                onStatusChanged?.invoke("Decoder gagal: ${e.message ?: e.toString()}")
            }
        }
    }

    private fun stopCodec() {
        synchronized(lock) {
            try { codec?.stop() } catch (_: Exception) {}
            try { codec?.release() } catch (_: Exception) {}
            codec = null
            initialized = false
            submitted = 0
        }
    }

    /** Ukuran video asli dari header stream. Dipanggil sebelum packet pertama. */
    fun setVideoSize(w: Int, h: Int) {
        if (w !in 1..10000 || h !in 1..10000) return
        var restart = false
        synchronized(lock) {
            if (w != width || h != height || !initialized) {
                width = w
                height = h
                restart = true
            }
        }
        if (restart) {
            stopCodec()
            startCodec()
            post { requestLayout() }
        }
    }

    /**
     * SPS/PPS (Annex-B) dari packet CONFIG scrcpy.
     * Disimpan dulu karena packet ini dikirim sekali dan bisa tiba sebelum surface siap.
     */
    fun setCodecConfig(data: ByteArray) {
        val copy = data.copyOf()
        var queueNow = false
        synchronized(lock) {
            configData = copy
            queueNow = initialized
        }
        if (queueNow) {
            try {
                synchronized(lock) {
                    val c = codec ?: return
                    val index = c.dequeueInputBuffer(20_000)
                    if (index >= 0) {
                        val buffer = c.getInputBuffer(index) ?: return
                        buffer.clear()
                        buffer.put(copy)
                        c.queueInputBuffer(index, 0, copy.size, 0, MediaCodec.BUFFER_FLAG_CODEC_CONFIG)
                    }
                }
            } catch (e: Exception) {
                onStatusChanged?.invoke("Codec config gagal: ${e.message ?: e.toString()}")
            }
        } else {
            onStatusChanged?.invoke("SPS/PPS diterima (${copy.size} byte), menunggu decoder")
        }
    }

    /** Satu access unit H.264. `ptsUs` sudah dalam mikrodetik dari scrcpy. */
    fun feedFrame(data: ByteArray, ptsUs: Long, keyFrame: Boolean) {
        val c = codec ?: return
        if (!initialized) return
        try {
            synchronized(lock) {
                val index = c.dequeueInputBuffer(20_000)
                if (index >= 0) {
                    val buffer = c.getInputBuffer(index) ?: return
                    buffer.clear()
                    buffer.put(data)
                    val flags = if (keyFrame) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                    c.queueInputBuffer(index, 0, data.size, ptsUs, flags)
                    submitted++
                }
                drainOutputLocked(c)
            }
        } catch (e: Exception) {
            onStatusChanged?.invoke("Feed frame gagal: ${e.message ?: e.toString()}")
        }
    }

    private fun drainOutputLocked(c: MediaCodec) {
        val info = MediaCodec.BufferInfo()
        while (true) {
            val index = c.dequeueOutputBuffer(info, 0)
            if (index >= 0) {
                c.releaseOutputBuffer(index, true)
            } else {
                break
            }
        }
    }
}
