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
 * Memisahkan stream Video (source) dan stream Kontrol (sink).
 * Protokol berdasarkan scrcpy v2.7:
 * - Control packet: 1 byte type + 31 bytes payload
 *   - INJECT_TOUCH_EVENT (type 0x02): action(1) + pointer_id(8) + x(4) + y(4) + screen_width(2) + screen_height(2) + pressure(2) + action_button(4) + buttons(4)
 * - Keycode packet: 14 bytes total (1 byte type + 13 bytes payload)
 *   - INJECT_KEYCODE: action(1) + keycode(4) + repeat(4) + meta_state(4)
 * - Video metadata: 1 dummy byte + device_name(64) + codec_id(4) + video_size(8)
 * - Video packets: header(12: pts_flags 8 + len 4) + payload(len bytes)
 */
class ScrcpyController(
    private val videoSource: BufferedSource,
    private val controlSink: BufferedSink?,
    private val onFrame: (data: ByteArray, w: Int, h: Int, ptsNs: Long, sync: Boolean) -> Unit,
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

    /** Inject touch event (type 0x02) ke stream Kontrol. */
    fun injectTouch(action: Int, x: Int, y: Int, pressureU16: Int = 0xFFFF) {
        val sink = controlSink ?: return
        if (!isStreaming) return
        try {
            val buf = ByteBuffer.allocate(32).order(ByteOrder.BIG_ENDIAN)
            buf.put(0x02.toByte())              // type: INJECT_TOUCH_EVENT
            buf.position(1)                       // payload starts at byte 1
            buf.putLong(0L)                       // pointer_id: 0 (8 bytes)
            buf.putInt(x)                         // x (4 bytes big-endian)
            buf.putInt(y)                         // y (4 bytes big-endian)
            buf.putShort(0.toShort())             // screen_width (2 bytes big-endian)
            buf.putShort(0.toShort())             // screen_height (2 bytes big-endian)
            buf.putShort(pressureU16.toShort())   // pressure (2 bytes u16 fixed-point)
            buf.putInt(0)                         // action_button (4 bytes)
            buf.putInt(0)                         // buttons (4 bytes)
            // Total: 1 + 8 + 4 + 4 + 2 + 2 + 2 + 4 + 4 = 31 bytes payload
            // + 1 byte type = 32 bytes total (sesuai scrcpy v2.7)
            sink.write(buf.array())
            sink.flush()
        } catch (_: Exception) { }
    }

    /** Inject keycode (type 0x00) ke stream Kontrol. */
    fun injectKeycode(keycode: Int) {
        val sink = controlSink ?: return
        if (!isStreaming) return
        try {
            // Down event (14 bytes total: 1 type + 13 payload)
            val down = ByteBuffer.allocate(14).order(ByteOrder.BIG_ENDIAN)
            down.put(0x00.toByte())              // type: INJECT_KEYCODE
            down.put(0.toByte())                 // action: down
            down.putInt(keycode)                 // keycode (big-endian int32)
            down.putInt(0)                        // repeat count
            down.putInt(0)                        // metaState
            sink.write(down.array())
            // Up event
            val up = ByteBuffer.allocate(14).order(ByteOrder.BIG_ENDIAN)
            up.put(0x00.toByte())                // type: INJECT_KEYCODE
            up.put(1.toByte())                   // action: up
            up.putInt(keycode)
            up.putInt(0)                          // repeat
            up.putInt(0)                          // metaState
            sink.write(up.array())
            sink.flush()
        } catch (_: Exception) { }
    }

    private suspend fun runStreamLoop() {
        try {
            // --- Metadata dari video source ---
            // Urutan byte di video socket (tunnel_forward=true mode):
            //   byte 0: dummy byte (0x00) untuk mendeteksi koneksi
            //   bytes 1-64: device name (64 bytes null-padded)
            //   bytes 65-68: codec ID (4 bytes big-endian)
            //   bytes 69-76: video width & height (8 bytes big-endian: width first, height second)
            //   bytes 77+: video packet stream (header 12 bytes: pts_flags 8 + len 4, lalu payload)

            // 1. Baca dummy byte
            val dummy = videoSource.readByte().toInt() and 0xFF
            if (dummy != 0) {
                onStateChanged("WARNING: dummy byte expected but got ${dummy.toByte()}, continuing anyway")
            }

            // 2. Baca device name (64 bytes)
            val nameBuf = ByteArray(64)
            videoSource.readFully(nameBuf)
            val deviceName = String(nameBuf, Charsets.UTF_8).trimEnd('\u0000', ' ')
            onStateChanged("DEVICE: $deviceName")

            // 3. Baca codec ID (4 bytes)
            val codecBuf = ByteArray(4)
            videoSource.readFully(codecBuf)
            val codecId = intBE(codecBuf, 0)

            // 4. Baca video size (8 bytes: width 4 + height 4)
            val sizeBuf = ByteArray(8)
            videoSource.readFully(sizeBuf)
            val vw = intBE(sizeBuf, 0)
            val vh = intBE(sizeBuf, 4)
            onStateChanged("STREAMING: ${vw}x${vh}")

            // 3. Loop baca paket video
            // Setiap paket memiliki header 12 bytes: pts_flags (8 bytes) + len (4 bytes BIG-ENDIAN)
            // Diikuti oleh [len] bytes payload.
            // 64-bit header scrcpy: bit tertinggi = flags (SYNC=bit0), 56 bit bawah = PTS dalam NANOSECONDE.
            // MediaCodec butuh PTS dalam MIKROSECONDE, jadi konversi dilakukan di sisi decoder.
            while (isStreaming) {
                val header = ByteArray(12)
                videoSource.readFully(header)
                val len = intBE(header, 8)

                if (len < 0 || len > (1 shl 22)) break

                val rawPts = longBE(header, 0)
                val flags = (rawPts ushr 56).toInt()
                val ptsNs = rawPts and 0x00FFFFFFFFFFFFFFL
                val sync = (flags and 0x01) != 0

                val payload = ByteArray(len)
                videoSource.readFully(payload)
                onFrame(payload, vw, vh, ptsNs, sync)
            }
        } catch (e: Exception) {
            if (isStreaming) {
                onStateChanged("STREAM_ERROR: ${e.message}")
                delay(2000)
            }
        }
    }

    private fun longBE(b: ByteArray, off: Int): Long {
        var v = 0L
        for (i in 0 until 8) {
            v = (v shl 8) or (b[off + i].toLong() and 0xFF)
        }
        return v
    }

    private fun intBE(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 24) or
            ((b[off + 1].toInt() and 0xFF) shl 16) or
                ((b[off + 2].toInt() and 0xFF) shl 8) or
                (b[off + 3].toInt() and 0xFF)
}