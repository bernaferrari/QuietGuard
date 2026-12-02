package com.bernaferrari.quietguard.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BasicModeSelectionTest {
    private fun rule(
        packageName: String?,
        isPackage: Boolean = true,
        apply: Boolean = true,
        system: Boolean = false,
    ) = BasicModeRule(packageName, isPackage, apply, system)

    @Test
    fun noBlockedRulesProducesNoCandidates() {
        assertTrue(
            BasicModeSelection.blockedCandidates(
                listOf(rule("unmanaged.user", apply = false)),
                manageSystem = false,
                allowedPackages = emptySet(),
            ).isEmpty()
        )
    }

    @Test
    fun vanishedPackagesRemainCandidatesForBuilderAdmissionCheck() {
        assertEquals(
            setOf("missing.user"),
            BasicModeSelection.blockedCandidates(
                listOf(rule("missing.user")),
                manageSystem = false,
                allowedPackages = emptySet(),
            ),
        )
    }

    @Test
    fun unrelatedAllowedPackageIsExcluded() {
        assertTrue(
            BasicModeSelection.blockedCandidates(
                listOf(rule("blocked.user")),
                manageSystem = false,
                allowedPackages = setOf("blocked.user"),
            ).isEmpty()
        )
    }

    @Test
    fun unmanagedSystemPackageIsExcludedUntilManaged() {
        val rules = listOf(rule("system.app", system = true))
        assertTrue(
            BasicModeSelection.blockedCandidates(rules, manageSystem = false, allowedPackages = emptySet()).isEmpty()
        )
        assertEquals(
            setOf("system.app"),
            BasicModeSelection.blockedCandidates(rules, manageSystem = true, allowedPackages = emptySet()),
        )
    }

    @Test
    fun disconnectedStateDoesNotChangeRuleSelection() {
        val selection = BasicModeSelection.blockedCandidates(
            listOf(rule("offline.user")),
            manageSystem = false,
            allowedPackages = emptySet(),
        )
        assertEquals(setOf("offline.user"), selection)
    }

    @Test
    fun syntheticAndNonApplyingRowsAreExcluded() {
        assertTrue(
            BasicModeSelection.blockedCandidates(
                listOf(
                    rule("root", isPackage = false, system = true),
                    rule("ignored.user", apply = false),
                    rule(null),
                ),
                manageSystem = true,
                allowedPackages = emptySet(),
            ).isEmpty()
        )
    }
}
