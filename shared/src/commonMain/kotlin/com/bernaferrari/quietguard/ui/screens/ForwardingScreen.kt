package com.bernaferrari.quietguard.ui.screens

import com.bernaferrari.quietguard.ui.icons.MaterialSymbols




import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bernaferrari.quietguard.ui.components.ConnectedToggleButtonRow
import com.bernaferrari.quietguard.ui.components.groupItemShape
import com.bernaferrari.quietguard.ui.components.AppIcon
import com.bernaferrari.quietguard.domain.FirewallRule
import com.bernaferrari.quietguard.platform.ForwardingEntry
import com.bernaferrari.quietguard.platform.NetGuardPlatform
import com.bernaferrari.quietguard.platform.loadAllRulesForPicker
import com.bernaferrari.quietguard.ui.screens.vm.ForwardingListFilter
import com.bernaferrari.quietguard.ui.screens.vm.ForwardingViewModel
import com.bernaferrari.quietguard.ui.theme.spacing
import com.bernaferrari.quietguard.ui.util.ConfirmDestructiveDialog
import com.bernaferrari.quietguard.ui.util.StatePlaceholder
import com.bernaferrari.quietguard.platform.loadAppDisplayInfo
import com.bernaferrari.quietguard.ui.util.LoadErrorPlaceholder
import com.bernaferrari.quietguard.generated.resources.Res
import com.bernaferrari.quietguard.generated.resources.ui_apps_filter_empty_title
import com.bernaferrari.quietguard.generated.resources.ui_show_all
import com.bernaferrari.quietguard.generated.resources.action_back
import com.bernaferrari.quietguard.generated.resources.menu_add
import com.bernaferrari.quietguard.generated.resources.menu_cancel
import com.bernaferrari.quietguard.generated.resources.menu_delete
import com.bernaferrari.quietguard.generated.resources.menu_protocol_tcp
import com.bernaferrari.quietguard.generated.resources.menu_protocol_udp
import com.bernaferrari.quietguard.generated.resources.protocolNames
import com.bernaferrari.quietguard.generated.resources.protocolValues
import com.bernaferrari.quietguard.generated.resources.setting_forwarding
import com.bernaferrari.quietguard.generated.resources.title_dport
import com.bernaferrari.quietguard.generated.resources.title_raddr
import com.bernaferrari.quietguard.generated.resources.title_rport
import com.bernaferrari.quietguard.generated.resources.title_ruid
import com.bernaferrari.quietguard.generated.resources.ui_empty_forwarding_body
import com.bernaferrari.quietguard.generated.resources.ui_empty_forwarding_title
import com.bernaferrari.quietguard.generated.resources.ui_filter_all
import com.bernaferrari.quietguard.generated.resources.ui_forwarding_filter_empty
import com.bernaferrari.quietguard.generated.resources.ui_forwarding_title
import com.bernaferrari.quietguard.generated.resources.ui_loading
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

import com.bernaferrari.quietguard.ui.icons.Icon
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ForwardingScreen(
    onBack: () -> Unit = {},
    viewModel: ForwardingViewModel = koinViewModel(),
) {
    val spacing = MaterialTheme.spacing
    val fwdUi by viewModel.uiState.collectAsStateWithLifecycle()
    val entries = fwdUi.entries.data
    val loading = !fwdUi.entries.isReady && entries.isEmpty() && !fwdUi.entries.hasFailed
    val protocolFilter = fwdUi.protocolFilter
    val showDialog = fwdUi.showAddDialog
    val filteredEntries = fwdUi.filtered
    var pendingDelete by remember { mutableStateOf<ForwardingEntry?>(null) }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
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
                        text = stringResource(Res.string.ui_forwarding_title),
                        fontWeight = FontWeight.Bold,
                    )
                },
                scrollBehavior = scrollBehavior,
            )
        },
        // Adding a rule is this screen's primary action, so it gets the FAB.
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { viewModel.setShowAddDialog(true) },
                icon = { Icon(icon = MaterialSymbols.Filled.Add, contentDescription = null) },
                text = { Text(text = stringResource(Res.string.menu_add)) },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when {
                fwdUi.entries.hasFailed && entries.isEmpty() -> {
                    LoadErrorPlaceholder(
                        icon = MaterialSymbols.AutoMirrored.Filled.Forward,
                        onRetry = viewModel::retry,
                    )
                }

                loading -> {
                    StatePlaceholder(
                        title = stringResource(Res.string.ui_loading),
                        message = stringResource(Res.string.setting_forwarding),
                        icon = MaterialSymbols.Filled.Add,
                        isLoading = true,
                    )
                }

                entries.isEmpty() -> {
                    StatePlaceholder(
                        title = stringResource(Res.string.ui_empty_forwarding_title),
                        message = stringResource(Res.string.ui_empty_forwarding_body),
                        icon = MaterialSymbols.Filled.Add,
                        actionLabel = stringResource(Res.string.menu_add),
                        onAction = { viewModel.setShowAddDialog(true) },
                    )
                }

                else -> {
                    ForwardingResults(
                        entries = filteredEntries,
                        protocolFilter = protocolFilter,
                        onFilterChanged = viewModel::setProtocolFilter,
                        onDelete = { pendingDelete = it },
                    )
                }
            }
        }
    }

    pendingDelete?.let { entry ->
        ConfirmDestructiveDialog(
            title = "${entry.dport} → ${entry.raddr}:${entry.rport}",
            confirmLabel = stringResource(Res.string.menu_delete),
            icon = MaterialSymbols.Filled.Delete,
            onConfirm = { viewModel.deleteForward(entry) },
            onDismiss = { pendingDelete = null },
        )
    }

    if (showDialog) {
        ForwardingAddDialog(
            onDismiss = { viewModel.setShowAddDialog(false) },
            onAdd = { protocol, dport, raddr, rport, ruid ->
                viewModel.addForward(protocol, dport, raddr, rport, ruid)
            },
        )
    }
}

