package com.bernaferrari.quietguard.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FirewallPolicyTest {
    private fun allows(lockdown: Boolean, known: Boolean, udp: Boolean, allowed: Boolean = false) =
        FirewallPolicy.allows(
            uid = 12345, protocol = if (udp) 17 else 6, known = known,
            appAllowed = allowed, lockdown = lockdown, filterUdp = false,
            playStoreRelease = true, self = false,
        ) { true }

    @Test fun lockdownPrecedesUdpUnknownAndDestinationExceptions() {
        assertFalse(allows(lockdown = true, known = true, udp = true))
        assertFalse(allows(lockdown = true, known = false, udp = false))
        assertFalse(allows(lockdown = true, known = true, udp = false))
        assertTrue(allows(lockdown = true, known = true, udp = false, allowed = true))
        assertTrue(allows(lockdown = false, known = false, udp = false))
    }

    @Test fun lockdownStillHonorsDestinationBlocksForExemptApps() {
        assertFalse(FirewallPolicy.allows(
            uid = 12345, protocol = 17, known = true, appAllowed = true,
            lockdown = true, filterUdp = false, playStoreRelease = false, self = false,
        ) { false })
    }

    @Test fun normalModeRetainsUdpPreferenceAndDeniesUnresolvedOwners() {
        fun udp(uid: Int) = FirewallPolicy.allows(
            uid = uid, protocol = 17, known = true, appAllowed = false,
            lockdown = false, filterUdp = false, playStoreRelease = true, self = false,
        ) { error("UDP exemption should not consult destination rules") }

        assertTrue(udp(12345))
        assertFalse(udp(-1))
    }
}
