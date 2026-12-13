package com.cosmic.livestudio.adb

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okio.BufferedSink
import okio.BufferedSource
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Implementasi klien protokol scrcpy v2.7.
 *
 * Urutan di video socket (tunnel_forward=true, send_dummy_byte=true default):
 *   byte 0      : dummy 0x00
 *   bytes 1-64  : nama device (64 byte, null-padded)
 *   bytes 65-68 : codec id (4 byte BE). 0 = stream dimatikan, 1 = error konfigurasi encoder
 *   bytes 69-76 : width (4 byte BE) + height (4 byte BE)
 *   bytes 77+   : paket: header 12 byte (ptsAndFlags 8 byte BE + size 4 byte BE) + payload
 *
 * Flag pada ptsAndFlags (scrcpy v2.7 / Streamer.java):
 *   bit 63 = PACKET_FLAG_CONFIG   (payload = SPS/PPS, bukan frame video)
 *   bit 62 = PACKET_FLAG_KEY_FRAME
 *   bit 0..61 = PTS dalam MIKRODETIK (presentationTimeUs, apa yang MediaCodec harapkan)
 *
 * Control socket (big-endian):
 *   INJECT_KEYCODE (0x00): action(1) + keycode(4) + repeat(4) + metaState(4) = 14 byte
 *   INJECT_TOUCH   (0x02): action(1) + pointerId(8) + x(4) + y(4) + screenW(2) + screenH(2)
 *                          + pressure(2, u16 fixed point) + actionButton(4) + buttons(4) = 32 byte
 *
 * Semua operasi I/O berjalan pada satu thread (coroutine pemanggil), jadi tidak ada
 * akses bersamaan ke SSLEngine/Kadb dari dua thread — ini mencegah "TLS write returned -1".
 */
class ScrcpyController(
    private val videoSource: BufferedSource,
    private val controlSink: BufferedSink?,
    private val onVideoSize: (Int, Int) -> Unit,
    private val onConfig: (ByteArray) -> Unit,
    private val onFrame: (data: ByteArray, ptsUs: Long, keyFrame: Boolean) -> Unit,
    private val onStateChanged: (String) -> Unit
) {

    private var job: Job? = null
    var isStreaming: Boolean = false
        private set

    @Volatile
    private var videoW = 0

    @Volatile
    private var videoH = 0

    private val controlLock = Any()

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

    /** INJECT_TOUCH_EVENT: x/y dalam koordinat piksel video (bukan layar tampilan HP 2). */
    fun injectTouch(action: Int, x: Int, y: Int, pressureU16: Int = 0xFFFF) {
        val sink = controlSink ?: return
        val w = videoW
        val h = videoH
        if (!isStreaming || w <= 0 || h <= 0) return
        try {
            val buf = ByteBuffer.allocate(32).order(ByteOrder.BIG_ENDIAN)
            buf.put(0x02.toByte())              // type: INJECT_TOUCH_EVENT
            buf.put(action.toByte())            // action: 0=down, 2=move, 1=up
            buf.putLong(0L)                     // pointer_id
            buf.putInt(x.coerceIn(0, w))
            buf.putInt(y.coerceIn(0, h))
            buf.putShort(w.coerceIn(0, 65535).toShort())   // screen_width (video width)
            buf.putShort(h.coerceIn(0, 65535).toShort())   // screen_height (video height)
            buf.putShort(pressureU16.toShort())            // pressure (u16 fixed point)
            buf.putInt(0)                                  // action_button (0 = sentuh jari)
            buf.putInt(if (action == 0 || action == 2) 1 else 0) // buttons: primary tombol saat ditekan/digeser
            synchronized(controlLock) {
                sink.write(buf.array())
                sink.flush()
            }
        } catch (_: Exception) { }
    }

    /** INJECT_KEYCODE: kirim pasangan down + up. */
    fun injectKeycode(keycode: Int) {
        val sink = controlSink ?: return
        if (!isStreaming) return
        try {
            val down = keyPacket(0, keycode)
            val up = keyPacket(1, keycode)
            synchronized(controlLock) {
                sink.write(down)
                sink.write(up)
                sink.flush()
            }
        } catch (_: Exception) { }
    }

    private fun keyPacket(action: Int, keycode: Int): ByteArray {
        val buf = ByteBuffer.allocate(14).order(ByteOrder.BIG_ENDIAN)
        buf.put(0x00.toByte())       // type: INJECT_KEYCODE
        buf.put(action.toByte())     // 0 = down, 1 = up
        buf.putInt(keycode)
        buf.putInt(0)                // repeat
        buf.putInt(0)                // metaState
        return buf.array()
    }

    private suspend fun runStreamLoop() {
        try {
            // 1. Dummy byte yang dikirim server agar klien mendeteksi koneksi gagal.
            val dummy = videoSource.readByte().toInt() and 0xFF
            if (dummy != 0) {
                onStateChanged("WARNING: dummy byte = $dummy, tetap lanjut")
            }

            // 2. Nama device (64 byte).
            val nameBuf = ByteArray(64)
            videoSource.readFully(nameBuf)
            val deviceName = String(nameBuf, Charsets.UTF_8).trimEnd('\u0000', ' ')
            onStateChanged("DEVICE: $deviceName")

            // 3. Codec id. 0 = server menonaktifkan video, 1 = error konfigurasi encoder.
            val codecBuf = ByteArray(4)
            videoSource.readFully(codecBuf)
            val codecId = intBE(codecBuf, 0)
            if (codecId <= 1) {
                isStreaming = false
                onStateChanged(if (codecId == 1) "STREAM_ERROR: encoder gagal diinisialisasi"
                    else "STREAM_DISABLED: video dimatikan server")
                return
            }

            // 4. Ukuran video asli dari encoder.
            val sizeBuf = ByteArray(8)
            videoSource.readFully(sizeBuf)
            val vw = intBE(sizeBuf, 0)
            val vh = intBE(sizeBuf, 4)
            videoW = vw
            videoH = vh
            onVideoSize(vw, vh)
            onStateChanged("STREAMING: ${vw}x${vh}")

            // 5. Paket video: ptsAndFlags (8 byte) + size (4 byte) + payload.
            while (isStreaming) {
                val header = ByteArray(12)
                videoSource.readFully(header)
                val ptsAndFlags = longBE(header, 0)
                val len = intBE(header, 8)

                if (len <= 0 || len > (1 shl 24)) {
                    onStateChanged("STREAM_ERROR: ukuran paket tidak valid ($len)")
                    break
                }

                val config = (ptsAndFlags and (1L shl 63)) != 0L
                val keyFrame = (ptsAndFlags and (1L shl 62)) != 0L
                val ptsUs = ptsAndFlags and ((1L shl 62) - 1)

                val payload = ByteArray(len)
                videoSource.readFully(payload)
                if (config) onConfig(payload) else onFrame(payload, ptsUs, keyFrame)
            }
        } catch (e: Exception) {
            if (isStreaming) {
                onStateChanged("STREAM_ERROR: ${e.message ?: e.toString()}")
                delay(200)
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
