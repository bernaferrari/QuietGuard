package com.bernaferrari.quietguard

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.bernaferrari.quietguard.data.PreferencesRepository
import com.bernaferrari.quietguard.generated.resources.Res
import com.bernaferrari.quietguard.generated.resources.settings_save_failed
import com.bernaferrari.quietguard.platform.PlatformContext
import com.bernaferrari.quietguard.platform.PlatformToast
import com.bernaferrari.quietguard.platform.onDemoFirewallToggled
import com.bernaferrari.quietguard.ui.AppNavigation
import com.bernaferrari.quietguard.ui.Home
import com.bernaferrari.quietguard.ui.main.MainViewModel
import com.bernaferrari.quietguard.ui.theme.NetGuardAppTheme
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun AppContent(
    onToggleEnabled: (Boolean) -> Unit,
    startRoute: String = Home.route,
    pendingRoute: String? = null,
    onRouteNavigated: () -> Unit = {},
    viewModel: MainViewModel = koinViewModel(),
) {
    NetGuardAppTheme {
        val snackbarHostState = remember { SnackbarHostState() }
        val toastMessage by PlatformToast.message.collectAsState()

        val preferences = koinInject<PreferencesRepository>()
        val saveWarning = stringResource(Res.string.settings_save_failed)
        LaunchedEffect(preferences, saveWarning) {
            preferences.unsavedChanges.collect { snackbarHostState.showSnackbar(saveWarning) }
        }

        LaunchedEffect(toastMessage) {
            val message = toastMessage ?: return@LaunchedEffect
            snackbarHostState.showSnackbar(message)
            PlatformToast.dismiss()
        }

        Box(modifier = Modifier.fillMaxSize()) {
            Surface(modifier = Modifier.fillMaxSize()) {
                val handleToggleEnabled: (Boolean) -> Unit = { enabled ->
                    if (PlatformContext.isDemoMode()) {
                        viewModel.setEnabled(enabled)
                        onDemoFirewallToggled(enabled)
                    } else {
                        onToggleEnabled(enabled)
                    }
                }
                AppNavigation(
                    viewModel = viewModel,
                    onToggleEnabled = handleToggleEnabled,
                    startRoute = startRoute,
                    pendingRoute = pendingRoute,
                    onRouteNavigated = onRouteNavigated,
                    snackbarHostState = snackbarHostState,
                )
            }
        }
    }
}
