package com.bernaferrari.quietguard.domain

import android.app.NotificationManager
import android.content.Context
import com.bernaferrari.quietguard.Rule
import com.bernaferrari.quietguard.data.PreferencesRepository
import com.bernaferrari.quietguard.platform.NetGuardPlatform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.core.annotation.Single

@Single
class AndroidRulesRepository(
    private val preferencesRepository: PreferencesRepository,
    private val context: Context,
) : RulesRepository {
    @Volatile private var allInstalledRules: List<FirewallRule> = emptyList()

    override suspend fun loadRules(refresh: Boolean): List<FirewallRule> =
        withContext(Dispatchers.IO) {
            val rules = Rule.getRules(all = true, context, refresh)
            allInstalledRules = rules.map { it.toFirewallRule() }
            rules.filter { it.visible }.map { it.toFirewallRule() }
        }

    /** Enforcement needs every UID but no labels, host counts or display sorting. */
    fun loadEnforcementRules(): List<FirewallRule> =
        Rule.getRules(all = true, context, forEnforcement = true).map { it.toFirewallRule() }

    fun loadAllRules(): List<FirewallRule> =
        Rule.getRules(all = true, context).map { it.toFirewallRule() }

    override fun persistRule(before: FirewallRule, after: FirewallRule) {
        write(before, allInstalledRules, RuleSetting.changes(before, after))
    }

    fun setNetworkRule(uid: Int, packageName: String, setting: RuleSetting, blocked: Boolean) {
        require(setting == RuleSetting.Wifi || setting == RuleSetting.Mobile)
        val installed = loadAllRules()
        val rule = installed.firstOrNull { it.uid == uid && it.packageName == packageName } ?: return
        write(rule, installed, mapOf(setting to blocked))
    }

    private fun write(rule: FirewallRule, installed: List<FirewallRule>, edits: Map<RuleSetting, Boolean>) {
        val affected = rule.relatedRules(installed)
        val changes = affected.preferenceChanges(edits)
        if (changes.isEmpty()) return
        preferencesRepository.putBooleans(changes)
        val manager = context.getSystemService(NotificationManager::class.java)
        affected.map { it.uid }.distinct().forEach { manager.cancel(it) }
        NetGuardPlatform.firewall.reload("rule changed", false)
        NetGuardPlatform.widgets.updateFirewall()
    }
}

private fun Rule.toFirewallRule(): FirewallRule =
    FirewallRule(
        uid = uid,
        packageName = packageName,
        name = name,
        icon = icon,
        wifi_blocked = wifi_blocked,
        other_blocked = other_blocked,
        wifi_default = wifi_default,
        other_default = other_default,
        screen_wifi = screen_wifi,
        screen_other = screen_other,
        screen_wifi_default = screen_wifi_default,
        screen_other_default = screen_other_default,
        roaming = roaming,
        roaming_default = roaming_default,
        lockdown = lockdown,
        notify = notify,
        apply = apply,
        system = system,
        internet = internet,
        enabled = enabled,
        installedPackage = pkg,
        related = related?.toList() ?: emptyList(),
    )
