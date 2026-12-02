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
import com.bernaferrari.quietguard.generated.resources.*
import com.bernaferrari.quietguard.platform.PlatformToast
import com.bernaferrari.quietguard.ui.SettingsSection
import com.bernaferrari.quietguard.ui.icons.MaterialSymbols
import com.bernaferrari.quietguard.ui.screens.vm.SettingsViewModel
import com.bernaferrari.quietguard.ui.theme.spacing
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
    val spacing = MaterialTheme.spacing
    var rcode by remember { mutableStateOf(str("rcode", "3")) }
    var ttl by remember { mutableStateOf(str("ttl", "259200")) }
    var socksEnabled by remember { mutableStateOf(bool("socks5_enabled", false)) }
    var socksAddress by remember { mutableStateOf(str("socks5_addr", "")) }
    var socksPort by remember { mutableStateOf(str("socks5_port", "0")) }
    var socksUsername by remember { mutableStateOf("") }
    var socksPassword by remember { mutableStateOf("") }
    var removeCredentials by remember { mutableStateOf(false) }
    var vpn4 by remember { mutableStateOf(str("vpn4", "10.1.10.1")) }
    var vpn6 by remember { mutableStateOf(str("vpn6", "fd00:1:fd00:1:fd00:1:fd00:1")) }
    var dns1 by remember { mutableStateOf(str("dns", "")) }
    var dns2 by remember { mutableStateOf(str("dns2", "")) }
    var saving by remember { mutableStateOf(false) }
    val invalidMessage = stringResource(Res.string.msg_invalid)

    if (section == SettingsSection.Network) {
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
                            text = stringResource(Res.string.msg_invalid),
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
                                    "ttl" to ttl,
                                    "socks5_addr" to socksAddress,
                                    "socks5_port" to socksPort,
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
                                    socksPassword = ""
                                    socksUsername = ""
                                    removeCredentials = false
                                },
                                onError = {
                                    saving = false
                                    PlatformToast.show(invalidMessage)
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
): String? {
    if ((rcode.toIntOrNull() ?: -1) !in 0..15) return "rcode"
    val ttlValue = ttl.toLongOrNull() ?: -1L
    if (ttlValue < 0 || ttlValue > Int.MAX_VALUE) return "ttl"
    if (!isUsableUnicast(vpn4, 4) || !isUsableUnicast(vpn6, 6)) return "vpn"
    if (!isOptionalUsableDns(dns1) || !isOptionalUsableDns(dns2)) return "dns"
    if (socksEnabled) {
        if (!isValidNumericIp(socksAddress)) return "socks address"
        if ((socksPort.toIntOrNull() ?: 0) !in 1..65535) return "socks port"
    }
    if (socksUsername.isEmpty() != socksPassword.isEmpty()) return "credentials"
    if (socksUsername.encodeToByteArray().size > 255 || socksPassword.encodeToByteArray().size > 255) {
        return "credentials length"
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
