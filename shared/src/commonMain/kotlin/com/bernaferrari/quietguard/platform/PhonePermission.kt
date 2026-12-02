package com.bernaferrari.quietguard.platform

import androidx.compose.runtime.Composable

/** Requests phone-state permission where the platform supports call-state monitoring. */
@Composable
expect fun rememberPhonePermissionRequester(onResult: (Boolean) -> Unit): () -> Unit
