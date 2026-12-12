package com.bernaferrari.quietguard.service

import com.bernaferrari.quietguard.*

import android.os.Process
import android.util.Log

import com.bernaferrari.quietguard.netguard.NativeCallbacks
import com.bernaferrari.quietguard.netguard.NativeDnsRecord
import com.bernaferrari.quietguard.netguard.NativeFlow
import com.bernaferrari.quietguard.netguard.NativePacket
import com.bernaferrari.quietguard.netguard.NativeRedirect
import com.bernaferrari.quietguard.netguard.NativeUsage

/**
 * Android-policy adapter for the generated UniFFI callback contract.
 *
 * It deliberately contains only representation conversion. Service policy and
 * Android lifecycle remain owned by [ServiceSinkhole].
 */
internal class NativeVpnCallbacks(
    private val uidFor: (Int, Int, String, Int, String, Int) -> Int,
    private val addressAllowed: (Packet) -> Allowed?,
    private val domainBlocked: (String) -> Boolean,
    private val packetLogger: (Packet) -> Unit,
    private val dnsRecorder: (ResourceRecord) -> Unit,
    private val socketProtector: (Int) -> Boolean,
    private val usageRecorder: (Usage) -> Unit,
    private val exitReporter: (String) -> Unit,
) : NativeCallbacks {
    private inline fun <T> guarded(fallback: T, action: () -> T): T =
        try {
            action()
        } catch (e: Exception) {
            Log.w(TAG, "Native callback failed", e)
            fallback
        }
    override fun uidFor(flow: NativeFlow): Int =
        guarded(Process.INVALID_UID) {
            uidFor(
                flow.version,
                flow.protocol,
                flow.source,
                flow.sourcePort,
                flow.destination,
                flow.destinationPort,
            )
        }

    override fun allow(packet: NativePacket): NativeRedirect? =
        guarded(null) {
            val admission = packet.toPacket()
            val allowed = addressAllowed(admission) ?: return@guarded null
            val redirected = allowed.raddr != null && allowed.rport != 0
            NativeRedirect(
                allowed.raddr ?: packet.flow.destination,
                if (allowed.rport != 0) allowed.rport else packet.flow.destinationPort,
                redirected,
                admission.time,
            )
        }

    override fun domainBlocked(name: String): Boolean = guarded(true) { domainBlocked.invoke(name) }

    override fun logBlocked(packet: NativePacket, synTimeMillis: Long?, hostname: String?) {
        guarded(Unit) {
            packetLogger(packet.toPacket().apply {
                allowed = false
                replacesSynAt = synTimeMillis
                observedHostname = hostname
            })
        }
    }

    override fun dnsResolved(record: NativeDnsRecord) {
        guarded(Unit) {
            dnsRecorder(ResourceRecord().apply {
                Time = record.timeMillis
                QName = record.question
                AName = record.answerName
                Resource = record.resource
                TTL = record.ttl
                uid = record.uid
            })
        }
    }

    override fun protectSocket(fd: Int): Boolean = guarded(false) { socketProtector(fd) }

    override fun usage(usage: NativeUsage) {
        guarded(Unit) {
            usageRecorder(Usage().apply {
                Time = usage.timeMillis
                Version = usage.flow.version
                Protocol = usage.flow.protocol
                DAddr = usage.flow.destination
                DPort = usage.flow.destinationPort
                Uid = usage.uid
                Sent = usage.sent
                Received = usage.received
            })
        }
    }

    override fun reportExit(message: String) {
        guarded(Unit) { exitReporter(message) }
    }

    private companion object {
        const val TAG = "NetGuard.NativeCallbacks"
    }
}

private fun NativePacket.toPacket() = Packet(
    time = System.currentTimeMillis(),
    version = flow.version,
    protocol = flow.protocol,
    flags = flags,
    saddr = flow.source,
    sport = flow.sourcePort,
    daddr = flow.destination,
    dport = flow.destinationPort,
    data = data,
    uid = uid,
)
