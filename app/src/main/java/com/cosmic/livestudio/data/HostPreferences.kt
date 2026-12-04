package com.cosmic.livestudio.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.putString
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.FirstSubscribedApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

// ------------------------------------------------------------
// Trusted Hosts & connection config persistence (DataStore)
// Mirrors: SharedPreferences / DataStore saved hosts strip
// ------------------------------------------------------------
object HostPreferences {
    private const val FILE_NAME = "cosmic_hosts.pb"
    private const val KEY_TRUSTED_HOSTS = "trusted_hosts"
    private const val KEY_LAST_IP = "last_ip"
    private const val KEY_LAST_CONNECT_PORT = "last_connect_port"
    private const val KEY_LAST_PAIRING_PORT = "last_pairing_port"
    private const val KEY_LAST_PAIRING_CODE = "last_pairing_code"
    private const val KEY_LAST_RESOLUTION = "last_resolution"
    private const val KEY_LAST_FPS = "last_fps"
    private const val KEY_LAST_BITRATE = "last_bitrate"
    private const val KEY_REMOTE_TOUCH = "remote_touch"
    private const val KEY_TURN_OFF_SCREEN = "turn_off_screen"
    private const val KEY_FORWARD_AUDIO = "forward_audio"

    private lateinit var store: androidx.datastore.preferences.core.PreferencesDataStore

    fun init(context: Context) {
        store = context.preferencesDataStore(FILE_NAME)
    }

    val dataStore: androidx.datastore.preferences.core.PreferencesDataStore
        get() = store

    suspend fun saveTrustedHosts(hosts: List<String>) = store.edit { it[KEY_TRUSTED_HOSTS] = hosts.joinToString(",") }

    fun flowTrustedHosts(): Flow<List<String>> =
        store.data.map { prefs ->
            val raw = prefs[stringPreferencesKey(KEY_TRUSTED_HOSTS)] ?: ""
            raw.split(",").filter { it.isNotEmpty() }
        }

    suspend fun saveLastIp(ip: String) = store.edit { it[stringPreferencesKey(KEY_LAST_IP)] = ip }
    suspend fun saveLastConnectPort(port: String) = store.edit { it[stringPreferencesKey(KEY_LAST_CONNECT_PORT)] = port }
    suspend fun saveLastPairingPort(port: String) = store.edit { it[stringPreferencesKey(KEY_LAST_PAIRING_PORT)] = port }
    suspend fun saveLastPairingCode(code: String) = store.edit { it[stringPreferencesKey(KEY_LAST_PAIRING_CODE)] = code }
    suspend fun saveLastResolution(res: String) = store.edit { it[stringPreferencesKey(KEY_LAST_RESOLUTION)] = res }
    suspend fun saveLastFps(fps: String) = store.edit { it[stringPreferencesKey(KEY_LAST_FPS)] = fps }
    suspend fun saveLastBitrate(bitrate: String) = store.edit { it[stringPreferencesKey(KEY_LAST_BITRATE)] = bitrate }
    suspend fun saveRemoteTouch(enabled: Boolean) = store.edit { it[booleanPreferencesKey(KEY_REMOTE_TOUCH)] = enabled }
    suspend fun saveTurnOffScreen(enabled: Boolean) = store.edit { it[booleanPreferencesKey(KEY_TURN_OFF_SCREEN)] = enabled }
    suspend fun saveForwardAudio(enabled: Boolean) = store.edit { it[booleanPreferencesKey(KEY_FORWARD_AUDIO)] = enabled }

    suspend fun loadLastIp(): String? = store.data.first().map { it[stringPreferencesKey(KEY_LAST_IP)] }.first()
    suspend fun loadLastConnectPort(): String? = store.data.first().map { it[stringPreferencesKey(KEY_LAST_CONNECT_PORT)] }.first()
    suspend fun loadLastPairingPort(): String? = store.data.first().map { it[stringPreferencesKey(KEY_LAST_PAIRING_PORT)] }.first()
    suspend fun loadLastPairingCode(): String? = store.data.first().map { it[stringPreferencesKey(KEY_LAST_PAIRING_CODE)] }.first()
    suspend fun loadLastResolution(): String? = store.data.first().map { it[stringPreferencesKey(KEY_LAST_RESOLUTION)] }.first()
    suspend fun loadLastFps(): String? = store.data.first().map { it[stringPreferencesKey(KEY_LAST_FPS)] }.first()
    suspend fun loadLastBitrate(): String? = store.data.first().map { it[stringPreferencesKey(KEY_LAST_BITRATE)] }.first()
    suspend fun loadRemoteTouch(): Boolean = store.data.first().map { it[booleanPreferencesKey(KEY_REMOTE_TOUCH)] ?: true }.first()
    suspend fun loadTurnOffScreen(): Boolean = store.data.first().map { it[booleanPreferencesKey(KEY_TURN_OFF_SCREEN)] ?: false }.first()
    suspend fun loadForwardAudio(): Boolean = store.data.first().map { it[booleanPreferencesKey(KEY_FORWARD_AUDIO)] ?: true }.first()

    private fun stringPreferencesKey(key: String) = androidx.datastore.preferences.core.stringPreferencesKey(key)
    private fun booleanPreferencesKey(key: String) = androidx.datastore.preferences.core.booleanPreferencesKey(key)
}
