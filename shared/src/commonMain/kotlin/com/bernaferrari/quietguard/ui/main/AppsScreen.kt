package com.bernaferrari.quietguard.ui.main

import com.bernaferrari.quietguard.ui.icons.MaterialSymbols




import org.jetbrains.compose.resources.stringResource
import com.bernaferrari.quietguard.generated.resources.Res
import com.bernaferrari.quietguard.generated.resources.action_clear_search
import com.bernaferrari.quietguard.generated.resources.action_close_search
import com.bernaferrari.quietguard.generated.resources.ui_show_all
import com.bernaferrari.quietguard.generated.resources.home_apps_hint
import com.bernaferrari.quietguard.generated.resources.menu_refresh
import com.bernaferrari.quietguard.generated.resources.menu_search
import com.bernaferrari.quietguard.generated.resources.menu_traffic_allowed
import com.bernaferrari.quietguard.generated.resources.menu_traffic_blocked
import com.bernaferrari.quietguard.generated.resources.rules_paused
import com.bernaferrari.quietguard.generated.resources.title_mobile
import com.bernaferrari.quietguard.generated.resources.title_wifi
import com.bernaferrari.quietguard.generated.resources.ui_apps_search_empty
import com.bernaferrari.quietguard.generated.resources.ui_apps_search_empty_title
import com.bernaferrari.quietguard.generated.resources.ui_apps_title
import com.bernaferrari.quietguard.generated.resources.ui_apps_filter_empty_title
import com.bernaferrari.quietguard.generated.resources.ui_empty_apps_body
import com.bernaferrari.quietguard.generated.resources.ui_empty_apps_title
import com.bernaferrari.quietguard.generated.resources.ui_filter_all
import com.bernaferrari.quietguard.generated.resources.ui_filter_empty
import com.bernaferrari.quietguard.generated.resources.ui_loading
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.animateColor

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ripple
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import com.bernaferrari.quietguard.ui.theme.fastEffectsSpec
import com.bernaferrari.quietguard.ui.components.AppIcon
import com.bernaferrari.quietguard.ui.components.ConnectedToggleButtonRow
import com.bernaferrari.quietguard.ui.components.GroupPosition
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bernaferrari.quietguard.domain.FirewallRule
import com.bernaferrari.quietguard.domain.NetworkRuleState
import com.bernaferrari.quietguard.platform.NetGuardPlatform
import com.bernaferrari.quietguard.ui.components.DiagonalWipeIcon
import com.bernaferrari.quietguard.ui.components.IndexedFastScroller
import com.bernaferrari.quietguard.ui.theme.LocalMotion
import com.bernaferrari.quietguard.ui.theme.spacing
import com.bernaferrari.quietguard.ui.util.StatePlaceholder
import com.bernaferrari.quietguard.ui.util.LoadErrorPlaceholder
import kotlinx.coroutines.flow.distinctUntilChanged

