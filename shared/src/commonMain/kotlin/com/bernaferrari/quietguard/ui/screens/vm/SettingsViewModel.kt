package com.bernaferrari.quietguard.ui.screens.vm

import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bernaferrari.quietguard.data.PreferencesRepository
import com.bernaferrari.quietguard.platform.registerUpdateCheckListener
import com.bernaferrari.quietguard.platform.NetGuardPlatform
import com.bernaferrari.quietguard.platform.writeSocks5Credentials
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import org.koin.core.annotation.KoinViewModel

@KoinViewModel
class SettingsViewModel(
    private val preferencesRepository: PreferencesRepository,
) : ViewModel() {
    val preferences: StateFlow<Preferences> =
        preferencesRepository.data.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            preferencesRepository.data.value,
        )

    fun putBoolean(key: String, value: Boolean) = preferencesRepository.putBoolean(key, value)

    fun putString(key: String, value: String?) = preferencesRepository.putString(key, value)

    fun putStringSet(key: String, value: Set<String>) = preferencesRepository.putStringSet(key, value)

    fun putInt(key: String, value: Int) = preferencesRepository.putInt(key, value)

    fun saveNetworkConfig(
        values: Map<String, String>,
        socksEnabled: Boolean,
        replaceCredentials: Pair<String, String>?,
        removeCredentials: Boolean,
        onSuccess: () -> Unit,
        onError: () -> Unit,
    ) {
        viewModelScope.launch {
            try {
                when {
                    removeCredentials -> writeSocks5Credentials("", "")
                    replaceCredentials != null ->
                        writeSocks5Credentials(replaceCredentials.first, replaceCredentials.second)
                }
                preferencesRepository.saveNetworkSettings(
                    strings = values,
                    flags = buildMap {
                        put("socks5_enabled", socksEnabled)
                        if (socksEnabled) put("filter", true)
                    },
                )
                NetGuardPlatform.firewall.reload("network settings", false)
                onSuccess()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                onError()
            }
        }
    }

    fun removeString(key: String) = preferencesRepository.removeString(key)

    fun removeBoolean(key: String) = preferencesRepository.removeBoolean(key)

    fun getBoolean(key: String, default: Boolean = false): Boolean =
        preferencesRepository.getBoolean(key, default)

    fun getString(key: String, default: String? = null): String? =
        preferencesRepository.getString(key, default)

    fun getInt(key: String, default: Int = 0): Int =
        preferencesRepository.getInt(key, default)

    fun registerUpdateCheck(onResult: (String?, String?) -> Unit): () -> Unit =
        registerUpdateCheckListener(onResult)
}
