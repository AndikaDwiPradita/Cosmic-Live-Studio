package com.cosmic.livestudio.media

import android.content.Context
import android.graphics.SurfaceTexture
import android.media.MediaCodec
import android.media.MediaFormat
import android.view.Surface
import android.view.TextureView

// ------------------------------------------------------------
// H264DecoderView: TextureView + MediaCodec hardware-accelerated decoder
// Menerima frame H.264 mentah (Annex-B) dari stream scrcpy dan menampilkannya
// secara langsung ke layar tanpa Compose.
// ------------------------------------------------------------
class H264DecoderView(context: Context) : TextureView(context), TextureView.SurfaceTextureListener {

    private var codec: MediaCodec? = null
    private var surface: Surface? = null
    private var width = 1080
    private var height = 2400
    private val lock = Any()
    private var initialized = false

    var onStatusChanged: ((String) -> Unit)? = null

    init {
        surfaceTextureListener = this
    }

    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
        surface = Surface(st)
        startCodec()
    }

    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}

    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
        stopCodec()
        surface?.release()
        surface = null
        initialized = false
        return true
    }

    override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}

    private fun startCodec() {
        val s = surface ?: return
        synchronized(lock) {
            if (initialized) return
            try {
                val format = MediaFormat.createVideoFormat("video/avc", width, height)
                format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 1024 * 1024)
                val c = MediaCodec.createDecoderByType("video/avc")
                c.configure(format, s, null, 0)
                c.start()
                codec = c
                initialized = true
                onStatusChanged?.invoke("Decoder siap ${width}x${height}")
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
        }
    }

    /** Set ukuran video dari stream (untuk reconfigure jika diperlukan). */
    fun setVideoSize(w: Int, h: Int) {
        synchronized(lock) {
            if (w in 1..10000 && h in 1..10000) {
                width = w
                height = h
            }
        }
    }

    /** Masukkan satu frame H.264 (Annex-B NAL unit / access unit) ke decoder. */
    fun feedFrame(data: ByteArray) {
        val c = codec ?: return
        try {
            synchronized(lock) {
                val inIndex = c.dequeueInputBuffer(5000)
                if (inIndex >= 0) {
                    val inBuf = c.getInputBuffer(inIndex) ?: return
                    inBuf.clear()
                    inBuf.put(data)
                    c.queueInputBuffer(inIndex, 0, data.size, 0, 0)
                }
                val info = MediaCodec.BufferInfo()
                var outIndex = c.dequeueOutputBuffer(info, 0)
                while (outIndex >= 0) {
                    c.releaseOutputBuffer(outIndex, true)
                    outIndex = c.dequeueOutputBuffer(info, 0)
                }
            }
        } catch (_: Exception) {}
    }
}
