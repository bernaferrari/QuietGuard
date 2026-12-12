package com.bernaferrari.quietguard.domain

data class FirewallRule(
    val uid: Int = 0,
    val packageName: String? = null,
    val name: String? = null,
    val icon: Int = 0,
    val wifi_blocked: Boolean = false,
    val other_blocked: Boolean = false,
    val wifi_default: Boolean = false,
    val other_default: Boolean = false,
    val screen_wifi: Boolean = false,
    val screen_other: Boolean = false,
    val screen_wifi_default: Boolean = false,
    val screen_other_default: Boolean = false,
    val roaming: Boolean = false,
    val roaming_default: Boolean = false,
    val lockdown: Boolean = false,
    val notify: Boolean = true,
    val apply: Boolean = true,
    val system: Boolean = false,
    val internet: Boolean = false,
    val enabled: Boolean = true,
    val installedPackage: Boolean = true,
    val related: List<String> = emptyList(),
) {
    val isRestricted: Boolean
        get() = apply && (wifi_blocked || other_blocked)

    val networkRuleState: NetworkRuleState
        get() = when {
            !apply -> NetworkRuleState.Paused
            wifi_blocked && other_blocked -> NetworkRuleState.Blocked
            wifi_blocked || other_blocked -> NetworkRuleState.Partial
            else -> NetworkRuleState.Allowed
        }
}

enum class NetworkRuleState { Paused, Blocked, Partial, Allowed }
