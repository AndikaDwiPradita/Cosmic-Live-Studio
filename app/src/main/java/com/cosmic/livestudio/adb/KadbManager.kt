package com.cosmic.livestudio.adb

import android.content.SharedPreferences
import com.flyfishxu.kadb.Kadb
import com.flyfishxu.kadb.cert.KadbCert
import com.flyfishxu.kadb.stream.AdbStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Wrapper di atas library Kadb 1.3.0.
 *
 * Desain koneksi:
 *   - videoKadb  : koneksi ADB utama (pairing, shell, push, dan stream VIDEO)
 *   - controlKadb: koneksi ADB terpisah untuk stream KONTROL
 *
 * Alasan pemisahan: satu instance Kadb (= satu TCP/TLS channel dengan satu SSLEngine) tidak
 * aman jika diakses secara bersamaan dari dua thread. Thread pembaca video memanggil
 * engine.unwrap() sambil thread kontrol memanggil engine.wrap(); SSLEngine Java rusak dan
 * mengeluarkan "TLS write returned -1". Dengan dua koneksi terpisah, masing-masing SSLEngine
 * hanya digunakan oleh satu arah aliran, sehingga race condition tidak terjadi.
 */
class KadbManager(private val prefs: SharedPreferences) {

    private var videoKadb: Kadb? = null    // ADB utama: pairing/shell/push + stream video
    private var controlKadb: Kadb? = null  // stream kontrol terpisah

    // Pastikan kunci RSA ADB tersedia (digunakan oleh Kadb secara otomatis saat pair & connect).
    // Key pair disimpan di SharedPreferences agar tetap valid setelah aplikasi ditutup & dibuka.
    suspend fun ensureKeyPair() = withContext(Dispatchers.IO) {
        val savedCert = prefs.getString("adb_cert", null)
        val savedKey = prefs.getString("adb_key", null)
        if (!savedCert.isNullOrEmpty() && !savedKey.isNullOrEmpty()) {
            try {
                KadbCert.set(savedCert.toByteArray(), savedKey.toByteArray())
                return@withContext
            } catch (_: Exception) {
                // korpus gagal → generate baru
            }
        }
        val (cert, key) = try { KadbCert.getOrError() } catch (_: IllegalStateException) { KadbCert.get() }
        prefs.edit()
            .putString("adb_cert", String(cert))
            .putString("adb_key", String(key))
            .apply()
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

    // Koneksi ADB utama (untuk shell, push, dan stream video)
    suspend fun connect(host: String, port: Int): Boolean = withContext(Dispatchers.IO) {
        try {
            videoKadb = Kadb.create(host, port)
            true
        } catch (e: Exception) {
            false
        }
    }

    // Koneksi ADB terpisah untuk stream kontrol
    suspend fun connectControl(host: String, port: Int): Boolean = withContext(Dispatchers.IO) {
        try {
            controlKadb = Kadb.create(host, port)
            true
        } catch (e: Exception) {
            false
        }
    }

    // Buka stream VIDEO ke destination (contoh: "localabstract:scrcpy")
    suspend fun openVideoStream(destination: String): AdbStream? = withContext(Dispatchers.IO) {
        videoKadb?.open(destination)
    }

    // Buka stream KONTROL ke destination
    suspend fun openControlStream(destination: String): AdbStream? = withContext(Dispatchers.IO) {
        controlKadb?.open(destination)
    }

    // Push file lokal ke HP 1 (protokol ADB SYNC)
    suspend fun pushFile(localPath: String, remotePath: String): Boolean = withContext(Dispatchers.IO) {
        try {
            videoKadb?.push(File(localPath), remotePath)
            true
        } catch (e: Exception) {
            false
        }
    }

    // Jalankan perintah shell di HP 1
    suspend fun shell(command: String): String = withContext(Dispatchers.IO) {
        videoKadb?.shell(command)?.output ?: ""
    }

    // Forward port TCP lokal (HP 2) ke port TCP di HP 1
    suspend fun tcpForward(localPort: Int, remotePort: Int): Boolean = withContext(Dispatchers.IO) {
        try {
            videoKadb?.tcpForward(localPort, remotePort)
            true
        } catch (e: Exception) {
            false
        }
    }

    /** Tutup semua koneksi ADB dengan benar. */
    fun close() {
        try { videoKadb?.close() } catch (_: Exception) {}
        try { controlKadb?.close() } catch (_: Exception) {}
        videoKadb = null
        controlKadb = null
    }
}
