package com.bernaferrari.quietguard.service

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Handler
import android.os.Looper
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
        private var lastConditions: NetworkConditions? = null
        private var lastDns: List<InetAddress>? = null

        override fun onAvailable(network: Network) {
            if (!started) return
            bestPhysicalNetwork = network
            lastNetwork = network
            lastConditions = appContext.networkConditions(prefs)
            reload("network available")
        }

        override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
            if (!started || connectivityManager.underlay() != network) return
            val dns = linkProperties.dnsServers.toList()
            if (lastDns != dns) {
                lastDns = dns
                reload("link properties changed")
            }
        }

        override fun onCapabilitiesChanged(
            network: Network,
            networkCapabilities: NetworkCapabilities,
        ) {
            if (!started) return
            val underlay = connectivityManager.underlay()
            if (underlay != network) {
                if (lastNetwork != underlay && underlay != null) {
                    lastNetwork = underlay
                    reload("underlay changed")
                }
                return
            }

            val conditions = appContext.networkConditions(prefs, networkCapabilities)
            if (network != lastNetwork || lastConditions != conditions) {
                lastNetwork = network
                lastConditions = conditions
                reload("network policy changed")
            }
        }

        override fun onLost(network: Network) {
            if (!started) return
            if (bestPhysicalNetwork == network) bestPhysicalNetwork = null
            if (lastNetwork == network || connectivityManager.underlay() == null) {
                lastNetwork = connectivityManager.underlay()
                lastConditions = null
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
        connectivityManager.registerBestMatchingNetworkCallback(
            request, networkCallback, Handler(Looper.getMainLooper()),
        )
        started = true
    }

    fun stop() {
        if (!started) return
        started = false
        bestPhysicalNetwork = null
        try {
            connectivityManager.unregisterNetworkCallback(networkCallback)
        } catch (error: IllegalArgumentException) {
            Log.w(TAG, "Network callback was already unregistered", error)
        }
    }

    private companion object {
        const val TAG = "NetGuard.Network"
    }
}
