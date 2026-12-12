package com.bernaferrari.quietguard.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class TrafficRepositoryTest {
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun countRecoversFromTransientFailureWithoutResubscribing() = runTest {
        var attempts = 0
        val counts = sampleBlockedToday {
            attempts++
            if (attempts == 2) error("temporary read failure")
            attempts.toLong()
        }.take(3).toList()
        assertEquals(listOf(1L, null, 3L), counts)
        assertEquals(30_000L, testScheduler.currentTime)
    }

    @Test(expected = CancellationException::class)
    fun countPropagatesCancellation() {
        runTest {
            sampleBlockedToday { throw CancellationException("screen stopped") }.first()
        }
    }
}
