package com.bernaferrari.quietguard.data

data class BooleanPreference(val name: String, val default: Boolean)

object PreferenceKeys {
    const val DNS_TTL = "ttl"
    const val DNS_TTL_DEFAULT_SECONDS = 259200
    val MANAGE_SYSTEM = BooleanPreference("manage_system", false)
    val NATIONAL_ROAMING = BooleanPreference("national_roaming", false)
    val EU_ROAMING = BooleanPreference("eu_roaming", false)
    val UNMETERED_2G = BooleanPreference("unmetered_2g", false)
    val UNMETERED_3G = BooleanPreference("unmetered_3g", false)
    val UNMETERED_4G = BooleanPreference("unmetered_4g", false)
    val SCREEN_ON = BooleanPreference("screen_on", true)
    val WHITELIST_WIFI = BooleanPreference("whitelist_wifi", false)
    val WHITELIST_OTHER = BooleanPreference("whitelist_other", false)
    val FILTER_UDP = BooleanPreference("filter_udp", true)
    val LOCKDOWN_WIFI = BooleanPreference("lockdown_wifi", true)
    val LOCKDOWN_OTHER = BooleanPreference("lockdown_other", true)
    val USE_METERED = BooleanPreference("use_metered", true)

    const val ENABLED = "enabled"
    const val FILTER = "filter"
    const val LOCKDOWN = "lockdown"
    const val SHOW_STATS = "show_stats"
    const val APPEARANCE = "appearance"
    const val THEME = "theme"
    const val AUTO_ENABLE = "auto_enable"
    const val LOG = "log"
    const val UPDATE_CHECK = "update_check"

    val SOCKS5_ENABLED = BooleanPreference("socks5_enabled", false)
    const val SOCKS5_ADDRESS = "socks5_addr"
    const val SOCKS5_PORT = "socks5_port"
    internal const val SOCKS5_CREDENTIALS = "socks5_encrypted_credentials"

    /** Opt-in GitHub Releases check. Off until the user enables it. */
    const val UPDATE_CHECK_DEFAULT = false
    const val STATS_SAMPLES_DEFAULT = "90"

    private val PER_APP_RULE_PREFIXES =
        listOf(
            "wifi",
            "other",
            "apply",
            "screen_wifi",
            "screen_other",
            "roaming",
            "lockdown",
            "notify",
        )

    fun isPerAppRuleKey(key: String): Boolean = PER_APP_RULE_PREFIXES.any { prefix ->
        key.startsWith("${prefix}_") && key.substring(prefix.length + 1).contains('.')
    }
}
