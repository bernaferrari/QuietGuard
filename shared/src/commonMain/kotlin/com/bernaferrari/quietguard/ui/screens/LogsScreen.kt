package com.bernaferrari.quietguard.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bernaferrari.quietguard.generated.resources.Res
import com.bernaferrari.quietguard.generated.resources.action_close
import com.bernaferrari.quietguard.generated.resources.action_enable
import com.bernaferrari.quietguard.generated.resources.action_retry
import com.bernaferrari.quietguard.generated.resources.home_logs_hint
import com.bernaferrari.quietguard.generated.resources.menu_clear
import com.bernaferrari.quietguard.generated.resources.setting_log_app
import com.bernaferrari.quietguard.generated.resources.summary_log_app
import com.bernaferrari.quietguard.generated.resources.title_enable_filtering
import com.bernaferrari.quietguard.generated.resources.title_enable_help2
import com.bernaferrari.quietguard.generated.resources.ui_empty_logs_body
import com.bernaferrari.quietguard.generated.resources.ui_empty_logs_title
import com.bernaferrari.quietguard.generated.resources.ui_load_failed
import com.bernaferrari.quietguard.generated.resources.ui_loading
import com.bernaferrari.quietguard.generated.resources.ui_logs_clear_failed
import com.bernaferrari.quietguard.generated.resources.ui_logs_clear_filters
import com.bernaferrari.quietguard.generated.resources.ui_logs_filtered_empty_body
import com.bernaferrari.quietguard.generated.resources.ui_logs_filtered_empty_title
import com.bernaferrari.quietguard.generated.resources.ui_logs_group_by_app
import com.bernaferrari.quietguard.generated.resources.ui_logs_title
import com.bernaferrari.quietguard.generated.resources.ui_logs_unknown_source
import com.bernaferrari.quietguard.platform.AppDisplayInfo
import com.bernaferrari.quietguard.platform.LogEntry
import com.bernaferrari.quietguard.ui.components.GroupPosition
import com.bernaferrari.quietguard.ui.icons.Icon
import com.bernaferrari.quietguard.ui.icons.MaterialSymbols
import com.bernaferrari.quietguard.ui.screens.vm.LogsViewModel
import com.bernaferrari.quietguard.ui.theme.fastEffectsSpec
import com.bernaferrari.quietguard.ui.theme.spacing
import com.bernaferrari.quietguard.ui.theme.spatialSpec
import com.bernaferrari.quietguard.ui.util.ConfirmDestructiveDialog
import com.bernaferrari.quietguard.ui.util.LoadErrorPlaceholder
import com.bernaferrari.quietguard.ui.util.StatePlaceholder
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
)
@Composable
fun LogsScreen(
    viewModel: LogsViewModel = koinViewModel(),
    onOpenAppRules: (uid: Int) -> Unit = {},
) {
    val spacing = MaterialTheme.spacing
    val logsUi by viewModel.uiState.collectAsStateWithLifecycle()
    val unknownSourceLabel = stringResource(Res.string.ui_logs_unknown_source)
    val loggingEnabled = logsUi.loggingEnabled
    val filteringEnabled = logsUi.filteringEnabled
    val outcomeFilter = logsUi.filters.outcome
    val protocolFilter = logsUi.filters.protocol
    val groupMode = logsUi.filters.group
    val selectedAppUid = logsUi.filters.selectedUid
    val entries = logsUi.logs.data
    val isLoading = !logsUi.preferencesLoaded ||
        (loggingEnabled && !logsUi.logs.isReady && entries.isEmpty())
    var selectedLogEntry by remember { mutableStateOf<LogEntry?>(null) }
    var confirmClearLogs by remember { mutableStateOf(false) }

    val unknownSource = AppDisplayInfo(unknownSourceLabel, null)
    fun appDisplay(uid: Int): AppDisplayInfo = logsUi.displays[uid] ?: unknownSource

    val groupedEntries = remember(logsUi.groups, logsUi.displays, unknownSourceLabel) {
        logsUi.groups.entries.sortedBy { appDisplay(it.key).label.lowercase() }
    }
    val appPickerOptions = remember(groupedEntries, logsUi.displays, unknownSourceLabel) {
        groupedEntries.map { (uid, appEntries) ->
            val display = appDisplay(uid)
            AppPickerOption(uid, display.label, appEntries.size, display.packageName)
        }
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.small),
                    ) {
                        Text(
                            text = stringResource(Res.string.ui_logs_title),
                            fontWeight = FontWeight.Bold,
                        )
                        if (!isLoading && entries.isNotEmpty()) {
                            Surface(
                                shape = MaterialTheme.shapes.extraLarge,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                            ) {
                                Text(
                                    text = logsUi.visibleCount.toString(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(
                                        horizontal = spacing.small,
                                        vertical = 2.dp,
                                    ),
                                )
                            }
                        }
                    }
                },
                actions = {
                    // Filters only make sense once there is a log to filter.
                    if (loggingEnabled) {
                        ProtocolFilterButton(
                            selected = protocolFilter,
                            onSelect = { viewModel.setProtocolFilter(it) },
                        )
                        FilledIconToggleButton(
                            checked = groupMode == LogsGroupMode.ByApp,
                            onCheckedChange = {
                                viewModel.setGroupMode(if (it) LogsGroupMode.ByApp else LogsGroupMode.Timeline)
                            },
                            shapes = IconButtonDefaults.toggleableShapes(),
                            // Plain while off, filled only while grouping by app, so it never reads as on by mistake.
                            // The on colours are set explicitly: left to default, the off icon colour carried into
                            // the checked state and the icon disappeared on the filled teal. On matches the
                            // selected filter chip below it.
                            colors = IconButtonDefaults.filledIconToggleButtonColors(
                                containerColor = Color.Transparent,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ),
                        ) {
                            Icon(
                                icon = MaterialSymbols.Filled.Apps,
                                contentDescription = stringResource(Res.string.ui_logs_group_by_app),
                            )
                        }
                        if (entries.isNotEmpty()) {
                            IconButton(onClick = { confirmClearLogs = true }) {
                                Icon(
                                    icon = MaterialSymbols.Filled.DeleteSweep,
                                    contentDescription = stringResource(Res.string.menu_clear),
                                )
                            }
                        }
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            // One row, like the Firewall list: the outcome is the filter people reach for.
            if (loggingEnabled) {
                LogsOutcomeRow(
                    selected = outcomeFilter,
                    onSelect = { viewModel.setOutcomeFilter(it) },
                    modifier = Modifier.padding(horizontal = spacing.default, vertical = spacing.small),
                )
            }

            if (loggingEnabled && !filteringEnabled) {
                EnableFilteringBanner(
                    onEnableFiltering = {
                        viewModel.enableFiltering()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = spacing.default)
                        .padding(top = spacing.small),
                )
            }

            if (logsUi.clearFailed || (logsUi.logs.hasFailed && entries.isNotEmpty())) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.default),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(
                            if (logsUi.clearFailed) Res.string.ui_logs_clear_failed else Res.string.ui_load_failed,
                        ),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                    )
                    if (logsUi.clearFailed) {
                        TextButton(onClick = viewModel::dismissClearFailure) {
                            Text(stringResource(Res.string.action_close))
                        }
                    } else {
                        TextButton(onClick = viewModel::retryLogs) {
                            Text(stringResource(Res.string.action_retry))
                        }
                    }
                }
            }

            when {
                !logsUi.preferencesLoaded -> {
                    StatePlaceholder(
                        title = stringResource(Res.string.ui_loading),
                        message = stringResource(Res.string.home_logs_hint),
                        icon = MaterialSymbols.Filled.Inbox,
                        isLoading = true,
                    )
                }

                !loggingEnabled -> {
                    StatePlaceholder(
                        title = stringResource(Res.string.setting_log_app),
                        message = stringResource(Res.string.summary_log_app),
                        icon = MaterialSymbols.Filled.Inbox,
                        actionLabel = stringResource(Res.string.action_enable),
                        onAction = {
                            viewModel.enableLogging()
                        },
                    )
                }

                logsUi.logs.hasFailed && entries.isEmpty() -> {
                    LoadErrorPlaceholder(
                        icon = MaterialSymbols.Filled.Inbox,
                        onRetry = viewModel::retryLogs,
                    )
                }

                !logsUi.logs.isReady && entries.isEmpty() -> {
                    StatePlaceholder(
                        title = stringResource(Res.string.ui_loading),
                        message = stringResource(Res.string.home_logs_hint),
                        icon = MaterialSymbols.Filled.Inbox,
                        isLoading = true,
                    )
                }

                entries.isEmpty() && selectedAppUid == null && logsUi.filters.active -> {
                    FilteredLogsPlaceholder(viewModel::clearFilters)
                }

                entries.isEmpty() && selectedAppUid == null -> {
                    StatePlaceholder(
                        title = stringResource(Res.string.ui_empty_logs_title),
                        message = stringResource(Res.string.ui_empty_logs_body),
                        icon = MaterialSymbols.Filled.Inbox,
                    )
                }

                else -> {
                    val modeFadeSpec = fastEffectsSpec<Float>()
                    val modeSlideSpec = spatialSpec<IntOffset>()
                    AnimatedContent(
                        targetState = groupMode,
                        transitionSpec = {
                            (fadeIn(modeFadeSpec) + slideInVertically(modeSlideSpec) { it / 8 })
                                .togetherWith(
                                    fadeOut(modeFadeSpec) + slideOutVertically(modeSlideSpec) { -it / 12 },
                                )
                        },
                        label = "logsModeSwitch",
                    ) { mode ->
                        when (mode) {
                            LogsGroupMode.Timeline -> {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(
                                        horizontal = spacing.default,
                                        vertical = spacing.small,
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    itemsIndexed(
                                        items = entries,
                                        key = { _, entry -> entry.id },
                                    ) { index, entry ->
                                        val display = appDisplay(entry.uid)
                                        LogEntryCard(
                                            entry = entry,
                                            appName = display.label,
                                            packageName = display.packageName,
                                            showAppName = true,
                                            position = GroupPosition.of(index, entries.size),
                                            onClick = { selectedLogEntry = entry },
                                            modifier = Modifier,
                                        )
                                    }
                                }
                            }

                            LogsGroupMode.ByApp -> {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    AppPickerField(
                                        options = appPickerOptions,
                                        selectedUid = selectedAppUid,
                                        onSelectUid = { viewModel.selectAppUid(it) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(
                                                horizontal = spacing.default,
                                                vertical = spacing.small
                                            ),
                                    )

                                    if (logsUi.visibleCount == 0) {
                                        FilteredLogsPlaceholder(viewModel::clearFilters)
                                    } else {
                                        LazyColumn(
                                            modifier = Modifier.fillMaxSize(),
                                            contentPadding = PaddingValues(
                                                horizontal = spacing.default,
                                                vertical = spacing.small,
                                            ),
                                            verticalArrangement = Arrangement.spacedBy(0.dp),
                                        ) {
                                            groupedEntries.forEach { (uid, appEntries) ->
                                                if (selectedAppUid != null && uid != selectedAppUid) return@forEach
                                                val display = appDisplay(uid)
                                                item(key = "group_$uid") {
                                                    AppLogGroupHeader(
                                                        appName = display.label,
                                                        packageName = display.packageName,
                                                        count = appEntries.size,
                                                        modifier = Modifier
                                                            .padding(top = 2.dp, bottom = 0.dp)
                                                            .animateContentSize(),
                                                    )
                                                }
                                                itemsIndexed(
                                                    items = appEntries,
                                                    key = { _, entry -> entry.id },
                                                ) { index, entry ->
                                                    LogEntryCard(
                                                        entry = entry,
                                                        appName = display.label,
                                                        packageName = display.packageName,
                                                        showAppName = false,
                                                        position = GroupPosition.of(
                                                            index,
                                                            appEntries.size
                                                        ),
                                                        onClick = { selectedLogEntry = entry },
                                                        modifier = Modifier,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmClearLogs) {
        ConfirmDestructiveDialog(
            title = stringResource(Res.string.menu_clear),
            confirmLabel = stringResource(Res.string.menu_clear),
            icon = MaterialSymbols.Filled.DeleteSweep,
            onConfirm = viewModel::clearLogs,
            onDismiss = { confirmClearLogs = false },
        )
    }

    selectedLogEntry?.let { entry ->
        val display = appDisplay(entry.uid)
        LogEntryDetailsSheet(
            entry = entry,
            appName = display.label,
            packageName = display.packageName,
            onDismiss = { selectedLogEntry = null },
            onOpenAppRules = if (entry.uid > 0) {
                {
                    selectedLogEntry = null
                    onOpenAppRules(entry.uid)
                }
            } else {
                null
            },
        )
    }
}

@Composable
private fun EnableFilteringBanner(
    onEnableFiltering: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.tertiaryContainer,
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(Res.string.title_enable_filtering),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Text(
                text = stringResource(Res.string.title_enable_help2),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            TextButton(onClick = onEnableFiltering) {
                Text(text = stringResource(Res.string.action_enable))
            }
        }
    }
}

@Composable
private fun FilteredLogsPlaceholder(onClear: () -> Unit) {
    StatePlaceholder(
        title = stringResource(Res.string.ui_logs_filtered_empty_title),
        message = stringResource(Res.string.ui_logs_filtered_empty_body),
        icon = MaterialSymbols.Filled.FilterList,
        actionLabel = stringResource(Res.string.ui_logs_clear_filters),
        onAction = onClear,
    )
}
