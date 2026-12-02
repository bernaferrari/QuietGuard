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
        cachedRules = demo.map { applyPrefs(it.copy()) }
        return cachedRules!!
    }

    override fun persistRule(rule: FirewallRule, allRules: List<FirewallRule>) {
        val packageName = rule.packageName ?: return
        persistPref("wifi", packageName, rule.wifi_blocked, rule.wifi_default)
        persistPref("other", packageName, rule.other_blocked, rule.other_default)
        persistPref("apply", packageName, rule.apply, default = true)
        persistPref("screen_wifi", packageName, rule.screen_wifi, rule.screen_wifi_default)
        persistPref("screen_other", packageName, rule.screen_other, rule.screen_other_default)
        persistPref("roaming", packageName, rule.roaming, rule.roaming_default)
        if (rule.lockdown) {
            preferencesRepository.putBoolean(PreferencesRepository.namespaced("lockdown", packageName), true)
        } else {
            preferencesRepository.removeBoolean(PreferencesRepository.namespaced("lockdown", packageName))
        }
        if (rule.notify) {
            preferencesRepository.removeBoolean(PreferencesRepository.namespaced("notify", packageName))
        } else {
            preferencesRepository.putBoolean(PreferencesRepository.namespaced("notify", packageName), false)
        }
        NetGuardPlatform.firewall.reload("rule changed", false)
        NetGuardPlatform.widgets.updateFirewall()
        cachedRules = allRules.map { current -> if (current.packageName == rule.packageName) rule.copy() else current.copy() }
    }

    private fun persistPref(
        prefix: String,
        packageName: String,
        value: Boolean,
        default: Boolean,
    ) {
        val key = PreferencesRepository.namespaced(prefix, packageName)
        if (value == default) {
            preferencesRepository.removeBoolean(key)
        } else {
            preferencesRepository.putBoolean(key, value)
        }
    }

    private fun applyPrefs(rule: FirewallRule): FirewallRule {
        val packageName = rule.packageName ?: return rule
        rule.wifi_blocked =
            preferencesRepository.getBoolean(
                PreferencesRepository.namespaced("wifi", packageName),
                rule.wifi_default,
            )
        rule.other_blocked =
            preferencesRepository.getBoolean(
                PreferencesRepository.namespaced("other", packageName),
                rule.other_default,
            )
        rule.apply =
            preferencesRepository.getBoolean(
                PreferencesRepository.namespaced("apply", packageName),
                true,
            )
        rule.screen_wifi =
            preferencesRepository.getBoolean(
                PreferencesRepository.namespaced("screen_wifi", packageName),
                rule.screen_wifi_default,
            )
        rule.screen_other =
            preferencesRepository.getBoolean(
                PreferencesRepository.namespaced("screen_other", packageName),
                rule.screen_other_default,
            )
        rule.roaming =
            preferencesRepository.getBoolean(
                PreferencesRepository.namespaced("roaming", packageName),
                rule.roaming_default,
            )
        rule.lockdown =
            preferencesRepository.getBoolean(
                PreferencesRepository.namespaced("lockdown", packageName),
                false,
            )
        rule.notify =
            preferencesRepository.getBoolean(
                PreferencesRepository.namespaced("notify", packageName),
                true,
            )
        return rule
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
