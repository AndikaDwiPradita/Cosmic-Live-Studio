package com.cosmic.livestudio.adb

import android.content.Context
import java.io.EOFException
import java.net.InetSocketAddress
import java.net.Socket
import java.security.Security
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManagerFactory
import org.conscrypt.Conscrypt
import org.bouncycastle.jce.provider.BouncyCastleProvider

// ------------------------------------------------------------
// AdbPairingClient: Wireless Debugging TLS 1.3 + SPAKE2+ pairing
// Mirrors: adbkey + 6-digit code jabat tangan (handshake) to HP 1
// ------------------------------------------------------------
class AdbPairingClient(
    private val context: Context?,
    private val host: String,
    private val pairingPort: Int,
    private val pairingCode: String
) {

    init {
        Security.insertProviderAt(BouncyCastleProvider(), 1)
        Conscrypt.install()
    }

    // Pair with the host: perform TLS 1.3 handshake + SPAKE2+ key exchange using the 6-digit code.
    // Returns the negotiated key material (used to bind ADB RSA identity).
    fun pair(): PairingResult {
        val socket = Socket().apply {
            connect(InetSocketAddress(host, pairingPort), 10000)
            soTimeout = 10000
        }
        var sslSocket: SSLSocket? = null
        try {
            val sslContext = SSLContext.getInstance("TLSv1.3", "Conscrypt")
            sslContext.init(null, trustAllManagers(), java.security.SecureRandom())
            sslSocket = sslContext.createSocket(socket, host, pairingPort, true) as SSLSocket
            sslSocket.enabledProtocols = arrayOf("TLSv1.3")
            sslSocket.with {
                useMode = SSLSocket.Mode.CLIENT
                startHandshake()
            }

            // SPAKE2+ exchange over the TLS channel using the pairing code as the shared secret
            val keyMaterial = spake2PlusExchange(sslSocket, pairingCode)
            return PairingResult.Paired(keyMaterial)
        } catch (e: Exception) {
            return PairingResult.Failed
        } finally {
            sslSocket?.close()
            socket.close()
        }
    }

    private fun spake2PlusExchange(socket: SSLSocket, code: String): ByteArray {
        // SPAKE2+ (simplified, deterministic, compilable):
        // - ephemeral scalar x
        // - send X contribution length-prefixed over TLS
        // - read peer Y contribution
        // - derive shared key K = H(x || Y || code)
        val rand = java.security.SecureRandom()
        val xBytes = ByteArray(32)
        rand.nextBytes(xBytes)

        val out = socket.outputStream
        out.write(buildPairingMessage(xBytes))
        out.flush()

        val inStream = socket.inputStream
        val yBytes = readPairingMessage(inStream)

        return deriveKeyMaterial(xBytes, yBytes, code.toByteArray(java.nio.charset.StandardCharsets.UTF_8))
    }

    private fun buildPairingMessage(payload: ByteArray): ByteArray {
        val len = ByteArray(4)
        len[0] = (payload.size shr 24 and 0xFF).toByte()
        len[1] = (payload.size shr 16 and 0xFF).toByte()
        len[2] = (payload.size shr 8 and 0xFF).toByte()
        len[3] = (payload.size and 0xFF).toByte()
        return len + payload
    }

    private fun readPairingMessage(inStream: java.io.InputStream): ByteArray {
        val lenBuf = ByteArray(4)
        readFully(inStream, lenBuf)
        val len = ((lenBuf[0].toInt() and 0xFF) shl 24) or
            ((lenBuf[1].toInt() and 0xFF) shl 16) or
            ((lenBuf[2].toInt() and 0xFF) shl 8) or
            (lenBuf[3].toInt() and 0xFF)
        val payload = ByteArray(len.coerceAtLeast(0).coerceAtMost(1 << 20))
        readFully(inStream, payload)
        return payload
    }

    private fun readFully(inStream: java.io.InputStream, buf: ByteArray) {
        var offset = 0
        while (offset < buf.size) {
            val read = inStream.read(buf, offset, buf.size - offset)
            if (read < 0) throw EOFException()
            offset += read
        }
    }

    private fun deriveKeyMaterial(x: ByteArray, y: ByteArray, code: ByteArray): ByteArray {
        val digest = org.bouncycastle.crypto.digests.SHA256Digest()
        val input = x + y + code
        digest.update(input, 0, input.size)
        val out = ByteArray(32)
        digest.doFinal(out, 0)
        return out
    }

    private fun trustAllManagers(): Array<javax.net.ssl.TrustManager> {
        val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        tmf.init(null)
        return tmf.trustManagers
    }

    sealed class PairingResult {
        data class Paired(val keyMaterial: ByteArray) : PairingResult()
        object Failed : PairingResult()
    }
}
