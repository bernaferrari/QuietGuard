package com.bernaferrari.quietguard

import android.app.PendingIntent
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.util.Log
import com.bernaferrari.quietguard.data.PreferenceKeys
import com.bernaferrari.quietguard.data.preferences
import com.bernaferrari.quietguard.platform.ProtectionState
import com.bernaferrari.quietguard.platform.ProtectionStateReporter

class ServiceTileMain : PreferenceTileService() {
    override val logTag: String = TAG
    override val watchedKeys: Set<String> = setOf(PreferenceKeys.ENABLED)

    override fun updateTileState() {
        val protection = ProtectionStateReporter.state.value
        val tile = qsTile
        if (tile != null) {
            tile.state = when (protection) {
                ProtectionState.Active -> Tile.STATE_ACTIVE
                ProtectionState.Updating -> Tile.STATE_UNAVAILABLE
                else -> Tile.STATE_INACTIVE
            }
            tile.subtitle = getString(protection.labelResource())
            tile.icon = securityIcon()
            tile.updateTile()
        }
    }

    override fun onClick() {
        Log.i(TAG, "Click")

        when (ProtectionStateReporter.state.value) {
            ProtectionState.Active -> WidgetAdmin.disableWithAutoEnable(this, "tile")
            ProtectionState.Updating -> return
            ProtectionState.Off -> openEnableFirewall()
            ProtectionState.Paused, ProtectionState.NeedsAttention -> {
                if (preferences().getBoolean(ActivityMain.VPN_DISCLOSURE_ACCEPTED, false) &&
                    VpnService.prepare(this) == null
                ) {
                    WidgetAdmin.cancelAutoEnable(this)
                    ServiceSinkhole.start("tile", this)
                } else {
                    openEnableFirewall()
                }
            }
        }
    }

    private fun openEnableFirewall() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val launch = PendingIntent.getActivity(
                this,
                0,
                ActivityMain.createEnableFirewallIntent(this),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            startActivityAndCollapse(launch)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(ActivityMain.createEnableFirewallIntent(this))
        }
    }

    companion object {
        private const val TAG = "NetGuard.TileMain"
    }
}
