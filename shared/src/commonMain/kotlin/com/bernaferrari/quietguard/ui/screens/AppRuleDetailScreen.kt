package com.bernaferrari.quietguard.ui.screens

import com.bernaferrari.quietguard.ui.icons.MaterialSymbols
import com.bernaferrari.quietguard.domain.AppDecision

import org.jetbrains.compose.resources.stringResource
import com.bernaferrari.quietguard.generated.resources.Res
import com.bernaferrari.quietguard.generated.resources.applied_rule_allowed
import com.bernaferrari.quietguard.generated.resources.applied_rule_screen_on
import com.bernaferrari.quietguard.generated.resources.applied_rule_unmanaged
import com.bernaferrari.quietguard.generated.resources.applied_rule_lockdown
import com.bernaferrari.quietguard.generated.resources.applied_rule_roaming
import com.bernaferrari.quietguard.generated.resources.applied_rule_screen_off
import com.bernaferrari.quietguard.generated.resources.applied_rule_wifi
import com.bernaferrari.quietguard.generated.resources.applied_rule_mobile
import com.bernaferrari.quietguard.generated.resources.action_back
import com.bernaferrari.quietguard.generated.resources.action_clear_access_history
import com.bernaferrari.quietguard.generated.resources.section_access_history
import com.bernaferrari.quietguard.generated.resources.menu_launch
import com.bernaferrari.quietguard.generated.resources.menu_app_info
import com.bernaferrari.quietguard.generated.resources.ui_access_history_empty
import com.bernaferrari.quietguard.generated.resources.menu_traffic_blocked
import com.bernaferrari.quietguard.generated.resources.menu_traffic_allowed
import com.bernaferrari.quietguard.generated.resources.menu_clear
import com.bernaferrari.quietguard.ui.util.ConfirmDestructiveDialog
import com.bernaferrari.quietguard.generated.resources.setting_options
import com.bernaferrari.quietguard.generated.resources.setting_reset_to_value
import com.bernaferrari.quietguard.generated.resources.setting_section_advanced
import com.bernaferrari.quietguard.generated.resources.rules_paused
import com.bernaferrari.quietguard.generated.resources.setting_section_firewall
import com.bernaferrari.quietguard.generated.resources.setting_value_off
import com.bernaferrari.quietguard.generated.resources.setting_value_on
import com.bernaferrari.quietguard.generated.resources.title_apply
import com.bernaferrari.quietguard.generated.resources.title_lockdown
import com.bernaferrari.quietguard.generated.resources.title_mobile
import com.bernaferrari.quietguard.generated.resources.title_notify
import com.bernaferrari.quietguard.generated.resources.title_roaming
import com.bernaferrari.quietguard.generated.resources.title_screen_other
import com.bernaferrari.quietguard.generated.resources.title_screen_wifi
import com.bernaferrari.quietguard.generated.resources.title_wifi
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bernaferrari.quietguard.ui.theme.fastEffectsSpec
import com.bernaferrari.quietguard.ui.theme.spatialSpec
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.unit.lerp
import com.bernaferrari.quietguard.domain.FirewallRule
import com.bernaferrari.quietguard.platform.AccessEntry
import com.bernaferrari.quietguard.platform.PlatformContext
import com.bernaferrari.quietguard.ui.screens.vm.AppRuleDetailViewModel
import org.koin.compose.viewmodel.koinViewModel
import com.bernaferrari.quietguard.platform.launchApp
import com.bernaferrari.quietguard.platform.openAppDetails
import com.bernaferrari.quietguard.ui.components.AppIcon
import com.bernaferrari.quietguard.ui.components.FirewallTile
import com.bernaferrari.quietguard.ui.components.groupItemShape
import com.bernaferrari.quietguard.ui.components.groupPairTileShape
import com.bernaferrari.quietguard.ui.components.GroupOuterCorner
import com.bernaferrari.quietguard.ui.theme.spacing
import com.bernaferrari.quietguard.ui.theme.statusColors

