package com.bernaferrari.quietguard.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import com.bernaferrari.quietguard.data.PreferenceKeys
import com.bernaferrari.quietguard.generated.resources.*
import com.bernaferrari.quietguard.platform.PlatformToast
import com.bernaferrari.quietguard.ui.SettingsSection
import com.bernaferrari.quietguard.ui.icons.MaterialSymbols
import com.bernaferrari.quietguard.ui.screens.vm.SettingsViewModel
import com.bernaferrari.quietguard.ui.theme.spacing
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SettingsNetworkSection(
    section: SettingsSection?,
    bool: (String, Boolean) -> Boolean,
    str: (String, String) -> String,
    viewModel: SettingsViewModel,
    onOpenDns: () -> Unit,
    onOpenForwarding: () -> Unit,
) {
    if (section != SettingsSection.Network) return
    val spacing = MaterialTheme.spacing
    var rcode by remember { mutableStateOf(str("rcode", "3")) }
    var ttl by remember {
        mutableStateOf(str(PreferenceKeys.DNS_TTL, PreferenceKeys.DNS_TTL_DEFAULT_SECONDS.toString()))
    }
    val storedProxy = bool(PreferenceKeys.SOCKS5_ENABLED.name, PreferenceKeys.SOCKS5_ENABLED.default)
    val storedAddress = str(PreferenceKeys.SOCKS5_ADDRESS, "")
    val storedPort = str(PreferenceKeys.SOCKS5_PORT, "0")
    var socksEnabled by remember(storedProxy) { mutableStateOf(storedProxy) }
    var socksAddress by remember(storedAddress) { mutableStateOf(storedAddress) }
    var socksPort by remember(storedPort) { mutableStateOf(storedPort) }
    val changingProxy = storedAddress.isNotBlank() &&
        (storedAddress != socksAddress.trim() || storedPort != socksPort.trim())
    var socksUsername by remember { mutableStateOf("") }
    var socksPassword by remember { mutableStateOf("") }
    var removeCredentials by remember { mutableStateOf(false) }
    var vpn4 by remember { mutableStateOf(str("vpn4", "10.1.10.1")) }
    var vpn6 by remember { mutableStateOf(str("vpn6", "fd00:1:fd00:1:fd00:1:fd00:1")) }
    var dns1 by remember { mutableStateOf(str("dns", "")) }
    var dns2 by remember { mutableStateOf(str("dns2", "")) }
    var saving by remember { mutableStateOf(false) }
    val saveFailure = stringResource(Res.string.settings_network_save_failed)

    val saved = stringResource(Res.string.settings_network_saved)

    val validationError = networkValidationError(
        rcode = rcode,
        ttl = ttl,
        socksEnabled = socksEnabled,
        socksAddress = socksAddress,
        socksPort = socksPort,
        socksUsername = socksUsername,
        socksPassword = socksPassword,
        vpn4 = vpn4,
        vpn6 = vpn6,
        dns1 = dns1,
        dns2 = dns2,
    )

    Column(verticalArrangement = Arrangement.spacedBy(spacing.medium)) {
        SettingsGroup(title = stringResource(Res.string.setting_section_dns)) {
            item { first, last ->
                SettingTextRowWithTooltip(
                    title = stringResource(Res.string.setting_rcode, SettingValuePlaceholder),
                    tooltip = stringResource(Res.string.tooltip_rcode),
                    value = rcode,
                    keyboardType = KeyboardType.Number,
                    isFirst = first,
                    isLast = last,
                ) { rcode = it }
            }
            item { first, last ->
                SettingTextRowWithTooltip(
                    title = stringResource(Res.string.setting_ttl, SettingValuePlaceholder),
                    tooltip = stringResource(Res.string.tooltip_ttl),
                    value = ttl,
                    keyboardType = KeyboardType.Number,
                    isFirst = first,
                    isLast = last,
                ) { ttl = it }
            }
            item { first, last ->
                SettingsDestinationRow(
                    title = stringResource(Res.string.setting_show_resolved),
                    subtitle = stringResource(Res.string.ui_dns_hint),
                    icon = MaterialSymbols.Filled.Dns,
                    isFirst = first,
                    isLast = last,
                    onClick = onOpenDns,
                )
            }
        }
    }

    SettingsGroup(title = stringResource(Res.string.setting_section_proxy)) {
        item { first, last ->
            SettingToggleRow(
                title = stringResource(Res.string.setting_socks5_enabled),
                checked = socksEnabled,
                subtitle = stringResource(Res.string.settings_proxy_behavior),
                isFirst = first,
                isLast = last,
            ) { socksEnabled = it }
        }
        item { first, last ->
            SettingTextRow(
                title = stringResource(Res.string.setting_socks5_addr, SettingValuePlaceholder),
                value = socksAddress,
                isFirst = first,
                isLast = last,
                onValueChange = { socksAddress = it },
            )
        }
        item { first, last ->
            SettingTextRow(
                title = stringResource(Res.string.setting_socks5_port, SettingValuePlaceholder),
                value = socksPort,
                keyboardType = KeyboardType.Number,
                isFirst = first,
                isLast = last,
                onValueChange = { socksPort = it },
            )
        }
        item { first, last ->
            SettingTextRow(
                title = stringResource(Res.string.setting_socks5_username, SettingValuePlaceholder),
                value = socksUsername,
                isFirst = first,
                isLast = last,
                onValueChange = {
                    socksUsername = it
                    if (it.isNotEmpty()) removeCredentials = false
                },
            )
        }
        item { first, last ->
            SettingTextRow(
                title = stringResource(Res.string.setting_socks5_password, SettingValuePlaceholder),
                value = socksPassword,
                keyboardType = KeyboardType.Password,
                isFirst = first,
                isLast = last,
                onValueChange = {
                    socksPassword = it
                    if (it.isNotEmpty()) removeCredentials = false
                },
            )
        }
        item { first, last ->
            SettingToggleRow(
                title = stringResource(Res.string.setting_socks5_remove_auth),
                checked = removeCredentials,
                subtitle = if (changingProxy) stringResource(Res.string.settings_proxy_changed) else null,
                isFirst = first,
                isLast = last,
            ) {
                removeCredentials = it
                if (it) {
                    socksUsername = ""
                    socksPassword = ""
                }
            }
        }
    }

    SettingsGroup(title = stringResource(Res.string.setting_section_vpn)) {
        item { first, last ->
            SettingTextRow(
                title = stringResource(Res.string.setting_vpn4, SettingValuePlaceholder),
                value = vpn4,
                isFirst = first,
                isLast = last,
                onValueChange = { vpn4 = it },
            )
        }
        item { first, last ->
            SettingTextRow(
                title = stringResource(Res.string.setting_vpn6, SettingValuePlaceholder),
                value = vpn6,
                isFirst = first,
                isLast = last,
                onValueChange = { vpn6 = it },
            )
        }
        item { first, last ->
            SettingTextRow(
                title = stringResource(Res.string.setting_dns, SettingValuePlaceholder),
                value = dns1,
                isFirst = first,
                isLast = last,
                onValueChange = { dns1 = it },
            )
        }
        item { first, last ->
            SettingTextRow(
                title = stringResource(Res.string.setting_dns2, SettingValuePlaceholder),
                value = dns2,
                isFirst = first,
                isLast = last,
                onValueChange = { dns2 = it },
            )
        }
        item { _, _ ->
            Column(verticalArrangement = Arrangement.spacedBy(spacing.small)) {
                if (validationError != null) {
                    Text(
                        text = stringResource(validationError),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                FilledTonalButton(
                    enabled = validationError == null && !saving,
                    onClick = {
                        saving = true
                        viewModel.saveNetworkConfig(
                            values = mapOf(
                                "rcode" to rcode,
                                PreferenceKeys.DNS_TTL to ttl,
                                PreferenceKeys.SOCKS5_ADDRESS to socksAddress,
                                PreferenceKeys.SOCKS5_PORT to socksPort,
                                "vpn4" to vpn4,
                                "vpn6" to vpn6,
                                "dns" to dns1,
                                "dns2" to dns2,
                            ),
                            socksEnabled = socksEnabled,
                            replaceCredentials =
                                if (!removeCredentials && socksUsername.isNotEmpty() && socksPassword.isNotEmpty()) {
                                    socksUsername to socksPassword
                                } else {
                                    null
                                },
                            removeCredentials = removeCredentials,
                            onSuccess = {
                                saving = false
                                PlatformToast.show(saved)
                                socksPassword = ""
                                socksUsername = ""
                                removeCredentials = false
                            },
                            onError = {
                                saving = false
                                PlatformToast.show(saveFailure)
                            },
                        )
                    },
                ) {
                    Text(stringResource(Res.string.menu_save))
                }
            }
        }
    }

    SettingsGroup {
        item { first, last ->
            SettingsDestinationRow(
                title = stringResource(Res.string.ui_forwarding_title),
                subtitle = stringResource(Res.string.ui_forwarding_hint),
                icon = MaterialSymbols.AutoMirrored.Filled.Forward,
                isFirst = first,
                isLast = last,
                onClick = onOpenForwarding,
            )
        }
    }
}

private fun networkValidationError(
    rcode: String,
    ttl: String,
    socksEnabled: Boolean,
    socksAddress: String,
    socksPort: String,
    socksUsername: String,
    socksPassword: String,
    vpn4: String,
    vpn6: String,
    dns1: String,
    dns2: String,
): StringResource? {
    if ((rcode.toIntOrNull() ?: -1) !in 0..15) return Res.string.settings_invalid_rcode
    val ttlValue = ttl.toLongOrNull() ?: -1L
    if (ttlValue < 0 || ttlValue > Int.MAX_VALUE) return Res.string.settings_invalid_ttl
    if (!isUsableUnicast(vpn4, 4) || !isUsableUnicast(vpn6, 6)) return Res.string.settings_invalid_vpn
    if (!isOptionalUsableDns(dns1) || !isOptionalUsableDns(dns2)) return Res.string.settings_invalid_dns
    if (socksEnabled) {
        if (!isLiteralAddress(socksAddress.trim())) return Res.string.settings_invalid_proxy_address
        if ((socksPort.toIntOrNull() ?: 0) !in 1..65535) return Res.string.settings_invalid_proxy_port
    }
    if (socksUsername.isEmpty() != socksPassword.isEmpty()) return Res.string.settings_invalid_proxy_credentials
    if (socksUsername.encodeToByteArray().size > 255 || socksPassword.encodeToByteArray().size > 255) {
        return Res.string.settings_invalid_proxy_credentials
    }
    return null
}

private fun isOptionalUsableDns(value: String): Boolean =
    value.isBlank() || isUsableUnicast(value, null)

private fun isUsableUnicast(value: String, family: Int?): Boolean {
    if (!isValidNumericIp(value)) return false
    val v4 = parseIpv4(value)
    if (v4 != null) {
        if (family == 6) return false
        val first = v4[0]
        return first != 0 && first != 127 && first < 224
    }
    if (family == 4) return false
    val groups = expandIpv6(value) ?: return false
    val first = groups.first()
    return groups.any { it != 0 } && !groups.contentEquals(intArrayOf(0, 0, 0, 0, 0, 0, 0, 1)) &&
        first < 0xff00
}

private fun isValidNumericIp(value: String): Boolean =
    parseIpv4(value) != null || expandIpv6(value) != null

private fun parseIpv4(value: String): IntArray? {
    val parts = value.trim().split('.')
    if (parts.size != 4) return null
    val parsed = parts.map { part ->
        if (part.isEmpty() || part.length > 3 || !part.all(Char::isDigit)) return null
        val number = part.toIntOrNull() ?: return null
        if (number > 255 || (part.length > 1 && part.startsWith("0"))) return null
        number
    }
    return parsed.toIntArray()
}

private fun expandIpv6(value: String): IntArray? {
    val input = value.trim()
    if (input.isEmpty() || input.count { it == ':' } < 2 || input.contains(":::")) return null
    val sides = input.split("::", limit = 2)
    if (sides.size > 2) return null
    fun parseSide(side: String): List<Int>? {
        if (side.isEmpty()) return emptyList()
        return side.split(':').map { group ->
            if (group.isEmpty() || group.length > 4 || !group.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) {
                return null
            }
            group.toInt(16)
        }
    }
    return if (sides.size == 2) {
        val left = parseSide(sides[0]) ?: return null
        val right = parseSide(sides[1]) ?: return null
        val zeros = 8 - left.size - right.size
        if (zeros <= 0) return null
        (left + IntArray(zeros).toList() + right).toIntArray()
    } else {
        val groups = parseSide(input) ?: return null
        if (groups.size != 8) return null
        groups.toIntArray()
    }
}
