package com.bernaferrari.quietguard.ui.screens

import com.bernaferrari.quietguard.data.BooleanPreference
import com.bernaferrari.quietguard.data.PreferenceKeys
import com.bernaferrari.quietguard.ui.icons.MaterialSymbols

import org.jetbrains.compose.resources.stringResource
import com.bernaferrari.quietguard.generated.resources.Res
import com.bernaferrari.quietguard.generated.resources.action_back
import com.bernaferrari.quietguard.generated.resources.menu_about
import com.bernaferrari.quietguard.generated.resources.menu_ok
import com.bernaferrari.quietguard.generated.resources.setting_auto
import com.bernaferrari.quietguard.generated.resources.setting_delay
import com.bernaferrari.quietguard.generated.resources.settings_group_mobile
import com.bernaferrari.quietguard.generated.resources.settings_group_screen
import com.bernaferrari.quietguard.generated.resources.settings_group_local_network
import com.bernaferrari.quietguard.generated.resources.settings_group_automation
import com.bernaferrari.quietguard.generated.resources.settings_group_metered
import com.bernaferrari.quietguard.generated.resources.setting_appearance_auto
import com.bernaferrari.quietguard.generated.resources.setting_appearance_dark
import com.bernaferrari.quietguard.generated.resources.setting_appearance_light
import com.bernaferrari.quietguard.generated.resources.setting_call
import com.bernaferrari.quietguard.generated.resources.setting_eu_roaming
import com.bernaferrari.quietguard.generated.resources.setting_hosts
import com.bernaferrari.quietguard.generated.resources.setting_hosts_append
import com.bernaferrari.quietguard.generated.resources.hosts_import_action
import com.bernaferrari.quietguard.generated.resources.hosts_import_done
import com.bernaferrari.quietguard.generated.resources.hosts_import_failed
import com.bernaferrari.quietguard.platform.rememberHostsFileImporter
import com.bernaferrari.quietguard.platform.rememberPhonePermissionRequester
import com.bernaferrari.quietguard.generated.resources.setting_hosts_download
import com.bernaferrari.quietguard.generated.resources.setting_hosts_url
import com.bernaferrari.quietguard.generated.resources.setting_ip6
import com.bernaferrari.quietguard.generated.resources.setting_lan
import com.bernaferrari.quietguard.generated.resources.setting_metered
import com.bernaferrari.quietguard.generated.resources.setting_metered_2g
import com.bernaferrari.quietguard.generated.resources.setting_metered_3g
import com.bernaferrari.quietguard.generated.resources.setting_metered_4g
import com.bernaferrari.quietguard.generated.resources.setting_national_roaming
import com.bernaferrari.quietguard.generated.resources.setting_screen_on
import com.bernaferrari.quietguard.generated.resources.setting_screen_other
import com.bernaferrari.quietguard.generated.resources.setting_screen_wifi
import com.bernaferrari.quietguard.generated.resources.setting_section_advanced
import com.bernaferrari.quietguard.generated.resources.setting_section_appearance
import com.bernaferrari.quietguard.generated.resources.setting_section_background
import com.bernaferrari.quietguard.generated.resources.setting_section_firewall
import com.bernaferrari.quietguard.generated.resources.setting_section_hosts
import com.bernaferrari.quietguard.generated.resources.setting_section_network
import com.bernaferrari.quietguard.generated.resources.setting_subnet
import com.bernaferrari.quietguard.generated.resources.setting_tethering
import com.bernaferrari.quietguard.generated.resources.setting_use_hosts
import com.bernaferrari.quietguard.generated.resources.setting_whitelist_roaming
import com.bernaferrari.quietguard.generated.resources.summary_block_domains
import com.bernaferrari.quietguard.generated.resources.ui_settings_title
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.bernaferrari.quietguard.ui.screens.vm.SettingsViewModel
import com.bernaferrari.quietguard.ui.SettingsSection
import org.koin.compose.viewmodel.koinViewModel
import com.bernaferrari.quietguard.ui.components.groupItemShape
import com.bernaferrari.quietguard.ui.components.ColorStylePicker
import com.bernaferrari.quietguard.ui.theme.ColorStyle
import com.bernaferrari.quietguard.ui.theme.themeSeedColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.layout.heightIn
import com.bernaferrari.quietguard.ui.theme.DynamicThemeSwatchColor
import com.bernaferrari.quietguard.ui.theme.THEME_INITIAL
import com.bernaferrari.quietguard.ui.theme.platformDynamicColorScheme
import com.bernaferrari.quietguard.ui.theme.resolveThemeName
import com.bernaferrari.quietguard.ui.theme.spacing
import com.bernaferrari.quietguard.ui.theme.themeSwatchOptions

