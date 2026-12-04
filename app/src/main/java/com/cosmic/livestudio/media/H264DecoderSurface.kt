package com.cosmic.livestudio.media

import android.annotation.SuppressLint
import android.content.Context
import android.media.MediaCodec
import android.media.MediaFormat
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.ui.platform.AbstractComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.platform.androidView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.nio.ByteBuffer

// ------------------------------------------------------------
// H264DecoderSurface: MediaCodec hardware-accelerated H.264 decoder
// Feeds decoded frames directly to a SurfaceView for full-screen mirror.
// ------------------------------------------------------------

@Composable
fun H264DecoderSurface(
    modifier: Modifier = Modifier,
    onSurfaceReady: (Surface) -> Unit = {},
    onFrameDecoded: () -> Unit = {}
) {
    val context = LocalContext.current
    androidView(
        factory = { context ->
            DecoderSurfaceView(context).apply {
                this.onSurfaceReady = { surface ->
                    onSurfaceReady(surface)
                }
                this.onFrameDecoded = {
                    onFrameDecoded()
                }
            }
        },
        modifier = modifier,
        update = { view ->
            view.onSurfaceReady = onSurfaceReady
            view.onFrameDecoded = onFrameDecoded
        }
    )
}

class DecoderSurfaceView constructor(context: Context) : SurfaceView(context), SurfaceHolder.Callback {
    private var codec: MediaCodec? = null
    private var surface: Surface? = null
    private var decodeThread: Thread? = null
    private var running = false
    private val frameQueue = java.util.concurrent.ConcurrentLinkedQueue<ByteArray>()

    var onSurfaceReady: (Surface) -> Unit = {}
    var onFrameDecoded: () -> Unit = {}

    init {
        holder.addCallback(this)
        setZOrderMediaOverlay(true)
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        surface = holder.surface
        initCodec()
        onSurfaceReady(surface!!)
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        stopCodec()
        surface = null
    }

    private fun initCodec() {
        try {
            val format = MediaFormat.createVideoFormat("video/avc", 1080, 2400)
            format.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodec.CodecCapabilities.COLOR_FormatSurface)
            codec = MediaCodec.createDecoderByType("video/avc")
            codec!!.configure(format, surface, null, 0)
            codec!!.start()
            running = true
            decodeThread = Thread { decodeLoop() }
            decodeThread!!.start()
        } catch (e: Exception) {
            // codec init failed - surface still available
        }
    }

    private fun stopCodec() {
        running = false
        decodeThread?.interrupt()
        decodeThread = null
        try { codec?.stop() } catch (_: Exception) {}
        try { codec?.release() } catch (_: Exception) {}
        codec = null
    }

    // Feed a raw H.264 NAL unit / access unit to the decoder
    fun submitFrame(h264: ByteArray) {
        if (!running || codec == null) return
        frameQueue.offer(h264)
    }

    private fun decodeLoop() {
        while (running) {
            val h264 = frameQueue.poll()
            if (h264 == null) {
                try { Thread.sleep(2) } catch (_: InterruptedException) { break }
                continue
            }
            try {
                val inputBufferIndex = codec!!.dequeueInputBuffer(1000)
                if (inputBufferIndex >= 0) {
                    val inputBuffer = codec!!.getInputBuffer(inputBufferIndex) ?: continue
                    inputBuffer.clear()
                    inputBuffer.put(h264)
                    codec!!.queueInputBuffer(inputBufferIndex, 0, h264.size, 0, 0)
                }
                val info = MediaCodec.BufferInfo()
                val outputBufferIndex = codec!!.dequeueOutputBuffer(info, 0)
                if (outputBufferIndex >= 0) {
                    codec!!.releaseOutputBuffer(outputBufferIndex, true)
                    onFrameDecoded()
                }
            } catch (_: Exception) {}
        }
    }

    override fun detachFromWindow() {
        stopCodec()
        super.detachFromWindow()
    }
}
