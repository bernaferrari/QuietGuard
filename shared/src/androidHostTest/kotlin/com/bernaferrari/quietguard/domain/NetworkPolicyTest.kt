package com.bernaferrari.quietguard.domain

import com.bernaferrari.quietguard.platform.ProtectionState
import com.bernaferrari.quietguard.platform.ProtectionStateReporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NetworkPolicyTest {
    private val mobile = NetworkPolicy(
        metered = true, roaming = false, lockdown = false,
        manageSystem = false, screenRules = true, interactive = true,
    )

    @Test fun roamingChangeAndScreenTransitionsReevaluateTheSameRule() {
        val rule = FirewallRule(other_blocked = true, screen_other = true, roaming = true)
        assertEquals(AppDecision.ScreenOn, mobile.decision(rule))
        assertEquals(AppDecision.Roaming, mobile.copy(roaming = true).decision(rule))
        assertEquals(AppDecision.ScreenOff, mobile.copy(interactive = false).decision(rule))
        assertEquals(AppDecision.MobileBlocked, mobile.copy(screenRules = false).decision(rule))
        assertEquals(AppDecision.Allowed, mobile.copy(metered = false).decision(rule))
    }

    @Test fun lockdownRequiresManagedAppAndNormalAccess() {
        val policy = mobile.copy(lockdown = true)
        val exception = FirewallRule(lockdown = true)
        assertEquals(AppDecision.Lockdown, policy.decision(FirewallRule()))
        assertEquals(AppDecision.Lockdown, policy.decision(exception.copy(apply = false)))
        assertEquals(AppDecision.Lockdown, policy.decision(exception.copy(system = true)))
        assertEquals(AppDecision.MobileBlocked, policy.decision(exception.copy(other_blocked = true)))
        assertEquals(AppDecision.Allowed, policy.decision(exception))
    }

    @Test fun resolverWithoutAnInstalledPackageHonorsSystemManagementAndLockdown() {
        val dns = FirewallRule(uid = 1051, system = true, installedPackage = false, other_blocked = true)
        assertEquals(true, mobile.decision(dns).admitted)
        assertEquals(AppDecision.MobileBlocked, mobile.copy(manageSystem = true).decision(dns))
        assertEquals(AppDecision.Lockdown, mobile.copy(lockdown = true).decision(dns))
    }

    @Test fun staleOwnerCannotPublishOldLockdownState() {
        val reporter = ProtectionStateReporter
        val owner = reporter.claimOwner()
        val policy = AppliedPolicy(true, emptyMap())
        reporter.publish(owner, ProtectionState.Active, policy)
        assertEquals(policy, reporter.policy.value)
        reporter.publish(owner, ProtectionState.Updating, policy)
        assertNull(reporter.policy.value)
        reporter.retire(owner)
        reporter.publish(owner, ProtectionState.Active, policy)
        assertNull(reporter.policy.value)
    }
}
