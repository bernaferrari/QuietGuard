package com.bernaferrari.quietguard.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class RuleSettingTest {
    @Test
    fun mobileEditsLeaveScreenExceptionsAndOtherSettingsUntouched() {
        val before = FirewallRule(packageName = "app.one", screen_wifi = true, notify = false)
        val after = before.copy(other_blocked = true)
        assertEquals(
            mapOf("other_app.one" to true),
            listOf(before).preferenceChanges(RuleSetting.changes(before, after)),
        )
    }

    @Test
    fun notificationAndScreenWriteTheSameSettingsAcrossRelatedPackages() {
        val first = FirewallRule(packageName = "app.one", uid = 42, related = listOf("app.two"))
        val second = FirewallRule(
            packageName = "app.two", uid = 42, wifi_default = true, related = listOf("app.one"),
        )
        val unrelated = FirewallRule(packageName = "app.three", uid = 43)
        val affected = first.relatedRules(listOf(first, second, unrelated))
        val expected = mapOf("wifi_app.one" to true, "wifi_app.two" to null)
        assertEquals(expected, affected.preferenceChanges(mapOf(RuleSetting.Wifi to true)))
        assertEquals(expected, affected.preferenceChanges(RuleSetting.changes(first, first.copy(wifi_blocked = true))))
    }
}
