package com.example.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

enum class NetworkTransport {
    WIFI,
    CELLULAR,
    OTHER,
    OFFLINE,
}

data class NetworkStatus(
    val isOnline: Boolean = true,
    val transport: NetworkTransport = NetworkTransport.WIFI,
)

object NetworkMonitor {

    fun currentStatus(context: Context): NetworkStatus {
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return NetworkStatus(isOnline = true, transport = NetworkTransport.OTHER)
        val activeNetwork = cm.activeNetwork ?: return NetworkStatus(isOnline = false, transport = NetworkTransport.OFFLINE)
        val caps = cm.getNetworkCapabilities(activeNetwork)
            ?: return NetworkStatus(isOnline = false, transport = NetworkTransport.OFFLINE)
        return statusFromCapabilities(caps)
    }

    fun observe(context: Context): Flow<NetworkStatus> = callbackFlow {
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm == null) {
            trySend(NetworkStatus(isOnline = true, transport = NetworkTransport.OTHER))
            close()
            return@callbackFlow
        }

        trySend(currentStatus(context))

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(currentStatus(context))
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                trySend(statusFromCapabilities(networkCapabilities))
            }

            override fun onLost(network: Network) {
                trySend(currentStatus(context))
            }

            override fun onUnavailable() {
                trySend(NetworkStatus(isOnline = false, transport = NetworkTransport.OFFLINE))
            }
        }

        try {
            cm.registerDefaultNetworkCallback(callback)
        } catch (_: Exception) {
            trySend(currentStatus(context))
        }

        awaitClose {
            try {
                cm.unregisterNetworkCallback(callback)
            } catch (_: Exception) {
                // Already unregistered
            }
        }
    }.distinctUntilChanged()

    private fun statusFromCapabilities(caps: NetworkCapabilities): NetworkStatus {
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val online = hasInternet && (validated || caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) || caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))
        if (!online) {
            return NetworkStatus(isOnline = false, transport = NetworkTransport.OFFLINE)
        }
        val transport = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkTransport.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkTransport.CELLULAR
            else -> NetworkTransport.OTHER
        }
        return NetworkStatus(isOnline = true, transport = transport)
    }
}
