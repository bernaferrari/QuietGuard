package com.bernaferrari.quietguard.ui.screens.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bernaferrari.quietguard.data.PreferenceKeys
import com.bernaferrari.quietguard.data.PreferencesRepository
import com.bernaferrari.quietguard.platform.NetGuardPlatform
import com.bernaferrari.quietguard.platform.encryptSocks5Credentials
import com.bernaferrari.quietguard.platform.registerUpdateCheckListener
import com.bernaferrari.quietguard.platform.removeLegacySocks5Credentials
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.annotation.KoinViewModel

data class UpdateCheckState(
    val inProgress: Boolean = false,
    val status: String? = null,
    val version: String? = null,
)

@KoinViewModel
class SettingsViewModel(
    private val preferencesRepository: PreferencesRepository,
) : ViewModel() {
    val preferences = preferencesRepository.data
    val hostsDownloadSupported get() = NetGuardPlatform.hosts.hostsDownloadSupported
    val updateCheckSupported get() = NetGuardPlatform.firewall.updateCheckSupported

    private val update = MutableStateFlow(UpdateCheckState())
    val updateCheck = update.asStateFlow()
    private var unregisterUpdateCheck: (() -> Unit)? = null

    fun checkForUpdate() {
        if (!updateCheckSupported || update.value.inProgress) return
        if (unregisterUpdateCheck == null) {
            unregisterUpdateCheck = registerUpdateCheckListener { status, version ->
                update.value = UpdateCheckState(status = status ?: "failed", version = version)
            }
        }
        update.value = UpdateCheckState(inProgress = true)
        NetGuardPlatform.firewall.checkForUpdateNow("settings")
    }

    override fun onCleared() {
        unregisterUpdateCheck?.invoke()
    }

    fun downloadHosts() = NetGuardPlatform.hosts.startHostsDownload()

    fun updateFirewallFlag(key: String, value: Boolean) {
        if (key == PreferenceKeys.MANAGE_SYSTEM.name) {
            preferencesRepository.putBooleans(mapOf(key to value, "show_system" to value))
        } else {
            preferencesRepository.putBoolean(key, value)
        }
        NetGuardPlatform.firewall.reload("settings")
        if (key == PreferenceKeys.LOCKDOWN) NetGuardPlatform.widgets.updateLockdown()
    }

    fun updateStatsFlag(key: String, value: Boolean) {
        preferencesRepository.putBoolean(key, value)
        NetGuardPlatform.firewall.reloadStats("settings")
    }

    fun updateAppearance(mode: String) {
        preferencesRepository.setAppearance(mode)
        NetGuardPlatform.widgets.updateAll()
    }

    fun putBoolean(key: String, value: Boolean) = preferencesRepository.putBoolean(key, value)

    fun putString(key: String, value: String?) {
        preferencesRepository.putString(key, value)
        if (key == PreferenceKeys.THEME || key == "color_style") NetGuardPlatform.widgets.updateAll()
    }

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
                val encrypted = when {
                    removeCredentials -> ""
                    replaceCredentials != null ->
                        encryptSocks5Credentials(replaceCredentials.first, replaceCredentials.second)
                    else -> null
                }
                // Once queued, the write survives navigation. Apply its result to the
                // service even when the settings screen closes during the disk write.
                withContext(NonCancellable) {
                    preferencesRepository.saveNetworkSettings(
                        strings = values,
                        flags = mapOf(PreferenceKeys.SOCKS5_ENABLED.name to socksEnabled),
                        encryptedCredentials = encrypted,
                    )
                    NetGuardPlatform.firewall.reload("network settings")
                    if (preferencesRepository.getString(PreferenceKeys.SOCKS5_CREDENTIALS) != null) {
                        removeLegacySocks5Credentials()
                    }
                }
                onSuccess()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                onError()
            }
        }
    }
}
