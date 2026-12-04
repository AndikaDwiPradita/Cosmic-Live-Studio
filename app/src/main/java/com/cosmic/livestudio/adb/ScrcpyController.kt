package com.cosmic.livestudio.adb

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.Socket
import java.util.concurrent.TimeUnit

class ScrcpyController(
    private val host: String,
    private val port: Int,
    private val onFrame: (ByteArray, Int, Int) -> Unit,
    private val onStateChanged: (String) -> Unit
) {

    private var socket: Socket? = null
    private var input: DataInputStream? = null
    private var output: DataOutputStream? = null
    private var job: Job? = null

    var isStreaming: Boolean = false
        private set

    fun start(scope: CoroutineScope) {
        isStreaming = true
        job = scope.launch(Dispatchers.IO) {
            runStreamLoop()
        }
    }

    fun stop() {
        isStreaming = false
        job?.cancel()
        job = null
        try { input?.close() } catch (_: Exception) {}
        try { output?.close() } catch (_: Exception) {}
        try { socket?.close() } catch (_: Exception) {}
        socket = null
        input = null
        output = null
        onStateChanged("STREAM_STOPPED")
    }

    private suspend fun runStreamLoop() {
        while (isStreaming) {
            try {
                socket = Socket().apply {
                    connect(java.net.InetSocketAddress(host, port), 10000)
                    soTimeout = 5000
                    tcpNoDelay = true
                }
                input = DataInputStream(socket!!.inputStream)
                output = DataOutputStream(socket!!.outputStream)

                sendClientHello()
                onStateChanged("STREAMING")

                while (isStreaming) {
                    val typeBuf = ByteArray(4)
                    readFully(input!!, typeBuf)
                    val packetType = typeBuf[0].toInt() and 0xFF

                    val lenBuf = ByteArray(4)
                    readFully(input!!, lenBuf)
                    val length = ((lenBuf[0].toInt() and 0xFF) shl 24) or
                        ((lenBuf[1].toInt() and 0xFF) shl 16) or
                        ((lenBuf[2].toInt() and 0xFF) shl 8) or
                        (lenBuf[3].toInt() and 0xFF)

                    val payload = ByteArray(length.coerceIn(0, 1 shl 22))
                    readFully(input!!, payload)

                    when (packetType) {
                        0x00 -> {
                            val dims = parseVideoDimensions(payload)
                            onFrame(payload, dims.first, dims.second)
                        }
                        0x01 -> { /* audio frame - ignore */ }
                        else -> { /* control / unknown - skip */ }
                    }
                }
            } catch (e: Exception) {
                if (isStreaming) {
                    onStateChanged("STREAM_ERROR: ${e.message}")
                    delay(TimeUnit.SECONDS.toMillis(2).toLong())
                }
            } finally {
                closeQuietly()
            }
        }
    }

    private fun sendClientHello() {
        output?.writeByte(0x01)
        output?.writeInt(0)
        output?.flush()
    }

    fun injectTouch(action: Int, x: Float, y: Float, pressure: Float = 1.0f, size: Float = 1.0f) {
        if (!isStreaming || output == null) return
        try {
            output!!.writeByte(0x02)
            output!!.writeInt(16)
            output!!.writeByte(action)
            output!!.writeFloat(x)
            output!!.writeFloat(y)
            output!!.writeFloat(pressure)
            output!!.writeFloat(size)
            output!!.flush()
        } catch (_: Exception) { /* ignore */ }
    }

    fun injectKeycode(keycode: Int, metaState: Int = 0) {
        if (!isStreaming || output == null) return
        try {
            output!!.writeByte(0x02)
            output!!.writeInt(8)
            output!!.writeByte(3)
            output!!.writeInt(keycode)
            output!!.writeInt(metaState)
            output!!.flush()
        } catch (_: Exception) { /* ignore */ }
    }

    private fun parseVideoDimensions(payload: ByteArray): Pair<Int, Int> {
        if (payload.size >= 8) {
            val w = ((payload[0].toInt() and 0xFF) shl 8) or (payload[1].toInt() and 0xFF)
            val h = ((payload[2].toInt() and 0xFF) shl 8) or (payload[3].toInt() and 0xFF)
            return if (w > 0 && h > 0) Pair(w, h) else Pair(1080, 2400)
        }
        return Pair(1080, 2400)
    }

    private fun readFully(inStream: DataInputStream, buf: ByteArray) {
        inStream.readFully(buf)
    }

    private fun closeQuietly() {
        try { input?.close() } catch (_: Exception) {}
        try { output?.close() } catch (_: Exception) {}
        try { socket?.close() } catch (_: Exception) {}
        socket = null
        input = null
        output = null
    }
}
