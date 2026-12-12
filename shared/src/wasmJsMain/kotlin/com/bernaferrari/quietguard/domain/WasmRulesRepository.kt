package com.bernaferrari.quietguard.domain

import com.bernaferrari.quietguard.data.PreferencesRepository
import com.bernaferrari.quietguard.demo.wasmDemoAppList
import com.bernaferrari.quietguard.platform.NetGuardPlatform
import kotlinx.coroutines.flow.first
import org.koin.core.annotation.Single

@Single
class WasmRulesRepository(
    private val preferencesRepository: PreferencesRepository,
) : RulesRepository {
    private var cachedRules: List<FirewallRule>? = null

    override suspend fun loadRules(refresh: Boolean): List<FirewallRule> {
        preferencesRepository.isLoaded.first { it }
        if (!refresh && cachedRules != null) {
            return cachedRules!!
        }
        val demo =
            wasmDemoAppList.map { app ->
                demoRule(
                    packageName = app.packageName,
                    name = app.name,
                    uid = app.uid,
                    wifiBlocked = app.wifiBlocked,
                    otherBlocked = app.otherBlocked,
                    system = app.system,
                )
            }
        cachedRules = demo.map(::applyPrefs)
        return cachedRules!!
    }

    override fun persistRule(before: FirewallRule, after: FirewallRule) {
        val edits = RuleSetting.changes(before, after)
        val changes = before.relatedRules(cachedRules.orEmpty()).preferenceChanges(edits)
        cachedRules = null
        preferencesRepository.putBooleans(changes)
        NetGuardPlatform.firewall.reload("rule changed", false)
        NetGuardPlatform.widgets.updateFirewall()
    }

    private fun applyPrefs(rule: FirewallRule): FirewallRule {
        val packageName = rule.packageName ?: return rule
        fun value(setting: RuleSetting, default: Boolean) =
            preferencesRepository.getBoolean(PreferencesRepository.namespaced(setting.prefix, packageName), default)
        return rule.copy(
            wifi_blocked = value(RuleSetting.Wifi, rule.wifi_default),
            other_blocked = value(RuleSetting.Mobile, rule.other_default),
            apply = value(RuleSetting.Apply, true),
            screen_wifi = value(RuleSetting.ScreenWifi, rule.screen_wifi_default),
            screen_other = value(RuleSetting.ScreenMobile, rule.screen_other_default),
            roaming = value(RuleSetting.Roaming, rule.roaming_default),
            lockdown = value(RuleSetting.Lockdown, false),
            notify = value(RuleSetting.Notify, true),
        )
    }

    private fun demoRule(
        packageName: String,
        name: String,
        uid: Int,
        wifiBlocked: Boolean,
        otherBlocked: Boolean,
        system: Boolean = false,
    ): FirewallRule =
        FirewallRule(
            uid = uid,
            packageName = packageName,
            name = name,
            wifi_blocked = wifiBlocked,
            other_blocked = otherBlocked,
            wifi_default = wifiBlocked,
            other_default = otherBlocked,
            internet = true,
            enabled = true,
            system = system,
        )
}
