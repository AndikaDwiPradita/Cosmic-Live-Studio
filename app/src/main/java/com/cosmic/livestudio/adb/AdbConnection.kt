package com.cosmic.livestudio.adb

import android.content.Context
import java.io.EOFException
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.security.Security
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManagerFactory
import java.security.KeyStore
import org.conscrypt.Conscrypt
import org.bouncycastle.jce.provider.BouncyCastleProvider

// ------------------------------------------------------------
// AdbConnection: ADB TCP/TLS shell connection, SYNC push & shell
// Mirrors: adb connect, adb sync push scrcpy-server.jar, adb shell server launch
// ------------------------------------------------------------
class AdbConnection(
    private val context: Context?,
    private val host: String,
    private val port: Int
) {

    init {
        Security.insertProviderAt(BouncyCastleProvider(), 1)
    }

    private var socket: Socket? = null
    private var input: java.io.InputStream? = null
    private var output: OutputStream? = null

    var isConnected: Boolean = false
        private set

    // Open ADB connection to host:port (TLS when useTls = true)
    fun connect(useTls: Boolean = false): Boolean {
        return try {
            val sock = Socket().apply {
                connect(InetSocketAddress(host, port), 10000)
                soTimeout = 10000
                tcpNoDelay = true
            }
            if (useTls) {
                val sslContext = SSLContext.getInstance("TLSv1.3")
                sslContext.init(null, trustAllManagers(), SecureRandom())
                val sslSock = sslContext.socketFactory.createSocket(sock, host, port, true) as SSLSocket
                sslSock.enabledProtocols = arrayOf("TLSv1.3")
                sslSock.startHandshake()
                socket = sslSock
            } else {
                socket = sock
            }
            input = socket!!.inputStream
            output = socket!!.outputStream
            isConnected = true
            true
        } catch (e: Exception) {
            close()
            false
        }
    }

    // ADB SYNC push: push local file to remote path on host
    fun syncPush(localPath: String, remotePath: String): Boolean {
        if (!isConnected) return false
        return try {
            val file = java.io.File(localPath)
            val size = file.length()
            val cmd = ("SEND$remotePath\u00000644\u0000$size\n").toByteArray(StandardCharsets.UTF_8)
            output!!.write(cmd)
            output!!.write(file.readBytes())
            output!!.flush()

            // Read SYNC OK response (4 bytes "OKAY")
            val resp = ByteArray(4)
            readFully(input!!, resp)
            val ok = String(resp, StandardCharsets.UTF_8) == "OKAY"
            ok
        } catch (e: Exception) {
            close()
            false
        }
    }

    // Execute a shell command on the host via ADB
    fun shell(command: String): String {
        if (!isConnected) return ""
        return try {
            output!!.write(("shell:$command\n").toByteArray(StandardCharsets.UTF_8))
            output!!.flush()
            val buf = java.io.ByteArrayOutputStream()
            val tmp = ByteArray(4096)
            var read: Int
            while (input!!.available() > 0) {
                read = input!!.read(tmp)
                if (read < 0) break
                buf.write(tmp, 0, read)
            }
            buf.toString("UTF-8")
        } catch (e: Exception) {
            close()
            ""
        }
    }

    // Forward local port to remote port on host (scrcpy tunnel)
    fun forward(localPort: Int, remotePort: Int): Boolean {
        if (!isConnected) return false
        return try {
            output!!.write(("forward:tcp:$localPort;tcp:$remotePort\n").toByteArray(StandardCharsets.UTF_8))
            output!!.flush()
            val resp = ByteArray(4)
            readFully(input!!, resp)
            String(resp, StandardCharsets.UTF_8) == "OKAY"
        } catch (e: Exception) {
            close()
            false
        }
    }

    private fun readFully(inStream: java.io.InputStream, buf: ByteArray) {
        var offset = 0
        while (offset < buf.size) {
            val read = inStream.read(buf, offset, buf.size - offset)
            if (read < 0) throw EOFException()
            offset += read
        }
    }

    private fun trustAllManagers(): Array<javax.net.ssl.TrustManager> {
        val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        val ks = KeyStore.getInstance(KeyStore.getDefaultType())
        ks.load(null, null)
        tmf.init(ks)
        return tmf.trustManagers
    }

    fun close() {
        isConnected = false
        try { input?.close() } catch (_: Exception) {}
        try { output?.close() } catch (_: Exception) {}
        try { socket?.close() } catch (_: Exception) {}
        input = null
        output = null
        socket = null
    }
}
