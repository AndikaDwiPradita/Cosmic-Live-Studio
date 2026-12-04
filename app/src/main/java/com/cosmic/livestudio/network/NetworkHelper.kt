package com.cosmic.livestudio.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.awaitClose
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

// ------------------------------------------------------------
// NetworkHelper: Hotspot Gateway IP detection + NSD discovery
// Mirrors: ConnectivityManager & LinkProperties gateway detection
// ------------------------------------------------------------
class NetworkHelper private constructor(private val context: Context) {

    companion object {
        @Volatile private var instance: NetworkHelper? = null
        fun get(context: Context): NetworkHelper {
            return instance ?: synchronized(this) {
                instance ?: NetworkHelper(context.applicationContext).also { instance = it }
            }
        }
    }

    private val connectivityManager by lazy { context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager }

    // Default gateway candidate IPs commonly used by Android hotspots
    private val defaultGatewayCandidates = listOf("192.168.43.1", "192.168.137.1", "192.168.1.1", "192.168.0.1")

    // Detect the default gateway IP when connected to a hotspot / Wi-Fi
    fun detectHotspotGatewayIp(): String? {
        val network = connectivityManager.activeNetwork ?: return null
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return null
        if (!capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return null

        val linkProperties = connectivityManager.getLinkProperties(network) ?: return null
        val routes = linkProperties.routes
        for (route in routes) {
            if (route.isDefaultRoute) {
                val gw = route.gateway
                if (gw != null) {
                    return gw.hostAddress
                }
            }
        }
        // Fallback to first candidate if reachable on the active Wi-Fi
        return defaultGatewayCandidates.firstOrNull { candidate -> isReachable(candidate, 5555, 800) }
    }

    private fun isReachable(host: String, port: Int, timeoutMillis: Int): Boolean {
        return try {
            java.net.Socket().apply {
                connect(java.net.InetSocketAddress(host, port), timeoutMillis)
                close()
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    // NSD discovery for _adb-tls-pairing._tcp and _adb-tls-connect._tcp
    fun discoverAdbServices(
        serviceType: String,
        listener: (NsdServiceInfo) -> Unit
    ): NsdManager.DiscoveryListener {
        val nsdManager = context.getSystemService(Context.NSD_SERVICE) as NsdManager
        val discoveryListener = object : NsdManager.DiscoveryListener {
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onDiscoveryStarted(serviceType: String) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onServiceFound(info: NsdServiceInfo) {
                listener(info)
            }
            override fun onServiceLost(info: NsdServiceInfo) {}
        }
        nsdManager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, discoveryListener)
        return discoveryListener
    }

    fun stopDiscovery(listener: NsdManager.DiscoveryListener) {
        try {
            (context.getSystemService(Context.NSD_SERVICE) as NsdManager).stopServiceDiscovery(listener)
        } catch (_: Exception) {}
    }

    // Resolve service info to host:port
    fun resolveService(info: NsdServiceInfo, nsdManager: NsdManager, callback: (String?, Int?) -> Unit) {
        val resolver = object : NsdManager.ResolveListener {
            override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                callback(null, null)
            }
            override fun onServiceResolved(info: NsdServiceInfo) {
                callback(info.host.hostAddress, info.port)
            }
        }
        nsdManager.resolveService(info, resolver)
    }

    // Flow of detected gateway IP (re-emits on network change)
    fun gatewayIpFlow(): Flow<String?> = callbackFlow {
        val networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                super.onAvailable(network)
                try {
                    val ip = detectHotspotGatewayIp()
                    if (ip != null) trySend(ip)
                } catch (e: Exception) {
                    close(e)
                }
            }
        }
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()
        connectivityManager.registerNetworkCallback(request, networkCallback)
        awaitClose {
            connectivityManager.unregisterNetworkCallback(networkCallback)
        }
    }
}
