package com.bernaferrari.quietguard.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.input.KeyboardType
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.bernaferrari.quietguard.data.BooleanPreference
import com.bernaferrari.quietguard.data.PreferenceKeys
import com.bernaferrari.quietguard.generated.resources.*
import com.bernaferrari.quietguard.ui.screens.vm.SettingsViewModel
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SettingsAdvancedSection(prefs: Preferences, viewModel: SettingsViewModel) {
    fun bool(key: String, default: Boolean) = prefs[booleanPreferencesKey(key)] ?: default
    fun bool(key: BooleanPreference) = bool(key.name, key.default)
    fun str(key: String, default: String) = prefs[stringPreferencesKey(key)] ?: default

    SettingsGroup(title = stringResource(Res.string.settings_group_logging)) {
        item { first, last ->
            SettingToggleRow(
                title = stringResource(Res.string.setting_system),
                checked = bool(PreferenceKeys.MANAGE_SYSTEM),
                isFirst = first,
                isLast = last,
            ) { viewModel.updateFirewallFlag(PreferenceKeys.MANAGE_SYSTEM.name, it) }
        }
        item { first, last ->
            SettingToggleRow(
                title = stringResource(Res.string.setting_log_app),
                checked = bool(PreferenceKeys.LOG, false),
                isFirst = first,
                isLast = last,
            ) { viewModel.updateFirewallFlag(PreferenceKeys.LOG, it) }
        }
        item { first, last ->
            SettingTextRowWithTooltip(
                title = stringResource(Res.string.setting_log_retention_days),
                tooltip = stringResource(Res.string.summary_log_retention_days),
                value = str("log_retention_days", "3"),
                keyboardType = KeyboardType.Number,
                isFirst = first,
                isLast = last,
            ) { input ->
                val numeric = input.filter(Char::isDigit).take(3)
                val normalized =
                    numeric.toIntOrNull()?.coerceIn(0, 365)?.toString() ?: numeric
                viewModel.putString("log_retention_days", normalized)
            }
        }
        item { first, last ->
            SettingToggleRow(
                title = stringResource(Res.string.setting_access),
                checked = bool("notify_access", false),
                isFirst = first,
                isLast = last,
            ) { viewModel.putBoolean("notify_access", it) }
        }
    }

    SettingsGroup(title = stringResource(Res.string.settings_group_filtering)) {
        item { first, last ->
            val proxyEnabled = bool(PreferenceKeys.SOCKS5_ENABLED)
            SettingToggleRow(
                title = stringResource(Res.string.setting_filter),
                subtitle = stringResource(
                    if (proxyEnabled) Res.string.settings_filter_required_by_proxy
                    else Res.string.tooltip_filter,
                ),
                enabled = !proxyEnabled,
                checked = bool(PreferenceKeys.FILTER, false),
                isFirst = first,
                isLast = last,
            ) { viewModel.updateFirewallFlag(PreferenceKeys.FILTER, it) }
        }
        item { first, last ->
            SettingToggleRow(
                title = stringResource(Res.string.setting_filter_udp),
                checked = bool(PreferenceKeys.FILTER_UDP),
                isFirst = first,
                isLast = last,
            ) { viewModel.updateFirewallFlag(PreferenceKeys.FILTER_UDP.name, it) }
        }
        item { first, last ->
            SettingToggleRowWithTooltip(
                title = stringResource(Res.string.setting_lockdown),
                tooltip = stringResource(Res.string.tooltip_lockdown),
                checked = bool(PreferenceKeys.LOCKDOWN, false),
                isFirst = first,
                isLast = last,
            ) { viewModel.updateFirewallFlag(PreferenceKeys.LOCKDOWN, it) }
        }
        item { first, last ->
            SettingTogglePairRow(
                firstTitle = stringResource(Res.string.setting_lockdown_wifi),
                firstChecked = bool(PreferenceKeys.LOCKDOWN_WIFI),
                onFirstCheckedChange = { viewModel.updateFirewallFlag(PreferenceKeys.LOCKDOWN_WIFI.name, it) },
                secondTitle = stringResource(Res.string.setting_lockdown_other),
                secondChecked = bool(PreferenceKeys.LOCKDOWN_OTHER),
                onSecondCheckedChange = {
                    viewModel.updateFirewallFlag(PreferenceKeys.LOCKDOWN_OTHER.name, it)
                },
                isFirst = first,
                isLast = last,
            )
        }
    }

    SettingsGroup(title = stringResource(Res.string.settings_group_protection)) {
        item { first, last ->
            SettingToggleRow(
                title = stringResource(Res.string.setting_track_usage),
                checked = bool("track_usage", false),
                isFirst = first,
                isLast = last,
            ) { viewModel.updateFirewallFlag("track_usage", it) }
        }
    }

    SettingsGroup(title = stringResource(Res.string.settings_group_statistics)) {
        item { first, last ->
            SettingToggleRow(
                title = stringResource(Res.string.setting_stats),
                checked = bool(PreferenceKeys.SHOW_STATS, false),
                isFirst = first,
                isLast = last,
            ) { viewModel.updateStatsFlag(PreferenceKeys.SHOW_STATS, it) }
        }
        item { first, last ->
            SettingToggleRow(
                title = stringResource(Res.string.setting_stats_top),
                checked = bool("show_top", false),
                isFirst = first,
                isLast = last,
            ) { viewModel.updateStatsFlag("show_top", it) }
        }
        item { first, last ->
            SettingTextRow(
                title = stringResource(Res.string.setting_stats_frequency, SettingValuePlaceholder),
                value = str("stats_frequency", "1000"),
                keyboardType = KeyboardType.Number,
                isFirst = first,
                isLast = last,
                onValueChange = {
                    viewModel.putString("stats_frequency", it)
                },
            )
        }
        item { first, last ->
            SettingTextRow(
                title = stringResource(
                    Res.string.setting_stats_samples,
                    SettingValuePlaceholder,
                ),
                value = str("stats_samples", PreferenceKeys.STATS_SAMPLES_DEFAULT),
                keyboardType = KeyboardType.Number,
                isFirst = first,
                isLast = last,
                onValueChange = { viewModel.putString("stats_samples", it) },
            )
        }
    }
}
