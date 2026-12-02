package com.bernaferrari.quietguard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionTest {
    @Test
    fun comparesNumericSegmentsAndOptionalVPrefix() {
        assertTrue(Version("1.0.1") < Version("v1.0.2"))
        assertTrue(Version("v1.10") > Version("1.2"))
        assertEquals(0, Version("1.2.0").compareTo(Version("v1.2")))
    }

    @Test
    fun ordersPrereleasesBeforeStableReleases() {
        assertTrue(Version("1.0.1-beta") < Version("1.0.1"))
        assertTrue(Version("1.0.1-alpha.1") < Version("1.0.1-alpha.2"))
    }
}
