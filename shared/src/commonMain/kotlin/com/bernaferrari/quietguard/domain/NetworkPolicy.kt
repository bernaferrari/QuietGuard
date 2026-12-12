package com.bernaferrari.quietguard.domain

/** The app-level decision, before any protocol, address or host-specific filtering. */
enum class AppDecision {
    Allowed, ScreenOn, Unmanaged, Lockdown, Roaming, ScreenOff, WifiBlocked, MobileBlocked;

    val admitted: Boolean get() = this == Allowed || this == ScreenOn || this == Unmanaged
}

data class NetworkPolicy(
    val metered: Boolean,
    val roaming: Boolean,
    val lockdown: Boolean,
    val manageSystem: Boolean,
    val screenRules: Boolean,
    val interactive: Boolean,
) {
    fun decision(rule: FirewallRule): AppDecision {
        // Daemons such as Android's DNS resolver have UIDs but no package to exclude
        // from the TUN. Filtering must also honor unmanaged access inside the tunnel.
        if (!rule.apply || (rule.system && !manageSystem)) {
            return if (lockdown) AppDecision.Lockdown else AppDecision.Unmanaged
        }
        if (lockdown && !rule.lockdown) return AppDecision.Lockdown
        if (metered && roaming && rule.roaming) return AppDecision.Roaming
        val blocked = if (metered) rule.other_blocked else rule.wifi_blocked
        if (!blocked) return AppDecision.Allowed
        if (screenRules && (if (metered) rule.screen_other else rule.screen_wifi)) {
            return if (interactive) AppDecision.ScreenOn else AppDecision.ScreenOff
        }
        return if (metered) AppDecision.MobileBlocked else AppDecision.WifiBlocked
    }
}

/** Published only after the tunnel and its policy have both been installed. */
data class AppliedPolicy(
    val lockdown: Boolean,
    val decisions: Map<Int, AppDecision>,
)
