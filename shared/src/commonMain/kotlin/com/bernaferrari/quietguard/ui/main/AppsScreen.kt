package com.bernaferrari.quietguard.ui.main

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bernaferrari.quietguard.domain.FirewallRule
import com.bernaferrari.quietguard.domain.NetworkRuleState
import com.bernaferrari.quietguard.generated.resources.Res
import com.bernaferrari.quietguard.generated.resources.action_clear_search
import com.bernaferrari.quietguard.generated.resources.action_close_search
import com.bernaferrari.quietguard.generated.resources.home_apps_hint
import com.bernaferrari.quietguard.generated.resources.menu_refresh
import com.bernaferrari.quietguard.generated.resources.menu_search
import com.bernaferrari.quietguard.generated.resources.menu_traffic_allowed
import com.bernaferrari.quietguard.generated.resources.menu_traffic_blocked
import com.bernaferrari.quietguard.generated.resources.ui_apps_filter_empty_title
import com.bernaferrari.quietguard.generated.resources.ui_apps_search_empty
import com.bernaferrari.quietguard.generated.resources.ui_apps_search_empty_title
import com.bernaferrari.quietguard.generated.resources.ui_apps_title
import com.bernaferrari.quietguard.generated.resources.ui_empty_apps_body
import com.bernaferrari.quietguard.generated.resources.ui_empty_apps_title
import com.bernaferrari.quietguard.generated.resources.ui_filter_all
import com.bernaferrari.quietguard.generated.resources.ui_filter_empty
import com.bernaferrari.quietguard.generated.resources.ui_filter_partial
import com.bernaferrari.quietguard.generated.resources.ui_loading
import com.bernaferrari.quietguard.generated.resources.ui_show_all
import com.bernaferrari.quietguard.ui.components.ConnectedToggleButtonRow
import com.bernaferrari.quietguard.ui.components.GroupPosition
import com.bernaferrari.quietguard.ui.components.IndexedFastScroller
import com.bernaferrari.quietguard.ui.icons.Icon
import com.bernaferrari.quietguard.ui.icons.MaterialSymbols
import com.bernaferrari.quietguard.ui.theme.LocalMotion
import com.bernaferrari.quietguard.ui.theme.effectsSpec
import com.bernaferrari.quietguard.ui.theme.fastEffectsSpec
import com.bernaferrari.quietguard.ui.theme.spacing
import com.bernaferrari.quietguard.ui.theme.spatialSpec
import com.bernaferrari.quietguard.ui.util.LoadErrorPlaceholder
import com.bernaferrari.quietguard.ui.util.StatePlaceholder
import kotlinx.coroutines.flow.distinctUntilChanged
import org.jetbrains.compose.resources.stringResource

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
)
@Composable
fun AppsScreen(
    viewModel: MainViewModel,
    selectedRulePackageName: String? = null,
    onNavigateToDetail: (FirewallRule) -> Unit = {},
) {
    val spacing = MaterialTheme.spacing
    val motion = LocalMotion.current
    val focusManager = LocalFocusManager.current
    val searchFocusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()
    val rulesUiState by viewModel.rulesUiState.collectAsStateWithLifecycle()
    val rules = rulesUiState.data
    val isInitialLoading = !rulesUiState.isReady && rules.isEmpty() && !rulesUiState.hasFailed
    val isRefreshing = rulesUiState.isRefreshing && rules.isNotEmpty()
    var filter by rememberSaveable { mutableStateOf(AppsFilter.All) }
    var isSearchOpen by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val normalizedSearchQuery = searchQuery.trim()

    LaunchedEffect(Unit) {
        viewModel.ensureRulesLoaded()
    }

    LaunchedEffect(isSearchOpen) {
        if (isSearchOpen) {
            searchFocusRequester.requestFocus()
        }
    }

    LaunchedEffect(listState, isSearchOpen) {
        snapshotFlow { listState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling ->
                if (scrolling && isSearchOpen) {
                    focusManager.clearFocus()
                }
            }
    }

    val filteredRules = remember(rules, filter, normalizedSearchQuery) {
        val base = when (filter) {
            AppsFilter.All -> rules
            AppsFilter.Blocked -> rules.filter { it.networkRuleState == NetworkRuleState.Blocked }
            AppsFilter.Partial -> rules.filter { it.networkRuleState == NetworkRuleState.Partial }
            AppsFilter.Allowed -> rules.filter { it.networkRuleState == NetworkRuleState.Allowed }
        }
        if (normalizedSearchQuery.isEmpty()) {
            base
        } else {
            base.filter { matchesAppQuery(it, normalizedSearchQuery) }
        }
    }
    val badgeCount = filteredRules.size

    // Group by first letter for section headers
    val groupedRules = remember(filteredRules) {
        val items = mutableListOf<AppListItem>()
        var lastLetter = ""
        filteredRules.forEach { rule ->
            val name = rule.name ?: rule.packageName.orEmpty()
            val letter = name.firstOrNull()?.uppercaseChar()?.toString() ?: "#"
            val section = if (letter.first().isLetter()) letter else "#"
            if (section != lastLetter) {
                items.add(AppListItem.Header(section))
                lastLetter = section
            }
            items.add(AppListItem.App(rule, position = GroupPosition.Middle))
        }
        // Assign positions within each section
        var i = 0
        while (i < items.size) {
            if (items[i] is AppListItem.Header) {
                val sectionStart = i + 1
                var sectionEnd = sectionStart
                while (sectionEnd < items.size && items[sectionEnd] is AppListItem.App) sectionEnd++
                val count = sectionEnd - sectionStart
                for (j in sectionStart until sectionEnd) {
                    val pos = GroupPosition.of(j - sectionStart, count)
                    items[j] = (items[j] as AppListItem.App).copy(position = pos)
                }
                i = sectionEnd
            } else {
                i++
            }
        }
        items
    }
    val showFastScroller = filteredRules.size >= 24
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            LargeFlexibleTopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.small),
                    ) {
                        Text(
                            text = stringResource(Res.string.ui_apps_title),
                            fontWeight = FontWeight.Bold,
                        )
                        if (badgeCount > 0) {
                            Surface(
                                shape = MaterialTheme.shapes.extraLarge,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                            ) {
                                Text(
                                    text = badgeCount.toString(),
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
                    val rotation =
                        if (isRefreshing && !motion.reducedMotion) {
                            val infiniteTransition = rememberInfiniteTransition(label = "refresh")
                            val animatedRotation by infiniteTransition.animateFloat(
                                initialValue = 0f,
                                targetValue = 360f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(durationMillis = 800, easing = LinearEasing),
                                ),
                                label = "refreshRotation",
                            )
                            animatedRotation
                        } else {
                            0f
                        }
                    IconButton(
                        onClick = {
                            if (isSearchOpen) {
                                isSearchOpen = false
                                searchQuery = ""
                                focusManager.clearFocus()
                            } else {
                                isSearchOpen = true
                            }
                        },
                    ) {
                        Icon(
                            icon = if (isSearchOpen) MaterialSymbols.Filled.Close else MaterialSymbols.Filled.Search,
                            contentDescription = if (isSearchOpen) {
                                stringResource(Res.string.action_close_search)
                            } else {
                                stringResource(Res.string.menu_search)
                            },
                        )
                    }
                    IconButton(
                        onClick = { viewModel.refreshRules() },
                        enabled = !isRefreshing,
                    ) {
                        Icon(
                            icon = MaterialSymbols.Filled.Refresh,
                            contentDescription = stringResource(Res.string.menu_refresh),
                            modifier = Modifier.graphicsLayer {
                                rotationZ = if (isRefreshing) rotation else 0f
                            },
                        )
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
            // Search sits right under the title, above the filters it narrows down.
            AnimatedVisibility(
                visible = isSearchOpen,
                enter = expandVertically(spatialSpec()) + fadeIn(effectsSpec()),
                exit = shrinkVertically(effectsSpec()) + fadeOut(fastEffectsSpec()),
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(searchFocusRequester)
                        .padding(horizontal = spacing.default, vertical = spacing.small),
                    shape = MaterialTheme.shapes.extraLarge,
                    singleLine = true,
                    placeholder = { Text(stringResource(Res.string.menu_search)) },
                    leadingIcon = {
                        Icon(
                            icon = MaterialSymbols.Filled.Search,
                            contentDescription = null,
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    icon = MaterialSymbols.Filled.Close,
                                    contentDescription = stringResource(Res.string.action_clear_search),
                                )
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = { focusManager.clearFocus() },
                    ),
                )
            }

            // Filter chips
            ConnectedToggleButtonRow(
                options = AppsFilter.entries,
                selected = filter,
                onSelect = { filter = it },
                label = { stringResource(it.label) },
                modifier = Modifier.padding(horizontal = spacing.default),
            )

            when {
                rulesUiState.hasFailed && rules.isEmpty() -> {
                    LoadErrorPlaceholder(
                        icon = MaterialSymbols.Filled.Apps,
                        onRetry = viewModel::refreshRules,
                    )
                }

                isInitialLoading -> {
                    StatePlaceholder(
                        title = stringResource(Res.string.ui_loading),
                        message = stringResource(Res.string.home_apps_hint),
                        icon = MaterialSymbols.Filled.Apps,
                        isLoading = true,
                    )
                }

                rules.isEmpty() -> {
                    StatePlaceholder(
                        title = stringResource(Res.string.ui_empty_apps_title),
                        message = stringResource(Res.string.ui_empty_apps_body),
                        icon = MaterialSymbols.Filled.Apps,
                        actionLabel = stringResource(Res.string.menu_refresh),
                        actionIcon = MaterialSymbols.Filled.Refresh,
                        onAction = { viewModel.refreshRules() },
                    )
                }

                filteredRules.isEmpty() -> {
                    if (normalizedSearchQuery.isNotEmpty()) {
                        StatePlaceholder(
                            title = stringResource(Res.string.ui_apps_search_empty_title),
                            message = stringResource(Res.string.ui_apps_search_empty),
                            icon = MaterialSymbols.Filled.Search,
                            actionLabel = stringResource(Res.string.action_clear_search),
                            onAction = { searchQuery = "" },
                        )
                    } else {
                        StatePlaceholder(
                            title = stringResource(Res.string.ui_apps_filter_empty_title),
                            message = stringResource(Res.string.ui_filter_empty),
                            icon = MaterialSymbols.Filled.Apps,
                            actionLabel = stringResource(Res.string.ui_show_all),
                            onAction = { filter = AppsFilter.All },
                        )
                    }
                }

                else -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                end = if (showFastScroller) 32.dp else 0.dp,
                                bottom = spacing.default,
                            ),
                        ) {
                            groupedRules.forEach { item ->
                                when (item) {
                                    is AppListItem.Header -> {
                                        item(key = "header_${item.letter}") {
                                            AppSectionHeader(letter = item.letter, showNetworks = item == groupedRules.first())
                                        }
                                    }

                                    is AppListItem.App -> {
                                        item(key = "${item.rule.packageName ?: "uid"}_${item.rule.uid}") {
                                            RuleCard(
                                                rule = item.rule,
                                                isSelected = selectedRulePackageName == item.rule.packageName,
                                                position = item.position,
                                                searchQuery = normalizedSearchQuery,
                                                onToggleWifi = {
                                                    viewModel.updateRule(item.rule.packageName.orEmpty()) { current ->
                                                        current.copy(
                                                            wifi_blocked = !current.wifi_blocked,
                                                        )
                                                    }
                                                },
                                                onToggleMobile = {
                                                    viewModel.updateRule(item.rule.packageName.orEmpty()) { current ->
                                                        current.copy(
                                                            other_blocked = !current.other_blocked,
                                                        )
                                                    }
                                                },
                                                onClick = {
                                                    onNavigateToDetail(item.rule)
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (showFastScroller) {
                            IndexedFastScroller(
                                items = groupedRules,
                                listState = listState,
                                getIndexKey = { item ->
                                    when (item) {
                                        is AppListItem.Header -> item.letter
                                        is AppListItem.App -> item.rule.name
                                            ?: item.rule.packageName.orEmpty()
                                    }
                                },
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(vertical = spacing.small),
                            )
                        }
                    }
                }
            }
        }
    }
}

enum class AppsFilter(val label: org.jetbrains.compose.resources.StringResource) {
    All(Res.string.ui_filter_all),
    Blocked(Res.string.menu_traffic_blocked),
    Partial(Res.string.ui_filter_partial),
    Allowed(Res.string.menu_traffic_allowed),
}

private sealed interface AppListItem {
    data class Header(val letter: String) : AppListItem
    data class App(val rule: FirewallRule, val position: GroupPosition) : AppListItem
}
