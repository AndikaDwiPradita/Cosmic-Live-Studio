package com.cosmic.livestudio.adb

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okio.BufferedSource
import okio.BufferedSink
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit

/**
 * ScrcpyController v2.7 protocol implementation.
 *
 * Protokol scrcpy v2.7 (berdasarkan source scrcpy server/client):
 *
 * 1. Device metadata (client membaca dari server):
 *    - device_name: 64 bytes (null-padded, fixed length)
 *    - video_codec_id: 4 bytes (big-endian uint32, 0x68323634 = "h264")
 *    - video_width: 4 bytes (big-endian uint32)
 *    - video_height: 4 bytes (big-endian uint32)
 *
 * 2. Paket streaming video:
 *    Setiap paket memiliki header 12 bytes:
 *      - pts_flags: 8 bytes (big-endian uint64)
 *      - len: 4 bytes (big-endian uint32, panjang payload H.264 NAL units)
 *    Diikuti oleh [len] bytes payload.
 *
 * Client -> server (control socket, scrcpy v2.7):
 *    - INJECT_TOUCH_EVENT (type 0x02, 32 bytes payload):
 *      - action: 1 byte
 *      - pointer_id: 8 bytes (big-endian uint64)
 *      - x: 4 bytes (big-endian int32)
 *      - y: 4 bytes (big-endian int32)
 *      - screen_width: 2 bytes (big-endian uint16)
 *      - screen_height: 2 bytes (big-endian uint16)
 *      - pressure: 2 bytes (big-endian uint16, fixed-point u16)
 *      - action_button: 4 bytes (big-endian uint32)
 *      - buttons: 4 bytes (big-endian uint32)
 *
 *    - INJECT_KEYCODE (type 0x00, 14 bytes payload):
 *      - action: 1 byte (0=down, 1=up, 2=multi)
 *      - keycode: 4 bytes (big-endian int32)
 *      - repeat: 4 bytes (big-endian uint32)
 *      - meta_state: 4 bytes (big-endian uint32)
 *
 * Catatan: Semua payload dikemas dengan ByteBuffer (big-endian) dan ditulis
 * sekaligus menggunakan sink.write(ByteArray) untuk menghindari ambiguitas
 * tipe Int/Byte pada okio 3.x (BufferedSink.writeByte(Byte) vs writeByte(Int)).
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

    /**
     * Inject touch event ke HP 1 via kontrol scrcpy v2.7 (type INJECT_TOUCH_EVENT = 2).
     *
     * @param action 0=down, 1=up, 2=move
     * @param x koordinat x dalam piksel layar HP 1
     * @param y koordinat y dalam piksel layar HP 1
     * @param pressureU16 tekanan sebagai u16 fixed-point (0xFFFF = 1.0)
     */
    fun injectTouch(
        action: Int,
        x: Int,
        y: Int,
        pressureU16: Int = 0xFFFF,
        actionButton: Int = 0,
        buttons: Int = 0
    ) {
        if (!isStreaming) return
        try {
            val buf = ByteBuffer.allocate(32).order(ByteOrder.BIG_ENDIAN)
            buf.put(0x02.toByte())              // type: INJECT_TOUCH_EVENT
            buf.put(action.toByte())             // action
            buf.putLong(0L)                      // pointer_id: 0 (single finger)
            buf.putInt(x)                        // x (big-endian int32)
            buf.putInt(y)                        // y (big-endian int32)
            buf.putShort(0.toShort())            // screen_width (placeholder; actual width di-metadata)
            buf.putShort(0.toShort())            // screen_height (placeholder; actual height di-metadata)
            buf.putShort(pressureU16.toShort())  // pressure (u16 fixed-point)
            buf.putInt(actionButton)             // action button
            buf.putInt(buttons)                  // buttons
            sink.write(buf.array())
            sink.flush()
        } catch (_: Exception) { }
    }

    /**
     * Inject keycode (kirim event down + up) ke HP 1 via kontrol scrcpy v2.7
     * (type INJECT_KEYCODE = 0).
     *
     * @param keycode kode tombol Android (misal KEYCODE_BACK=4, KEYCODE_HOME=3,
     *                KEYCODE_APP_SWITCH=187)
     * @param metaState meta state (bitmask META_*)
     */
    fun injectKeycode(keycode: Int, metaState: Int = 0) {
        if (!isStreaming) return
        try {
            val down = ByteBuffer.allocate(14).order(ByteOrder.BIG_ENDIAN)
            down.put(0x00.toByte())              // type: INJECT_KEYCODE
            down.put(0)                          // action: down
            down.putInt(keycode)
            down.putInt(0)                        // repeat
            down.putInt(metaState)
            sink.write(down.array())

            val up = ByteBuffer.allocate(14).order(ByteOrder.BIG_ENDIAN)
            up.put(0x00.toByte())                // type: INJECT_KEYCODE
            up.put(1)                             // action: up
            up.putInt(keycode)
            up.putInt(0)                          // repeat
            up.putInt(metaState)
            sink.write(up.array())
            sink.flush()
        } catch (_: Exception) { }
    }

    private suspend fun runStreamLoop() {
        try {
            // 1. Baca device name (64 bytes)
            val nameBuf = ByteArray(64)
            source.readFully(nameBuf)
            onStateChanged("DEVICE: " + String(nameBuf, Charsets.UTF_8).trimEnd('\u0000', ' '))

            // 2. Baca video codec id (4 bytes BE)
            val codecBuf = ByteArray(4)
            source.readFully(codecBuf)
            val codecId = intBE(codecBuf, 0)
            onStateChanged("CODEC: 0x" + Integer.toHexString(codecId))

            // 3. Baca video size (width 4 + height 4 = 8 bytes BE)
            val sizeBuf = ByteArray(8)
            source.readFully(sizeBuf)
            val vw = intBE(sizeBuf, 0)
            val vh = intBE(sizeBuf, 4)
            onStateChanged("VIDEO: ${vw}x${vh}")

            onStateChanged("STREAMING")

            // 4. Loop baca paket video (header 12 bytes: pts_flags 8 + len 4, lalu payload)
            while (isStreaming) {
                val header = ByteArray(12)
                source.readFully(header)
                val len = intBE(header, 8)

                if (len < 0 || len > (1 shl 22)) {
                    onStateChanged("STREAM_ERROR: invalid length $len")
                    break
                }

                val payload = ByteArray(len)
                source.readFully(payload)
                onFrame(payload, vw, vh)
            }
        } catch (e: Exception) {
            if (isStreaming) {
                onStateChanged("STREAM_ERROR: ${e.message}")
                delay(TimeUnit.SECONDS.toMillis(2).toLong())
            }
        }
    }

    // Baca int32 big-endian dari array byte mulai offset [off].
    private fun intBE(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 24) or
            ((b[off + 1].toInt() and 0xFF) shl 16) or
            ((b[off + 2].toInt() and 0xFF) shl 8) or
            (b[off + 3].toInt() and 0xFF)
}
