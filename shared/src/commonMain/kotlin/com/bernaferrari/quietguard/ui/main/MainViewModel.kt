package com.bernaferrari.quietguard.ui.main

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bernaferrari.quietguard.data.PreferenceKeys
import com.bernaferrari.quietguard.data.PreferencesRepository
import com.bernaferrari.quietguard.data.TrafficRepository
import com.bernaferrari.quietguard.domain.FirewallRule
import com.bernaferrari.quietguard.domain.RulesRepository
import com.bernaferrari.quietguard.platform.PlatformContext
import com.bernaferrari.quietguard.platform.ProtectionState
import com.bernaferrari.quietguard.platform.ProtectionStateReporter
import com.bernaferrari.quietguard.ui.util.UiAsyncState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.koin.core.annotation.KoinViewModel

internal fun resolveProtectionState(
    requested: Boolean,
    reported: ProtectionState,
    demoMode: Boolean,
): ProtectionState =
    if (demoMode) {
        if (requested) ProtectionState.Active else ProtectionState.Off
    } else {
        reported
    }

data class FirewallUiState(
    val requested: Boolean,
    val protection: ProtectionState,
) {
    val activelyProtected: Boolean
        get() = protection == ProtectionState.Active
}

@KoinViewModel
class MainViewModel(
    private val preferencesRepository: PreferencesRepository,
    private val rulesRepository: RulesRepository,
    trafficRepository: TrafficRepository,
) : ViewModel() {
    private var pendingRefreshJob: Job? = null
    private var loadJob: Job? = null

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val blockedToday: StateFlow<Long?> = preferencesRepository.data
        .map { it[booleanPreferencesKey(PreferenceKeys.LOG)] == true || PlatformContext.isDemoMode() }
        .distinctUntilChanged()
        .flatMapLatest { logging ->
            if (logging) trafficRepository.blockedToday() else flowOf(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(0, 0), null)

    val firewallState: StateFlow<UiAsyncState<FirewallUiState>> =
        combine(
                preferencesRepository.enabledFlow,
                preferencesRepository.isLoaded,
                ProtectionStateReporter.state,
            ) { enabled, loaded, protection ->
                UiAsyncState(
                    data =
                        FirewallUiState(
                            requested = enabled,
                            protection =
                                resolveProtectionState(
                                    requested = enabled,
                                    reported = protection,
                                    demoMode = PlatformContext.isDemoMode(),
                                ),
                        ),
                    isLoading = !loaded,
                    hasReceived = loaded,
                )
            }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                UiAsyncState(
                    data = FirewallUiState(requested = false, protection = ProtectionState.Off),
                    isLoading = true,
                ),
            )
    private val _rulesUiState = MutableStateFlow(UiAsyncState<List<FirewallRule>>(emptyList()))
    val rulesUiState: StateFlow<UiAsyncState<List<FirewallRule>>> = _rulesUiState.asStateFlow()

    init {
        viewModelScope.launch {
            preferencesRepository.changes.collect { keys ->
                pendingRefreshJob?.cancel()
                if (keys.any(PreferenceKeys::isPerAppRuleKey)) {
                    loadRules(refreshFromSystem = false)
                    return@collect
                }
                pendingRefreshJob = launch {
                    delay(300L)
                    loadRules(refreshFromSystem = false)
                }
            }
        }
    }

    fun setEnabled(enabled: Boolean) {
        preferencesRepository.putBoolean(PreferenceKeys.ENABLED, enabled)
    }

    fun ensureRulesLoaded() {
        val state = _rulesUiState.value
        if (state.hasReceived || state.isLoading) {
            return
        }
        loadRules(refreshFromSystem = false)
    }

    fun refreshRules() {
        loadRules(refreshFromSystem = true)
    }

    private fun loadRules(refreshFromSystem: Boolean) {
        loadJob?.cancel()
        _rulesUiState.update { it.copy(isLoading = true, error = null) }
        loadJob = viewModelScope.launch {
            try {
                val loaded =
                    rulesRepository.loadRules(refresh = refreshFromSystem).sortedBy {
                        (it.name ?: it.packageName.orEmpty()).lowercase()
                    }
                _rulesUiState.value =
                    UiAsyncState(
                        data = loaded,
                        isLoading = false,
                        hasReceived = true,
                    )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                _rulesUiState.update {
                    it.copy(isLoading = false, error = error)
                }
            }
        }
    }

    fun updateRule(
        packageName: String,
        transform: (FirewallRule) -> FirewallRule,
    ) {
        val rules = _rulesUiState.value.data.toMutableList()
        val index = rules.indexOfFirst { it.packageName == packageName }
        if (index < 0) {
            return
        }

        val previousRule = rules[index]
        val updatedRule = transform(previousRule)
        rules[index] = updatedRule
        rulesRepository.persistRule(previousRule, updatedRule)
        _rulesUiState.update { state -> state.copy(data = rules.toList()) }
    }

    override fun onCleared() {
        pendingRefreshJob?.cancel()
        super.onCleared()
    }
}
