package com.bernaferrari.quietguard

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bernaferrari.quietguard.data.PreferenceKeys
import com.bernaferrari.quietguard.data.preferences
import com.bernaferrari.quietguard.domain.AppDecision
import com.bernaferrari.quietguard.platform.ProtectionState
import com.bernaferrari.quietguard.platform.ProtectionStateReporter
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Requires the dedicated emulator and local echo server started by verify-vpn.py. */
@RunWith(AndroidJUnit4::class)
class FirewallTunnelTest {
    @Test fun appliedRulesControlAnotherUidAndAgreeWithTheLog() = runBlocking {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(Build.MODEL.contains("sdk") && args.containsKey("echoPort"))
        val port = args.getString("echoPort")!!.toInt()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val probe = instrumentation.context.packageName
        val uid = context.packageManager.getPackageUid(probe, 0)
        assertNotEquals(Process.myUid(), uid)
        assertNull(VpnService.prepare(context))
        val prefs = context.preferences()
        val dao = AndroidFirewallDatabase.getInstance(context).dao

        suspend fun checkAccess(expected: Boolean, vpn: Boolean = true) {
            val result = CompletableDeferred<Int>()
            val request = Intent().setClassName(probe, ProbeReceiver::class.java.name)
                .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
                .putExtra("port", port)
                .putExtra("vpn", vpn)
            context.sendOrderedBroadcast(request, null, object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    result.complete(if (resultData == uid.toString()) resultCode else -1)
                }
            }, Handler(Looper.getMainLooper()), -1, null, null)
            assertEquals(if (expected) 1 else 0, withTimeout(45_000) { result.await() })
        }

        suspend fun awaitRule(vararg expected: AppDecision) {
            withTimeout(60_000) {
                ProtectionStateReporter.policy.first { it?.decisions?.get(uid)?.let { decision -> decision in expected } == true }
            }
        }

        checkAccess(true, vpn = false)
        try {
            prefs.putBooleans(mapOf(
                ActivityMain.VPN_DISCLOSURE_ACCEPTED to true,
                PreferenceKeys.FILTER to true,
                PreferenceKeys.LOG to true,
                "wifi_$probe" to true,
                "other_$probe" to true,
            ))
            ServiceSinkhole.start("tunnel test", context)
            awaitRule(AppDecision.WifiBlocked, AppDecision.MobileBlocked)
            checkAccess(false)
            withTimeoutOrNull(30_000) {
                while (dao.getLogs(0, 1, 0, 0, 1, 100).none { it.uid == uid && it.dport == port }) {
                    delay(100)
                }
            } ?: error("Missing blocked TCP uid=$uid port=$port. Recent TCP (uid, port, allowed) " +
                dao.getLogs(0, 1, 0, 1, 1, 20).map { Triple(it.uid, it.dport, it.allowed) })
            prefs.putBooleans(mapOf("wifi_$probe" to false, "other_$probe" to false))
            ServiceSinkhole.reload("allow probe", context, false)
            awaitRule(AppDecision.Allowed)
            checkAccess(true)
            prefs.putBoolean(PreferenceKeys.LOCKDOWN, true)
            ServiceSinkhole.reload("lockdown", context, false)
            awaitRule(AppDecision.Lockdown)
            checkAccess(false)
            prefs.putBoolean("lockdown_$probe", true)
            ServiceSinkhole.reload("lockdown exception", context, false)
            awaitRule(AppDecision.Allowed)
            checkAccess(true)
        } finally {
            prefs.setEnabled(false)
            ServiceSinkhole.stop("tunnel test complete", context, false)
            withTimeout(30_000) { ProtectionStateReporter.state.first { it == ProtectionState.Off } }
        }
        checkAccess(true, vpn = false)
    }
}
