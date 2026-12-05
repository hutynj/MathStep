package com.example.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap

class NetworkConnectivityObserver(context: Context) {

    private val appContext = context.applicationContext
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val trackedNetworks = ConcurrentHashMap<Network, NetworkCapabilities>()
    private val probeMutex = Mutex()

    @Volatile
    private var lastVerifiedOnline: Boolean = evaluateSystemNetworks()

    fun isCurrentlyOnline(): Boolean {
        val sysOnline = evaluateSystemNetworks()
        if (!sysOnline) {
            lastVerifiedOnline = false
            return false
        }
        return lastVerifiedOnline
    }

    suspend fun checkOnlineNow(): Boolean {
        if (!evaluateSystemNetworks()) {
            lastVerifiedOnline = false
            return false
        }
        val reachable = probeInternetReachability()
        lastVerifiedOnline = reachable
        return reachable
    }

    private fun isAirplaneModeOn(): Boolean {
        return try {
            Settings.Global.getInt(
                appContext.contentResolver,
                Settings.Global.AIRPLANE_MODE_ON,
                0
            ) != 0
        } catch (_: Exception) {
            false
        }
    }

    private fun areRadiosExplicitlyDisabled(): Boolean {
        return try {
            val wifiOn = Settings.Global.getInt(
                appContext.contentResolver,
                Settings.Global.WIFI_ON,
                1
            )
            // Returns -1 on Wi-Fi-only tablets where "mobile_data" setting does not exist
            val mobileData = Settings.Global.getInt(
                appContext.contentResolver,
                "mobile_data",
                -1
            )
            wifiOn == 0 && mobileData == 0
        } catch (_: Exception) {
            false
        }
    }

    private fun isCapabilityOnline(caps: NetworkCapabilities): Boolean {
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val isValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val notSuspended = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED)
        } else {
            true
        }
        val hasTransport = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)

        if (isAirplaneModeOn() && !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
            return false
        }
        if (areRadiosExplicitlyDisabled() &&
            !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
            !caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
        ) {
            return false
        }
        return hasInternet && isValidated && notSuspended && hasTransport
    }

    private fun evaluateSystemNetworks(): Boolean {
        if (areRadiosExplicitlyDisabled()) return false
        val cm = connectivityManager ?: return true
        return try {
            val active = cm.activeNetwork
            val activeCaps = active?.let { cm.getNetworkCapabilities(it) }
            if (active != null && activeCaps != null) {
                if (isCapabilityOnline(activeCaps)) return true
            }
            val iterator = trackedNetworks.keys.iterator()
            while (iterator.hasNext()) {
                val net = iterator.next()
                val liveCaps = cm.getNetworkCapabilities(net)
                if (liveCaps == null) {
                    iterator.remove()
                } else {
                    trackedNetworks[net] = liveCaps
                    if (isCapabilityOnline(liveCaps)) return true
                }
            }
            false
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun probeInternetReachability(): Boolean = withContext(Dispatchers.IO) {
        probeMutex.withLock {
            if (!evaluateSystemNetworks()) return@withLock false
            canConnectTcp("8.8.8.8", 53, 1100) || canConnectTcp("1.1.1.1", 443, 1200)
        }
    }

    private fun canConnectTcp(host: String, port: Int, timeoutMs: Int): Boolean {
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    val isOnlineFlow: Flow<Boolean> = callbackFlow {
        val cm = connectivityManager
        if (cm == null) {
            trySend(true)
            awaitClose { }
            return@callbackFlow
        }

        val scope = this

        fun refreshStatus(forceProbe: Boolean) {
            val sysOnline = evaluateSystemNetworks()
            if (!sysOnline) {
                lastVerifiedOnline = false
                trySend(false)
                return
            }
            if (!forceProbe) {
                trySend(lastVerifiedOnline)
            }
            scope.launch {
                val reachable = probeInternetReachability()
                lastVerifiedOnline = reachable
                trySend(reachable)
            }
        }

        // Initial check
        refreshStatus(forceProbe = true)

        val requestCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                cm.getNetworkCapabilities(network)?.let { trackedNetworks[network] = it }
                refreshStatus(forceProbe = true)
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                trackedNetworks[network] = networkCapabilities
                refreshStatus(forceProbe = true)
            }

            override fun onLost(network: Network) {
                trackedNetworks.remove(network)
                refreshStatus(forceProbe = true)
            }

            override fun onUnavailable() {
                trackedNetworks.clear()
                lastVerifiedOnline = false
                trySend(false)
            }
        }

        val defaultCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                cm.getNetworkCapabilities(network)?.let { trackedNetworks[network] = it }
                refreshStatus(forceProbe = true)
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                trackedNetworks[network] = networkCapabilities
                refreshStatus(forceProbe = true)
            }

            override fun onLost(network: Network) {
                trackedNetworks.remove(network)
                refreshStatus(forceProbe = true)
            }

            override fun onUnavailable() {
                lastVerifiedOnline = false
                trySend(false)
            }
        }

        val registeredRequest = try {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(request, requestCallback)
            true
        } catch (_: Exception) {
            false
        }

        val registeredDefault = try {
            cm.registerDefaultNetworkCallback(defaultCallback)
            true
        } catch (_: Exception) {
            false
        }

        val stateReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                refreshStatus(forceProbe = true)
            }
        }
        val filter = IntentFilter().apply {
            @Suppress("DEPRECATION")
            addAction(ConnectivityManager.CONNECTIVITY_ACTION)
            addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
            addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)
        }
        val registeredReceiver = try {
            ContextCompat.registerReceiver(
                appContext,
                stateReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            true
        } catch (_: Exception) {
            false
        }

        val settingsObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                refreshStatus(forceProbe = true)
            }
        }
        val registeredObserver = try {
            appContext.contentResolver.registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.WIFI_ON),
                false,
                settingsObserver
            )
            appContext.contentResolver.registerContentObserver(
                Settings.Global.getUriFor("mobile_data"),
                false,
                settingsObserver
            )
            appContext.contentResolver.registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.AIRPLANE_MODE_ON),
                false,
                settingsObserver
            )
            true
        } catch (_: Exception) {
            false
        }

        // Foreground reachability watchdog to catch emulator/NAT stale transport states quickly
        val watchdogJob = launch {
            while (isActive) {
                delay(2500L)
                val sysOnline = evaluateSystemNetworks()
                val actual = if (!sysOnline) {
                    trackedNetworks.clear()
                    false
                } else {
                    probeInternetReachability()
                }
                if (actual != lastVerifiedOnline) {
                    lastVerifiedOnline = actual
                    trySend(actual)
                }
            }
        }

        awaitClose {
            watchdogJob.cancel()
            if (registeredObserver) {
                try {
                    appContext.contentResolver.unregisterContentObserver(settingsObserver)
                } catch (_: Exception) {
                }
            }
            if (registeredRequest) {
                try {
                    cm.unregisterNetworkCallback(requestCallback)
                } catch (_: Exception) {
                }
            }
            if (registeredDefault) {
                try {
                    cm.unregisterNetworkCallback(defaultCallback)
                } catch (_: Exception) {
                }
            }
            if (registeredReceiver) {
                try {
                    appContext.unregisterReceiver(stateReceiver)
                } catch (_: Exception) {
                }
            }
        }
    }.distinctUntilChanged()
}
