package com.cosmic.livestudio

import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.cosmic.livestudio.adb.KadbManager
import com.cosmic.livestudio.adb.ScrcpyController
import com.cosmic.livestudio.media.H264DecoderView
import com.flyfishxu.kadb.stream.AdbStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean

// ------------------------------------------------------------
// Cosmic Live Studio — MIRROR // ADB (client-only)
// UI monokrom OLED + logika pairing, push server, streaming via Kadb.
// ------------------------------------------------------------
class MainActivity : AppCompatActivity() {

    // Palette
    private val BG_PURE_BLACK = 0xFF000000.toInt()
    private val SURFACE_CARD = 0xFF0A0A0A.toInt()
    private val SURFACE_ELEVATED = 0xFF111111.toInt()
    private val BORDER_SUBTLE = 0xFF1F1F1F.toInt()
    private val BORDER_ACCENT = 0x66FFFFFF.toInt()
    private val TEXT_PRIMARY = 0xFFFFFFFF.toInt()
    private val TEXT_SECONDARY = 0xFF8E8E93.toInt()
    private val TEXT_MUTED = 0xFF48484A.toInt()
    private val OK_GREEN = 0xFF16C784.toInt()
    private val ERR_RED = 0xFFEA3943.toInt()

    // Root containers
    private lateinit var root: FrameLayout
    private lateinit var mainColumn: LinearLayout
    private lateinit var mirrorContainer: FrameLayout
    private lateinit var contentColumn: LinearLayout
    private lateinit var scroll: ScrollView

    // Header
    private lateinit var statusDot: View
    private lateinit var statusText: TextView

    // Section A
    private lateinit var ipInput: EditText
    private lateinit var pairPortInput: EditText
    private lateinit var pairCodeInput: EditText
    private lateinit var pairBtn: Button

    // Section B
    private lateinit var connectPortInput: EditText
    private lateinit var serverDebug: Switch
    private lateinit var connectBtn: Button
    private lateinit var logText: TextView

    // Stream options
    private lateinit var touchSwitch: Switch
    private lateinit var screenSwitch: Switch
    private lateinit var bitrateSeek: SeekBar
    private lateinit var bitrateLabel: TextView
    private var resIndex = 1          // 0=720P, 1=1080P, 2=NATIVE
    private var fpsIndex = 1          // 0=30, 1=60
    private lateinit var resButtons: List<Button>
    private lateinit var fpsButtons: List<Button>

    // Mirror view
    private lateinit var decoderView: H264DecoderView
    private lateinit var hudText: TextView

    // Reconnect overlay
    private lateinit var reconnectContainer: FrameLayout
    private lateinit var reconnectInfo: TextView
    private lateinit var reconnectBtn: Button

    // State
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var scrcpy: ScrcpyController? = null
    // Same preferences used for settings; key pair disimpan berdampingan agar ADB wireless
    // tetap di-authorized setelah aplikasi ditutup & dibuka ulang.
    private val kadbManager by lazy {
        KadbManager(getSharedPreferences("cosmic_live_studio", MODE_PRIVATE))
    }
    private var lastW = 1080
    private var lastH = 2400
    private var connectJobRunning = false
    private var autoReconnectCount = 0
    private var userDisconnected = false

