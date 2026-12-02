package com.bernaferrari.quietguard.service

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities

/** Selects the physical network underneath the VPN rather than the VPN interface itself. */
fun ConnectivityManager.underlay(): Network? {
    fun capabilities(network: Network): NetworkCapabilities? = getNetworkCapabilities(network)
    fun usable(network: Network): Boolean =
        capabilities(network)?.let { caps ->
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
        } == true

    val active = activeNetwork
    if (active != null && usable(active)) return active



    return allNetworks.firstOrNull { network ->
        usable(network) &&
            capabilities(network)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    } ?: allNetworks.firstOrNull(::usable)
}
