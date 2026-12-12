package com.bernaferrari.quietguard.service

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities

/** The VPN service owns one best-match subscription for the process. */
@Volatile
internal var bestPhysicalNetwork: Network? = null

internal inline fun <T : Any> selectUnderlay(active: T?, best: T?, usable: (T) -> Boolean): T? =
    active?.takeIf(usable) ?: best?.takeIf(usable)

fun ConnectivityManager.underlay(): Network? =
    selectUnderlay(activeNetwork, bestPhysicalNetwork) { network ->
        getNetworkCapabilities(network)?.let { caps ->
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
        } == true
    }
