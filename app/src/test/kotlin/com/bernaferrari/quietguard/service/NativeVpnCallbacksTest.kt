package com.bernaferrari.quietguard.service

import com.bernaferrari.quietguard.Allowed
import com.bernaferrari.quietguard.Packet
import com.bernaferrari.quietguard.netguard.NativeFlow
import com.bernaferrari.quietguard.netguard.NativePacket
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

    @Test
    fun lateTlsBlockReplacesOnlyItsOwnAdmissionAndIncludesObservedHostname() {
        val logged = mutableListOf<Packet>()
        val callbacks = NativeVpnCallbacks(
            uidFor = { _, _, _, _, _, _ -> 42 },
            addressAllowed = { packet ->
                packet.allowed = true
                logged.add(packet)
                Allowed()
            },
            domainBlocked = { true },
            packetLogger = { logged.add(it) },
            dnsRecorder = {},
            socketProtector = { false },
            usageRecorder = {},
            exitReporter = {},
        )
        val flow = NativeFlow(4, 6, "192.0.2.2", 42000, "192.0.2.1", 443)
        val admission = requireNotNull(callbacks.allow(NativePacket(flow, "S", "", 42)))
        assertEquals(logged.single().time, admission.admittedAtMillis)
        callbacks.logBlocked(
            NativePacket(flow, "AP", "Blocked TLS hostname", 42),
            admission.admittedAtMillis,
            "deny.example",
        )
        val block = logged.last()
        assertFalse(block.allowed)
        assertEquals(logged.first().time, block.replacesSynAt)
        assertEquals("deny.example", block.observedHostname)
        assertEquals(flow.sourcePort, block.sport)
        assertEquals(flow.destination, block.daddr)
        assertEquals("Blocked TLS hostname", block.data)

        callbacks.logBlocked(
            NativePacket(flow.copy(protocol = 17), "", "SOCKS5 requires TCP", 42),
            null,
            null,
        )
        assertFalse(logged.last().allowed)
        assertEquals(null, logged.last().replacesSynAt)
        assertEquals(null, logged.last().observedHostname)
    }
}