    // Last used connection params (for reconnect page)
    private var lastIp = ""
    private var lastPort = 0
    private var lastResIndex = 1
    private var lastFpsIndex = 1
    private var lastBitrate = 8

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
    }

    // ================= UI BUILD =================
    private fun buildUi() {
        root = FrameLayout(this)
        root.setBackgroundColor(BG_PURE_BLACK)
        root.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        )

        // --- main column ---
        mainColumn = LinearLayout(this)
        mainColumn.orientation = LinearLayout.VERTICAL
        mainColumn.setBackgroundColor(BG_PURE_BLACK)

        mainColumn.addView(buildHeader())

        scroll = ScrollView(this)
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        scroll.layoutParams = lp
        scroll.isFillViewport = true

        contentColumn = LinearLayout(this)
        contentColumn.orientation = LinearLayout.VERTICAL
        contentColumn.setPadding(dp(12), dp(12), dp(12), dp(24))

        contentColumn.addView(buildSectionA())
        contentColumn.addView(buildSectionB())
        contentColumn.addView(buildLogCard())

        scroll.addView(contentColumn)
        mainColumn.addView(scroll)

        root.addView(mainColumn)
        root.addView(buildMirrorContainer())
        root.addView(buildReconnectOverlay())

        setContentView(root)
        loadSettings()
        updateStatus("DISCONNECTED", TEXT_SECONDARY)
    }

    private fun buildHeader(): View {
        val header = LinearLayout(this)
        header.orientation = LinearLayout.HORIZONTAL
        header.gravity = Gravity.CENTER_VERTICAL
        header.setBackgroundColor(SURFACE_CARD)
        header.setPadding(dp(14), dp(14), dp(14), dp(14))
        header.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )

        val titleBox = LinearLayout(this)
        titleBox.orientation = LinearLayout.VERTICAL
        titleBox.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)

        val title = TextView(this)
        title.text = "MIRROR // ADB"
        title.setTextColor(TEXT_PRIMARY)
        title.textSize = 15f
        title.setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
        titleBox.addView(title)

        val sub = TextView(this)
        sub.text = "CLIENT-ONLY · NO APP ON HOST"
        sub.setTextColor(TEXT_MUTED)
        sub.textSize = 9f
        sub.setTypeface(Typeface.MONOSPACE)
        titleBox.addView(sub)

        val statusRow = LinearLayout(this)
        statusRow.orientation = LinearLayout.HORIZONTAL
        statusRow.gravity = Gravity.CENTER_VERTICAL
        statusRow.setPadding(0, dp(6), 0, 0)

        statusDot = View(this)
        statusDot.layoutParams = LinearLayout.LayoutParams(dp(8), dp(8))
        statusDot.background = circle(TEXT_SECONDARY)
        val dotParams = statusDot.layoutParams as LinearLayout.LayoutParams
        dotParams.rightMargin = dp(6)
        statusRow.addView(statusDot)

        statusText = TextView(this)
        statusText.text = "DISCONNECTED"
        statusText.setTextColor(TEXT_SECONDARY)
        statusText.textSize = 10f
        statusText.setTypeface(Typeface.MONOSPACE)
        statusRow.addView(statusText)

        titleBox.addView(statusRow)
        header.addView(titleBox)

        val helpBtn = Button(this)
        helpBtn.text = "?"
        helpBtn.textSize = 13f
        helpBtn.setTextColor(TEXT_PRIMARY)
        helpBtn.background = box(SURFACE_ELEVATED, BORDER_SUBTLE, 20)
        val hlp = LinearLayout.LayoutParams(dp(38), dp(38))
        helpBtn.layoutParams = hlp
        helpBtn.setOnClickListener { showHelpDialog() }
        header.addView(helpBtn)

        return header
    }

    private fun buildSectionA(): View {
        val card = sectionCard("Wireless Debugging Pairing", "FIRST-TIME AUTH · pair HP 1 sekali di awal")

        ipInput = field("HP 1 IP Address", "192.168.43.1", numeric = false)
        pairPortInput = field("Pairing Port (5-digit)", "37842", numeric = true)
        pairCodeInput = field("Pairing Code (6-digit)", "482915", numeric = true)
        pairCodeInput.filters = arrayOf(InputFilter.LengthFilter(6))

        card.addView(lbl("HOST IP ADDRESS"))
        card.addView(ipInput)
        card.addView(lbl("PAIRING PORT (5-DIGIT)"))
        card.addView(pairPortInput)
        card.addView(lbl("PAIRING CODE (6-DIGIT)"))
        card.addView(pairCodeInput)

        // Tombol utama: RECONNECT (pakai setting tersimpan)
        val reconnectBtnMain = primaryButton("RECONNECT")
        reconnectBtnMain.setOnClickListener { doConnect() }
        card.addView(reconnectBtnMain)

        // Tombol sekunder: PAIR (hanya untuk pairing pertama kali)
        pairBtn = ghostButton("PAIR (pertama kali)")
        pairBtn.setOnClickListener { doPair() }
        card.addView(pairBtn)

        return card
    }

    private fun buildSectionB(): View {
        val card = sectionCard("ADB Stream Session", "SCRCPY ENGINE · H.264 / AVC")

        serverDebug = switchRow(card, "Server Debug Log", "Tampilkan log scrcpy server dari HP 1", true)

        connectPortInput = field("Connect Port (5-digit)", "41295", numeric = true)

        card.addView(lbl("CONNECT PORT"))
        card.addView(connectPortInput)

        // Resolution segmented
        card.addView(lbl("MAX RESOLUTION"))
        resButtons = buildSegmented(listOf("720P", "1080P", "NATIVE"), 1) { idx ->
            resIndex = idx
        }
        card.addView(resButtons.first().parent as View)

        // FPS segmented
        card.addView(lbl("FRAME RATE"))
        fpsButtons = buildSegmented(listOf("30 FPS", "60 FPS"), 1) { idx ->
            fpsIndex = idx
        }
        card.addView(fpsButtons.first().parent as View)

        // Bitrate
        val brRow = LinearLayout(this)
        brRow.orientation = LinearLayout.HORIZONTAL
        brRow.gravity = Gravity.CENTER_VERTICAL
        brRow.setPadding(0, dp(8), 0, dp(4))

        val brLabel = lbl("VIDEO BITRATE")
        brLabel.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        brRow.addView(brLabel)

        bitrateLabel = TextView(this)
        bitrateLabel.text = "8 Mbps"
        bitrateLabel.setTextColor(TEXT_PRIMARY)
        bitrateLabel.textSize = 12f
        bitrateLabel.setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
        brRow.addView(bitrateLabel)
        card.addView(brRow)

        bitrateSeek = SeekBar(this)
        bitrateSeek.max = 16
        bitrateSeek.progress = 8
        bitrateSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                bitrateLabel.text = "$progress Mbps"
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        card.addView(bitrateSeek)

        // Switches
        touchSwitch = switchRow(card, "Remote Touch Control", "Kendalikan layar HP 1 dari HP 2", true)
        screenSwitch = switchRow(card, "Turn Off HP 1 Screen", "Hemat baterai saat mirror", false)

        connectBtn = primaryButton("CONNECT & MIRROR")
        connectBtn.setOnClickListener { doConnect() }
        card.addView(connectBtn)

        return card
    }

    private fun buildLogCard(): View {
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.background = box(SURFACE_CARD, BORDER_SUBTLE, 12)
        card.setPadding(dp(12), dp(10), dp(12), dp(10))
        val lp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        lp.topMargin = dp(10)
        card.layoutParams = lp

        val title = TextView(this)
        title.text = "TERMINAL / LOG"
        title.setTextColor(TEXT_SECONDARY)
        title.textSize = 10f
        title.setTypeface(Typeface.MONOSPACE)
        card.addView(title)

        logText = TextView(this)
        logText.text = "> siap.\n"
        logText.setTextColor(TEXT_MUTED)
        logText.textSize = 10f
        logText.setTypeface(Typeface.MONOSPACE)
        logText.setPadding(0, dp(6), 0, 0)
        card.addView(logText)

        return card
    }

    private fun buildMirrorContainer(): View {
        mirrorContainer = FrameLayout(this)
        mirrorContainer.setBackgroundColor(BG_PURE_BLACK)
        mirrorContainer.visibility = View.GONE
        mirrorContainer.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        )

        decoderView = H264DecoderView(this)
        val videoLp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        videoLp.gravity = Gravity.CENTER
        decoderView.layoutParams = videoLp
        decoderView.onStatusChanged = { s -> log("$s") }
        decoderView.setOnTouchListener { v, event ->
            handleTouch(v, event)
        }
        mirrorContainer.addView(decoderView)

        // Top HUD
        val hudBar = LinearLayout(this)
        hudBar.orientation = LinearLayout.HORIZONTAL
        hudBar.gravity = Gravity.CENTER_VERTICAL
        hudBar.setBackgroundColor(0x88000000.toInt())
        hudBar.setPadding(dp(12), dp(8), dp(12), dp(8))
        val hudParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        hudParams.gravity = Gravity.TOP
        hudBar.layoutParams = hudParams

        val live = TextView(this)
        live.text = "● LIVE"
        live.setTextColor(OK_GREEN)
        live.textSize = 11f
        live.setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
        hudBar.addView(live)

        hudText = TextView(this)
        hudText.text = ""
        hudText.setTextColor(TEXT_PRIMARY)
        hudText.textSize = 11f
        hudText.setTypeface(Typeface.MONOSPACE)
        hudText.setPadding(dp(10), 0, dp(10), 0)
        hudText.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        hudBar.addView(hudText)

        // Tombol DISCONNECT dihapus dari HUD agar tidak menghalangi video

        mirrorContainer.addView(hudBar)

        // Bottom dock
        val dock = LinearLayout(this)
        dock.orientation = LinearLayout.HORIZONTAL
        dock.gravity = Gravity.CENTER_VERTICAL
        dock.setBackgroundColor(0x88000000.toInt())
        dock.setPadding(dp(8), dp(8), dp(8), dp(8))
        val dockParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        dockParams.gravity = Gravity.BOTTOM
        dock.layoutParams = dockParams

        dock.addView(dockButton("BACK") { scrcpy?.injectKeycode(4) })
        dock.addView(dockButton("HOME") { scrcpy?.injectKeycode(3) })
        dock.addView(dockButton("RECENTS") { scrcpy?.injectKeycode(187) })
        dock.addView(dockButton("SCREEN") { log("toggle screen: best-effort") })
        mirrorContainer.addView(dock)

        return mirrorContainer
    }

    private fun buildReconnectOverlay(): View {
        reconnectContainer = FrameLayout(this)
        reconnectContainer.setBackgroundColor(0xAA000000.toInt())
        reconnectContainer.visibility = View.GONE
        reconnectContainer.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        )

        // Center card
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.background = box(SURFACE_CARD, BORDER_SUBTLE, 20)
        card.setPadding(dp(24), dp(32), dp(24), dp(32))
        val lp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        card.layoutParams = lp

        val title = TextView(this)
        title.text = "KONEKS TERPUTUS"
        title.setTextColor(ERR_RED)
        title.textSize = 20f
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD)
        title.setGravity(Gravity.CENTER)
        card.addView(title)

        // Info text
        reconnectInfo = TextView(this)
        reconnectInfo.text = "Koneksi terputus. Coba reconnect?"
        reconnectInfo.setTextColor(TEXT_PRIMARY)
        reconnectInfo.textSize = 14f
        reconnectInfo.setTypeface(Typeface.MONOSPACE)
        reconnectInfo.setGravity(Gravity.CENTER)
        reconnectInfo.setPadding(0, dp(16), 0, dp(16))
        card.addView(reconnectInfo)

        // Last used settings preview
        val lastUsed = LinearLayout(this)
        lastUsed.orientation = LinearLayout.HORIZONTAL
        lastUsed.gravity = Gravity.CENTER
        lastUsed.setPadding(0, 0, 0, dp(24))

        val lastLabel = TextView(this)
        lastLabel.text = "Setting terakhir:"
        lastLabel.setTextColor(TEXT_MUTED)
        lastLabel.textSize = 10f
        lastUsed.addView(lastLabel)

        val lastVal = TextView(this)
        val resStr = listOf("720P", "1080P", "NATIVE")[lastResIndex]
        val fpsStr = if (lastFpsIndex == 1) "60 FPS" else "30 FPS"
        lastVal.text = if (lastIp.isNotEmpty()) "$lastIp:$lastPort · $resStr · $fpsStr · ${lastBitrate}Mbps"
            else "Belum pernah connect"
        lastVal.setTextColor(TEXT_SECONDARY)
        lastVal.textSize = 11f
        lastVal.setTypeface(Typeface.MONOSPACE)
        lastUsed.addView(lastVal)

        card.addView(lastUsed)

        // Reconnect button
        reconnectBtn = primaryButton("RECONNECT")
        reconnectBtn.setOnClickListener { doReconnect() }
        card.addView(reconnectBtn)

        // Disconnect button (untuk disconnect sepenuhnya)
        val disconnectBtn = ghostButton("DISCONNECT")
        disconnectBtn.setOnClickListener { doDisconnect() }
        card.addView(disconnectBtn)

        // Manual settings button
        val manualBtn = ghostButton("Ganti Setting")
        manualBtn.setOnClickListener { reconnectContainer.visibility = View.GONE }
        card.addView(manualBtn)

        reconnectContainer.addView(card)

        return reconnectContainer
    }

    private fun doReconnect() {
        if (lastIp.isEmpty()) {
            log("Belum pernah terhubung")
            return
        }
        if (connectJobRunning) {
            log("Connect sedang berjalan.")
            return
        }
        log("Sedang reconnect ke $lastIp:$lastPort")
        updateStatus("RECONNECTING...", TEXT_SECONDARY)
        connectJobRunning = true
        userDisconnected = false
        reconnectContainer.visibility = View.GONE

        scope.launch {
            val resLabel = listOf("720P", "1080P", "NATIVE")[lastResIndex]
            val fps = if (lastFpsIndex == 1) 60 else 30
            val bitrate = lastBitrate
            val maxSize = when (lastResIndex) { 0 -> 1280; 1 -> 1920; else -> 0 }

            var ok = false
            var attempt = 0
            while (attempt < 2 && !ok && !userDisconnected) {
                attempt++
                if (attempt > 1) {
                    log("↻ Retry reconnect (percobaan $attempt)…")
                    delay(1200)
                }
                ok = runConnect(lastIp, lastPort, resLabel, fps, bitrate, maxSize)
            }
            connectJobRunning = false
            if (!ok && !userDisconnected) {
                updateStatus("ERROR", ERR_RED)
                runOnUiThread { setBusy(connectBtn, false) }
            }
        }
    }

    private fun showReconnectOverlay(reason: String) {
        runOnUiThread {
            reconnectContainer.visibility = View.VISIBLE
            reconnectInfo.text = reason
            updateStatus("DISCONNECTED", ERR_RED)
        }
    }

    // ================= INTERACTION =================
    private fun doPair() {
        val ip = ipInput.text.toString().trim()
        val portStr = pairPortInput.text.toString().trim()
        val code = pairCodeInput.text.toString().trim()

        if (ip.isEmpty() || ip.count { it == '.' } != 3) {
            log("IP tidak valid: $ip"); return
        }
        val port = portStr.toIntOrNull()
        if (port == null || port !in 1024..65535) {
            log("Pairing port tidak valid: $portStr"); return
        }
        if (code.length != 6) {
            log("Pairing code harus 6 digit"); return
        }

        updateStatus("PAIRING…", TEXT_SECONDARY)
        log("Pairing ke $ip:$port …")
        setBusy(pairBtn, true)

        scope.launch {
            try {
                kadbManager.ensureKeyPair()
                val ok = kadbManager.pair(ip, port, code)
                runOnUiThread {
                    setBusy(pairBtn, false)
                    if (ok) {
                        updateStatus("PAIRED", OK_GREEN)
                        log("✔ Pairing sukses. Siap connect.")
                        Toast.makeText(this@MainActivity, "Paired ✔", Toast.LENGTH_SHORT).show()
                    } else {
                        updateStatus("PAIR FAILED", ERR_RED)
                        log("✘ Pairing gagal. Cek IP / Port / Kode di HP 1.")
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    setBusy(pairBtn, false)
                    updateStatus("PAIR FAILED", ERR_RED)
                    log("✘ Pairing exception: ${e.message}")
                }
            }
        }
    }

    private fun doConnect() {
        if (connectJobRunning) { log("Connect sedang berjalan."); return }
        
        // Simpan setting sebelum connect
        saveSettings()

        val ip = ipInput.text.toString().trim()
        val port = connectPortInput.text.toString().trim().toIntOrNull()
        if (ip.isEmpty() || port == null || port !in 1024..65535) {
            log("IP / Connect Port tidak valid"); return
        }
        if (scrcpy != null) { log("Sudah streaming."); return }

        userDisconnected = false
        autoReconnectCount = 0
        updateStatus("CONNECTING…", TEXT_SECONDARY)
        log("Connect $ip:$port […]")
        setBusy(connectBtn, true)
        connectJobRunning = true

        // Simpan parameter terakhir untuk reconnect
        lastIp = ip
        lastPort = port
        lastResIndex = resIndex
        lastFpsIndex = fpsIndex
        lastBitrate = bitrateSeek.progress

        scope.launch {
            val resLabel = listOf("720P", "1080P", "NATIVE")[resIndex]
            val fps = if (fpsIndex == 1) 60 else 30
            val bitrate = bitrateSeek.progress
            val maxSize = when (resIndex) { 0 -> 1280; 1 -> 1920; else -> 0 }

            var ok = false
            var attempt = 0
            while (attempt < 2 && !ok && !userDisconnected) {
                attempt++
                if (attempt > 1) {
                    log("↻ Retry connect (percobaan $attempt)…")
                    delay(1200)
                }
                ok = runConnect(ip, port, resLabel, fps, bitrate, maxSize)
            }
            connectJobRunning = false
            if (!ok && !userDisconnected) {
                updateStatus("ERROR", ERR_RED)
                runOnUiThread { setBusy(connectBtn, false) }
            }
        }
    }

    /**
     * Satu percobaan connect penuh. Return true bila stream benar-benar berjalan
     * (status STREAMING tercapai dalam batas waktu).
     */
    private suspend fun runConnect(
        ip: String,
        port: Int,
        resLabel: String,
        fps: Int,
        bitrate: Int,
        maxSize: Int
    ): Boolean {
        val streaming = AtomicBoolean(false)
        val failed = AtomicBoolean(false)

        try {
            // 1. Koneksi ADB: satu untuk video/utama, satu terpisah untuk kontrol.
            //    Pemisahan mencegah race SSLEngine (unwrap video vs wrap kontrol).
            kadbManager.ensureKeyPair()
            if (!kadbManager.connect(ip, port)) throw Exception("Gagal konek ADB (utama).")
            log("ADB utama tersambung.")

            if (!kadbManager.connectControl(ip, port)) throw Exception("Gagal konek ADB (kontrol).")
            log("ADB kontrol tersambung.")

            // 2. Salin scrcpy-server.jar dari assets ke cache lokal
            val local = File(cacheDir, "scrcpy-server.jar")
            extractAsset("scrcpy-server.jar", local)
            log("scrcpy-server.jar: ${local.length()} bytes")

            // 3. Push ke HP 1
            val remote = "/data/local/tmp/scrcpy-server.jar"
            kadbManager.pushFile(local.absolutePath, remote)
            log("Server jar di-push ke $remote")

            // 4. Jalankan server scrcpy v2.7 di background.
            //    tunnel_forward=true → server/listen di localabstract:scrcpy (kita pakai OPEN).
            //    audio=false → tidak perlu socket audio (menghindari accept blocking).
            val args = "CLASSPATH=$remote app_process / com.genymobile.scrcpy.Server 2.7 " +
                       "tunnel_forward=true control=true audio=false " +
                       "max_size=$maxSize max_fps=$fps video_bit_rate=${bitrate * 1_000_000}"

            val shellCmd = "$args > /data/local/tmp/scrcpy.log 2>&1 &"
            kadbManager.shell(shellCmd)
            log("Server command sent.")

            // 5. Tunggu server siap, lalu baca log untuk diagnostik
            delay(1200)

            if (serverDebug.isChecked) {
                try {
                    val serverLog = kadbManager.shell("cat /data/local/tmp/scrcpy.log").trim()
                    if (serverLog.isNotEmpty()) log("Server log:\n$serverLog")
                } catch (_: Exception) {}
            }

            // 6. Tampilkan mirror & tunggu TextureView surface siap sebelum streaming,
            //    supaya frame pertama tidak terbuang.
            runOnUiThread {
                setBusy(connectBtn, false)
                showMirror()
            }
            var waited = 0
            while (!decoderView.isSurfaceReady && waited < 2500) {
                delay(50)
                waited += 50
            }
            log(if (decoderView.isSurfaceReady) "Surface decoder siap." else "Surface decoder belum siap, lanjut.")

            // 7. Buka stream VIDEO (retry polling karena server mungkin belum bind socket)
            log("Opening video socket…")
            val videoStream = openVideoStreamWithRetry() ?: throw Exception("Gagal video socket")
            log("Video socket terbuka.")

            // 8. Buka stream KONTROL (koneksi terpisah)
            log("Opening control socket…")
            val controlStream = kadbManager.openControlStream("localabstract:scrcpy")
                ?: throw Exception("Gagal control socket")
            log("Control socket terbuka.")

            // 9. Controller scrcpy
            scrcpy = ScrcpyController(
                videoSource = videoStream.source,
                controlSink = controlStream.sink,
                onVideoSize = { w, h ->
                    decoderView.setVideoSize(w, h)
                    lastW = w
                    lastH = h
                },
                onConfig = { config ->
                    decoderView.setCodecConfig(config)
                    log("Server config diterima (${config.size} byte)")
                },
                onFrame = { data, ptsUs, keyFrame ->
                    decoderView.feedFrame(data, ptsUs, keyFrame)
                },
                onStateChanged = { state ->
                    log("stream: $state")
                    when {
                        state.startsWith("STREAMING") -> {
                            streaming.set(true)
                            updateStatus("STREAMING", OK_GREEN)
                            runOnUiThread {
                                hudText.text = "$ip · $resLabel · $fps FPS · $bitrate Mbps"
                            }
                        }
                        state.startsWith("STREAM_ERROR") -> {
                            failed.set(true)
                            updateStatus("STREAM ERROR", ERR_RED)
                            // Tampilkan overlay reconnect untuk koneksi yang terputus
                            if (!userDisconnected) {
                                scope.launch { delay(500); showReconnectOverlay(state) }
                            }
                        }
                    }
                }
            )
            scrcpy?.start(scope)

            // 10. Tunggu status STREAMING (batas 10 detik)
            val deadline = System.currentTimeMillis() + 10_000
            while (System.currentTimeMillis() < deadline) {
                if (streaming.get()) return true
                if (failed.get()) return false
                if (userDisconnected) return false
                delay(100)
            }
            log("✘ Stream tidak menghasilkan frame dalam 10 detik.")
            return false
        } catch (e: Exception) {
            log("✘ ${e.message ?: e.toString()}")
            updateStatus("ERROR", ERR_RED)
            return false
        } finally {
            if (!streaming.get()) {
                // Bersihkan sesi yang gagal supaya retry bisa lewat dengan koneksi baru.
                try { scrcpy?.stop() } catch (_: Exception) {}
                scrcpy = null
                kadbManager.close()
            }
        }
    }

    /** Polling buka stream video ADB sampai berhasil (maks ~10 detik). */
    private suspend fun openVideoStreamWithRetry(): AdbStream? {
        var attempt = 0
        while (attempt < 20) {
            attempt++
            val stream = try {
                kadbManager.openVideoStream("localabstract:scrcpy")
            } catch (_: Exception) {
                null
            }
            if (stream != null) return stream
            delay(400)
        }
        return null
    }

    private fun doDisconnect() {
        userDisconnected = true
        scope.launch {
            try { scrcpy?.stop() } catch (_: Exception) {}
            scrcpy = null
            kadbManager.close()
            runOnUiThread {
                hideMirror()
                updateStatus("DISCONNECTED", TEXT_SECONDARY)
                log("Disconnected.")
                Toast.makeText(this@MainActivity, "Disconnected", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun handleTouch(v: View, event: MotionEvent): Boolean {
        val ctrl = scrcpy ?: return false
        if (!touchSwitch.isChecked) return false
        if (lastW <= 0 || lastH <= 0) return false
        if (v.width <= 0 || v.height <= 0) return false
        val nx = (event.x / v.width) * lastW
        val ny = (event.y / v.height) * lastH
        val intX = nx.toInt()
        val intY = ny.toInt()
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> ctrl.injectTouch(0, intX, intY, 0xFFFF)
            MotionEvent.ACTION_MOVE -> ctrl.injectTouch(2, intX, intY, 0xFFFF)
            MotionEvent.ACTION_UP -> ctrl.injectTouch(1, intX, intY, 0)
        }
        return true
    }

    // ================= UI HELPERS =================
    private fun showMirror() {
        mainColumn.visibility = View.GONE
        mirrorContainer.visibility = View.VISIBLE
    }

    private fun hideMirror() {
        mirrorContainer.visibility = View.GONE
        mainColumn.visibility = View.VISIBLE
    }

    private fun updateStatus(text: String, color: Int) {
        runOnUiThread {
            statusText.text = text
            statusText.setTextColor(color)
            statusDot.background = circle(color)
        }
    }

    private fun log(msg: String) {
        runOnUiThread {
            logText.append("> $msg\n")
            (logText.parent as? View)?.let { scroll.fullScroll(View.FOCUS_DOWN) }
        }
    }

    private fun setBusy(btn: Button, busy: Boolean) {
        btn.isEnabled = !busy
        btn.alpha = if (busy) 0.5f else 1f
    }

    private fun extractAsset(name: String, dest: File) {
        assets.open(name).use { input ->
            FileOutputStream(dest).use { output -> input.copyTo(output) }
        }
    }

    private fun showHelpDialog() {
        AlertDialog.Builder(this)
            .setTitle("Setup HP 1 (Tanpa Aplikasi)")
            .setMessage(
                "1. Aktifkan Hotspot HP 1 atau sambungkan kedua HP ke Wi-Fi yang sama.\n\n" +
                "2. Buka Opsi Pengembang → aktifkan Proses Debug Nirkabel (Wireless Debugging).\n\n" +
                "3. Ketuk \"Pasangkan perangkat dengan kode\" di HP 1, lalu masukkan IP, Port & Kode Pairing di HP 2."
            )
            .setPositiveButton("MENGERTI", null)
            .show()
    }

    // ================= BUILD HELPERS =================
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun sectionCard(title: String, subtitle: String): LinearLayout {
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.background = box(SURFACE_CARD, BORDER_SUBTLE, 14)
        card.setPadding(dp(14), dp(14), dp(14), dp(14))
        val lp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        lp.bottomMargin = dp(12)
        card.layoutParams = lp

        val t = TextView(this)
        t.text = title
        t.setTextColor(TEXT_PRIMARY)
        t.textSize = 13f
        t.setTypeface(Typeface.DEFAULT, Typeface.BOLD)
        card.addView(t)

        val s = TextView(this)
        s.text = subtitle
        s.setTextColor(TEXT_MUTED)
        s.textSize = 9f
        s.setTypeface(Typeface.MONOSPACE)
        s.setPadding(0, dp(2), 0, dp(8))
        card.addView(s)

        return card
    }

    private fun lbl(text: String): TextView {
        val tv = TextView(this)
        tv.text = text
        tv.setTextColor(TEXT_SECONDARY)
        tv.textSize = 9f
        tv.setTypeface(Typeface.MONOSPACE)
        tv.setPadding(0, dp(8), 0, dp(3))
        return tv
    }

    private fun field(hint: String, value: String, numeric: Boolean): EditText {
        val et = EditText(this)
        et.hint = hint
        et.setText(value)
        et.setTextColor(TEXT_PRIMARY)
        et.setHintTextColor(TEXT_MUTED)
        et.textSize = 14f
        et.setTypeface(Typeface.MONOSPACE)
        et.setSingleLine(true)
        et.setPadding(dp(10), dp(9), dp(10), dp(9))
        et.background = box(SURFACE_ELEVATED, BORDER_SUBTLE, 10)
        if (numeric) {
            et.inputType = InputType.TYPE_CLASS_NUMBER
            et.filters = arrayOf(InputFilter.LengthFilter(8))
        }
        return et
    }

    private fun primaryButton(text: String): Button {
        val b = Button(this)
        b.text = text
        b.setTextColor(0xFF000000.toInt())
        b.textSize = 12f
        b.setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
        b.background = box(0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 10)
        val lp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        lp.topMargin = dp(12)
        b.layoutParams = lp
        return b
    }

    private fun ghostButton(text: String): Button {
        val b = Button(this)
        b.text = text
        b.setTextColor(TEXT_PRIMARY)
        b.textSize = 11f
        b.setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
        b.background = box(SURFACE_ELEVATED, BORDER_ACCENT, 10)
        val lp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        lp.topMargin = dp(10)
        b.layoutParams = lp
        return b
    }

    private fun dockButton(text: String, onClick: () -> Unit): Button {
        val b = Button(this)
        b.text = text
        b.setTextColor(TEXT_PRIMARY)
        b.textSize = 10f
        b.setTypeface(Typeface.MONOSPACE)
        b.background = box(0x33FFFFFF, 0x00FFFFFF, 8)
        val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        lp.marginEnd = dp(4)
        b.layoutParams = lp
        b.setOnClickListener { onClick() }
        return b
    }

    private fun buildSegmented(options: List<String>, initial: Int, onSelect: (Int) -> Unit): List<Button> {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.background = box(SURFACE_ELEVATED, BORDER_SUBTLE, 10)
        row.setPadding(dp(3), dp(3), dp(3), dp(3))
        row.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )

        val buttons = ArrayList<Button>()
        for ((i, label) in options.withIndex()) {
            val b = Button(this)
            b.text = label
            b.textSize = 11f
            b.setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            lp.marginEnd = if (i < options.size - 1) dp(3) else 0
            b.layoutParams = lp
            b.setOnClickListener {
                onSelect(i)
                buttons.forEachIndexed { idx, btn -> styleSegment(btn, idx == i) }
            }
            buttons.add(b)
            row.addView(b)
        }
        buttons.forEachIndexed { idx, btn -> styleSegment(btn, idx == initial) }
        return buttons
    }

    private fun styleSegment(b: Button, selected: Boolean) {
        if (selected) {
            b.setTextColor(0xFF000000.toInt())
            b.background = box(0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 8)
        } else {
            b.setTextColor(TEXT_SECONDARY)
            b.background = box(0x00000000, 0x00000000, 8)
        }
    }

    private fun switchRow(parent: LinearLayout, title: String, desc: String, checked: Boolean): Switch {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, dp(8), 0, dp(8))

        val texts = LinearLayout(this)
        texts.orientation = LinearLayout.VERTICAL
        texts.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)

        val t = TextView(this)
        t.text = title
        t.setTextColor(TEXT_PRIMARY)
        t.textSize = 12f
        texts.addView(t)

        val d = TextView(this)
        d.text = desc
        d.setTextColor(TEXT_MUTED)
        d.textSize = 9f
        d.setTypeface(Typeface.MONOSPACE)
        texts.addView(d)

        row.addView(texts)

        val sw = Switch(this)
        sw.isChecked = checked
        row.addView(sw)

        parent.addView(row)
        return sw
    }

    private fun circle(color: Int): GradientDrawable {
        val d = GradientDrawable()
        d.shape = GradientDrawable.OVAL
        d.setColor(color)
        return d
    }

    private fun box(fill: Int, stroke: Int, radiusDp: Int): GradientDrawable {
        val d = GradientDrawable()
        d.shape = GradientDrawable.RECTANGLE
        d.setColor(fill)
        if (stroke != 0) d.setStroke(1, stroke)
        d.cornerRadius = dp(radiusDp).toFloat()
        return d
    }

    // ================= SETTINGS PERSISTENCE =================
    private val prefs by lazy { getSharedPreferences("cosmic_live_studio", MODE_PRIVATE) }

    private fun saveSettings() {
        try {
            prefs.edit()
                .putString("ip", ipInput.text.toString().trim())
                .putString("pair_port", pairPortInput.text.toString().trim())
                .putString("pair_code", pairCodeInput.text.toString().trim())
                .putString("connect_port", connectPortInput.text.toString().trim())
                .putInt("res_index", resIndex)
                .putInt("fps_index", fpsIndex)
                .putInt("bitrate", bitrateSeek.progress)
                .putBoolean("server_debug", serverDebug.isChecked)
                .putBoolean("touch", touchSwitch.isChecked)
                .putBoolean("screen_off", screenSwitch.isChecked)
                .apply()
        } catch (_: Exception) {}
    }

    private fun loadSettings() {
        try {
            ipInput.setText(prefs.getString("ip", ipInput.text.toString()))
            pairPortInput.setText(prefs.getString("pair_port", pairPortInput.text.toString()))
            pairCodeInput.setText(prefs.getString("pair_code", pairCodeInput.text.toString()))
            connectPortInput.setText(prefs.getString("connect_port", connectPortInput.text.toString()))
            resIndex = prefs.getInt("res_index", resIndex).coerceIn(0, 2)
            fpsIndex = prefs.getInt("fps_index", fpsIndex).coerceIn(0, 1)
            bitrateSeek.progress = prefs.getInt("bitrate", bitrateSeek.progress).coerceIn(0, 16)
            serverDebug.isChecked = prefs.getBoolean("server_debug", serverDebug.isChecked)
            touchSwitch.isChecked = prefs.getBoolean("touch", touchSwitch.isChecked)
            screenSwitch.isChecked = prefs.getBoolean("screen_off", screenSwitch.isChecked)
            resButtons.forEachIndexed { i, b -> styleSegment(b, i == resIndex) }
            fpsButtons.forEachIndexed { i, b -> styleSegment(b, i == fpsIndex) }
            bitrateLabel.text = "${bitrateSeek.progress} Mbps"
        } catch (_: Exception) {}
    }

    override fun onDestroy() {
        super.onDestroy()
        try { scrcpy?.stop() } catch (_: Exception) {}
        kadbManager.close()
        scope.cancel()
    }
}
