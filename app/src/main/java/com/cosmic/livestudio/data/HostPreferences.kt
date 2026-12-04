package com.cosmic.livestudio.data

// ------------------------------------------------------------
// HostPreferences: trusted hosts & connection config store
// Simple in-memory store (persisted UI configuration)
// Mirrors: SharedPreferences / DataStore saved hosts strip
// ------------------------------------------------------------
object HostPreferences {
    private const val DEFAULT_IP = "192.168.43.1"
    private const val DEFAULT_PAIRING_PORT = "37842"
    private const val DEFAULT_PAIRING_CODE = "482915"
    private const val DEFAULT_CONNECT_PORT = "41295"
    private const val DEFAULT_RESOLUTION = "1080P"
    private const val DEFAULT_FPS = "60"
    private const val DEFAULT_BITRATE = "8.0"

    // Trusted / saved hosts
    var trustedHosts: MutableList<String> = mutableListOf(DEFAULT_IP, "192.168.1.14")

    // Last used connection config
    var lastIp: String = DEFAULT_IP
        private set
    var lastConnectPort: String = DEFAULT_CONNECT_PORT
        private set
    var lastPairingPort: String = DEFAULT_PAIRING_PORT
        private set
    var lastPairingCode: String = DEFAULT_PAIRING_CODE
        private set
    var lastResolution: String = DEFAULT_RESOLUTION
        private set
    var lastFps: String = DEFAULT_FPS
        private set
    var lastBitrate: String = DEFAULT_BITRATE
        private set
    var remoteTouch: Boolean = true
        private set
    var turnOffScreen: Boolean = false
        private set
    var forwardAudio: Boolean = true
        private set

    fun saveTrustedHosts(hosts: List<String>) {
        trustedHosts = hosts.toMutableList()
    }

    fun flowTrustedHosts(): List<String> = trustedHosts.toList()

    fun saveLastIp(ip: String) { lastIp = ip }
    fun saveLastConnectPort(port: String) { lastConnectPort = port }
    fun saveLastPairingPort(port: String) { lastPairingPort = port }
    fun saveLastPairingCode(code: String) { lastPairingCode = code }
    fun saveLastResolution(res: String) { lastResolution = res }
    fun saveLastFps(fps: String) { lastFps = fps }
    fun saveLastBitrate(bitrate: String) { lastBitrate = bitrate }
    fun saveRemoteTouch(enabled: Boolean) { remoteTouch = enabled }
    fun saveTurnOffScreen(enabled: Boolean) { turnOffScreen = enabled }
    fun saveForwardAudio(enabled: Boolean) { forwardAudio = enabled }

    fun loadLastIp(): String = lastIp
    fun loadLastConnectPort(): String = lastConnectPort
    fun loadLastPairingPort(): String = lastPairingPort
    fun loadLastPairingCode(): String = lastPairingCode
    fun loadLastResolution(): String = lastResolution
    fun loadLastFps(): String = lastFps
    fun loadLastBitrate(): String = lastBitrate
    fun loadRemoteTouch(): Boolean = remoteTouch
    fun loadTurnOffScreen(): Boolean = turnOffScreen
    fun loadForwardAudio(): Boolean = forwardAudio
}
