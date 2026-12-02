package com.bernaferrari.quietguard.platform

import org.koin.core.context.GlobalContext

actual fun appVersionLabel(): String {
    val context = org.koin.core.context.GlobalContext.get().get<android.content.Context>()
    return context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "unknown"
}
