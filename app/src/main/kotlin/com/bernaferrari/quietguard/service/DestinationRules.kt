package com.bernaferrari.quietguard.service

import android.net.InetAddresses
import com.bernaferrari.quietguard.Packet
import com.bernaferrari.quietguard.ResourceRecord
import com.bernaferrari.quietguard.data.db.AccessDnsRow
import java.net.Inet4Address
import java.net.InetAddress

/** Owned by the service policy lock. DNS history is persisted separately on the log worker. */
internal class DestinationRules(
    private val parse: (String) -> InetAddress? = { value ->
        if (InetAddresses.isNumericAddress(value)) InetAddresses.parseNumericAddress(value) else null
    },
) {
    private data class Rule(val key: IpRuleKey, val blocked: Boolean)
    private data class Source(val question: String, val answer: String?)
    private data class Decision(val blocked: Boolean, val expiresAt: Long)
    private val names = mutableMapOf<String, MutableSet<Rule>>()
    private val entries = mutableMapOf<IpRuleKey, MutableMap<InetAddress, MutableMap<Source, Decision>>>()
    private var nextCleanup = 0L

    fun clear() {
        names.clear()
        entries.clear()
        nextCleanup = 0L
    }

    fun load(rows: List<AccessDnsRow>) {
        clear()
        for (row in rows) {
            val rule = Rule(IpRuleKey(row.version, row.protocol, row.dport, row.uid), row.block > 0)
            val literal = parse(row.daddr)
            if (literal != null) {
                // A persistent numeric rule has no DNS lifetime.
                put(rule, literal, Source(row.daddr, null), Long.MAX_VALUE)
            } else {
                names.getOrPut(row.daddr) { mutableSetOf() }.add(rule)
                val address = row.resource?.let(parse) ?: continue
                val expiresAt = (row.time ?: continue) + (row.ttl ?: continue)
                put(rule, address, Source(row.daddr, row.aname), expiresAt)
            }
        }
    }

    fun resolved(record: ResourceRecord) {
        val name = record.QName ?: return
        val rules = names[name] ?: return
        val address = record.Resource?.let(parse) ?: return
        if (record.Time >= nextCleanup) {
            for (addresses in entries.values) {
                addresses.values.removeAll { sources ->
                    sources.values.removeAll { it.expiresAt <= record.Time }
                    sources.isEmpty()
                }
            }
            nextCleanup = record.Time + 60_000L
        }
        val source = Source(name, record.AName)
        for (rule in rules) put(rule, address, source, record.Time + record.TTL * 1000L)
    }

    private fun put(rule: Rule, address: InetAddress, source: Source, expiresAt: Long) {
        if (rule.key.version != (if (address is Inet4Address) 4 else 6)) return
        val addresses = entries.getOrPut(rule.key) { mutableMapOf() }
        addresses.getOrPut(address) { mutableMapOf() }[source] = Decision(rule.blocked, expiresAt)
    }

    fun allows(packet: Packet, now: Long = System.currentTimeMillis()): Boolean? {
        if (entries.isEmpty()) return null
        val key = IpRuleKey(packet.version, packet.protocol, packet.dport, packet.uid)
        val addresses = entries[key] ?: return null
        val address = packet.daddr?.let(parse) ?: return false
        val sources = addresses[address] ?: return null
        var result: Boolean? = null
        for (decision in sources.values) {
            if (decision.expiresAt <= now) continue
            if (decision.blocked) return false
            result = true
        }
        return result
    }
}
