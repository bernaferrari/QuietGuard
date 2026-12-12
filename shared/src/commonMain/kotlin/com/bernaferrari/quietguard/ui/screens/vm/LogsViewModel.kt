package com.bernaferrari.quietguard.ui.screens.vm

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bernaferrari.quietguard.data.PreferenceKeys
import com.bernaferrari.quietguard.data.PreferencesRepository
import com.bernaferrari.quietguard.data.TrafficRepository
import com.bernaferrari.quietguard.platform.AppDisplayInfo
import com.bernaferrari.quietguard.platform.LogEntry
import com.bernaferrari.quietguard.platform.NetGuardPlatform
import com.bernaferrari.quietguard.platform.PlatformContext
import com.bernaferrari.quietguard.ui.screens.LOGS_UI_MAX_ROWS
import com.bernaferrari.quietguard.ui.screens.LogsGroupMode
import com.bernaferrari.quietguard.ui.screens.LogsOutcomeFilter
import com.bernaferrari.quietguard.ui.screens.LogsProtocolFilter
import com.bernaferrari.quietguard.ui.screens.buildLogQueryFlags
import com.bernaferrari.quietguard.ui.screens.defaultOutcomeFilterFromPrefs
import com.bernaferrari.quietguard.ui.screens.defaultProtocolFilterFromPrefs
import com.bernaferrari.quietguard.ui.util.UiAsyncState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.koin.core.annotation.KoinViewModel

data class LogFilters(
    val outcome: LogsOutcomeFilter = LogsOutcomeFilter.All,
    val protocol: LogsProtocolFilter = LogsProtocolFilter.All,
    val group: LogsGroupMode = LogsGroupMode.Timeline,
    val selectedUid: Int? = null,
) {
    val active: Boolean
        get() = outcome != LogsOutcomeFilter.All || protocol != LogsProtocolFilter.All || selectedUid != null
}

data class LogsScreenState(
    val filters: LogFilters = LogFilters(),
    val logs: UiAsyncState<List<LogEntry>> = UiAsyncState(emptyList(), isLoading = true),
    val displays: Map<Int, AppDisplayInfo> = emptyMap(),
    val groups: Map<Int, List<LogEntry>> = emptyMap(),
    val preferencesLoaded: Boolean = false,
    val loggingEnabled: Boolean = false,
    val filteringEnabled: Boolean = false,
    val clearFailed: Boolean = false,
) {
    val visibleCount: Int
        get() = filters.selectedUid?.let { groups[it].orEmpty().size } ?: logs.data.size
}

// Include the selected app even when the current protocol/outcome has no matches.
// Its picker label and zero count must agree with the list and the title.
internal fun groupLogs(entries: List<LogEntry>, selectedUid: Int?): Map<Int, List<LogEntry>> {
    val groups = entries.groupBy { it.uid }
    return if (selectedUid != null && selectedUid !in groups) groups + (selectedUid to emptyList())
    else groups
}

