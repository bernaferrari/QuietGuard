package com.bernaferrari.quietguard.ui.screens

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiteralAddressTest {
    @Test
    fun acceptsCompleteCompressedAndMixedAddresses() {
        listOf(
            "0.0.0.0", "255.255.255.255", "::", "::1", "fe80::",
            "1:2:3:4:5:6:7::", "1:2:3:4:5:6:7:8", "::ffff:192.0.2.1",
            "1234:5678:9abc:DEF0:1234:5678:255.255.255.255",
        ).forEach { assertTrue(it, isLiteralAddress(it)) }
    }

    @Test
    fun rejectsInvalidGroupCountsAndOctets() {
        listOf(
            "", "localhost", "1:2:3:4:5:6:7:8::", "::1:2:3:4:5:6:7:8",
            "1::2::3", ":::1", "1:2:3", "2001:db8:1:2:3:4:5:6:7",
            "::ffff:256.0.0.1", "::ffff:192.0.2.01", "1.2.3", "1.2.3.",
            "1:2:3:4:5:6::192.0.2.1", "1.2.3.4::", "١.2.3.4",
        ).forEach { assertFalse(it, isLiteralAddress(it)) }
    }
}
