package com.bernaferrari.quietguard.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import kotlinx.coroutines.launch
import com.bernaferrari.quietguard.ui.util.ConfirmDestructiveDialog
import com.bernaferrari.quietguard.platform.rememberPcapExporter
import com.bernaferrari.quietguard.platform.pcapCaptureExists
import com.bernaferrari.quietguard.platform.deletePcapCapture
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.bernaferrari.quietguard.data.PreferenceKeys
import com.bernaferrari.quietguard.generated.resources.*
import com.bernaferrari.quietguard.platform.NetGuardPlatform
import com.bernaferrari.quietguard.platform.PlatformContext
import com.bernaferrari.quietguard.ui.SettingsSection
import com.bernaferrari.quietguard.ui.icons.Icon
import com.bernaferrari.quietguard.ui.icons.MaterialSymbols
import com.bernaferrari.quietguard.ui.screens.vm.SettingsViewModel
import com.bernaferrari.quietguard.ui.theme.spacing
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SettingsBackgroundSection(
    section: SettingsSection?,
    bool: (String, Boolean) -> Boolean,
    str: (String, String) -> String,
    viewModel: SettingsViewModel,
    updateCheckInProgress: Boolean,
    updateCheckStatus: String?,
    updateCheckVersion: String?,
    onCheckForUpdate: () -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val coroutineScope = rememberCoroutineScope()
    var captureExists by remember { mutableStateOf(pcapCaptureExists()) }
    var confirmPcapDelete by remember { mutableStateOf(false) }
    val exportPcap = rememberPcapExporter { captureExists = pcapCaptureExists() }
        // Background Section
        if (section == SettingsSection.Background) {
            SettingsGroup(title = stringResource(Res.string.settings_group_maintenance)) {
                if (NetGuardPlatform.firewall.updateCheckSupported) {
                    item { first, last ->
                        SettingToggleRow(
                            title = stringResource(Res.string.setting_update),
                            checked = bool(PreferenceKeys.UPDATE_CHECK, PreferenceKeys.UPDATE_CHECK_DEFAULT),
                            isFirst = first,
                            isLast = last,
                        ) { viewModel.putBoolean(PreferenceKeys.UPDATE_CHECK, it) }
                    }
                }
            }

            if (NetGuardPlatform.firewall.updateCheckSupported) {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.small)) {
                    FilledTonalButton(
                        onClick = onCheckForUpdate,
                        enabled = !updateCheckInProgress,
                    ) {
                        if (updateCheckInProgress) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                            )
                            Spacer(modifier = Modifier.width(spacing.small))
                            Text(text = stringResource(Res.string.setting_update_checking))
                        } else {
                            Icon(icon = MaterialSymbols.Filled.Refresh, contentDescription = null)
                            Spacer(modifier = Modifier.width(spacing.small))
                            Text(text = stringResource(Res.string.setting_update_now))
                        }
                    }

                    updateCheckStatus?.let { status ->
                        val message =
                            when (status) {
                                "available" ->
                                    if (!updateCheckVersion.isNullOrBlank()) {
                                        stringResource(
                                            Res.string.setting_update_result_available,
                                                updateCheckVersion,
                                        )
                                    } else {
                                        stringResource(
                                            Res.string.setting_update_result_available_unknown,
                                        )
                                    }

                                "upToDate" ->
                                    stringResource(Res.string.setting_update_result_up_to_date)

                                "unavailable" ->
                                    stringResource(Res.string.setting_update_result_unavailable)

                                else -> stringResource(Res.string.setting_update_result_failed)
                            }
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Diagnostics (merged into Background)
            SettingsGroup(title = stringResource(Res.string.setting_section_diagnostics)) {
                item { first, last ->
                    SettingToggleRowWithTooltip(
                        title = stringResource(Res.string.setting_pcap),
                        tooltip = stringResource(Res.string.tooltip_pcap),
                        checked = bool("pcap", false),
                        isFirst = first,
                        isLast = last,
                    ) { viewModel.putBoolean("pcap", it) }
                }
                item { first, last ->
                    SettingTextRow(
                        title = stringResource(Res.string.setting_pcap_record_size, SettingValuePlaceholder),
                        value = str("pcap_record_size", "64"),
                        keyboardType = KeyboardType.Number,
                        isFirst = first,
                        isLast = last,
                        onValueChange = {
                            viewModel.putString("pcap_record_size", it)
                        },
                    )
                }
                item { first, last ->
                    SettingTextRow(
                        title = stringResource(Res.string.setting_pcap_file_size, SettingValuePlaceholder),
                        value = str("pcap_file_size", "2"),
                        keyboardType = KeyboardType.Number,
                        isFirst = first,
                        isLast = last,
                        onValueChange = { viewModel.putString("pcap_file_size", it) },
                    )
                }
                if (!bool("pcap", false) && captureExists) {
                    item { first, last ->
                        Column(
                            modifier = Modifier,
                            verticalArrangement = Arrangement.spacedBy(spacing.small),
                        ) {
                            FilledTonalButton(
                                onClick = { exportPcap?.invoke() },
                                enabled = exportPcap != null,
                            ) {
                                Icon(icon = MaterialSymbols.Filled.Download, contentDescription = null)
                                Spacer(modifier = Modifier.width(spacing.small))
                                Text(text = stringResource(Res.string.setting_pcap_export))
                            }
                            OutlinedButton(onClick = { confirmPcapDelete = true }) {
                                Icon(icon = MaterialSymbols.Filled.Delete, contentDescription = null)
                                Spacer(modifier = Modifier.width(spacing.small))
                                Text(text = stringResource(Res.string.setting_pcap_delete))
                            }
                        }
                    }
                }
            }
        if (confirmPcapDelete) {
            ConfirmDestructiveDialog(
                title = stringResource(Res.string.setting_pcap_delete),
                confirmLabel = stringResource(Res.string.menu_delete),
                icon = MaterialSymbols.Filled.Delete,
                onConfirm = {
                    coroutineScope.launch {
                        if (deletePcapCapture()) captureExists = false
                    }
                },
                onDismiss = { confirmPcapDelete = false },
            )
        }
        }

}
