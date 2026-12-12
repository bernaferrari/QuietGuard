package com.bernaferrari.quietguard.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NetworkUnderlayTest {
    @Test fun physicalDefaultWinsAndVpnUsesSystemSelectionWithoutGuessing() {
        assertEquals("mobile", selectUnderlay("mobile", "wifi") { true })
        assertEquals("wifi", selectUnderlay("vpn", "wifi") { it != "vpn" })
        assertNull(selectUnderlay("vpn", "lost") { false })
        assertNull(selectUnderlay<String>(null, null) { true })
    }
}
