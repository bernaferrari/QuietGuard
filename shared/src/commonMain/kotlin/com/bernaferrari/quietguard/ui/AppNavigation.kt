package com.bernaferrari.quietguard.ui

import com.bernaferrari.quietguard.ui.icons.MaterialSymbols




import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigation3.rememberListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigationsuite.ExperimentalMaterial3AdaptiveNavigationSuiteApi
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.bernaferrari.quietguard.domain.FirewallRule
import com.bernaferrari.quietguard.ui.main.AppsScreen
import com.bernaferrari.quietguard.ui.main.HomeScreen
import com.bernaferrari.quietguard.ui.main.MainViewModel
import com.bernaferrari.quietguard.ui.screens.AppRuleDetailScreen
import com.bernaferrari.quietguard.ui.screens.DnsScreen
import com.bernaferrari.quietguard.ui.screens.ForwardingScreen
import com.bernaferrari.quietguard.ui.screens.LogsScreen
import com.bernaferrari.quietguard.ui.screens.SettingsScreen
import com.bernaferrari.quietguard.ui.screens.vm.LogsViewModel
import com.bernaferrari.quietguard.ui.theme.LocalMotion
import com.bernaferrari.quietguard.ui.util.LoadErrorPlaceholder
import com.bernaferrari.quietguard.ui.util.StatePlaceholder
import com.bernaferrari.quietguard.generated.resources.Res
import com.bernaferrari.quietguard.generated.resources.ui_apps_detail_placeholder_body
import com.bernaferrari.quietguard.generated.resources.ui_apps_detail_placeholder_title
import com.bernaferrari.quietguard.generated.resources.home_apps_hint
import com.bernaferrari.quietguard.generated.resources.menu_firewall
import com.bernaferrari.quietguard.generated.resources.menu_home
import com.bernaferrari.quietguard.generated.resources.menu_log
import com.bernaferrari.quietguard.generated.resources.menu_settings
import com.bernaferrari.quietguard.generated.resources.ui_loading
import com.bernaferrari.quietguard.generated.resources.ui_select_shared_uid_app
import com.bernaferrari.quietguard.generated.resources.ui_shared_uid_app_message
import com.bernaferrari.quietguard.generated.resources.menu_cancel
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

import com.bernaferrari.quietguard.ui.icons.Icon
import com.bernaferrari.quietguard.ui.icons.MaterialIcon
private enum class NavDestination(
    val key: AppNavKey,
    val labelRes: StringResource,
    val selectedIcon: MaterialIcon,
    val unselectedIcon: MaterialIcon = selectedIcon,
) {
    HomeTab(Home, Res.string.menu_home, MaterialSymbols.Filled.Shield, MaterialSymbols.Outlined.Shield),
    AppsTab(Apps, Res.string.menu_firewall, MaterialSymbols.Filled.AppBlocking, MaterialSymbols.Outlined.AppBlocking),
    LogsTab(Logs, Res.string.menu_log, MaterialSymbols.Filled.ReceiptLong, MaterialSymbols.Outlined.ReceiptLong),
    SettingsTab(
        Settings,
        Res.string.menu_settings,
        MaterialSymbols.Filled.Settings,
        MaterialSymbols.Outlined.Settings,
    ),
}

