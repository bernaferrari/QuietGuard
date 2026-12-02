package com.bernaferrari.quietguard.ui.components

import com.bernaferrari.quietguard.ui.icons.MaterialSymbols



import com.bernaferrari.quietguard.ui.icons.Icon
import com.bernaferrari.quietguard.ui.icons.MaterialIcon

import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class AppIconKey(
    val packageName: String,
    val densityDpi: Int,
    val uiMode: Int,
    val layoutDirection: Int,
)

private object AppIconCache {
    private val states = LruCache<AppIconKey, Drawable.ConstantState>(96)

    fun get(key: AppIconKey): Drawable.ConstantState? = states.get(key)

    fun put(key: AppIconKey, state: Drawable.ConstantState) {
        states.put(key, state)
    }

    fun clear() {
        states.evictAll()
    }
}

fun clearAppIconCache() = AppIconCache.clear()

@Composable
actual fun AppIcon(
    packageName: String?,
    displayName: String?,
    modifier: Modifier,
    size: Dp,
    cornerRadius: Dp,
    contentDescription: String?,
    fallbackIcon: MaterialIcon?,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val shape = RoundedCornerShape(cornerRadius)
    val icon = fallbackIcon ?: MaterialSymbols.Filled.Apps
    val cacheKey =
        packageName?.let {
            AppIconKey(
                packageName = it,
                densityDpi = configuration.densityDpi,
                uiMode = configuration.uiMode,
                layoutDirection = configuration.layoutDirection,
            )
        }
    val drawableState = produceState<Drawable?>(initialValue = null, cacheKey, density) {
        val key = cacheKey
        if (key == null) {
            value = null
            return@produceState
        }
        value =
            withContext(Dispatchers.IO) {
                runCatching {
                        val cached = AppIconCache.get(key)
                        val constant =
                            cached
                                ?: context.packageManager
                                    .getApplicationIcon(key.packageName)
                                    .constantState
                                    ?.also { AppIconCache.put(key, it) }
                        constant?.newDrawable(context.resources)?.mutate()
                    }
                    .getOrNull()
            }
    }

    val drawable = drawableState.value
    if (drawable == null) {
        Surface(
            modifier = modifier.size(size),
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    icon = icon,
                    contentDescription = contentDescription,
                    modifier = Modifier.size(size / 2f),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    } else {
        AsyncImage(
            model =
                ImageRequest.Builder(context)
                    .data(drawable)
                    .crossfade(true)
                    .build(),
            contentDescription = contentDescription,
            modifier = modifier.size(size).clip(shape),
        )
    }
}
