package com.bernaferrari.quietguard.service

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.system.OsConstants
import android.util.Log
import com.bernaferrari.quietguard.ActivityMain
import com.bernaferrari.quietguard.PendingIntentCompat
import com.bernaferrari.quietguard.ServiceSinkhole
import com.bernaferrari.quietguard.Util
import com.bernaferrari.quietguard.data.PreferenceKeys
import com.bernaferrari.quietguard.data.preferences
import com.bernaferrari.quietguard.data.PreferencesRepository
import com.bernaferrari.quietguard.domain.FirewallRule
import com.bernaferrari.quietguard.ipPrefix
import com.bernaferrari.quietguard.netguard.capabilities
import com.bernaferrari.quietguard.shared.R
import java.net.Inet4Address
import java.net.NetworkInterface

private const val TAG = "QuietGuard.Tunnel"

/** Stable for the life of a worker. Packet decisions never read partially edited settings. */
internal class TunnelOptions(prefs: PreferencesRepository) {
    val ipv6 = prefs.getBoolean("ip6", true)
    val filter = prefs.getBoolean(PreferenceKeys.FILTER)
    val filterUdp = prefs.getBoolean(PreferenceKeys.FILTER_UDP)
    val logging = prefs.getBoolean(PreferenceKeys.LOG)
}

internal fun ServiceSinkhole.buildTunnel(
    listAllowed: List<FirewallRule>,
    listRule: List<FirewallRule>,
    policyLockdown: Boolean,
    options: TunnelOptions,
): ServiceSinkhole.TrackingVpnBuilder {
    val prefs = preferences()
    val subnet = prefs.getBoolean("subnet", false)
    val tethering = prefs.getBoolean("tethering", false)
    val lan = prefs.getBoolean("lan", false)
    val ip6 = options.ipv6
    val filter = options.filter
    val system = prefs.getBoolean(PreferenceKeys.MANAGE_SYSTEM)
    val allowedNames = listAllowed.mapNotNull { it.packageName }.toSet()
    val builder = TrackingVpnBuilder()
    builder.setSession(getString(R.string.app_name))
    val routedCandidates = if (filter || policyLockdown) {
        0
    } else {
        BasicModeSelection.blockedCandidates(
            rules = listRule.map { rule ->
                BasicModeRule(rule.packageName, rule.installedPackage, rule.apply, rule.system)
            },
            manageSystem = system,
            allowedPackages = allowedNames,
        ).count { name ->
            try {
                builder.addAllowedApplication(name)
                true
            } catch (_: PackageManager.NameNotFoundException) {
                false
            }
        }
    }
    val captureTraffic = filter || policyLockdown || routedCandidates > 0

    builder.setMetered(Util.isMeteredNetwork(this))

    val vpn4 = prefs.getString("vpn4", "10.1.10.1") ?: "10.1.10.1"
    builder.addAddress(vpn4, 32)
    if (ip6) {
        val vpn6 =
            prefs.getString("vpn6", "fd00:1:fd00:1:fd00:1:fd00:1")
                ?: "fd00:1:fd00:1:fd00:1:fd00:1"
        builder.addAddress(vpn6, 128)
    }

    if (filter && captureTraffic) {
        for (dns in SinkholeDnsResolver.resolve(this)) {
            if (ip6 || dns is Inet4Address) {
                builder.addDnsServer(dns)
            }
        }
    }

    try {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val active = cm.underlay()
        val props = if (active == null) null else cm.getLinkProperties(active)
        val domain = props?.domains
        if (domain != null) {
            builder.addSearchDomain(domain)
        }
    } catch (ex: Throwable) {
        Log.e(TAG, ex.toString() + "\n" + Log.getStackTraceString(ex))
    }

    if (subnet && captureTraffic && !policyLockdown) {
        val exclusions = buildList {
            add(ipPrefix("127.0.0.0", 8))

            if (tethering && !lan) {
                add(ipPrefix("192.168.42.0", 23))
                add(ipPrefix("192.168.44.0", 24))
                add(ipPrefix("192.168.49.0", 24))

                try {
                    val nis = NetworkInterface.getNetworkInterfaces()
                    if (nis != null) {
                        while (nis.hasMoreElements()) {
                            val ni = nis.nextElement()
                            if (
                                ni != null &&
                                    !ni.isLoopback &&
                                    ni.isUp &&
                                    ni.name != null &&
                                    ni.name.startsWith("ap_br_wlan")
                            ) {
                                for (ia in ni.interfaceAddresses.orEmpty()) {
                                    val host = (ia.address as? Inet4Address)?.hostAddress
                                    if (host != null) add(ipPrefix(host, 24))
                                }
                            }
                        }
                    }
                } catch (ex: Throwable) {
                    Log.e(TAG, ex.toString())
                }
            }

            if (lan) {
                add(ipPrefix("10.0.0.0", 8))
                add(ipPrefix("172.16.0.0", 12))
                add(ipPrefix("192.168.0.0", 16))
            }

            addAll(carrierRouteExclusions(resources.configuration))
            add(ipPrefix("224.0.0.0", 3))
        }

        builder.addRoute("0.0.0.0", 0)
        for (prefix in exclusions.distinct()) {
            try {
                builder.excludeRoute(prefix)
            } catch (ex: Throwable) {
                Log.e(TAG, ex.toString() + "\n" + Log.getStackTraceString(ex))
            }
        }
    } else if (captureTraffic) {
        builder.addRoute("0.0.0.0", 0)
    }

    Log.i(TAG, "IPv6=$ip6 capture=$captureTraffic")
    if (captureTraffic) {
        builder.allowFamily(OsConstants.AF_INET)
        if (ip6) {
            builder.addRoute("::", 0)
            builder.allowFamily(OsConstants.AF_INET6)
        }
    } else {
        builder.allowFamily(OsConstants.AF_INET)
        builder.allowFamily(OsConstants.AF_INET6)
    }

    val mtu = capabilities().mtu.toInt()
    Log.i(TAG, "MTU=$mtu")
    builder.setMtu(mtu)

    if (filter || policyLockdown) {
        // Basic Lockdown captures even packages invisible to PackageManager. Only
        // explicitly permitted apps bypass the sinkhole. Filtering checks UIDs inside it.
        val bypass = when {
            !filter -> allowedNames
            policyLockdown -> emptySet()
            else -> listRule.filter { !it.apply || (!system && it.system) }
                .mapNotNull { it.packageName }.toSet()
        }
        for (name in bypass + packageName) {
            try {
                builder.addDisallowedApplication(name)
            } catch (_: PackageManager.NameNotFoundException) {
                // A removed package stays captured until the package-change reload.
            }
        }
    }

    val configure = Intent(this, ActivityMain::class.java)
    val pi =
        PendingIntentCompat.getActivity(this, 0, configure, PendingIntent.FLAG_UPDATE_CURRENT)
    builder.setConfigureIntent(pi)

    return builder
}
