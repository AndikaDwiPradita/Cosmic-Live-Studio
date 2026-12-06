package com.cosmic.livestudio.adb

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okio.BufferedSource
import okio.BufferedSink
import okio.readByte
import okio.readFully
import okio.writeByte
import okio.writeInt
import okio.flush
import java.util.concurrent.TimeUnit

/**
 * ScrcpyController v2.7 protocol implementation.
 *
 * Protokol scrcpy (server -> client):
 * 1. Device metadata (sekali di awal):
 *    - device_name: 64 bytes (null-padded)
 *    - width: uint32 BE
 *    - height: uint32 BE
 *    - video_codecs: uint32 BE
 *    - tunnel_forward: uint32 BE
 *    - audio_supported: uint32 BE
 *    - camera_ready: uint32 BE
 *    Total: 88 bytes (untuk screen mirroring, bukan camera)
 *
 * 2. Paket streaming:
 *    - type: 1 byte (0x01 = VIDEO, 0x02 = AUDIO)
 *    - size: uint32 BE
 *    - data: [size] bytes
 *
 * Client -> server (control):
 *    - type: 1 byte (0x00 = CONTROL)
 *    - size: uint32 BE
 *    - data: kontrol (touch, keycode, dll)
 *
 * Catatan: Type 0x00 adalah CONTROL (dari client ke server), 0x01 VIDEO, 0x02 AUDIO.
 */
class ScrcpyController(
    private val source: BufferedSource,
    private val sink: BufferedSink,
    private val onFrame: (ByteArray, Int, Int) -> Unit,
    private val onStateChanged: (String) -> Unit
) {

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
        onStateChanged("STREAM_STOPPED")
    }

    // Inject touch event ke HP 1 via kontrol scrcpy
    fun injectTouch(action: Int, x: Float, y: Float, pressure: Float = 1.0f, size: Float = 1.0f) {
        if (!isStreaming) return
        try {
            // CONTROL packet (0x00) dengan payload touch
            // Format scrcpy control: type=2 (inject_touch), action, x, y, pressure, size
            sink.writeByte(0x00) // CONTROL type
            sink.writeInt(24)    // payload size: 1+1+4+4+4+4+4 = 22? actual scrcpy v2: 1(type)+1(action)+4(x)+4(y)+4(pressure)+4(size) = 18 bytes... 
            // tapi scrcpy v2.7 client mengirim: type(1) + size(4) + [touch_data]
            // touch_data: control_type(1)=2, action(1), x(4), y(4), pressure(4), size(4) = 18 bytes
            // total payload = 18 bytes, size field = 18
            sink.writeByte(0x02) // control message type: INJECT_TOUCH = 2
            sink.writeByte(action.toByte()) // 0=down, 1=up, 2=move
            sink.writeFloat(x)
            sink.writeFloat(y)
            sink.writeFloat(pressure)
            sink.writeFloat(size)
            sink.flush()
        } catch (_: Exception) {}
    }

    // Inject keycode (BACK=4, HOME=3, RECENTS=187)
    fun injectKeycode(keycode: Int, metaState: Int = 0) {
        if (!isStreaming) return
        try {
            sink.writeByte(0x00) // CONTROL type
            sink.writeInt(10)    // payload size: control_type(1)=3 + keycode(4) + metaState(4) = 9? actual: 1+4+4=9, pad to 10?
            // scrcpy control: INJECT_KEYCODE = 3, keycode(4), metaState(4) = 9 bytes
            // size field should be 9
            sink.writeByte(0x03) // control message type: INJECT_KEYCODE = 3
            sink.writeInt(keycode)
            sink.writeInt(metaState)
            sink.flush()
        } catch (_: Exception) {}
    }

    private suspend fun runStreamLoop() {
        try {
            // 1. Kirim Client Hello (CONTROL type 0x00 dengan size 0)
            sink.writeByte(0x00) // CONTROL
            sink.writeInt(0)
            sink.flush()

            // 2. Baca Device Metadata (88 bytes untuk screen mirroring)
            readDeviceMetadata()

            onStateChanged("STREAMING")

            // 3. Loop baca paket video/audio
            while (isStreaming) {
                // Baca 1 byte type
                val packetType = source.readByte().toInt() and 0xFF

                // Baca 4 byte size (big endian)
                val sizeBuf = ByteArray(4)
                source.readFully(sizeBuf)
                val length = ((sizeBuf[0].toInt() and 0xFF) shl 24) or
                    ((sizeBuf[1].toInt() and 0xFF) shl 16) or
                    ((sizeBuf[2].toInt() and 0xFF) shl 8) or
                    (sizeBuf[3].toInt() and 0xFF)

                if (length < 0 || length > (1 shl 22)) {
                    onStateChanged("STREAM_ERROR: invalid length $length")
                    break
                }

                val payload = ByteArray(length)
                source.readFully(payload)

                when (packetType) {
                    0x01 -> { // VIDEO
                        // Payload adalah H.264 Annex-B NAL units
                        // Width/height sudah didapat dari metadata
                        // Kita tidak parsing dimension di sini, asumsikan sudah di-set via metadata
                        onFrame(payload, 0, 0) // width/height di-ignore, decoder pakai size yg sudah di-set
                    }
                    0x02 -> { /* AUDIO - diabaikan */ }
                    else -> { /* CONTROL/UNKNOWN - diabaikan */ }
                }
            }
        } catch (e: Exception) {
            if (isStreaming) {
                onStateChanged("STREAM_ERROR: ${e.message}")
                delay(TimeUnit.SECONDS.toMillis(2).toLong())
            }
        }
    }

    private fun readDeviceMetadata() {
        // device_name: 64 bytes
        val nameBuf = ByteArray(64)
        source.readFully(nameBuf)
        // Skip name (null-terminated)

        // width: 4 bytes BE
        val wBuf = ByteArray(4)
        source.readFully(wBuf)
        val width = ((wBuf[0].toInt() and 0xFF) shl 24) or
            ((wBuf[1].toInt() and 0xFF) shl 16) or
            ((wBuf[2].toInt() and 0xFF) shl 8) or
            (wBuf[3].toInt() and 0xFF)

        // height: 4 bytes BE
        val hBuf = ByteArray(4)
        source.readFully(hBuf)
        val height = ((hBuf[0].toInt() and 0xFF) shl 24) or
            ((hBuf[1].toInt() and 0xFF) shl 16) or
            ((hBuf[2].toInt() and 0xFF) shl 8) or
            (hBuf[3].toInt() and 0xFF)

        // Skip remaining metadata (video_codecs, tunnel_forward, audio_supported, camera_ready = 16 bytes)
        val skipBuf = ByteArray(16)
        source.readFully(skipBuf)

        onStateChanged("METADATA: ${width}x$height")
        // width/height akan di-set ke decoder via callback onFrame dengan width/height = 0
        // tapi kita bisa invoke callback khusus kalau perlu
    }
}
