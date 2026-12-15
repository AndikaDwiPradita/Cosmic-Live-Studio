package com.cosmic.livestudio

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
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
// UI melalui WebView (cosmic-live-studio.html) + JavaScript bridge.
// Streaming video render oleh H264DecoderView (TextureView) ditimpa di atas WebView.
// ------------------------------------------------------------
class MainActivity : AppCompatActivity() {

    // Palette (digunakan untuk UI native saat diperlukan)
    private val BG_PURE_BLACK = 0xFF000000.toInt()
    private val TEXT_PRIMARY = 0xFFFFFFFF.toInt()
    private val TEXT_SECONDARY = 0xFF8E8E93.toInt()
    private val TEXT_MUTED = 0xFF48484A.toInt()
    private val OK_GREEN = 0xFF16C784.toInt()
    private val ERR_RED = 0xFFEA3943.toInt()

    // WebView utama yang menampilkan cosmic-live-studio.html
    private lateinit var webView: WebView

    // Video decoder (ditimpa di atas WebView saat streaming)
    private lateinit var decoderView: H264DecoderView
    private lateinit var videoOverlay: FrameLayout

    // State
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var scrcpy: ScrcpyController? = null
    private val kadbManager by lazy {
        KadbManager(getSharedPreferences("cosmic_live_studio", MODE_PRIVATE))
    }
    private var lastW = 1080
    private var lastH = 2400
    private var connectJobRunning = false
    private var userDisconnected = false

    // JavaScript -> Android bridge
    private val jsBridge = AndroidBridge(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
    }

    // ================= UI BUILD =================
    private fun buildUi() {
        val root = FrameLayout(this)
        root.setBackgroundColor(BG_PURE_BLACK)
        root.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        )