@OptIn(
    ExperimentalMaterial3AdaptiveApi::class,
    ExperimentalMaterial3AdaptiveNavigationSuiteApi::class,
    ExperimentalMaterial3Api::class,
)
@Composable
fun AppNavigation(
    viewModel: MainViewModel,
    onToggleEnabled: (Boolean) -> Unit,
    startRoute: String,
    pendingRoute: String? = null,
    onRouteNavigated: () -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    // Root tabs are removed from the Navigation 3 back stack when switching tabs.
    // Keep logs at the app-navigation scope so a revisit can reuse its last real state.
    val logsViewModel: LogsViewModel = koinViewModel()
    val rootStates = rememberSaveableStateHolder()
    val startStack = remember(startRoute) {
        canonicalStackFor(NavRoutes.fromRoute(startRoute))
    }
    val backStack = rememberNavBackStack(
        appNavSavedStateConfiguration,
        *startStack.toTypedArray(),
    )
    val paneScaffoldDirective = calculatePaneScaffoldDirective(currentWindowAdaptiveInfoV2())
    val singlePaneLayout = paneScaffoldDirective.maxHorizontalPartitions == 1
    val listDetailStrategy = rememberListDetailSceneStrategy<NavKey>(
        directive = paneScaffoldDirective,
    )
    val motion = LocalMotion.current
    // Tab bar switches replace the stack; they must not inherit the detail slide.
    var tabTransition by remember { mutableStateOf(false) }
    // Global NavDisplay defaults. Detail entries no longer need per-route transition
    // metadata — see navigation-3/animate-destinations. Root tabs cross-fade.
    val fadeMillis = if (motion.reducedMotion) 0 else motion.durationFast
    val fadeTransition = remember(motion) {
        ContentTransform(
            targetContentEnter = fadeIn(
                animationSpec = tween(durationMillis = fadeMillis, easing = motion.easingDecelerate),
            ),
            initialContentExit = fadeOut(
                animationSpec = tween(durationMillis = fadeMillis, easing = motion.easingStandard),
            ),
        )
    }
    val forwardTransition = remember(motion) {
        ContentTransform(
            targetContentEnter = slideInHorizontally(
                animationSpec = tween(
                    durationMillis = if (motion.reducedMotion) 0 else 220,
                    easing = motion.easingDecelerate,
                ),
                initialOffsetX = { fullWidth -> fullWidth },
            ),
            initialContentExit = ExitTransition.None,
        )
    }
    val popTransition = remember(motion) {
        ContentTransform(
            targetContentEnter = EnterTransition.None,
            initialContentExit = slideOutHorizontally(
                animationSpec = tween(
                    durationMillis = if (motion.reducedMotion) 0 else 180,
                    easing = motion.easingAccelerate,
                ),
                targetOffsetX = { fullWidth -> fullWidth },
            ),
        )
    }
    // Dual-pane list/detail: keep the pane role, but suppress slide so selecting a row
    // does not animate the detail pane like a full-screen push.
    val dualPaneNoSlide = remember {
        NavDisplay.transitionSpec {
            ContentTransform(EnterTransition.None, ExitTransition.None)
        } +
            NavDisplay.popTransitionSpec {
                ContentTransform(EnterTransition.None, ExitTransition.None)
            }
    }
    val appDetailMetadata = remember(singlePaneLayout, dualPaneNoSlide) {
        val paneMetadata = ListDetailSceneStrategy.detailPane()
        if (!singlePaneLayout) {
            paneMetadata + dualPaneNoSlide
        } else {
            paneMetadata
        }
    }

    fun popBackStack() {
        tabTransition = false
        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
    }

    fun setStack(vararg keys: AppNavKey) {
        backStack.clear()
        backStack.addAll(keys.toList())
    }

    var retainedTabStacks by remember { mutableStateOf(mapOf<AppNavKey, List<AppNavKey>>()) }

    fun selectedTabFor(current: NavKey?): AppNavKey? {
        val appKey = current as? AppNavKey ?: return null
        return when (appKey) {
            is AppRuleDetail -> Apps
            Dns, Forwarding, is SettingsDetail -> Settings
            else -> appKey
        }
    }

    fun selectRoot(destination: AppNavKey, restoreDetails: Boolean = true) {
        val current = backStack.lastOrNull() as? AppNavKey
        val currentTab = selectedTabFor(current)
        val nextTab = selectedTabFor(destination)
        if (currentTab != null && currentTab != nextTab) {
            val currentStack = backStack.filterIsInstance<AppNavKey>()
            retainedTabStacks =
                if (currentStack.size > canonicalStackFor(currentTab).size) {
                    retainedTabStacks + (currentTab to currentStack)
                } else {
                    retainedTabStacks - currentTab
                }
        }
        tabTransition = currentTab != nextTab
        val target =
            if (restoreDetails && currentTab != nextTab) {
                retainedTabStacks[destination] ?: canonicalStackFor(destination)
            } else {
                canonicalStackFor(destination)
            }
        setStack(*target.toTypedArray())
    }

    fun push(destination: AppNavKey) {
        tabTransition = false
        if (backStack.lastOrNull() != destination) {
            backStack.add(destination)
        }
    }

    fun openFirewallDetail(packageName: String) {
        tabTransition = false
        val currentDetail = backStack.lastOrNull() as? AppRuleDetail
        if (currentDetail?.packageName == packageName) {
            return
        }
        if (currentDetail != null) {
            backStack[backStack.lastIndex] = AppRuleDetail(packageName)
            return
        }
        if (backStack.lastOrNull() !is Apps) {
            setStack(Home, Apps)
        }
        backStack.add(AppRuleDetail(packageName))
    }

    @Composable
    fun CenteredScreen(content: @Composable () -> Unit) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth(),
            ) {
                content()
            }
        }
    }

    LaunchedEffect(pendingRoute) {
        if (!pendingRoute.isNullOrBlank()) {
            selectRoot(NavRoutes.fromRoute(pendingRoute), restoreDetails = false)
            onRouteNavigated()
        }
    }

    BoundedNavigationSuiteScaffold(
        navigationSuiteItems = {
            val currentKey = backStack.lastOrNull()
            val selectedTab = selectedTabFor(currentKey)
            NavDestination.entries.forEach { destination ->
                val selected = selectedTab == destination.key
                item(
                    selected = selected,
                    onClick = { selectRoot(destination.key) },
                    icon = {
                        Icon(
                            icon =
                                if (selected) destination.selectedIcon else destination.unselectedIcon,
                            // The visible label already names the destination.
                            contentDescription = null,
                        )
                    },
                    label = { Text(stringResource(destination.labelRes)) },
                )
            }
        },
    ) {
        val activeDetail = backStack.lastOrNull()
        val rulesUiState by viewModel.rulesUiState.collectAsStateWithLifecycle()
        var sharedUidRules by remember { mutableStateOf<List<FirewallRule>?>(null) }
        var pendingLogUid by remember { mutableStateOf<Int?>(null) }

        LaunchedEffect(pendingLogUid, rulesUiState.data) {
            val uid = pendingLogUid
            if (uid != null && rulesUiState.hasReceived) {
                val matches = rulesUiState.data.filter { it.uid == uid }
                when {
                    matches.size == 1 -> matches[0].packageName?.let(::openFirewallDetail)
                    matches.size > 1 -> sharedUidRules = matches
                }
                pendingLogUid = null
            }
        }

        if (activeDetail is AppRuleDetail) {
            LaunchedEffect(activeDetail.packageName) {
                viewModel.ensureRulesLoaded()
            }
            LaunchedEffect(activeDetail.packageName, rulesUiState.hasReceived, rulesUiState.data) {
                if (
                    rulesUiState.hasReceived &&
                    !rulesUiState.hasFailed &&
                    rulesUiState.data.none { it.packageName == activeDetail.packageName }
                ) {
                    popBackStack()
                }
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            NavDisplay(
                backStack = backStack,
                modifier = Modifier.fillMaxSize(),
                sceneStrategies = listOf(listDetailStrategy),
                entryDecorators = listOf(
                    rememberSaveableStateHolderNavEntryDecorator(),
                    rememberViewModelStoreNavEntryDecorator(),
                ),
                transitionSpec = { if (tabTransition) fadeTransition else forwardTransition },
                popTransitionSpec = { if (tabTransition) fadeTransition else popTransition },
                predictivePopTransitionSpec = { if (tabTransition) fadeTransition else popTransition },
                entryProvider =
                    entryProvider {
                        entry<Home> {
                            rootStates.SaveableStateProvider("home") {
                                HomeScreen(
                                    viewModel = viewModel,
                                    onToggleEnabled = onToggleEnabled,
                                )
                            }
                        }
                        entry<Apps>(
                            metadata =
                                ListDetailSceneStrategy.listPane(
                                    detailPlaceholder = {
                                        StatePlaceholder(
                                            title = stringResource(Res.string.ui_apps_detail_placeholder_title),
                                            message = stringResource(Res.string.ui_apps_detail_placeholder_body),
                                            icon = MaterialSymbols.Outlined.AppBlocking,
                                        )
                                    },
                                ),
                        ) {
                            rootStates.SaveableStateProvider("apps") {
                                AppsScreen(
                                    viewModel = viewModel,
                                    selectedRulePackageName =
                                        (backStack.lastOrNull() as? AppRuleDetail)
                                            ?.packageName,
                                    onNavigateToDetail = { rule ->
                                        openFirewallDetail(rule.packageName.orEmpty())
                                    },
                                )
                            }
                        }
                        entry<AppRuleDetail>(
                            metadata = appDetailMetadata,
                        ) { key ->
                            val targetRule = rulesUiState.data.firstOrNull { it.packageName == key.packageName }
                            when {
                                targetRule != null -> {
                                    AppRuleDetailScreen(
                                        rule = targetRule,
                                        showBackButton = singlePaneLayout,
                                        onUpdateRule = { transform ->
                                            viewModel.updateRule(key.packageName, transform)
                                        },
                                        onBack = { popBackStack() },
                                    )
                                }

                                rulesUiState.hasFailed -> {
                                    LoadErrorPlaceholder(
                                        icon = MaterialSymbols.Filled.Apps,
                                        onRetry = viewModel::refreshRules,
                                    )
                                }

                                else -> {
                                    StatePlaceholder(
                                        title = stringResource(Res.string.ui_loading),
                                        message = stringResource(Res.string.home_apps_hint),
                                        icon = MaterialSymbols.Filled.Apps,
                                        isLoading = true,
                                    )
                                }
                            }
                        }
                        entry<Logs> {
                            rootStates.SaveableStateProvider("logs") {
                                CenteredScreen {
                                    LogsScreen(
                                        viewModel = logsViewModel,
                                        onOpenAppRules = { uid ->
                                            viewModel.ensureRulesLoaded()
                                            val matches = rulesUiState.data.filter { it.uid == uid }
                                            when {
                                                matches.size == 1 ->
                                                    matches[0].packageName?.let(::openFirewallDetail)
                                                matches.size > 1 -> sharedUidRules = matches
                                                else -> pendingLogUid = uid
                                            }
                                        },
                                    )
                                }
                            }
                        }
                        entry<Settings> {
                            rootStates.SaveableStateProvider("settings") {
                                CenteredScreen {
                                    SettingsScreen(
                                        section = null,
                                        onOpenSection = { push(SettingsDetail(it)) },
                                        onOpenDns = { push(Dns) },
                                        onOpenForwarding = { push(Forwarding) },
                                    )
                                }
                            }
                        }
                        entry<SettingsDetail> { key ->
                            CenteredScreen {
                                SettingsScreen(
                                    section = key.section,
                                    onBack = { popBackStack() },
                                    onOpenSection = { push(SettingsDetail(it)) },
                                    onOpenDns = { push(Dns) },
                                    onOpenForwarding = { push(Forwarding) },
                                )
                            }
                        }
                        entry<Dns> {
                            CenteredScreen {
                                DnsScreen(onBack = { popBackStack() })
                            }
                        }
                        entry<Forwarding> {
                            CenteredScreen {
                                ForwardingScreen(onBack = { popBackStack() })
                            }
                        }
                    },
            )

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
            ) { data ->
                Snackbar(snackbarData = data)
            }

            sharedUidRules?.let { candidates ->
                AlertDialog(
                    onDismissRequest = { sharedUidRules = null },
                    title = { Text(stringResource(Res.string.ui_select_shared_uid_app)) },
                    text = {
                        Column {
                            Text(stringResource(Res.string.ui_shared_uid_app_message))
                            candidates.forEach { rule ->
                                TextButton(
                                    onClick = {
                                        sharedUidRules = null
                                        rule.packageName?.let(::openFirewallDetail)
                                    },
                                ) {
                                    Text(rule.name ?: rule.packageName.orEmpty())
                                }
                            }
                        }
                    },
                    confirmButton = {},
                    dismissButton = {
                        TextButton(onClick = { sharedUidRules = null }) {
                            Text(stringResource(Res.string.menu_cancel))
                        }
                    },
                )
            }
        }
    }
}