@Composable
private fun ForwardingResults(
    entries: List<ForwardingEntry>,
    protocolFilter: ForwardingListFilter,
    onFilterChanged: (ForwardingListFilter) -> Unit,
    onDelete: (ForwardingEntry) -> Unit,
) {
    val spacing = MaterialTheme.spacing

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = spacing.default),
        verticalArrangement = Arrangement.spacedBy(spacing.small),
    ) {
        val options = listOf(
            ForwardingListFilter.All to stringResource(Res.string.ui_filter_all),
            ForwardingListFilter.Udp to stringResource(Res.string.menu_protocol_udp),
            ForwardingListFilter.Tcp to stringResource(Res.string.menu_protocol_tcp),
        )
        ConnectedToggleButtonRow(
            options = options,
            selected = options.first { it.first == protocolFilter },
            onSelect = { onFilterChanged(it.first) },
            label = { it.second },
            modifier = Modifier.padding(top = spacing.small),
        )

        if (entries.isEmpty()) {
            Box(modifier = Modifier.weight(1f)) {
                StatePlaceholder(
                    title = stringResource(Res.string.ui_apps_filter_empty_title),
                    message = stringResource(Res.string.ui_forwarding_filter_empty),
                    icon = MaterialSymbols.AutoMirrored.Filled.Forward,
                    actionLabel = stringResource(Res.string.ui_show_all),
                    onAction = { onFilterChanged(ForwardingListFilter.All) },
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                // Room below the last rule so the FAB never covers its delete button.
                contentPadding = PaddingValues(bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                itemsIndexed(
                    entries,
                    key = { _, it -> it.id },
                ) { index, entry ->
                    ForwardingEntryCard(
                        entry = entry,
                        shape = groupItemShape(
                            isFirst = index == 0,
                            isLast = index == entries.lastIndex,
                        ),
                        onDelete = { onDelete(entry) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ForwardingEntryCard(
    entry: ForwardingEntry,
    shape: Shape,
    onDelete: () -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val protocolLabel = NetGuardPlatform.uiHelpers.getProtocolName(entry.protocol, 0, false)
    val uidFallback = stringResource(Res.string.title_ruid) + ": ${entry.ruid}"
    val appLabel = remember(entry.ruid, uidFallback) {
        loadAppDisplayInfo(entry.ruid, uidFallback).label
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.medium),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.small),
        ) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Icon(
                    icon = MaterialSymbols.AutoMirrored.Filled.Forward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(8.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(spacing.extraSmall),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(spacing.small),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = MaterialTheme.shapes.extraLarge,
                    ) {
                        Text(
                            text = protocolLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(
                                horizontal = spacing.small,
                                vertical = 2.dp
                            ),
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        shape = MaterialTheme.shapes.extraLarge,
                    ) {
                        Text(
                            text = appLabel,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(
                                horizontal = spacing.small,
                                vertical = 2.dp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.extraSmall),
                ) {
                    Text(
                        text = entry.dport.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                    )
                    Icon(
                        icon = MaterialSymbols.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "${entry.raddr}:${entry.rport}",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            FilledTonalIconButton(
                onClick = onDelete,
                shapes = IconButtonDefaults.shapes(),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ),
            ) {
                Icon(
                    icon = MaterialSymbols.Filled.Delete,
                    contentDescription = stringResource(Res.string.menu_delete),
                )
            }
        }
    }
}
@Composable
private fun ForwardingAddDialog(
    onDismiss: () -> Unit,
    onAdd: (protocol: Int, dport: Int, raddr: String, rport: Int, ruid: Int) -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val protocolNames = stringArrayResource(Res.array.protocolNames)
    val protocolValues = stringArrayResource(Res.array.protocolValues)
    var protocolIndex by remember { mutableStateOf(0) }
    var dport by remember { mutableStateOf("") }
    var raddr by remember { mutableStateOf("") }
    var rport by remember { mutableStateOf("") }
    var rules by remember { mutableStateOf<List<FirewallRule>>(emptyList()) }
    var rulesLoading by remember { mutableStateOf(true) }
    var selectedRuleUid by remember { mutableStateOf<Int?>(null) }
    var ruleMenuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        rules = loadAllRulesForPicker()
        rulesLoading = false
    }

    val dportValue = dport.toIntOrNull()?.takeIf { it in 1..65535 }
    val rportValue = rport.toIntOrNull()?.takeIf { it in 1..65535 }
    val candidateRules = rules.distinctBy { it.packageName ?: it.uid.toString() }
    val selectedRule = candidateRules.firstOrNull { it.uid == selectedRuleUid }
    val protocol =
        protocolValues.getOrNull(protocolIndex)?.toIntOrNull()?.takeIf { it == 6 || it == 17 }
    val validAddress = isLiteralAddress(raddr.trim())
    val canAdd =
        protocol != null &&
            dportValue != null &&
            rportValue != null &&
            validAddress &&
            selectedRule != null &&
            selectedRule.uid >= 0

    val fieldShape = RoundedCornerShape(12.dp)
    val fieldColors = TextFieldDefaults.colors(
        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        disabledIndicatorColor = Color.Transparent,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(Res.string.ui_forwarding_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.medium)) {
                ConnectedToggleButtonRow(
                    options = protocolNames.indices.toList(),
                    selected = protocolIndex,
                    onSelect = { protocolIndex = it },
                    label = { protocolNames[it] },
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )

                TextField(
                    value = dport,
                    onValueChange = { dport = it.filter(Char::isDigit).take(5) },
                    label = { Text(text = stringResource(Res.string.title_dport)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    shape = fieldShape,
                    colors = fieldColors,
                    singleLine = true,
                )
                TextField(
                    value = raddr,
                    onValueChange = { raddr = it },
                    label = { Text(text = stringResource(Res.string.title_raddr)) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = fieldShape,
                    colors = fieldColors,
                    singleLine = true,
                )
                TextField(
                    value = rport,
                    onValueChange = { rport = it.filter(Char::isDigit).take(5) },
                    label = { Text(text = stringResource(Res.string.title_rport)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    shape = fieldShape,
                    colors = fieldColors,
                    singleLine = true,
                )

                Box {
                    Surface(
                        onClick = {
                            if (!rulesLoading && rules.isNotEmpty()) ruleMenuExpanded = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = fieldShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    ) {
                        Row(
                            modifier = Modifier
                                .heightIn(min = 56.dp)
                                .padding(horizontal = spacing.default),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.small),
                        ) {
                            if (rulesLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else if (selectedRule != null) {
                                AppIcon(
                                    packageName = selectedRule.packageName,
                                    displayName = selectedRule.name,
                                    size = 32.dp,
                                    cornerRadius = 10.dp,
                                    fallbackIcon = MaterialSymbols.Filled.Apps,
                                )
                            } else {
                                Icon(
                                    icon = MaterialSymbols.Filled.Apps,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = selectedRule?.name
                                    ?: selectedRule?.packageName
                                    ?: stringResource(Res.string.title_ruid),
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (selectedRule != null) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                icon = MaterialSymbols.Filled.ArrowDropDown,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canAdd,
                onClick = {
                    onAdd(protocol!!, dportValue!!, raddr.trim(), rportValue!!, selectedRule!!.uid)
                },
            ) {
                Text(text = stringResource(Res.string.menu_add))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(Res.string.menu_cancel))
            }
        },
    )

    if (ruleMenuExpanded) {
        AlertDialog(
            onDismissRequest = { ruleMenuExpanded = false },
            title = { Text(text = stringResource(Res.string.title_ruid)) },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    itemsIndexed(
                        items = candidateRules,
                        key = { _, rule -> rule.packageName ?: "uid_${rule.uid}" },
                    ) { _, rule ->
                        Surface(
                            onClick = {
                                selectedRuleUid = rule.uid
                                ruleMenuExpanded = false
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(spacing.small),
                            ) {
                                AppIcon(
                                    packageName = rule.packageName,
                                    displayName = rule.name,
                                    size = 32.dp,
                                    cornerRadius = 10.dp,
                                    fallbackIcon = MaterialSymbols.Filled.Apps,
                                )
                                Text(
                                    text = rule.name ?: rule.packageName ?: rule.uid.toString(),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { ruleMenuExpanded = false }) {
                    Text(text = stringResource(Res.string.menu_cancel))
                }
            },
        )
    }
}