import com.bernaferrari.quietguard.ui.icons.Icon
import com.bernaferrari.quietguard.ui.icons.MaterialIcon
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRuleDetailScreen(
    rule: FirewallRule,
    showBackButton: Boolean = true,
    onUpdateRule: ((FirewallRule) -> FirewallRule) -> Unit = {},
    onBack: () -> Unit = {},
) {
    val detailViewModel: AppRuleDetailViewModel = koinViewModel()
    val haptic = LocalHapticFeedback.current
    val appliedPolicy by detailViewModel.appliedPolicy.collectAsStateWithLifecycle()
    val accessUi by detailViewModel.accessState.collectAsStateWithLifecycle()
    val accessHistoryBelongsToRule = accessUi.data.uid == rule.uid
    val accessEntries = if (accessHistoryBelongsToRule) accessUi.data.entries else emptyList()
    val hasAccessHistory = accessEntries.isNotEmpty()

    LaunchedEffect(rule.uid) {
        detailViewModel.bindRule(rule)
    }

    val appName = rule.name ?: rule.packageName.orEmpty()
    var confirmClearAccess by remember { mutableStateOf(false) }
    val canLaunch = PlatformContext.isAndroid() && rule.packageName != null
    val updateRule: ((FirewallRule) -> FirewallRule) -> Unit = { transform ->
        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
        onUpdateRule(transform)
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val collapsedFraction = scrollBehavior.state.collapsedFraction.coerceIn(0f, 1f)
    val iconTileSize = lerp(48.dp, 32.dp, collapsedFraction)
    val iconCorner = lerp(16.dp, 10.dp, collapsedFraction)

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            LargeFlexibleTopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(
                            lerp(14.dp, 10.dp, collapsedFraction),
                        ),
                    ) {
                        AppIcon(
                            packageName = rule.packageName,
                            size = iconTileSize,
                            cornerRadius = iconCorner,
                        )
                        Text(
                            text = appName,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                subtitle = rule.packageName?.takeIf { it != appName }?.let { packageName ->
                    {
                        Text(
                            text = packageName,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                navigationIcon = if (showBackButton) {
                    {
                        IconButton(onClick = onBack) {
                            Icon(
                                icon = MaterialSymbols.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(Res.string.action_back),
                            )
                        }
                    }
                } else {
                    {}
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface,
                ),
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = MaterialTheme.spacing.small, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            // ── Firewall ────────────────────────────
            DetailSection(
                title = stringResource(if (rule.apply) Res.string.setting_section_firewall else Res.string.rules_paused),
            ) {
                appliedPolicy?.decisions?.get(rule.uid)?.let { decision ->
                    val reason = when (decision) {
                        AppDecision.Allowed -> Res.string.applied_rule_allowed
                        AppDecision.ScreenOn -> Res.string.applied_rule_screen_on
                        AppDecision.Unmanaged -> Res.string.applied_rule_unmanaged
                        AppDecision.Lockdown -> Res.string.applied_rule_lockdown
                        AppDecision.Roaming -> Res.string.applied_rule_roaming
                        AppDecision.ScreenOff -> Res.string.applied_rule_screen_off
                        AppDecision.WifiBlocked -> Res.string.applied_rule_wifi
                        AppDecision.MobileBlocked -> Res.string.applied_rule_mobile
                    }
                    Text(
                        text = stringResource(reason),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                // IntrinsicSize.Min keeps both tiles the same height when one label wraps.
                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    FirewallTile(
                        allowedIcon = MaterialSymbols.Filled.Wifi,
                        blockedIcon = MaterialSymbols.Filled.WifiOff,
                        label = stringResource(Res.string.title_wifi),
                        allowed = !rule.wifi_blocked,
                        onToggle = {
                            updateRule { current ->
                                current.copy(wifi_blocked = !current.wifi_blocked)
                            }
                        },
                        shape = groupPairTileShape(
                            isLeadingTile = true,
                            isFirst = true,
                            isLast = true,
                        ),
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                    FirewallTile(
                        allowedIcon = MaterialSymbols.Outlined.MobiledataArrows,
                        blockedIcon = MaterialSymbols.Outlined.MobiledataOff,
                        label = stringResource(Res.string.title_mobile),
                        allowed = !rule.other_blocked,
                        onToggle = {
                            updateRule { current ->
                                current.copy(other_blocked = !current.other_blocked)
                            }
                        },
                        shape = groupPairTileShape(
                            isLeadingTile = false,
                            isFirst = true,
                            isLast = true,
                        ),
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }

            // ── Advanced ────────────────────────────
            DetailSection(
                title = stringResource(Res.string.setting_section_advanced),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    ToggleRow(
                        checkedIcon = MaterialSymbols.Filled.Wifi,
                        uncheckedIcon = MaterialSymbols.Outlined.Wifi,
                        label = stringResource(Res.string.title_screen_wifi),
                        checked = rule.screen_wifi,
                        defaultChecked = rule.screen_wifi_default,
                        isFirst = true,
                        onReset = {
                            updateRule { current ->
                                current.copy(screen_wifi = current.screen_wifi_default)
                            }
                        },
                        onCheckedChange = {
                            updateRule { current -> current.copy(screen_wifi = it) }
                        },
                    )
                    ToggleRow(
                        checkedIcon = MaterialSymbols.Filled.Smartphone,
                        uncheckedIcon = MaterialSymbols.Outlined.Smartphone,
                        label = stringResource(Res.string.title_screen_other),
                        checked = rule.screen_other,
                        defaultChecked = rule.screen_other_default,
                        onReset = {
                            updateRule { current ->
                                current.copy(screen_other = current.screen_other_default)
                            }
                        },
                        onCheckedChange = {
                            updateRule { current -> current.copy(screen_other = it) }
                        },
                    )
                    ToggleRow(
                        checkedIcon = MaterialSymbols.Filled.SignalCellularAlt,
                        uncheckedIcon = MaterialSymbols.Outlined.SignalCellularAlt,
                        label = stringResource(Res.string.title_roaming),
                        checked = rule.roaming,
                        defaultChecked = rule.roaming_default,
                        onReset = {
                            updateRule { current -> current.copy(roaming = current.roaming_default) }
                        },
                        onCheckedChange = {
                            updateRule { current -> current.copy(roaming = it) }
                        },
                    )
                    ToggleRow(
                        checkedIcon = MaterialSymbols.Filled.Lock,
                        uncheckedIcon = MaterialSymbols.Outlined.Lock,
                        label = stringResource(Res.string.title_lockdown),
                        checked = rule.lockdown,
                        defaultChecked = false,
                        onReset = {
                            updateRule { current -> current.copy(lockdown = false) }
                        },
                        onCheckedChange = {
                            updateRule { current -> current.copy(lockdown = it) }
                        },
                    )
                    ToggleRow(
                        checkedIcon = MaterialSymbols.Filled.Shield,
                        uncheckedIcon = MaterialSymbols.Outlined.Shield,
                        label = stringResource(Res.string.title_apply),
                        checked = rule.apply,
                        defaultChecked = true,
                        onReset = {
                            updateRule { current -> current.copy(apply = true) }
                        },
                        onCheckedChange = {
                            updateRule { current -> current.copy(apply = it) }
                        },
                    )
                    ToggleRow(
                        checkedIcon = MaterialSymbols.Filled.Notifications,
                        uncheckedIcon = MaterialSymbols.Outlined.Notifications,
                        label = stringResource(Res.string.title_notify),
                        checked = rule.notify,
                        defaultChecked = true,
                        isLast = true,
                        onReset = {
                            updateRule { current -> current.copy(notify = true) }
                        },
                        onCheckedChange = {
                            updateRule { current -> current.copy(notify = it) }
                        },
                    )
                }
            }

            // ── Access log ──────────────────────────
            AccessLogSection(
                accessEntries = accessEntries,
                loading = !accessHistoryBelongsToRule || accessUi.isInitialLoading,
            )

            // ── Actions ─────────────────────────────
            DetailSection(
                title = stringResource(Res.string.setting_options),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    ActionRow(
                        icon = MaterialSymbols.Filled.Info,
                        label = stringResource(Res.string.menu_app_info),
                        isFirst = true,
                        isLast = !canLaunch && !hasAccessHistory,
                        onClick = {
                            rule.packageName?.let { openAppDetails(it) }
                        },
                    )
                    if (canLaunch) {
                        ActionRow(
                            icon = MaterialSymbols.AutoMirrored.Filled.Launch,
                            label = stringResource(Res.string.menu_launch),
                            isLast = !hasAccessHistory,
                            onClick = { launchApp(rule.packageName) },
                        )
                    }
                    if (hasAccessHistory) {
                        ActionRow(
                            icon = MaterialSymbols.Filled.Delete,
                            label = stringResource(Res.string.action_clear_access_history),
                            isLast = true,
                            tint = MaterialTheme.colorScheme.error,
                            showChevron = false,
                            onClick = { confirmClearAccess = true },
                        )
                    }
                }
            }

        }
    }

    if (confirmClearAccess) {
        ConfirmDestructiveDialog(
            title = stringResource(Res.string.action_clear_access_history),
            confirmLabel = stringResource(Res.string.menu_clear),
            icon = MaterialSymbols.Filled.DeleteSweep,
            message = appName,
            onConfirm = { detailViewModel.clearAccess(rule.uid) },
            onDismiss = { confirmClearAccess = false },
        )
    }
}

@Composable
private fun ToggleRow(
    checkedIcon: MaterialIcon,
    uncheckedIcon: MaterialIcon,
    label: String,
    checked: Boolean,
    defaultChecked: Boolean,
    isFirst: Boolean = false,
    isLast: Boolean = false,
    onReset: () -> Unit,
    onCheckedChange: (Boolean) -> Unit,
) {
    val isCustomized = checked != defaultChecked
    val shape = groupItemShape(isFirst, isLast)
    val containerColor =
        if (checked) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainerLow
    val iconTint =
        if (checked) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurfaceVariant
    val labelColor =
        if (checked) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier.weight(1f),
            shape = shape,
            color = containerColor,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 60.dp)
                    .clip(shape)
                    .toggleable(
                        value = checked,
                        role = Role.Switch,
                        onValueChange = onCheckedChange,
                    )
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Icon(
                    icon = if (checked) checkedIcon else uncheckedIcon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge,
                    color = labelColor,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Switch(
                    checked = checked,
                    onCheckedChange = null,
                )
            }
        }
        val enterSpec = spatialSpec<IntSize>()
        val enterOffsetSpec = spatialSpec<IntOffset>()
        val exitSpec = fastEffectsSpec<IntSize>()
        val exitOffsetSpec = fastEffectsSpec<IntOffset>()
        AnimatedVisibility(
            visible = isCustomized,
            enter = expandHorizontally(enterSpec, expandFrom = Alignment.End) +
                slideInHorizontally(enterOffsetSpec) { width -> width / 3 } +
                fadeIn(fastEffectsSpec()),
            exit = shrinkHorizontally(exitSpec, shrinkTowards = Alignment.End) +
                slideOutHorizontally(exitOffsetSpec) { width -> width / 3 } +
                fadeOut(fastEffectsSpec()),
        ) {
            Row {
                Spacer(modifier = Modifier.size(4.dp))
                Surface(
                    onClick = onReset,
                    modifier = Modifier.size(60.dp),
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.primary,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            icon = MaterialSymbols.AutoMirrored.Filled.Undo,
                            contentDescription = stringResource(
                                Res.string.setting_reset_to_value,
                                stringResource(
                                    if (defaultChecked) {
                                        Res.string.setting_value_on
                                    } else {
                                        Res.string.setting_value_off
                                    },
                                ),
                            ),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionRow(
    icon: MaterialIcon,
    label: String,
    onClick: () -> Unit,
    isFirst: Boolean = false,
    isLast: Boolean = false,
    enabled: Boolean = true,
    showChevron: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.primary,
) {
    val shape = groupItemShape(isFirst, isLast)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clip(shape)
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(
                icon = icon,
                contentDescription = null,
                tint = if (enabled) tint
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                modifier = Modifier.weight(1f),
            )
            if (showChevron) {
                Icon(
                    icon = MaterialSymbols.Filled.ChevronRight,
                    contentDescription = null,
                    tint = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun DetailSection(
    title: String,
    content: @Composable () -> Unit,
) {
    val spacing = MaterialTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.small)) {
        SectionLabel(title)
        content()
    }
}

@Composable
private fun SectionLabel(text: String) {
    val spacing = MaterialTheme.spacing
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = spacing.default),
    )
}

@Composable
private fun AccessLogSection(
    accessEntries: List<AccessEntry>,
    loading: Boolean,
) {
    // Skip only the brief first load; an empty history still shows the section so
    // people learn that attempts will be recorded here.
    if (loading) return

    DetailSection(
        title = stringResource(Res.string.section_access_history),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(GroupOuterCorner),
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            if (accessEntries.isEmpty()) {
                Text(
                    text = stringResource(Res.string.ui_access_history_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                )
                return@Surface
            }
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                accessEntries.forEachIndexed { index, entry ->
                    val isAllowed = entry.allowed > 0
                    val statusColor = if (isAllowed) MaterialTheme.statusColors.allowed
                    else MaterialTheme.colorScheme.error

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // allowed: 1 = allowed, 0 = blocked, negative = not decided yet.
                        val isUnknown = entry.allowed < 0
                        Icon(
                            icon = when {
                                isUnknown -> MaterialSymbols.Outlined.Info
                                isAllowed -> MaterialSymbols.Outlined.CheckCircle
                                else -> MaterialSymbols.Filled.Block
                            },
                            contentDescription = when {
                                isUnknown -> null
                                isAllowed -> stringResource(Res.string.menu_traffic_allowed)
                                else -> stringResource(Res.string.menu_traffic_blocked)
                            },
                            modifier = Modifier.size(16.dp),
                            tint = if (isUnknown) MaterialTheme.colorScheme.outline else statusColor,
                        )
                        Text(
                            text = entry.timeText,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "${entry.daddr}:${entry.dport}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (index < accessEntries.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 48.dp, end = 20.dp),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                        )
                    }
                }
            }
        }
    }
}
