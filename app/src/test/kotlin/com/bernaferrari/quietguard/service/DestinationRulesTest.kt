package com.bernaferrari.quietguard.service

import com.bernaferrari.quietguard.Packet
import com.bernaferrari.quietguard.ResourceRecord
import com.bernaferrari.quietguard.data.db.AccessDnsRow
import java.net.InetAddress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DestinationRulesTest {
    private val ip = "192.0.2.1"
    private val packet = Packet(version = 4, uid = 42, protocol = 6, dport = 443, daddr = ip)
    private val rules = DestinationRules { if (it == ip) InetAddress.getByAddress(byteArrayOf(-64, 0, 2, 1)) else null }

    private fun row(name: String, block: Int, ttl: Long?) = AccessDnsRow(
        uid = 42, version = 4, protocol = 6, dport = 443, daddr = name, block = block,
        resource = if (ttl != null) ip else null, aname = name, time = 1000L, ttl = ttl,
    )

    @Test fun overlappingHostsExpireIndependentlyRegardlessOfOrder() {
        val rows = listOf(row("blocked.example", 1, 1000), row("allowed.example", 0, 2000))
        for (order in listOf(rows, rows.reversed())) {
            rules.load(order)
            assertEquals(false, rules.allows(packet, 1999))
            assertEquals(true, rules.allows(packet, 2000))
            assertNull(rules.allows(packet, 3000))
        }
    }

    @Test fun newAnswerAppliesBeforePersistenceAndOnlyToMatchingFlow() {
        rules.load(listOf(row("blocked.example", 1, null)))
        assertNull(rules.allows(packet, 1000))
        rules.resolved(ResourceRecord().apply {
            QName = "blocked.example"
            AName = QName
            Resource = ip
            Time = 1000L
            TTL = 1
        })
        assertEquals(false, rules.allows(packet, 1000))
        assertNull(rules.allows(packet.copy(uid = 43), 1000))
        assertNull(rules.allows(packet.copy(dport = 80), 1000))
        assertNull(rules.allows(packet, 2000))
    }

    @Test fun numericDecisionsAreDurableUntilRemoved() {
        rules.load(listOf(row(ip, 1, null)))
        assertEquals(false, rules.allows(packet, 100_000_000_000L))
        rules.load(emptyList())
        assertNull(rules.allows(packet))
    }
}