import com.bernaferrari.quietguard.ui.icons.Icon

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsScreen(
    section: SettingsSection? = null,
    onBack: () -> Unit = {},
    onOpenSection: (SettingsSection) -> Unit = {},
    onOpenDns: () -> Unit,
    onOpenForwarding: () -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val viewModel: SettingsViewModel = koinViewModel()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val scrollState = rememberScrollState()
    val uriHandler = LocalUriHandler.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    fun bool(key: String, default: Boolean) = prefs[booleanPreferencesKey(key)] ?: default
    fun bool(key: BooleanPreference) = bool(key.name, key.default)
    fun str(key: String, default: String) = prefs[stringPreferencesKey(key)] ?: default
    val requestPhonePermission = rememberPhonePermissionRequester { granted ->
        if (granted) {
            viewModel.updateFirewallFlag("disable_on_call", true)
        }
    }
    var hostImportResult by remember { mutableStateOf<Boolean?>(null) }
    val importHostsFile = rememberHostsFileImporter { hostImportResult = it }
    val appearanceMode =
        when (str("appearance", "")) {
            "light", "dark", "auto" -> str("appearance", "auto")
            else ->
                if (prefs.asMap().containsKey(booleanPreferencesKey("dark_theme"))) {
                    if (bool("dark_theme", false)) "dark" else "light"
                } else {
                    "auto"
                }
        }

    val screenTitle =
        when (section) {
            null -> stringResource(Res.string.ui_settings_title)
            SettingsSection.Firewall -> stringResource(Res.string.setting_section_firewall)
            SettingsSection.Advanced -> stringResource(Res.string.setting_section_advanced)
            SettingsSection.Hosts -> stringResource(Res.string.setting_section_hosts)
            SettingsSection.Network -> stringResource(Res.string.setting_section_network)
            SettingsSection.Background -> stringResource(Res.string.setting_section_background)
            SettingsSection.About -> stringResource(Res.string.menu_about)
        }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            if (section == null) {
                LargeFlexibleTopAppBar(
                    title = {
                        Text(
                            text = screenTitle,
                            fontWeight = FontWeight.Bold,
                        )
                    },
                    scrollBehavior = scrollBehavior,
                )
            } else {
                MediumFlexibleTopAppBar(
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                icon = MaterialSymbols.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(Res.string.action_back),
                            )
                        }
                    },
                    title = {
                        Text(
                            text = screenTitle,
                            fontWeight = FontWeight.Bold,
                        )
                    },
                    scrollBehavior = scrollBehavior,
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.surface,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(scrollState)
                .padding(horizontal = spacing.large, vertical = spacing.default),
            verticalArrangement = Arrangement.spacedBy(spacing.extraLarge),
        ) {

            if (section == null) {
                val currentTheme = resolveThemeName(str("theme", THEME_INITIAL))
                val themeChoices = themeSwatchOptions()
                val dynamicSwatchColor =
                    platformDynamicColorScheme(isDark = false)?.primary ?: DynamicThemeSwatchColor

                QuickFirewallControls(
                    wifiAllowed = !bool(PreferenceKeys.WHITELIST_WIFI),
                    mobileAllowed = !bool(PreferenceKeys.WHITELIST_OTHER),
                    onToggleWifi = {
                        viewModel.updateFirewallFlag(
                            PreferenceKeys.WHITELIST_WIFI.name,
                            !bool(PreferenceKeys.WHITELIST_WIFI),
                        )
                    },
                    onToggleMobile = {
                        viewModel.updateFirewallFlag(
                            PreferenceKeys.WHITELIST_OTHER.name,
                            !bool(PreferenceKeys.WHITELIST_OTHER),
                        )
                    },
                )

                SettingsDirectory(onOpenSection = onOpenSection)

                SettingsGroup(title = stringResource(Res.string.setting_section_appearance)) {
                    item { first, last ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = groupItemShape(first, last),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            val modeOptions = listOf(
                                Triple(
                                    "light",
                                    stringResource(Res.string.setting_appearance_light),
                                    MaterialSymbols.Outlined.LightMode,
                                ),
                                Triple(
                                    "dark",
                                    stringResource(Res.string.setting_appearance_dark),
                                    MaterialSymbols.Outlined.DarkMode,
                                ),
                                Triple(
                                    "auto",
                                    stringResource(Res.string.setting_appearance_auto),
                                    MaterialSymbols.Outlined.BrightnessAuto,
                                ),
                            )
                            val selectedIndex =
                                modeOptions.indexOfFirst { it.first == appearanceMode }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(spacing.default),
                                horizontalArrangement = Arrangement.spacedBy(
                                    ButtonGroupDefaults.ConnectedSpaceBetween,
                                ),
                            ) {
                                modeOptions.forEachIndexed { index, (mode, label, icon) ->
                                    val selected = index == selectedIndex
                                    ToggleButton(
                                        checked = selected,
                                        onCheckedChange = { isChecked ->
                                            if (isChecked) viewModel.updateAppearance(mode)
                                        },
                                        shapes = when (index) {
                                            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                            modeOptions.lastIndex ->
                                                ButtonGroupDefaults.connectedTrailingButtonShapes()

                                            else ->
                                                ButtonGroupDefaults.connectedMiddleButtonShapes()
                                        },
                                        // The family standard: the chosen mode solid in primary with a check,
                                        // the others raised off the card.
                                        colors = ToggleButtonDefaults.colors(
                                            checkedContainerColor = MaterialTheme.colorScheme.primary,
                                            checkedContentColor = MaterialTheme.colorScheme.onPrimary,
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            // 48dp, like the style row below and the touch target guideline.
                                            .heightIn(min = 48.dp)
                                            .semantics { role = Role.RadioButton },
                                    ) {
                                        Icon(
                                            icon =
                                                if (selected) MaterialSymbols.Filled.Check else icon,
                                            contentDescription = null,
                                            modifier = Modifier.size(ToggleButtonDefaults.IconSize),
                                        )
                                        Spacer(
                                            modifier =
                                                Modifier.size(ToggleButtonDefaults.IconSpacing),
                                        )
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    item { first, last ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = groupItemShape(first, last),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            FlowRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(spacing.default),
                                horizontalArrangement = Arrangement.spacedBy(
                                    0.dp,
                                    Alignment.CenterHorizontally,
                                ),
                                verticalArrangement = Arrangement.spacedBy(0.dp),
                            ) {
                                themeChoices.forEach { option ->
                                    val theme = option.id
                                    ThemeSwatch(
                                        theme = theme,
                                        seedColor = option.seedColor,
                                        isSelected = currentTheme == theme,
                                        isEnabled = true,
                                        dynamicColor = dynamicSwatchColor,
                                        onClick = {
                                            viewModel.putString("theme", theme)
                                        },
                                    )
                                }
                            }
                        }
                    }
                    // The style of the chosen color, as wordless gradient segments under the swatches. Only for
                    // the app's own colors: wallpaper colors come as Android gives them.
                    if (currentTheme != "dynamic") item { first, last ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = groupItemShape(first, last),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            ColorStylePicker(
                                selected = ColorStyle.from(str("color_style", "")),
                                seedColor = if (currentTheme == "dynamic") dynamicSwatchColor else themeSeedColor(currentTheme),
                                dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f,
                                onSelect = {
                                    viewModel.putString("color_style", it.id)
                                },
                                modifier = Modifier.fillMaxWidth().padding(spacing.default),
                            )
                        }
                    }
                }
            }

            // Firewall Section
            if (section == SettingsSection.Firewall) {
                SettingsGroup(title = stringResource(Res.string.settings_group_mobile)) {
                    item { first, last ->
                        SettingToggleRow(
                            title = stringResource(Res.string.setting_whitelist_roaming),
                            checked = bool("whitelist_roaming", true),
                            isFirst = first,
                            isLast = last,
                        ) { viewModel.updateFirewallFlag("whitelist_roaming", it) }
                    }
                }

                SettingsGroup(title = stringResource(Res.string.settings_group_screen)) {
                    item { first, last ->
                        SettingToggleRow(
                            title = stringResource(Res.string.setting_screen_on),
                            checked = bool(PreferenceKeys.SCREEN_ON),
                            isFirst = first,
                            isLast = last,
                        ) { viewModel.updateFirewallFlag(PreferenceKeys.SCREEN_ON.name, it) }
                    }
                    item { first, last ->
                        SettingTogglePairRow(
                            firstTitle = stringResource(Res.string.setting_screen_wifi),
                            firstChecked = bool("screen_wifi", false),
                            onFirstCheckedChange = { viewModel.updateFirewallFlag("screen_wifi", it) },
                            secondTitle = stringResource(Res.string.setting_screen_other),
                            secondChecked = bool("screen_other", false),
                            onSecondCheckedChange = { viewModel.updateFirewallFlag("screen_other", it) },
                            isFirst = first,
                            isLast = last,
                        )
                    }
                    item { first, last ->
                        SettingTextRow(
                            title = stringResource(Res.string.setting_delay, SettingValuePlaceholder),
                            value = str("screen_delay", "0"),
                            keyboardType = KeyboardType.Number,
                            isFirst = first,
                            isLast = last,
                            onValueChange = { viewModel.putString("screen_delay", it) },
                        )
                    }
                }

                SettingsGroup(title = stringResource(Res.string.settings_group_local_network)) {
                    item { first, last ->
                        SettingToggleRow(
                            title = stringResource(Res.string.setting_subnet),
                            checked = bool("subnet", false),
                            isFirst = first,
                            isLast = last,
                        ) { viewModel.updateFirewallFlag("subnet", it) }
                    }
                    item { first, last ->
                        SettingToggleRow(
                            title = stringResource(Res.string.setting_tethering),
                            checked = bool("tethering", false),
                            isFirst = first,
                            isLast = last,
                        ) { viewModel.updateFirewallFlag("tethering", it) }
                    }
                    item { first, last ->
                        SettingToggleRow(
                            title = stringResource(Res.string.setting_lan),
                            checked = bool("lan", false),
                            isFirst = first,
                            isLast = last,
                        ) { viewModel.updateFirewallFlag("lan", it) }
                    }
                    item { first, last ->
                        SettingToggleRow(
                            title = stringResource(Res.string.setting_ip6),
                            checked = bool("ip6", true),
                            isFirst = first,
                            isLast = last,
                        ) { viewModel.updateFirewallFlag("ip6", it) }
                    }
                }

                SettingsGroup(title = stringResource(Res.string.settings_group_automation)) {
                    item { first, last ->
                        SettingTextRow(
                            title = stringResource(Res.string.setting_auto, SettingValuePlaceholder),
                            value = str("auto_enable", "0"),
                            keyboardType = KeyboardType.Number,
                            isFirst = first,
                            isLast = last,
                            onValueChange = { viewModel.putString("auto_enable", it) },
                        )
                    }
                }

                SettingsGroup(title = stringResource(Res.string.settings_group_metered)) {
                    item { first, last ->
                        SettingToggleRow(
                            title = stringResource(Res.string.setting_metered),
                            checked = bool(PreferenceKeys.USE_METERED),
                            isFirst = first,
                            isLast = last,
                        ) { viewModel.updateFirewallFlag(PreferenceKeys.USE_METERED.name, it) }
                    }
                    item { first, last ->
                        SettingTogglePairRow(
                            firstTitle = stringResource(Res.string.setting_metered_2g),
                            firstChecked = bool(PreferenceKeys.UNMETERED_2G),
                            onFirstCheckedChange = { viewModel.updateFirewallFlag(PreferenceKeys.UNMETERED_2G.name, it) },
                            secondTitle = stringResource(Res.string.setting_metered_3g),
                            secondChecked = bool(PreferenceKeys.UNMETERED_3G),
                            onSecondCheckedChange = { viewModel.updateFirewallFlag(PreferenceKeys.UNMETERED_3G.name, it) },
                            isFirst = first,
                            isLast = last,
                        )
                    }
                    item { first, last ->
                        SettingToggleRow(
                            title = stringResource(Res.string.setting_metered_4g),
                            checked = bool(PreferenceKeys.UNMETERED_4G),
                            isFirst = first,
                            isLast = last,
                        ) { viewModel.updateFirewallFlag(PreferenceKeys.UNMETERED_4G.name, it) }
                    }
                    item { first, last ->
                        SettingToggleRow(
                            title = stringResource(Res.string.setting_national_roaming),
                            checked = bool(PreferenceKeys.NATIONAL_ROAMING),
                            isFirst = first,
                            isLast = last,
                        ) { viewModel.updateFirewallFlag(PreferenceKeys.NATIONAL_ROAMING.name, it) }
                    }
                    item { first, last ->
                        SettingToggleRow(
                            title = stringResource(Res.string.setting_eu_roaming),
                            checked = bool(PreferenceKeys.EU_ROAMING),
                            isFirst = first,
                            isLast = last,
                        ) { viewModel.updateFirewallFlag(PreferenceKeys.EU_ROAMING.name, it) }
                    }
                    item { first, last ->
                        SettingToggleRow(
                            title = stringResource(Res.string.setting_call),
                            checked = bool("disable_on_call", false),
                            isFirst = first,
                            isLast = last,
                        ) { enabled ->
                            if (enabled) {
                                requestPhonePermission()
                            } else {
                                viewModel.updateFirewallFlag("disable_on_call", false)
                            }
                        }
                    }
                }
            }

            if (section == SettingsSection.Advanced) {
                SettingsAdvancedSection(prefs, viewModel)
            }

            // Hosts Section
            if (section == SettingsSection.Hosts) {
                SettingsGroup {
                    item { first, last ->
                        SettingToggleRow(
                            title = stringResource(Res.string.setting_use_hosts),
                            checked = bool("use_hosts", false),
                            isFirst = first,
                            isLast = last,
                        ) { viewModel.updateFirewallFlag("use_hosts", it) }
                    }
                    item { first, last ->
                        SettingTextRow(
                            title = stringResource(Res.string.setting_hosts_url),
                            value = str("hosts_url", ""),
                            isFirst = first,
                            isLast = last,
                            onValueChange = { viewModel.putString("hosts_url", it) },
                        )
                    }
                }

                // Download is the primary action; importing a local file is Android-only.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                ) {
                    FilledTonalButton(
                        onClick = { viewModel.downloadHosts() },
                        enabled = viewModel.hostsDownloadSupported,
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(icon = MaterialSymbols.Filled.Download, contentDescription = null)
                        Spacer(modifier = Modifier.width(spacing.small))
                        Text(
                            text = stringResource(Res.string.setting_hosts_download),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (importHostsFile != null) {
                        Box {
                            var showImportMenu by remember { mutableStateOf(false) }
                            OutlinedButton(
                                onClick = { showImportMenu = true },
                                shapes = ButtonDefaults.shapes(),
                            ) {
                                Icon(icon = MaterialSymbols.Filled.UploadFile, contentDescription = null)
                                Spacer(modifier = Modifier.width(spacing.small))
                                Text(text = stringResource(Res.string.hosts_import_action))
                            }
                            DropdownMenu(
                                expanded = showImportMenu,
                                onDismissRequest = { showImportMenu = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(Res.string.setting_hosts)) },
                                    leadingIcon = {
                                        Icon(MaterialSymbols.Filled.UploadFile, contentDescription = null)
                                    },
                                    onClick = {
                                        showImportMenu = false
                                        importHostsFile(false)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(Res.string.setting_hosts_append)) },
                                    leadingIcon = {
                                        Icon(MaterialSymbols.Filled.PlaylistAdd, contentDescription = null)
                                    },
                                    onClick = {
                                        showImportMenu = false
                                        importHostsFile(true)
                                    },
                                )
                            }
                        }
                    }
                }
            }

            SettingsNetworkSection(
                section = section,
                bool = ::bool,
                str = ::str,
                viewModel = viewModel,
                onOpenDns = onOpenDns,
                onOpenForwarding = onOpenForwarding,
            )

            SettingsBackgroundSection(
                section = section,
                bool = ::bool,
                str = ::str,
                viewModel = viewModel,
            )

            if (section == SettingsSection.About) {
                AboutContent(onOpenUrl = uriHandler::openUri)
            }
        }
    } // end Scaffold

    hostImportResult?.let { success ->
        AlertDialog(
            onDismissRequest = { hostImportResult = null },
            confirmButton = {
                TextButton(onClick = { hostImportResult = null }) {
                    Text(text = stringResource(Res.string.menu_ok))
                }
            },
            title = {
                Text(
                    text = stringResource(
                        if (success) Res.string.hosts_import_done else Res.string.hosts_import_failed,
                    ),
                )
            },
            text = if (success) {
                { Text(text = stringResource(Res.string.summary_block_domains)) }
            } else {
                null
            },
        )
    }
}

/**
 * M3 Expressive grouped list: items are collected and rendered as individual filled
 * surfaces separated by 2dp gaps; the first and last items get large outer corners.
 */
internal class SettingsGroupScope {
    val items = mutableListOf<@Composable (isFirst: Boolean, isLast: Boolean) -> Unit>()

    fun item(content: @Composable (isFirst: Boolean, isLast: Boolean) -> Unit) {
        items += content
    }
}

@Composable
internal fun SettingsGroup(
    title: String? = null,
    builder: SettingsGroupScope.() -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val scope = SettingsGroupScope().apply(builder)
    Column(verticalArrangement = Arrangement.spacedBy(spacing.small)) {
        title?.let { SettingsSubheader(it) }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            scope.items.forEachIndexed { index, item ->
                item(index == 0, index == scope.items.lastIndex)
            }
        }
    }
}

@Composable
internal fun SettingsSubheader(title: String) {
    val spacing = MaterialTheme.spacing
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = spacing.default),
    )
}
