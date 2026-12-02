package com.bernaferrari.quietguard.service

import android.content.Context
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.bernaferrari.quietguard.Util

/** Owns registration state for telephony-driven VPN reloads. */
internal class SinkholeTelephonyMonitor(
    private val context: Context,
    private val isFirewallEnabled: () -> Boolean,
    private val usesMeteredGenerationRules: () -> Boolean,
    private val onReload: (reason: String) -> Unit,
    private val onStart: () -> Unit,
    private val onTemporaryStop: () -> Unit,
) {
    private var callStateCallback: TelephonyCallback? = null
    private var dataConnectionCallback: TelephonyCallback? = null
    private var lastGeneration: String? = null

    fun setCallStateListening(telephonyManager: TelephonyManager, enabled: Boolean) {
        if (enabled) registerCallStateListener(telephonyManager) else unregisterCallStateListener(telephonyManager)
    }

    fun startDataConnectionListener(telephonyManager: TelephonyManager) {
        if (dataConnectionCallback != null || !Util.hasPhoneStatePermission(context)) return
        val callback = object : TelephonyCallback(), TelephonyCallback.DataConnectionStateListener {
            override fun onDataConnectionStateChanged(state: Int, networkType: Int) {
                handleDataConnectionStateChanged(state)
            }
        }
        try {
            telephonyManager.registerTelephonyCallback(ContextCompat.getMainExecutor(context), callback)
            dataConnectionCallback = callback
        } catch (error: SecurityException) {
            Log.w(TAG, "Could not register data connection callback", error)
        } catch (error: UnsupportedOperationException) {
            Log.w(TAG, "Data connection callback unsupported", error)
        }
    }

    fun stop(telephonyManager: TelephonyManager) {
        unregisterCallStateListener(telephonyManager)
        unregisterDataConnectionListener(telephonyManager)
    }

    private fun handleDataConnectionStateChanged(state: Int) {
        if (state != TelephonyManager.DATA_CONNECTED) return

        val currentGeneration = Util.getNetworkGeneration(context)
        Log.i(TAG, "Data connected generation=$currentGeneration")
        if (lastGeneration == currentGeneration) return

        Log.i(TAG, "New network generation=$currentGeneration")
        lastGeneration = currentGeneration
        if (usesMeteredGenerationRules()) onReload("data connection state changed")
    }

    private fun handleCallStateChanged(state: Int) {
        Log.i(TAG, "New call state=$state")
        if (!isFirewallEnabled()) return
        if (state == TelephonyManager.CALL_STATE_IDLE) onStart() else onTemporaryStop()
    }

    private fun registerCallStateListener(telephonyManager: TelephonyManager) {
        if (callStateCallback != null || !Util.hasPhoneStatePermission(context)) return
        val callback = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
            override fun onCallStateChanged(state: Int) = handleCallStateChanged(state)
        }
        try {
            telephonyManager.registerTelephonyCallback(ContextCompat.getMainExecutor(context), callback)
            callStateCallback = callback
        } catch (error: SecurityException) {
            Log.w(TAG, "Could not register call state callback", error)
        } catch (error: UnsupportedOperationException) {
            Log.w(TAG, "Call state callback unsupported", error)
        }
    }

    private fun unregisterCallStateListener(telephonyManager: TelephonyManager) {
        val callback = callStateCallback ?: return
        try {
            telephonyManager.unregisterTelephonyCallback(callback)
        } catch (error: SecurityException) {
            Log.w(TAG, "Could not unregister call state callback", error)
        } catch (error: UnsupportedOperationException) {
            Log.w(TAG, "Call state callback unsupported", error)
        } finally {
            callStateCallback = null
        }
    }

    private fun unregisterDataConnectionListener(telephonyManager: TelephonyManager) {
        val callback = dataConnectionCallback ?: return
        try {
            telephonyManager.unregisterTelephonyCallback(callback)
        } catch (error: SecurityException) {
            Log.w(TAG, "Could not unregister data connection callback", error)
        } catch (error: UnsupportedOperationException) {
            Log.w(TAG, "Data connection callback unsupported", error)
        } finally {
            dataConnectionCallback = null
        }
    }

    private companion object {
        const val TAG = "NetGuard.Service"
    }
}
