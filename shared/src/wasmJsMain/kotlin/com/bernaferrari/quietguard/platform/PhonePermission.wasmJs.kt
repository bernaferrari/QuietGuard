package com.bernaferrari.quietguard.platform

import androidx.compose.runtime.Composable

@Composable
actual fun rememberPhonePermissionRequester(onResult: (Boolean) -> Unit): () -> Unit = {
    onResult(false)
}
