package com.bernaferrari.quietguard.domain

import com.bernaferrari.quietguard.data.PreferencesRepository

enum class RuleSetting(
    val prefix: String,
    val value: (FirewallRule) -> Boolean,
    private val default: (FirewallRule) -> Boolean,
) {
    Wifi("wifi", FirewallRule::wifi_blocked, FirewallRule::wifi_default),
    Mobile("other", FirewallRule::other_blocked, FirewallRule::other_default),
    ScreenWifi("screen_wifi", FirewallRule::screen_wifi, FirewallRule::screen_wifi_default),
    ScreenMobile("screen_other", FirewallRule::screen_other, FirewallRule::screen_other_default),
    Roaming("roaming", FirewallRule::roaming, FirewallRule::roaming_default),
    Apply("apply", FirewallRule::apply, { true }),
    Lockdown("lockdown", FirewallRule::lockdown, { false }),
    Notify("notify", FirewallRule::notify, { true });

    companion object {
        fun changes(before: FirewallRule, after: FirewallRule): Map<RuleSetting, Boolean> =
            entries.filter { it.value(before) != it.value(after) }.associateWith { it.value(after) }
    }

    fun storedValue(rule: FirewallRule, desired: Boolean): Boolean? =
        desired.takeUnless { it == default(rule) }
}

internal fun FirewallRule.relatedRules(installed: List<FirewallRule>): Collection<FirewallRule> {
    val byPackage = installed.associateBy { it.packageName }
    val affected = mutableMapOf<String, FirewallRule>()

    fun visit(rule: FirewallRule) {
        val name = rule.packageName ?: return
        if (name in affected) return
        affected[name] = rule
        rule.related.forEach { byPackage[it]?.let(::visit) }
    }
    visit(this)
    return affected.values
}

internal fun Collection<FirewallRule>.preferenceChanges(edits: Map<RuleSetting, Boolean>) =
    buildMap<String, Boolean?> {
        for (rule in this@preferenceChanges) {
            val name = rule.packageName ?: continue
            for ((setting, desired) in edits) {
                put(PreferencesRepository.namespaced(setting.prefix, name), setting.storedValue(rule, desired))
            }
        }
    }
