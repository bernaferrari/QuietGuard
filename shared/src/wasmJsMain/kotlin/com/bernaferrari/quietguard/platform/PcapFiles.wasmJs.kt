package com.bernaferrari.quietguard.platform

import androidx.compose.runtime.Composable

@Composable
actual fun rememberPcapExporter(onComplete: (Boolean) -> Unit): (() -> Unit)? = null

actual suspend fun deletePcapCapture(): Boolean = false

actual fun pcapCaptureExists(): Boolean = false
