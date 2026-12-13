package com.cosmic.livestudio.media

import android.content.Context
import android.graphics.SurfaceTexture
import android.media.MediaCodec
import android.media.MediaFormat
import android.view.Surface
import android.view.TextureView
import java.nio.ByteBuffer
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

// ------------------------------------------------------------
// H264DecoderView: TextureView + MediaCodec hardware-accelerated decoder.
//
// Desain yang stabil:
//  * SPS/PPS (paket CONFIG scrcpy) disimpan sebagai csd-0; decoder HANYA dibuat setelah
//    surface TextureView siap + ukuran video diketahui + SPS/PPS diterima.
//  * Thread pembaca ADB (ScrcpyController) HANYA menaruh frame ke antrian terbatas.
//    Thread dekoder terpisah yang memanggil MediaCodec — stall dekoder tidak memblokir
//    aliran ADB (penyebab utama "TLS write returned -1" sebelumnya).
//  * Aspect ratio dijaga di onMeasure agar video tidak gepeng.
// ------------------------------------------------------------
class H264DecoderView(context: Context) : TextureView(context), TextureView.SurfaceTextureListener {

    private data class FrameItem(val data: ByteArray, val ptsUs: Long, val keyFrame: Boolean)

    private var codec: MediaCodec? = null
    private var surface: Surface? = null
    private val lock = Any()
    private var decodeThread: Thread? = null
    private var running = false

    private var width = 0
    private var height = 0
    private var configData: ByteArray? = null
    private var surfaceReady = false

    private val queue = LinkedBlockingQueue<FrameItem>(60)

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
        surfaceReady = true
        tryCreateCodec()
    }

    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}

    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
        stopCodec()
        synchronized(lock) {
            surface?.release()
            surface = null
        }
        surfaceReady = false
        return true
    }

    override fun onSurfaceTextureUpdated(st: SurfaceTexture) {
        val n = ++rendered
        if (n == 1L || n % 120L == 0L) {
            onStatusChanged?.invoke("RENDER: $n frame tampil (input: $submitted)")
        }
    }

    /** Apakah TextureView surface sudah siap menerima frame? */
    val isSurfaceReady: Boolean
        get() = surfaceReady

    /** Ukuran video asli dari header stream scrcpy (dipanggil sebelum config). */
    fun setVideoSize(w: Int, h: Int) {
        if (w !in 1..10000 || h !in 1..10000) return
        synchronized(lock) {
            width = w
            height = h
        }
        tryCreateCodec()
    }

    /** SPS/PPS (Annex-B) dari paket CONFIG scrcpy → dijadikan csd-0. */
    fun setCodecConfig(data: ByteArray) {
        val copy = data.copyOf()
        synchronized(lock) { configData = copy }
        tryCreateCodec()
    }

    /** Enqueue satu frame H.264 — non-blocking, aman dipanggil dari thread ADB. */
    fun feedFrame(data: ByteArray, ptsUs: Long, keyFrame: Boolean) {
        if (!running) return
        // Jika antrian penuh, buang frame tertua agar tampilan tetap real-time.
        if (queue.remainingCapacity() == 0) queue.poll()
        queue.offer(FrameItem(data, ptsUs, keyFrame))
    }

    /** Hentikan codec + thread dekoder + bebaskan surface. */
    fun close() {
        stopCodec()
        synchronized(lock) {
            surface?.release()
            surface = null
        }
        surfaceReady = false
    }

    // ---------------- internal ----------------

    /** Buat MediaCodec begitu surface, ukuran, dan SPS/PPS semuanya tersedia. */
    private fun tryCreateCodec() {
        synchronized(lock) {
            if (codec != null) return
            if (width <= 0 || height <= 0) return
            if (!surfaceReady) return
            val s = surface ?: return
            val cfg = configData ?: return
            try {
                val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height)
                format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 4 * 1024 * 1024)
                format.setByteBuffer("csd-0", ByteBuffer.wrap(cfg))

                val c = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
                c.configure(format, s, null, 0)
                c.start()
                codec = c
                running = true

                decodeThread = Thread { decodeLoop() }
                decodeThread?.isDaemon = true
                decodeThread?.start()

                onStatusChanged?.invoke("Decoder siap ${width}x${height} (csd: ${cfg.size} byte)")
            } catch (e: Exception) {
                onStatusChanged?.invoke("Decoder gagal: ${e.message ?: e.toString()}")
            }
        }
    }

    private fun stopCodec() {
        running = false
        decodeThread?.interrupt()
        decodeThread = null
        synchronized(lock) {
            try { codec?.stop() } catch (_: Exception) {}
            try { codec?.release() } catch (_: Exception) {}
            codec = null
            submitted = 0L
        }
        queue.clear()
    }

    /** Loop dekoder: ambil frame dari antrian → MediaCodec → release ke Surface. */
    private fun decodeLoop() {
        while (running) {
            val item = try {
                queue.poll(100, TimeUnit.MILLISECONDS)
            } catch (_: Exception) {
                null
            } ?: continue

            val c = codec ?: continue
            try {
                synchronized(lock) {
                    val index = c.dequeueInputBuffer(20_000)
                    if (index >= 0) {
                        val buf = c.getInputBuffer(index)
                        if (buf != null) {
                            buf.clear()
                            buf.put(item.data)
                            val flags = if (item.keyFrame) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                            c.queueInputBuffer(index, 0, item.data.size, item.ptsUs, flags)
                            submitted++
                        }
                    }
                    drainOutputLocked(c)
                }
            } catch (e: Exception) {
                onStatusChanged?.invoke("Decode frame gagal: ${e.message ?: e.toString()}")
            }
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
}
