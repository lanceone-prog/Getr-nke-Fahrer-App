package com.example.data.service

import android.content.Context
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.print.PrintManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

data class DeviceHardwareStatus(
    val isOnline: Boolean = false,
    val isGpsEnabled: Boolean = false,
    val isPrintReady: Boolean = false
)

/**
 * Echter Hardware-/Systemstatus für die Statusleiste (ersetzt die statischen Pills aus dem Prototyp).
 */
class DeviceStatusMonitor(private val context: Context) {

    fun snapshot(): DeviceHardwareStatus = DeviceHardwareStatus(
        isOnline = checkOnline(),
        isGpsEnabled = checkGpsEnabled(),
        isPrintReady = checkPrintReady()
    )

    fun observeStatus(): Flow<DeviceHardwareStatus> = callbackFlow {
        trySend(snapshot())
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(snapshot())
            }

            override fun onLost(network: Network) {
                trySend(snapshot())
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                trySend(snapshot())
            }
        }
        val registered = runCatching {
            cm?.registerDefaultNetworkCallback(callback)
            cm != null
        }.getOrDefault(false)

        awaitClose {
            if (registered) {
                runCatching { cm?.unregisterNetworkCallback(callback) }
            }
        }
    }

    private fun checkOnline(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun checkGpsEnabled(): Boolean {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return false
        return runCatching {
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }.getOrDefault(false)
    }

    private fun checkPrintReady(): Boolean =
        context.getSystemService(Context.PRINT_SERVICE) is PrintManager
}
