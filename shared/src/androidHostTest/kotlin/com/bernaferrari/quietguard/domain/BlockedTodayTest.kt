package com.bernaferrari.quietguard.domain

import com.bernaferrari.quietguard.platform.startOfLocalDay
import java.time.Instant
import java.time.ZoneId
import org.junit.Test
import org.junit.Assert.assertEquals

class BlockedTodayTest {
    @Test fun usesLocalMidnightEvenWhenOffsetChangesDuringDay() {
        val zone = ZoneId.of("America/New_York")
        val now = Instant.parse("2026-03-09T03:59:59Z").toEpochMilli()
        assertEquals(Instant.parse("2026-03-08T05:00:00Z").toEpochMilli(), startOfLocalDay(now, zone))
        assertEquals(now + 1000, startOfLocalDay(now + 1000, zone))
    }
}