/**
 * NavigationSuiteScaffold assumes both axes are bounded and subtracts the navigation component's
 * size directly from the incoming maximum constraint. Web layout can briefly perform an unbounded,
 * zero-width probe; subtracting the bottom bar height from Constraints.Infinity turns it
 * into an unrepresentable finite value and aborts the whole Compose layout pass.
 *
 * Related upstream issue: https://youtrack.jetbrains.com/issue/CMP-8543
 *
 * Ignore that transient probe. ComposeViewport follows it with the real, bounded viewport measure.
 */
@Composable
private fun BoundedNavigationSuiteScaffold(
    navigationSuiteItems: NavigationSuiteScope.() -> Unit,
    content: @Composable () -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        if (
            constraints.hasBoundedWidth &&
                constraints.hasBoundedHeight &&
                constraints.maxWidth > 0 &&
                constraints.maxHeight > 0
        ) {
            NavigationSuiteScaffold(
                navigationSuiteItems = navigationSuiteItems,
                modifier = Modifier.fillMaxSize(),
                content = content,
            )
        }
    }
}

private fun canonicalStackFor(destination: AppNavKey): List<AppNavKey> =
    when (destination) {
        Home -> listOf(Home)
        Apps -> listOf(Home, Apps)
        Logs -> listOf(Home, Logs)
        Settings -> listOf(Home, Settings)
        is SettingsDetail -> listOf(Home, Settings, destination)
        Dns -> listOf(Home, Settings, Dns)
        Forwarding -> listOf(Home, Settings, Forwarding)
        is AppRuleDetail -> listOf(Home, Apps, destination)
    }
