package com.cosmic.livestudio.adb

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okio.BufferedSource
import okio.BufferedSink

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
 *
 * Catatan protokol touch (scrcpy v2.7):
 * Payload sentuh (32 bytes setelah type + size 4 byte):
 *   - action: 1 byte (0=down, 1=up, 2=move)
 *   - pointer_id: 8 bytes (big-endian)
 *   - x: 4 bytes (big-endian, coordinate x layar)
 *   - y: 4 bytes (big-endian, coordinate y layar)
 *   - screen_width: 2 bytes (big-endian)
 *   - screen_height: 2 bytes (big-endian)
 *   - action_button: 4 bytes (big-endian)
 *   - buttons: 4 bytes (big-endian)
 *
 * Protokol keycode (scrcpy v2.7):
 * Payload keycode (14 bytes setelah type + size 4 byte):
 *   - action: 1 byte (0=down, 1=up, 2=multi)
 *   - keycode: 4 bytes (big-endian)
 *   - repeat: 4 bytes (big-endian)
 *   - metastate: 4 bytes (big-endian)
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

    // Inject touch event ke HP 1 via kontrol scrcpy (scrcpy v2.7 protocol)
    fun injectTouch(action: Int, x: Int, y: Int, pressure: Int = 1, actionButton: Int = 0, buttons: Int = 0) {
        if (!isStreaming) return
        try {
            // CONTROL packet (0x00) dengan payload touch scrcpy v2.7
            // Format: type(1) + size(4) + payload(32 bytes)
            sink.writeByte(0x00.toByte()) // CONTROL type
            sink.writeInt(36)    // total payload size = 32 bytes
            // payload: action(1) + pointer_id(8) + x(4) + y(4) + screen_w(2) + screen_h(2) + action_button(4) + buttons(4)
            sink.writeByte(action.toByte()) // action: 0=down, 1=up, 2=move
            sink.writeLong(0L)      // pointer_id: 0 (single finger)
            sink.writeInt(x)        // x coordinate (big-endian int32)
            sink.writeInt(y)        // y coordinate (big-endian int32)
            sink.writeShort(1080)   // screen width (big-endian int16) — dummy/placeholder; akan di-update secara dinamis jika perlu
            sink.writeShort(2400)   // screen height (big-endian int16) — dummy/placeholder
            sink.writeInt(actionButton) // action button bits
            sink.writeInt(buttons)    // buttons state
            sink.flush()
        } catch (_: Exception) {}
    }

    // Inject keycode (scrcpy v2.7 protocol)
    fun injectKeycode(keycode: Int, metaState: Int = 0) {
        if (!isStreaming) return
        try {
            // CONTROL packet (0x00) dengan payload keycode scrcpy v2.7
            // Format: type(1) + size(4) + payload(14 bytes)
            sink.writeByte(0x00.toByte()) // CONTROL type
            sink.writeInt(14)    // total payload size = 14 bytes
            // payload: action(1) + keycode(4) + repeat(4) + metastate(4)
            sink.writeByte(0.toByte()) // action: 0=down
            sink.writeInt(keycode)       // keycode (big-endian int32)
            sink.writeInt(0)             // repeat count
            sink.writeInt(metaState)     // metaState (big-endian int32)
            sink.flush()
        } catch (_: Exception) {}
    }

    private suspend fun runStreamLoop() {
        try {
            // 1. Kirim dummy byte untuk meminta stream (scrcpy v2.7 protocol)
            sink.writeByte(0x00.toByte())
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
