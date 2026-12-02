package com.bernaferrari.quietguard.ui.util

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn

/** Simple async list/data state for screen ViewModels backed by cold Flows. */
data class UiAsyncState<T>(
    val data: T,
    val isLoading: Boolean = false,
    val hasReceived: Boolean = false,
    val error: Throwable? = null,
) {
    val isReady: Boolean get() = hasReceived && !isLoading
    val isInitialLoading: Boolean get() = isLoading && !hasReceived
    val isRefreshing: Boolean get() = isLoading && hasReceived
    val hasFailed: Boolean get() = error != null
}

fun <T> Flow<T>.asUiAsyncState(
    scope: CoroutineScope,
    initialData: T,
    started: SharingStarted = SharingStarted.WhileSubscribed(5_000),
    retryRequests: Flow<Unit>? = null,
): StateFlow<UiAsyncState<T>> {
    val upstream = this
    var latestData = initialData
    var hasReceived = false

    val state =
        flow {
            while (true) {
                emit(UiAsyncState(data = latestData, isLoading = true, hasReceived = hasReceived))
                try {
                    upstream.collect { value ->
                        latestData = value
                        hasReceived = true
                        emit(UiAsyncState(data = value, isLoading = false, hasReceived = true))
                    }
                    break
                } catch (cause: Throwable) {
                    if (cause is CancellationException) throw cause
                    emit(
                        UiAsyncState(
                            data = latestData,
                            isLoading = false,
                            hasReceived = hasReceived,
                            error = cause,
                        )
                    )
                    if (retryRequests == null) break
                    retryRequests.first()
                }
            }
        }

    return state.stateIn(
        scope = scope,
        started = started,
        initialValue = UiAsyncState(data = initialData, isLoading = true, hasReceived = false),
    )
}
