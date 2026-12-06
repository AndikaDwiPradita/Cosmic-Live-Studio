package com.cosmic.livestudio.adb

import com.flyfishxu.kadb.Kadb
import com.flyfishxu.kadb.cert.KadbCert
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Wrapper di atas library Kadb 1.3.0 yang mengimplementasikan protokol ADB biner asli
 * (bukan placeholder socket teks). Digunakan untuk pairing Wireless Debugging,
 * koneksi ADB, push file, eksekusi shell, dan port forwarding.
 */
class KadbManager {

    private var kadb: Kadb? = null

    // Pastikan kunci RSA ADB tersedia (digunakan oleh Kadb secara otomatis saat pair & connect)
    suspend fun ensureKeyPair() = withContext(Dispatchers.IO) {
        try {
            KadbCert.getOrError()
        } catch (_: IllegalStateException) {
            KadbCert.get()
        }
    }

    // Pairing Wireless Debugging ke HP 1 (TLS 1.3 + SPAKE2+ via 6-digit kode)
    suspend fun pair(host: String, port: Int, code: String): Boolean = withContext(Dispatchers.IO) {
        try {
            Kadb.pair(host, port, code)
            true
        } catch (e: Exception) {
            false
        }
    }

    // Koneksi ADB ke HP 1 (membutuhkan pasangan sudah di-pair)
    suspend fun connect(host: String, port: Int): Boolean = withContext(Dispatchers.IO) {
        try {
            kadb = Kadb.create(host, port)
            true
        } catch (e: Exception) {
            false
        }
    }

    // Push file lokal ke HP 1 (protokol ADB SYNC)
    suspend fun pushFile(localPath: String, remotePath: String): Boolean = withContext(Dispatchers.IO) {
        try {
            kadb?.push(File(localPath), remotePath)
            true
        } catch (e: Exception) {
            false
        }
    }

    // Jalankan perintah shell di HP 1
    suspend fun shell(command: String): String = withContext(Dispatchers.IO) {
        kadb?.shell(command)?.output ?: ""
    }

    // Forward port TCP lokal (HP 2) ke port TCP di HP 1
    suspend fun tcpForward(localPort: Int, remotePort: Int): Boolean = withContext(Dispatchers.IO) {
        try {
            kadb?.tcpForward(localPort, remotePort)
            true
        } catch (e: Exception) {
            false
        }
    }

    // Buka stream ADB langsung ke destination (contoh: "localabstract:scrcpy")
    suspend fun openStream(destination: String) = withContext(Dispatchers.IO) {
        kadb?.open(destination)
    }

    fun getKadb(): Kadb? = kadb

    fun close() {
        kadb = null
    }
}
