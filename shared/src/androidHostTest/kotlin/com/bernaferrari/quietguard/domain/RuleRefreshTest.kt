package com.bernaferrari.quietguard.domain

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.viewModelScope
import com.bernaferrari.quietguard.data.TrafficRepository
import com.bernaferrari.quietguard.data.PreferencesRepository
import com.bernaferrari.quietguard.ui.main.MainViewModel
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RuleRefreshTest {
    @Test
    fun externalPreferenceEditRefreshesAnAlreadyLoadedRow() = runTest {
        val file = File.createTempFile("firewall-rules", ".preferences_pb").apply { deleteOnExit() }
        val store = PreferenceDataStoreFactory.create(produceFile = { file })
        val prefs = PreferencesRepository(store)
        val repo = object : RulesRepository {
            override suspend fun loadRules(refresh: Boolean) = listOf(
                FirewallRule(packageName = "app.one", wifi_blocked = prefs.getBoolean("wifi_app.one")),
            )
            override fun persistRule(before: FirewallRule, after: FirewallRule) = error("Unexpected UI edit")
        }
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val model = MainViewModel(prefs, repo, TrafficRepository())
            try {
                model.ensureRulesLoaded()
                runCurrent()
                assertFalse(model.rulesUiState.value.data.single().wifi_blocked)
                prefs.putBoolean("wifi_app.one", true)
                runCurrent()
                assertTrue(model.rulesUiState.value.data.single().wifi_blocked)
            } finally {
                model.viewModelScope.cancel()
            }
        } finally {
            Dispatchers.resetMain()
        }
    }
}
