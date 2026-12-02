package com.bernaferrari.quietguard

import com.bernaferrari.quietguard.shared.R

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.bernaferrari.quietguard.data.preferences
import com.bernaferrari.quietguard.platform.ProtectionState
import com.bernaferrari.quietguard.platform.ProtectionStateReporter

class FirewallWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            FirewallWidgetContent()
        }
    }
}

@Composable
private fun FirewallWidgetContent() {
    val context = LocalContext.current
    val enabled = context.preferences().getBoolean("enabled", false)
    val label = context.getString(ProtectionStateReporter.state.value.labelResource())
    val action =
        if (enabled) {
            actionRunCallback<ToggleFirewallAction>()
        } else {
            actionStartActivity(ActivityMain.createEnableFirewallIntent(context))
        }
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .padding(12.dp)
            .clickable(action),
    ) {
        Text(
            text = label,
            style = TextStyle(),
        )
    }
}

internal fun ProtectionState.labelResource(): Int =
    when (this) {
        ProtectionState.Active -> R.string.widget_firewall_enabled
        ProtectionState.Updating -> R.string.protection_updating
        ProtectionState.Paused -> R.string.protection_paused
        ProtectionState.NeedsAttention -> R.string.protection_needs_attention
        ProtectionState.Off -> R.string.widget_firewall_disabled
    }

class FirewallWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FirewallWidget()
}

class ToggleFirewallAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val enabled = context.preferences().getBoolean("enabled", false)
        if (enabled) {
            WidgetAdmin.disableWithAutoEnable(context, "widget")
        }
    }
}
