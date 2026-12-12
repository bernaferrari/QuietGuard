package com.bernaferrari.quietguard.service

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.bernaferrari.quietguard.Util
import com.bernaferrari.quietguard.data.PreferenceKeys
import com.bernaferrari.quietguard.data.PreferencesRepository
import com.bernaferrari.quietguard.domain.NetworkPolicy

/** Compare the same inputs for handoffs and policy installation, including roaming-only changes. */
internal data class NetworkConditions(
    val connected: Boolean,
    val metered: Boolean,
    val roaming: Boolean,
) {
    fun policy(prefs: PreferencesRepository, interactive: Boolean) = NetworkPolicy(
        metered = metered,
        roaming = roaming,
        lockdown = prefs.getBoolean(PreferenceKeys.LOCKDOWN) &&
            prefs.getBoolean(if (metered) PreferenceKeys.LOCKDOWN_OTHER else PreferenceKeys.LOCKDOWN_WIFI),
        manageSystem = prefs.getBoolean(PreferenceKeys.MANAGE_SYSTEM),
        screenRules = prefs.getBoolean(PreferenceKeys.SCREEN_ON),
        interactive = interactive,
    )
}

internal fun Context.networkConditions(
    prefs: PreferencesRepository,
    caps: NetworkCapabilities? = getSystemService(ConnectivityManager::class.java).run {
        underlay()?.let(::getNetworkCapabilities)
    },
): NetworkConditions {
    val cellular = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
    val wifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    val unmetered = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true ||
        (wifi && !prefs.getBoolean(PreferenceKeys.USE_METERED)) ||
        (cellular && when (Util.getNetworkGeneration(this, caps)) {
            "2G" -> prefs.getBoolean(PreferenceKeys.UNMETERED_2G)
            "3G" -> prefs.getBoolean(PreferenceKeys.UNMETERED_3G)
            "4G" -> prefs.getBoolean(PreferenceKeys.UNMETERED_4G)
            else -> false
        })
    val roaming = cellular &&
        !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_ROAMING) &&
        !(prefs.getBoolean(PreferenceKeys.EU_ROAMING) && Util.isEU(this)) &&
        !(prefs.getBoolean(PreferenceKeys.NATIONAL_ROAMING) && Util.isNational(this))
    return NetworkConditions(caps != null, !unmetered, roaming)
}
