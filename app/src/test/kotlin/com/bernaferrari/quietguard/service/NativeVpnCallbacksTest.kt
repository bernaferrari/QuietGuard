package com.bernaferrari.quietguard.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeVpnCallbacksTest {
    @Test
    fun domainBlockedInvokesInjectedReaderInsteadOfRecursing() {
        var calls = 0
        val callbacks = NativeVpnCallbacks(
            uidFor = { _, _, _, _, _, _ -> 0 },
            addressAllowed = { null },
            domainBlocked = { name ->
                calls++
                name == "deny.example"
            },
            packetLogger = {},
            dnsRecorder = {},
            socketProtector = { false },
            usageRecorder = {},
            exitReporter = {},
        )

        assertTrue(callbacks.domainBlocked("deny.example"))
        assertFalse(callbacks.domainBlocked("allow.example"))
        assertEquals(2, calls)
    }
}
