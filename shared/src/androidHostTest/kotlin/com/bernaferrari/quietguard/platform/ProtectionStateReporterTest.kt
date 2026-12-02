package com.bernaferrari.quietguard.platform

import com.bernaferrari.quietguard.ui.main.FirewallUiState
import com.bernaferrari.quietguard.ui.main.resolveProtectionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtectionStateReporterTest {
    @Test
    fun newOwnerResetsToOffAndStaleOwnerCannotOverride() {
        val first = ProtectionStateReporter.claimOwner()
        assertEquals(ProtectionState.Off, ProtectionStateReporter.state.value)

        ProtectionStateReporter.publish(first, ProtectionState.Active)
        assertEquals(ProtectionState.Active, ProtectionStateReporter.state.value)

        val second = ProtectionStateReporter.claimOwner()
        assertEquals(ProtectionState.Off, ProtectionStateReporter.state.value)
        ProtectionStateReporter.publish(first, ProtectionState.Paused)
        assertEquals(ProtectionState.Off, ProtectionStateReporter.state.value)

        ProtectionStateReporter.publish(second, ProtectionState.NeedsAttention)
        assertEquals(ProtectionState.NeedsAttention, ProtectionStateReporter.state.value)
    }

    @Test
    fun retirePreventsSameOwnerPublishesWithoutClobberingNewOwner() {
        val first = ProtectionStateReporter.claimOwner()
        ProtectionStateReporter.publish(first, ProtectionState.Active)

        ProtectionStateReporter.retire(first)
        assertEquals(ProtectionState.Off, ProtectionStateReporter.state.value)
        ProtectionStateReporter.publish(first, ProtectionState.Active)
        assertEquals(ProtectionState.Off, ProtectionStateReporter.state.value)

        val second = ProtectionStateReporter.claimOwner()
        ProtectionStateReporter.publish(second, ProtectionState.Active)
        ProtectionStateReporter.retire(first)
        assertEquals(ProtectionState.Active, ProtectionStateReporter.state.value)
    }

    @Test
    fun requestedStateIsSeparateFromActualProtection() {
        val requestedButPaused = FirewallUiState(requested = true, protection = ProtectionState.Paused)
        val coldRequested = FirewallUiState(requested = true, protection = ProtectionState.Off)
        val active = FirewallUiState(requested = true, protection = ProtectionState.Active)

        assertTrue(requestedButPaused.requested)
        assertEquals(false, requestedButPaused.activelyProtected)
        assertEquals(false, coldRequested.activelyProtected)
        assertEquals(true, active.activelyProtected)

        assertEquals(
            ProtectionState.Active,
            resolveProtectionState(
                requested = true,
                reported = ProtectionState.Off,
                demoMode = true,
            ),
        )
        assertEquals(
            ProtectionState.Off,
            resolveProtectionState(
                requested = false,
                reported = ProtectionState.Active,
                demoMode = true,
            ),
        )
        assertEquals(
            ProtectionState.Paused,
            resolveProtectionState(
                requested = true,
                reported = ProtectionState.Paused,
                demoMode = false,
            ),
        )
    }
}
