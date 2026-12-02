package com.bernaferrari.quietguard.platform

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.context.GlobalContext

private fun captureFile(context: Context): File =
    File(context.getDir("data", Context.MODE_PRIVATE), "netguard.pcap")

@Composable
actual fun rememberPcapExporter(onComplete: (Boolean) -> Unit): (() -> Unit)? {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val currentOnComplete by rememberUpdatedState(onComplete)
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.tcpdump.pcap")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val success = withContext(Dispatchers.IO) {
                runCatching {
                    val source = captureFile(context)
                    check(source.isFile)
                    context.contentResolver.openOutputStream(uri, "wt")?.use { output ->
                        source.inputStream().use { input -> input.copyTo(output) }
                    } ?: error("Unable to open export destination")
                }.isSuccess
            }
            currentOnComplete(success)
        }
    }
    return { launcher.launch("quietguard.pcap") }
}

actual suspend fun deletePcapCapture(): Boolean = withContext(Dispatchers.IO) {
    val context = GlobalContext.get().get<Context>()
    val file = captureFile(context)
    !file.exists() || file.delete()
}

actual fun pcapCaptureExists(): Boolean =
    captureFile(GlobalContext.get().get<Context>()).isFile
