package com.bernaferrari.quietguard

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bernaferrari.quietguard.data.db.LogEntity
import com.bernaferrari.quietguard.data.db.NetGuardDatabase
import com.bernaferrari.quietguard.data.db.NetGuardDatabaseConstructor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LogOutcomeTest {
    @Test
    fun lateTlsBlockOnlyReplacesTheMatchingAllowedSyn() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder<NetGuardDatabase>(
            InstrumentationRegistry.getInstrumentation().targetContext,
            NetGuardDatabaseConstructor::initialize,
        ).setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
        try {
            val dao = db.netGuardDao()
            val admission = LogEntity(
                time = 1_000L, version = 4, protocol = 6, flags = "S",
                saddr = "192.0.2.2", sport = 42000, daddr = "192.0.2.1", dport = 443,
                dname = null, uid = 12345, data = "", allowed = 1, connection = 1, interactive = 1,
            )
            val parallel = admission.copy(sport = 42001)
            val earlier = admission.copy(time = 900L)
            val denied = admission.copy(allowed = 0)
            listOf(earlier, parallel, denied, admission).forEach { dao.insertLog(it) }

            // The hostname can arrive well after the old five-second cleanup threshold.
            val outcome = admission.copy(
                time = 9_000L, flags = "AP", dname = "deny.example",
                data = "Blocked TLS hostname", allowed = 0,
            )
            dao.insertLogEntry(outcome, replacesSynAt = admission.time)

            val rows = dao.getLogs(udp = 0, tcp = 1, other = 0, allowed = 1, blocked = 1, limit = 10)
            assertEquals(4, rows.size)
            assertEquals(
                setOf(earlier, parallel, denied, outcome),
                rows.map { it.copy(id = 0L) }.toSet(),
            )
            assertEquals(2L, dao.countBlocked(0L, outcome.time))
        } finally {
            db.close()
        }
    }
}