        // --- WebView ---
        webView = WebView(this)
        webView.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        )
        configureWebView(webView)
        root.addView(webView)

        // --- Video overlay (FrameLayout kosong, ditampilkan saat streaming) ---
        videoOverlay = FrameLayout(this)
        videoOverlay.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        )
        videoOverlay.visibility = View.GONE

        decoderView = H264DecoderView(this)
        val videoLp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        videoLp.gravity = Gravity.CENTER
        decoderView.layoutParams = videoLp
        decoderView.onStatusChanged = { s -> logToJs("stream: $s") }
        decoderView.setOnTouchListener { v, event ->
            handleTouch(v, event)
        }
        videoOverlay.addView(decoderView)

        root.addView(videoOverlay)

        setContentView(root)

        // Muat UI HTML dari assets
        webView.loadUrl("file:///android_asset/index.html")
    }

    private fun configureWebView(w: WebView) {
        w.settings.javaScriptEnabled = true
        w.settings.domStorageEnabled = true
        w.settings.mediaPlaybackRequiresUserGesture = false
        w.setWebViewClient(object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                // Biarkan WebView sendiri menangani; kita tidak arahkan ke browser eksternal
                return false
            }
        })
        w.setWebChromeClient(WebChromeClient())
        w.addJavascriptInterface(jsBridge, "AndroidBridge")
    }

    // ================= ANDROID BRIDGE =================
    inner class AndroidBridge(private val activity: Activity) {

        @JavascriptInterface
        fun doPair(ip: String, port: Int, code: String) {
            if (ip.isEmpty() || ip.count { it == '.' } != 3) {
                postJs("appendLog('IP tidak valid: $ip','err'); setAdbStatus('PAIR FAILED','red');")
                return
            }
            if (port !in 1024..65535) {
                postJs("appendLog('Pairing port tidak valid: $port','err'); setAdbStatus('PAIR FAILED','red');")
                return
            }
            if (code.length != 6) {
                postJs("appendLog('Pairing code harus 6 digit','err'); setAdbStatus('PAIR FAILED','red');")
                return
            }

            activity.runOnUiThread { postJs("setAdbStatus('PAIRING…',''); appendLog('Pairing ke $ip:$port …');") }

            scope.launch {
                try {
                    kadbManager.ensureKeyPair()
                    val ok = kadbManager.pair(ip, port, code)
                    activity.runOnUiThread {
                        if (ok) {
                            postJs("appendLog('✔ Pairing sukses. Siap connect.','ok'); setAdbStatus('PAIRED','green');")
                            Toast.makeText(activity, "Paired ✔", Toast.LENGTH_SHORT).show()
                        } else {
                            postJs("appendLog('✘ Pairing gagal. Cek IP / Port / Kode di HP 1.','err'); setAdbStatus('PAIR FAILED','red');")
                        }
                    }
                } catch (e: Exception) {
                    activity.runOnUiThread {
                        postJs("appendLog('✘ Pairing exception: ${e.message}','err'); setAdbStatus('PAIR FAILED','red');")
                    }
                }
            }
        }

        @JavascriptInterface
        fun doConnect(ip: String, port: Int) {
            if (connectJobRunning) {
                postJs("appendLog('Connect sedang berjalan.');")
                return
            }
            if (ip.isEmpty() || port !in 1024..65535) {
                postJs("appendLog('IP / Connect Port tidak valid', 'err');")
                return
            }
            if (scrcpy != null) {
                postJs("appendLog('Sudah streaming.');")
                return
            }

            userDisconnected = false
            connectJobRunning = true
            val prefs = activity.getSharedPreferences("cosmic_live_studio", Context.MODE_PRIVATE)
            prefs.edit()
                .putString("ip", ip)
                .putInt("connect_port", port)
                .apply()

            activity.runOnUiThread {
                postJs("setAdbStatus('CONNECTING…',''); appendLog('Connect $ip:$port […]');")
            }

            scope.launch {
                val bitrate = prefs.getInt("bitrate", 8)
                val resIndex = prefs.getInt("res_index", 1)
                val fpsIndex = prefs.getInt("fps_index", 1)
                val serverDebug = prefs.getBoolean("server_debug", true)
                val touch = prefs.getBoolean("touch", true)
                val screenOff = prefs.getBoolean("screen_off", false)

                val resLabel = listOf("720P", "1080P", "NATIVE")[resIndex]
                val fps = if (fpsIndex == 1) 60 else 30
                val maxSize = when (resIndex) { 0 -> 1280; 1 -> 1920; else -> 0 }

                var ok = false
                var attempt = 0
                while (attempt < 2 && !ok && !userDisconnected) {
                    attempt++
                    if (attempt > 1) {
                        activity.runOnUiThread { postJs("appendLog('↻ Retry connect (percobaan $attempt)…');") }
                        delay(1200)
                    }
                    ok = runConnect(ip, port, resLabel, fps, bitrate, maxSize, serverDebug, touch, screenOff)
                }
                connectJobRunning = false
                if (!ok && !userDisconnected) {
                    activity.runOnUiThread { postJs("setAdbStatus('ERROR','red'); appendLog('✘ Connect gagal.','err');") }
                }
            }
        }

        @JavascriptInterface
        fun doDisconnect() {
            activity.runOnUiThread {
                postJs("closeMirror(); setAdbStatus('DISCONNECTED',''); appendLog('Disconnected.');")
            }
            scope.launch {
                try { scrcpy?.stop() } catch (_: Exception) {}
                scrcpy = null
                kadbManager.close()
                activity.runOnUiThread {
                    hideVideoOverlay()
                    Toast.makeText(activity, "Disconnected", Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface
        fun injectKeycode(key: Int) {
            scope.launch { scrcpy?.injectKeycode(key) ?: Unit }
        }

        @JavascriptInterface
        fun injectTouch(action: Int, x: Float, y: Float) {
            scope.launch { scrcpy?.injectTouch(action, x.toInt(), y.toInt()) ?: Unit }
        }

        @JavascriptInterface
        fun toggleScreenOff(on: Boolean) {
            activity.runOnUiThread {
                postJs("hostScreenOff = $on; const f = document.getElementById('mirror-phone-frame'); if (f) f.classList.toggle('screen-off', $on);")
            }
        }

        @JavascriptInterface
        fun log(msg: String) {
            activity.runOnUiThread { postJs("appendLog('$msg','dim');") }
        }

        @JavascriptInterface
        fun getSettings(): String {
            val prefs = activity.getSharedPreferences("cosmic_live_studio", Context.MODE_PRIVATE)
            return """{"ip":"${prefs.getString("ip","192.168.43.1")}","pair_port":"${prefs.getString("pair_port","37842")}","pair_code":"${prefs.getString("pair_code","482915")}","connect_port":"${prefs.getString("connect_port","41295")}","res_index":${prefs.getInt("res_index",1)},"fps_index":${prefs.getInt("fps_index",1)},"bitrate":${prefs.getInt("bitrate",8)},"server_debug":${prefs.getBoolean("server_debug",true)},"touch":${prefs.getBoolean("touch",true)},"screen_off":${prefs.getBoolean("screen_off",false)}}"""
        }

        @JavascriptInterface
        fun saveSetting(key: String, value: String) {
            val prefs = activity.getSharedPreferences("cosmic_live_studio", Context.MODE_PRIVATE)
            prefs.edit().putString(key, value).apply()
        }

        @JavascriptInterface
        fun saveSettingInt(key: String, value: Int) {
            val prefs = activity.getSharedPreferences("cosmic_live_studio", Context.MODE_PRIVATE)
            prefs.edit().putInt(key, value).apply()
        }

        @JavascriptInterface
        fun saveSettingBool(key: String, value: Boolean) {
            val prefs = activity.getSharedPreferences("cosmic_live_studio", Context.MODE_PRIVATE)
            prefs.edit().putBoolean(key, value).apply()
        }

        @JavascriptInterface
        fun startMirror(videoIp: String, videoRes: String, videoFps: Int, videoBitrate: Int) {
            activity.runOnUiThread {
                postJs("setAdbStatus('STREAMING','green'); appendLog('stream: STREAMING','ok'); openMirror(false);")
            }
        }

        @JavascriptInterface
        fun setBitrate(value: Int) {
            val prefs = activity.getSharedPreferences("cosmic_live_studio", Context.MODE_PRIVATE)
            prefs.edit().putInt("bitrate", value).apply()
        }
        @JavascriptInterface
        fun setResIndex(value: Int) {
            val prefs = activity.getSharedPreferences("cosmic_live_studio", Context.MODE_PRIVATE)
            prefs.edit().putInt("res_index", value).apply()
        }
        @JavascriptInterface
        fun setFpsIndex(value: Int) {
            val prefs = activity.getSharedPreferences("cosmic_live_studio", Context.MODE_PRIVATE)
            prefs.edit().putInt("fps_index", value).apply()
        }
        @JavascriptInterface
        fun setServerDebug(value: Boolean) {
            val prefs = activity.getSharedPreferences("cosmic_live_studio", Context.MODE_PRIVATE)
            prefs.edit().putBoolean("server_debug", value).apply()
        }
        @JavascriptInterface
        fun setTouch(value: Boolean) {
            val prefs = activity.getSharedPreferences("cosmic_live_studio", Context.MODE_PRIVATE)
            prefs.edit().putBoolean("touch", value).apply()
        }
        @JavascriptInterface
        fun setScreenOff(value: Boolean) {
            val prefs = activity.getSharedPreferences("cosmic_live_studio", Context.MODE_PRIVATE)
            prefs.edit().putBoolean("screen_off", value).apply()
        }
        @JavascriptInterface
        fun stopMirror() {
            activity.runOnUiThread {
                hideVideoOverlay()
                postJs("closeMirror(); setAdbStatus('DISCONNECTED','');")
            }
            scope.launch {
                try { scrcpy?.stop() } catch (_: Exception) {}
                scrcpy = null
                kadbManager.close()
            }
        }
    }

    private fun postJs(js: String) {
        webView.post { webView.evaluateJavascript(js, null) }
    }

    private fun logToJs(msg: String) {
        postJs("appendLog('" + jsEscape(msg) + "','dim');")
    }

    private fun jsEscape(s: String): String {
        return s
            .replace("\\", "\\\\")
            .replace("'", "\\'")
            .replace("\n", "\\n")
            .replace("\r", "")
    }

    // ================= CONNECT / STREAM =================
    private suspend fun runConnect(
        ip: String,
        port: Int,
        resLabel: String,
        fps: Int,
        bitrate: Int,
        maxSize: Int,
        serverDebug: Boolean,
        touch: Boolean,
        screenOff: Boolean
    ): Boolean {
        val streaming = AtomicBoolean(false)
        val failed = AtomicBoolean(false)

        try {
            kadbManager.ensureKeyPair()
            if (!kadbManager.connect(ip, port)) throw Exception("Gagal konek ADB (utama).")
            postJs("appendLog('ADB utama tersambung.');")

            if (!kadbManager.connectControl(ip, port)) throw Exception("Gagal konek ADB (kontrol).")
            postJs("appendLog('ADB kontrol tersambung.');")

            val local = File(cacheDir, "scrcpy-server.jar")
            extractAsset("scrcpy-server.jar", local)
            postJs("appendLog('scrcpy-server.jar: ${local.length()} bytes');")

            val remote = "/data/local/tmp/scrcpy-server.jar"
            kadbManager.pushFile(local.absolutePath, remote)
            postJs("appendLog('Server jar di-push ke $remote');")

            val args = "CLASSPATH=$remote app_process / com.genymobile.scrcpy.Server 2.7 " +
                       "tunnel_forward=true control=true audio=false " +
                       "max_size=$maxSize max_fps=$fps video_bit_rate=${bitrate * 1_000_000}"
            val shellCmd = "$args > /data/local/tmp/scrcpy.log 2>&1 &"
            kadbManager.shell(shellCmd)
            postJs("appendLog('Server command sent.');")

            delay(1200)

            if (serverDebug) {
                try {
                    val serverLog = kadbManager.shell("cat /data/local/tmp/scrcpy.log").trim()
                    if (serverLog.isNotEmpty()) postJs("appendLog('Server log:\\n" + jsEscape(serverLog) + "','dim');")
                } catch (_: Exception) {}
            }

            // Tampilkan overlay video sebelum buka stream
            activityRunOnUiThread { showVideoOverlay() }
            var waited = 0
            while (!decoderView.isSurfaceReady && waited < 2500) {
                delay(50)
                waited += 50
            }

            log("Opening video socket…")
            val videoStream = openVideoStreamWithRetry() ?: throw Exception("Gagal video socket")
            log("Video socket terbuka.")

            log("Opening control socket…")
            val controlStream = kadbManager.openControlStream("localabstract:scrcpy")
                ?: throw Exception("Gagal control socket")
            log("Control socket terbuka.")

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
                    postJs("appendLog('Server config diterima (${config.size} byte)','ok');")
                },
                onFrame = { data, ptsUs, keyFrame ->
                    decoderView.feedFrame(data, ptsUs, keyFrame)
                },
                onStateChanged = { state ->
                    log("stream: $state")
                    when {
                        state.startsWith("STREAMING") -> {
                            streaming.set(true)
                            activityRunOnUiThread {
                                postJs("setAdbStatus('STREAMING','green');")
                                postJs("appendLog('stream: STREAMING','ok');")
                                showVideoOverlay()
                            }
                        }
                        state.startsWith("STREAM_ERROR") -> {
                            failed.set(true)
                            activityRunOnUiThread {
                                postJs("setAdbStatus('STREAM ERROR','red'); appendLog('stream: $state','err');")
                                if (!userDisconnected) {
                                    scope.launch { delay(500); postJs("document.getElementById('modal-reconnect').classList.add('active');"); }
                                }
                            }
                        }
                    }
                }
            )
            scrcpy?.start(scope)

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
            activityRunOnUiThread { postJs("setAdbStatus('ERROR','red'); appendLog('✘ ${jsEscape(e.message ?: e.toString())}','err');") }
            return false
        } finally {
            if (!streaming.get()) {
                try { scrcpy?.stop() } catch (_: Exception) {}
                scrcpy = null
                kadbManager.close()
                activityRunOnUiThread { hideVideoOverlay() }
            }
        }
    }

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

    // ================= VIDEO OVERLAY =================
    private fun showVideoOverlay() {
        videoOverlay.visibility = View.VISIBLE
        webView.visibility = View.GONE
    }

    private fun hideVideoOverlay() {
        videoOverlay.visibility = View.GONE
        webView.visibility = View.VISIBLE
    }

    private fun activityRunOnUiThread(block: () -> Unit) {
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) block() else runOnUiThread(block)
    }

    // ================= INTERACTION =================
    private fun handleTouch(v: View, event: MotionEvent): Boolean {
        val ctrl = scrcpy ?: return false
        if (lastW <= 0 || lastH <= 0) return false
        if (v.width <= 0 || v.height <= 0) return false
        val nx = (event.x / v.width) * lastW
        val ny = (event.y / v.height) * lastH
        val intX = nx.toInt()
        val intY = ny.toInt()
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> ctrl.injectTouch(0, intX, intY)
            MotionEvent.ACTION_MOVE -> ctrl.injectTouch(2, intX, intY)
            MotionEvent.ACTION_UP -> ctrl.injectTouch(1, intX, intY)
        }
        return true
    }

    // ================= UI HELPERS =================
    private fun log(msg: String) {
        activityRunOnUiThread { postJs("appendLog('" + jsEscape(msg) + "','dim');") }
    }

    private fun extractAsset(name: String, dest: File) {
        assets.open(name).use { input ->
            FileOutputStream(dest).use { output -> input.copyTo(output) }
        }
    }

    // ================= LIFECYCLE =================
    private fun doDisconnect() {
        userDisconnected = true
        scope.launch {
            try { scrcpy?.stop() } catch (_: Exception) {}
            scrcpy = null
            kadbManager.close()
            runOnUiThread {
                hideVideoOverlay()
                postJs("closeMirror(); setAdbStatus('DISCONNECTED',''); appendLog('Disconnected.');")
                Toast.makeText(this@MainActivity, "Disconnected", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try { scrcpy?.stop() } catch (_: Exception) {}
        kadbManager.close()
        scope.cancel()
        webView.destroy()
    }

    override fun onBackPressed() {
        if (scrcpy != null) {
            doDisconnect()
            return
        }
        super.onBackPressed()
    }

}
