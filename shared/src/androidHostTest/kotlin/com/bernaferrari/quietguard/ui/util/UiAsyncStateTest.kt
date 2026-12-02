package com.bernaferrari.quietguard.ui.util

import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class UiAsyncStateTest {
    @Test
    fun terminalFailurePreservesLatestData() = runTest {
        val state =
            flow<String> {
                    emit("one")
                    throw IOException("terminal")
                }
                .asUiAsyncState(this, "", SharingStarted.Eagerly)

        advanceUntilIdle()

        assertEquals("one", state.value.data)
        assertTrue(state.value.hasReceived)
        assertTrue(state.value.error is IOException)
    }

    @Test
    fun retryRequestRestartsUpstreamAndPreservesDataDuringFailure() = runTest {
        val retryRequests = MutableSharedFlow<Unit>()
        var attempts = 0
        val state =
            flow {
                    attempts++
                    if (attempts == 1) {
                        emit("one")
                        throw IOException("retryable")
                    }
                    emit("two")
                }
                .asUiAsyncState(this, "", SharingStarted.Eagerly, retryRequests)

        advanceUntilIdle()
        assertEquals("one", state.value.data)
        assertTrue(state.value.error is IOException)

        retryRequests.emit(Unit)
        advanceUntilIdle()

        assertEquals("two", state.value.data)
        assertEquals(null, state.value.error)
        assertEquals(2, attempts)
    }
}
