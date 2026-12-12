package com.bernaferrari.quietguard.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class NetworkRuleStateTest {
    @Test
    fun pausingAndResumingPreservesBothNetworkChoices() {
        for (wifi in listOf(false, true)) {
            for (mobile in listOf(false, true)) {
                var rule = FirewallRule(wifi_blocked = wifi, other_blocked = mobile)
                val configured = when {
                    wifi && mobile -> NetworkRuleState.Blocked
                    wifi || mobile -> NetworkRuleState.Partial
                    else -> NetworkRuleState.Allowed
                }
                assertEquals(wifi || mobile, rule.isRestricted)
                assertEquals(configured, rule.networkRuleState)
                rule = rule.copy(apply = false)
                assertEquals(NetworkRuleState.Paused, rule.networkRuleState)
                assertEquals(false, rule.isRestricted)
                rule = rule.copy(apply = true)
                assertEquals(configured, rule.networkRuleState)
            }
        }
    }
}