@OptIn(ExperimentalCoroutinesApi::class)
@KoinViewModel
class LogsViewModel(
    private val preferencesRepository: PreferencesRepository,
    private val trafficRepository: TrafficRepository,
) : ViewModel() {
    private val filters = MutableStateFlow(
        LogFilters(
            outcome = defaultOutcomeFilterFromPrefs(preferencesRepository),
            protocol = defaultProtocolFilterFromPrefs(preferencesRepository),
        )
    )
    private val retryVersion = MutableStateFlow(0L)
    private val clearFailed = MutableStateFlow(false)
    private val isDemoMode = PlatformContext.isDemoMode()

    private val prefsFlags =
        combine(preferencesRepository.data, preferencesRepository.isLoaded) { prefs, loaded ->
            PreferencesFlags(
                loggingEnabled = prefs[booleanPreferencesKey(PreferenceKeys.LOG)] == true || isDemoMode,
                filteringEnabled = prefs[booleanPreferencesKey(PreferenceKeys.FILTER)] == true || isDemoMode,
                loaded = loaded || isDemoMode,
            )
        }.distinctUntilChanged()

    // Changing the app or presentation mode reuses the same database subscription.
    private val query = combine(filters, prefsFlags) { current, prefs ->
        if (!prefs.loaded || !prefs.loggingEnabled) null
        else Query(current.outcome, current.protocol)
    }.distinctUntilChanged()

    private val results = query.flatMapLatest { request ->
        if (request == null) return@flatMapLatest flowOf(QueryResult(null))
        val flags = buildLogQueryFlags(request.protocol, request.outcome)
        observeLogRows(retryVersion) {
            trafficRepository.observeLogs(
                udp = flags.udp,
                tcp = flags.tcp,
                other = flags.other,
                allowed = flags.allowed,
                blocked = flags.blocked,
                limit = LOGS_UI_MAX_ROWS,
            )
        }.map { QueryResult(request, it) }
    }

    private fun observeScreen() = flow {
        // Keep only visible identities for this subscription. PackageManager lookups and
        // log row formatting run off the UI thread, including in the grouped view.
        var displays = emptyMap<Int, AppDisplayInfo>()
        val states = combine(filters, results, prefsFlags, clearFailed) { current, result, prefs, failed ->
            val matching = result.request?.let {
                it.protocol == current.protocol && it.outcome == current.outcome
            } == true
            val logs = if (matching && prefs.loggingEnabled) result.logs
                else UiAsyncState<List<LogEntry>>(emptyList(), isLoading = true)
            val uids = logs.data.mapTo(mutableSetOf()) { it.uid }
            current.selectedUid?.let { uids.add(it) }
            displays = uids.filter { it > 0 }.associateWith { uid ->
                displays[uid] ?: trafficRepository.appDisplay(uid, "UID $uid")
            }
            LogsScreenState(
                filters = current,
                logs = logs,
                displays = displays,
                groups = if (current.group == LogsGroupMode.ByApp) groupLogs(logs.data, current.selectedUid)
                    else emptyMap(),
                preferencesLoaded = prefs.loaded,
                loggingEnabled = prefs.loggingEnabled,
                filteringEnabled = prefs.filteringEnabled,
                clearFailed = failed,
            )
        }
        emitAll(states)
    }.flowOn(Dispatchers.Default)

    val uiState: StateFlow<LogsScreenState> = observeScreen().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        LogsScreenState(filters = filters.value),
    )

    fun setOutcomeFilter(filter: LogsOutcomeFilter) = filters.update { it.copy(outcome = filter) }

    fun setProtocolFilter(filter: LogsProtocolFilter) = filters.update { it.copy(protocol = filter) }

    fun setGroupMode(mode: LogsGroupMode) = filters.update {
        it.copy(group = mode, selectedUid = it.selectedUid.takeIf { mode == LogsGroupMode.ByApp })
    }

    fun selectAppUid(uid: Int?) = filters.update { it.copy(selectedUid = uid) }

    fun clearFilters() = filters.update { LogFilters(group = it.group) }

    fun enableFiltering() {
        preferencesRepository.putBoolean(PreferenceKeys.FILTER, true)
        NetGuardPlatform.firewall.reload("logs_enable_filtering", false)
    }

    fun enableLogging() {
        preferencesRepository.putBoolean(PreferenceKeys.LOG, true)
        NetGuardPlatform.firewall.reload("logs", false)
    }

    fun clearLogs() {
        viewModelScope.launch {
            clearFailed.value = false
            try {
                trafficRepository.clearAllLogs()
                clearFilters()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                clearFailed.value = true
            }
        }
    }

    fun dismissClearFailure() {
        clearFailed.value = false
    }

    fun retryLogs() = retryVersion.update { it + 1 }

    private data class Query(val outcome: LogsOutcomeFilter, val protocol: LogsProtocolFilter)

    private data class QueryResult(
        val request: Query?,
        val logs: UiAsyncState<List<LogEntry>> = UiAsyncState(emptyList(), isLoading = true),
    )

    private data class PreferencesFlags(
        val loggingEnabled: Boolean,
        val filteringEnabled: Boolean,
        val loaded: Boolean,
    )
}

// Scope retained rows to one query. Retrying a failed refresh can keep showing
// its last successful data, but a new filter must never display the old results.
@OptIn(ExperimentalCoroutinesApi::class)
internal fun observeLogRows(
    retries: StateFlow<Long>,
    observe: () -> Flow<List<LogEntry>>,
): Flow<UiAsyncState<List<LogEntry>>> = flow {
    var latest = UiAsyncState<List<LogEntry>>(emptyList())
    emitAll(retries.flatMapLatest {
        flow {
            emit(latest.copy(isLoading = true))
            observe().collect { entries ->
                latest = UiAsyncState(entries, hasReceived = true)
                emit(latest)
            }
        }.catch { error ->
            if (error is CancellationException) throw error
            emit(latest.copy(error = error))
        }
    })
}
