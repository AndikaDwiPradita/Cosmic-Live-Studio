package com.cosmic.livestudio.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import com.cosmic.livestudio.adb.AdbConnection
import com.cosmic.livestudio.adb.AdbPairingClient
import com.cosmic.livestudio.adb.ScrcpyController
import com.cosmic.livestudio.data.HostPreferences

class MirrorViewModel {

    // UI state
    private val _ip = mutableStateOf("192.168.43.1")
    var ip: String
        get() = _ip.value
        set(value) { _ip.value = value }

    private val _pairingPort = mutableStateOf("37842")
    var pairingPort: String
        get() = _pairingPort.value
        set(value) { _pairingPort.value = value }

    private val _pairingCode = mutableStateOf("482915")
    var pairingCode: String
        get() = _pairingCode.value
        set(value) { _pairingCode.value = value }

    private val _connectPort = mutableStateOf("41295")
    var connectPort: String
        get() = _connectPort.value
        set(value) { _connectPort.value = value }

    private val _isPaired = mutableStateOf(false)
    var isPaired: Boolean
        get() = _isPaired.value
        set(value) { _isPaired.value = value }

    private val _isStreaming = mutableStateOf(false)
    var isStreaming: Boolean
        get() = _isStreaming.value
        set(value) { _isStreaming.value = value }

    private val _status = mutableStateOf("DISCONNECTED")
    var status: String
        get() = _status.value
        set(value) { _status.value = value }

    private val _resolution = mutableStateOf("1080P")
    var resolution: String
        get() = _resolution.value
        set(value) { _resolution.value = value }

    private val _fps = mutableStateOf(60)
    var fps: Int
        get() = _fps.value
        set(value) { _fps.value = value }

    private val _bitrate = mutableStateOf(8f)
    var bitrate: Float
        get() = _bitrate.value
        set(value) { _bitrate.value = value }

    private val _remoteTouch = mutableStateOf(true)
    var remoteTouch: Boolean
        get() = _remoteTouch.value
        set(value) { _remoteTouch.value = value }

    private val _turnOffHostScreen = mutableStateOf(false)
    var turnOffHostScreen: Boolean
        get() = _turnOffHostScreen.value
        set(value) { _turnOffHostScreen.value = value }

    private val _forwardAudio = mutableStateOf(true)
    var forwardAudio: Boolean
        get() = _forwardAudio.value
        set(value) { _forwardAudio.value = value }

    private val _bootstrapStep = mutableStateOf(0)
    var bootstrapStep: Int
        get() = _bootstrapStep.value
        set(value) { _bootstrapStep.value = value }

    private val _bootstrapMessage = mutableStateOf("")
    var bootstrapMessage: String
        get() = _bootstrapMessage.value
        set(value) { _bootstrapMessage.value = value }

    private val _gatewayIp = mutableStateOf("")
    var gatewayIp: String
        get() = _gatewayIp.value
        set(value) { _gatewayIp.value = value }

    // ADB / scrcpy clients
    private var adbConnection: AdbConnection? = null
    private var scrcpyController: ScrcpyController? = null
    private var pairingJob: Job? = null

    fun syncIp(newIp: String) {
        ip = newIp
    }

    fun onPairClick(scope: CoroutineScope) {
        pairingJob?.cancel()
        pairingJob = scope.launch(Dispatchers.IO) {
            try {
                status = "PAIRING..."
                val client = AdbPairingClient(null, ip, pairingPort.toIntOrNull() ?: 37842, pairingCode)
                val result = client.pair()
                if (result is AdbPairingClient.PairingResult.Paired) {
                    isPaired = true
                    status = "PAIRED"
                } else {
                    status = "DISCONNECTED"
                }
            } catch (e: Exception) {
                status = "DISCONNECTED"
            }
        }
    }

    fun startMirror(scope: CoroutineScope) {
        isStreaming = true
        status = "STREAMING"
        bootstrapStep = 1
        bootstrapMessage = "Connecting ADB TCP to $ip:$connectPort..."

        adbConnection = AdbConnection(null, ip, connectPort.toIntOrNull() ?: 41295)
        val connected = adbConnection?.connect(useTls = false) ?: false
        if (!connected) {
            isStreaming = false
            status = "DISCONNECTED"
            return
        }

        bootstrapStep = 2
        bootstrapMessage = "Pushing scrcpy-server.jar to /data/local/tmp..."
        val pushed = adbConnection?.syncPush(
            "scrcpy-server.jar",
            "/data/local/tmp/scrcpy-server.jar"
        ) ?: false
        if (!pushed) {
            isStreaming = false
            status = "DISCONNECTED"
            return
        }

        bootstrapStep = 3
        bootstrapMessage = "Starting H.264 hardware decoder..."
        val maxSize = when (resolution) {
            "720P" -> 1280
            "NATIVE" -> 0
            else -> 1920
        }
        val serverCmd = "CLASSPATH=/data/local/tmp/scrcpy-server.jar app_process / com.genymobile.scrcpy.Server " +
            "--video-codec=h264 --max-size=$maxSize " +
            "--max-fps=$fps --bit-rate=${(bitrate * 1_000_000).toInt()} " +
            "${if (turnOffHostScreen) "-S" else ""} " +
            "${if (!remoteTouch) "--no-control" else ""}".trim()
        adbConnection?.shell(serverCmd)

        // Open scrcpy tunnel socket for H.264 stream + touch injection
        scrcpyController = ScrcpyController(
            host = ip,
            port = 5679,
            onFrame = { _, _, _ -> },
            onStateChanged = { state ->
                if (state == "STREAM_ERROR") {
                    isStreaming = false
                    status = "DISCONNECTED"
                }
            }
        )
        scrcpyController?.start(scope)
    }

    fun stopMirror() {
        isStreaming = false
        status = "DISCONNECTED"
        bootstrapStep = 0
        scrcpyController?.stop()
        scrcpyController = null
        adbConnection?.close()
        adbConnection = null
    }

    fun toggleRemoteTouch(enabled: Boolean) {
        remoteTouch = enabled
    }

    fun toggleHostScreenOff(enabled: Boolean) {
        turnOffHostScreen = enabled
    }

    fun toggleForwardAudio(enabled: Boolean) {
        forwardAudio = enabled
    }

    fun injectTouch(action: Int, x: Float, y: Float) {
        scrcpyController?.injectTouch(action, x, y)
    }

    fun injectKeycode(keycode: Int) {
        scrcpyController?.injectKeycode(keycode)
    }

    fun setResolution(res: String) { resolution = res }
    fun setFps(f: Int) { fps = f }
    fun setBitrate(b: Float) { bitrate = b }

    fun keyEventBack() { injectKeycode(4) }
    fun keyEventHome() { injectKeycode(3) }
    fun keyEventRecents() { injectKeycode(187) }
}

// Remembered ViewModel holder for Compose
@Composable
fun rememberMirrorViewModel(): MirrorViewModel {
    return remember { MirrorViewModel() }
}
