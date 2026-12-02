package com.bernaferrari.quietguard.service

import com.bernaferrari.quietguard.Util

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.util.Log
import com.bernaferrari.quietguard.data.PreferencesRepository
import java.net.InetAddress

/** Owns network callbacks and converts connectivity changes into service reload requests. */
internal class SinkholeNetworkMonitor(
    context: Context,
    private val prefs: PreferencesRepository,
    private val reload: (String) -> Unit,
) {
    private val appContext = context.applicationContext
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private var started = false

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        private var lastNetwork: Network? = null
        private var lastConnected: Boolean? = null
        private var lastMetered: Boolean? = null
        private var lastGeneration: String? = null
        private var lastDns: List<InetAddress>? = null

        override fun onAvailable(network: Network) {
            if (connectivityManager.underlay() != network) return
            Log.i(TAG, "Available underlay=$network")
            lastNetwork = network
            lastConnected = Util.isConnected(appContext)
            lastMetered = Util.isMeteredNetwork(appContext)
            reload("network available")
        }

        override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
            if (connectivityManager.underlay() != network) return
            val dns = linkProperties.dnsServers.toList()
            if (lastDns != dns) {
                Log.i(TAG, "Changed underlay DNS cur=$dns DNS prv=$lastDns")
                lastDns = dns
                reload("link properties changed")
            }
        }

        override fun onCapabilitiesChanged(
            network: Network,
            networkCapabilities: NetworkCapabilities,
        ) {
            val underlay = connectivityManager.underlay()
            if (underlay != network) {
                if (lastNetwork != underlay && underlay != null) {
                    lastNetwork = underlay
                    reload("underlay changed")
                }
                return
            }

            val connected = Util.isConnected(appContext)
            val metered = Util.isMeteredNetwork(appContext)
            val generation = Util.getNetworkGeneration(appContext)
            val reason = when {
                network != lastNetwork -> "Network changed"
                lastConnected != null && lastConnected != connected -> "Connected state changed"
                lastMetered != null && lastMetered != metered -> "Unmetered state changed"
                lastGeneration != null && lastGeneration != generation && shouldReloadForGeneration() ->
                    "Generation changed"
                else -> null
            }
            reason?.let(reload)

            lastNetwork = network
            lastConnected = connected
            lastMetered = metered
            lastGeneration = generation
        }

        override fun onLost(network: Network) {
            Log.i(TAG, "Lost network=$network")
            if (lastNetwork == network || connectivityManager.underlay() == null) {
                lastNetwork = connectivityManager.underlay()
                lastConnected = Util.isConnected(appContext)
                reload("network lost")
            }
        }
    }

    fun start() {
        if (started) return
        Log.i(TAG, "Starting listening to network changes")
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .build()
        connectivityManager.registerNetworkCallback(request, networkCallback)
        started = true
    }

    fun stop() {
        if (!started) return
        started = false
        try {
            connectivityManager.unregisterNetworkCallback(networkCallback)
        } catch (error: IllegalArgumentException) {
            Log.w(TAG, "Network callback was already unregistered", error)
        }
    }

    private fun shouldReloadForGeneration(): Boolean =
        prefs.getBoolean("unmetered_2g", false) ||
            prefs.getBoolean("unmetered_3g", false) ||
            prefs.getBoolean("unmetered_4g", false)

    private companion object {
        const val TAG = "NetGuard.Network"
    }
}
