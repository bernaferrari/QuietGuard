package com.bernaferrari.quietguard.platform

import androidx.compose.runtime.Composable

@Composable
expect fun rememberPcapExporter(onComplete: (Boolean) -> Unit): (() -> Unit)?

expect suspend fun deletePcapCapture(): Boolean

expect fun pcapCaptureExists(): Boolean
