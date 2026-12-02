package com.bernaferrari.quietguard.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class NetworkRuleStateTest {
    @Test
    fun pausingAndResumingPreservesBothNetworkChoices() {
        for (wifi in listOf(false, true)) {
            for (mobile in listOf(false, true)) {
                val rule = FirewallRule(wifi_blocked = wifi, other_blocked = mobile)
                val configured = if (wifi || mobile) NetworkRuleState.Blocked else NetworkRuleState.Allowed
                assertEquals(configured, rule.networkRuleState)
                rule.apply = false
                assertEquals(NetworkRuleState.Paused, rule.networkRuleState)
                rule.apply = true
                assertEquals(configured, rule.networkRuleState)
            }
        }
    }
}
