package com.bernaferrari.quietguard.ui.screens.vm

import com.bernaferrari.quietguard.platform.LogEntry
import com.bernaferrari.quietguard.ui.screens.LogsGroupMode
import com.bernaferrari.quietguard.ui.screens.LogsOutcomeFilter
import com.bernaferrari.quietguard.ui.screens.LogsProtocolFilter
import com.bernaferrari.quietguard.ui.util.UiAsyncState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogsScreenStateTest {
    @Test fun retryKeepsRowsUntilTheNewQueryReturns() = runTest {
        val retries = MutableStateFlow(0L)
        val entry = LogEntry(1L, 0L, "00:00", "UDP", "192.0.2.1", 53, null, 7, 0)
        val states = observeLogRows(retries) {
            flow {
                if (retries.value == 0L) {
                    emit(listOf(entry))
                    error("read failed")
                }
                emit(emptyList())
            }
        }.onEach { if (it.hasFailed) retries.value++ }.take(5).toList()

        assertTrue(states.first().isInitialLoading)
        assertTrue(states[2].hasFailed)
        assertTrue(states[3].isRefreshing)
        assertEquals(listOf(entry), states[3].data)
        assertTrue(states.last().isReady)
        assertTrue(states.last().data.isEmpty())
    }

    @Test fun appSelectionAndCountStayConsistentWhenFilteredOut() {
        val entry = LogEntry(1L, 0L, "00:00", "UDP", "192.0.2.1", 53, null, 7, 0)
        for (rows in listOf(listOf(entry), emptyList())) {
            val groups = groupLogs(rows, selectedUid = 42)
            val state = LogsScreenState(
                filters = LogFilters(group = LogsGroupMode.ByApp, selectedUid = 42),
                logs = UiAsyncState(rows, hasReceived = true),
                groups = groups,
            )
            assertTrue(groups.containsKey(42))
            assertEquals(0, state.visibleCount)
            assertEquals(rows.size, groups.values.sumOf { it.size })
            assertEquals(rows.size, state.copy(filters = LogFilters()).visibleCount)
        }
    }

    @Test fun groupingAloneDoesNotTurnAnEmptyLogIntoFilteredResults() {
        val filters = LogFilters(group = LogsGroupMode.ByApp)
        assertFalse(filters.active)
        assertTrue(filters.copy(outcome = LogsOutcomeFilter.Allowed).active)
        assertTrue(filters.copy(protocol = LogsProtocolFilter.Tcp).active)
        assertTrue(filters.copy(selectedUid = 2).active)
    }
}