import com.bernaferrari.quietguard.ui.icons.Icon
import com.bernaferrari.quietguard.ui.icons.MaterialIcon
import com.bernaferrari.quietguard.ui.theme.effectsSpec
import com.bernaferrari.quietguard.ui.theme.spatialSpec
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
            val filterOptions = listOf(
                FilterOption(
                    AppsFilter.All,
                    stringResource(Res.string.ui_filter_all),
                    selectedIcon = MaterialSymbols.Filled.Public,
                    unselectedIcon = MaterialSymbols.Outlined.Public,
                ),
                FilterOption(
                    AppsFilter.Blocked,
                    stringResource(Res.string.menu_traffic_blocked),
                    selectedIcon = MaterialSymbols.Filled.Block,
                    unselectedIcon = MaterialSymbols.Outlined.Block,
                ),
                FilterOption(
                    AppsFilter.Allowed,
                    stringResource(Res.string.menu_traffic_allowed),
                    selectedIcon = MaterialSymbols.Filled.CheckCircle,
                    unselectedIcon = MaterialSymbols.Outlined.CheckCircle,
                ),
            )
            ConnectedToggleButtonRow(
                options = filterOptions,
                selected = filterOptions.first { it.option == filter },
                onSelect = { filter = it.option },
                label = { it.label },
                icon = { item, checked -> if (checked) item.selectedIcon else item.unselectedIcon },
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
                                            SectionHeader(letter = item.letter, showNetworks = item == groupedRules.first())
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

enum class AppsFilter {
    All,
    Blocked,
    Allowed,
}

private data class FilterOption(
    val option: AppsFilter,
    val label: String,
    val selectedIcon: MaterialIcon,
    val unselectedIcon: MaterialIcon,
)

private sealed interface AppListItem {
    data class Header(val letter: String) : AppListItem
    data class App(val rule: FirewallRule, val position: GroupPosition) : AppListItem
}

@Composable
private fun SectionHeader(letter: String, showNetworks: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 32.dp, end = 32.dp, top = 16.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(NetworkSegmentGap),
    ) {
        Text(
            text = letter,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        if (showNetworks) {
            for (label in listOf(Res.string.title_wifi, Res.string.title_mobile)) {
                Text(
                    text = stringResource(label),
                    modifier = Modifier.width(NetworkSegmentWidth),
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun RuleCard(
    rule: FirewallRule,
    isSelected: Boolean = false,
    position: GroupPosition,
    searchQuery: String,
    onToggleWifi: () -> Unit,
    onToggleMobile: () -> Unit,
    onClick: () -> Unit,
) {
    // Keep the row's press/release interaction stable across selection changes.
    val interactionSource = remember { MutableInteractionSource() }
    val appName = rule.name ?: rule.packageName.orEmpty()
    // The toggle's state ("Allowed"/"Blocked") is announced separately as its stateDescription.
    val wifiDescription = stringResource(Res.string.title_wifi)
    val mobileDescription = stringResource(Res.string.title_mobile)
    val highlightColor = MaterialTheme.colorScheme.primary
    val highlightedAppName = remember(appName, searchQuery, highlightColor) {
        buildMatchHighlightedText(
            text = appName,
            query = searchQuery,
            highlightColor = highlightColor,
        )
    }

    val selectionTransition = updateTransition(
        targetState = isSelected,
        label = "ruleCardSelection",
    )
    val selectionAnimationSpec = spatialSpec<Dp>()
    val selectionColorAnimationSpec = effectsSpec<Color>()
    val selectedRadius = 28.dp
    val topStart by selectionTransition.animateDp(
        transitionSpec = { selectionAnimationSpec },
        label = "ruleCardTopStartRadius",
    ) { selected ->
        if (selected) selectedRadius else position.topCorner
    }
    val topEnd by selectionTransition.animateDp(
        transitionSpec = { selectionAnimationSpec },
        label = "ruleCardTopEndRadius",
    ) { selected ->
        if (selected) selectedRadius else position.topCorner
    }
    val bottomEnd by selectionTransition.animateDp(
        transitionSpec = { selectionAnimationSpec },
        label = "ruleCardBottomEndRadius",
    ) { selected ->
        if (selected) selectedRadius else position.bottomCorner
    }
    val bottomStart by selectionTransition.animateDp(
        transitionSpec = { selectionAnimationSpec },
        label = "ruleCardBottomStartRadius",
    ) { selected ->
        if (selected) selectedRadius else position.bottomCorner
    }
    val cardShape = RoundedCornerShape(topStart, topEnd, bottomEnd, bottomStart)
    val selectedCardColor = MaterialTheme.colorScheme.secondaryContainer
    val unselectedCardColor = MaterialTheme.colorScheme.surfaceContainerLow
    val selectedContentColor = MaterialTheme.colorScheme.onSecondaryContainer
    val unselectedContentColor = MaterialTheme.colorScheme.onSurface
    val selectedBorderColor = MaterialTheme.colorScheme.primary
    val cardColor by selectionTransition.animateColor(
        transitionSpec = { selectionColorAnimationSpec },
        label = "ruleCardContainerColor",
    ) { selected ->
        if (selected) selectedCardColor else unselectedCardColor
    }
    val contentColor by selectionTransition.animateColor(
        transitionSpec = { selectionColorAnimationSpec },
        label = "ruleCardContentColor",
    ) { selected ->
        if (selected) selectedContentColor else unselectedContentColor
    }
    val selectionBorderColor by selectionTransition.animateColor(
        transitionSpec = { selectionColorAnimationSpec },
        label = "ruleCardBorderColor",
    ) { selected ->
        selectedBorderColor.copy(alpha = if (selected) 1f else 0f)
    }
    val selectionBorderWidth by selectionTransition.animateDp(
        transitionSpec = { selectionAnimationSpec },
        label = "ruleCardBorderWidth",
    ) { selected ->
        if (selected) 2.dp else 0.dp
    }

    Surface(
        shape = cardShape,
        color = cardColor,
        border = BorderStroke(
            width = selectionBorderWidth,
            color = selectionBorderColor,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(
                top = if (position == GroupPosition.First || position == GroupPosition.Single) 0.dp else 2.dp,
            )
            .semantics { selected = isSelected },
    ) {
        Row(
            modifier = Modifier
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(),
                    role = Role.Button,
                    onClick = onClick,
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppIcon(
                packageName = rule.packageName,
                size = 40.dp,
                cornerRadius = 12.dp,
            )

            // App name + status
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = highlightedAppName,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = contentColor,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // One connected button group: two segments share a single pill silhouette (round outer
            // corners, small inner corners, a 2dp seam). A blocked network fills its whole segment.
            if (rule.networkRuleState == NetworkRuleState.Paused) {
                Text(
                    text = stringResource(Res.string.rules_paused),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(NetworkSegmentGap)) {
                    NetworkToggleSegment(
                        blocked = rule.wifi_blocked,
                        leading = true,
                        allowedIcon = MaterialSymbols.Filled.Wifi,
                        blockedIcon = MaterialSymbols.Filled.WifiOff,
                        contentDescription = wifiDescription,
                        onToggle = onToggleWifi,
                    )
                    NetworkToggleSegment(
                        blocked = rule.other_blocked,
                        leading = false,
                        allowedIcon = MaterialSymbols.Outlined.MobiledataArrows,
                        blockedIcon = MaterialSymbols.Outlined.MobiledataOff,
                        contentDescription = mobileDescription,
                        onToggle = onToggleMobile,
                    )
                }
            }
        }
    }
}

private val NetworkSegmentWidth = 52.dp
private val NetworkSegmentHeight = 40.dp
private val NetworkSegmentGap = 2.dp
// Material's connected button group: 8dp inner corners (ShapeDefaults.Small), 4dp while pressed.
private val NetworkSegmentInnerCorner = 8.dp
// Blocked rounds fully into its own pill, Material 3 Expressive's cue for a chosen segment.
private val NetworkSegmentBlockedInnerCorner = NetworkSegmentHeight / 2
private val NetworkSegmentPressedInnerCorner = 4.dp

/**
 * One half of the Wi-Fi/mobile button group. Allowed is a quiet tonal segment; blocked fills the
 * segment with the error container and rounds it into a full pill. Colors cross-fade, the inner
 * corners open when blocked and tighten on press. The visual is 52x40dp; Material's
 * minimum interactive size keeps the touch target at least 48dp.
 */
@Composable
private fun NetworkToggleSegment(
    blocked: Boolean,
    leading: Boolean,
    allowedIcon: MaterialIcon,
    blockedIcon: MaterialIcon,
    contentDescription: String,
    onToggle: () -> Unit,
) {
    val motion = LocalMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val outer = NetworkSegmentHeight / 2
    // Allowed halves share one pill with small inner corners; a blocked half opens into a pill of its
    // own, so blocking reads in the shape as well as the color. A press tightens the corners.
    val innerTarget = when {
        isPressed -> NetworkSegmentPressedInnerCorner
        blocked -> NetworkSegmentBlockedInnerCorner
        else -> NetworkSegmentInnerCorner
    }
    val inner by animateDpAsState(
        targetValue = innerTarget,
        animationSpec = if (motion.reducedMotion) snap() else spring(dampingRatio = 0.7f, stiffness = 700f),
        label = "networkSegmentInnerCorner",
    )
    val containerColor by animateColorAsState(
        targetValue = if (blocked) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = effectsSpec(),
        label = "networkSegmentContainer",
    )
    val allowedIconTint = if (blocked) {
        MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.44f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val blockedIconTint = if (blocked) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val shape = if (leading) {
        RoundedCornerShape(topStart = outer, bottomStart = outer, topEnd = inner, bottomEnd = inner)
    } else {
        RoundedCornerShape(topStart = inner, bottomStart = inner, topEnd = outer, bottomEnd = outer)
    }
    val stateLabel = stringResource(
        if (blocked) Res.string.menu_traffic_blocked else Res.string.menu_traffic_allowed,
    )
    Surface(
        checked = !blocked,
        onCheckedChange = { onToggle() },
        interactionSource = interactionSource,
        shape = shape,
        color = containerColor,
        modifier = Modifier
            .size(width = NetworkSegmentWidth, height = NetworkSegmentHeight)
            .semantics {
                role = Role.Switch
                stateDescription = stateLabel
            },
    ) {
        Box(contentAlignment = Alignment.Center) {
            DiagonalWipeIcon(
                blocked = blocked,
                allowedIcon = allowedIcon,
                blockedIcon = blockedIcon,
                allowedTint = allowedIconTint,
                blockedTint = blockedIconTint,
                contentDescription = contentDescription,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

private fun matchesAppQuery(rule: FirewallRule, query: String): Boolean {
    if (query.isBlank()) return true
    val appName = rule.name ?: rule.packageName.orEmpty()
    val packageName = rule.packageName.orEmpty()
    return findSubsequenceMatchIndices(appName, query) != null ||
            findSubsequenceMatchIndices(packageName, query) != null
}

private fun buildMatchHighlightedText(
    text: String,
    query: String,
    highlightColor: androidx.compose.ui.graphics.Color,
): AnnotatedString {
    val matchedIndices = findSubsequenceMatchIndices(text, query) ?: return AnnotatedString(text)
    if (matchedIndices.isEmpty()) return AnnotatedString(text)

    return buildAnnotatedString {
        text.forEachIndexed { index, c ->
            if (index in matchedIndices) {
                withStyle(SpanStyle(color = highlightColor)) {
                    append(c)
                }
            } else {
                append(c)
            }
        }
    }
}

private fun findSubsequenceMatchIndices(text: String, query: String): Set<Int>? {
    if (query.isBlank()) return emptySet()

    val normalizedQuery = query.filterNot(Char::isWhitespace)
    if (normalizedQuery.isEmpty()) return emptySet()

    val matched = mutableSetOf<Int>()
    var qIndex = 0
    for (i in text.indices) {
        if (qIndex >= normalizedQuery.length) break
        if (text[i].equals(normalizedQuery[qIndex], ignoreCase = true)) {
            matched.add(i)
            qIndex++
        }
    }

    return if (qIndex == normalizedQuery.length) matched else null
}
