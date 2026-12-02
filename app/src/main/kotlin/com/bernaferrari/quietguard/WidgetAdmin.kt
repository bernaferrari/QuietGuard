package com.bernaferrari.quietguard

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import com.bernaferrari.quietguard.data.preferences
import com.bernaferrari.quietguard.data.PreferenceKeys

class WidgetAdmin : ReceiverAutostart() {
    override fun onReceive(context: Context, intent: Intent?) {
        super.onReceive(context, intent)

        Log.i(TAG, "Received $intent")
        Util.logExtras(intent)

        val vs =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
        if (vs != null && vs.hasVibrator()) {
            vs.vibrate(VibrationEffect.createOneShot(50, VibrationEffect.DEFAULT_AMPLITUDE))
        }

        try {
            when (intent?.action) {
                INTENT_ON -> {
                    cancelAutoEnable(context)
                    ServiceSinkhole.start("widget", context)
                    Widgets.updateFirewall(context)
                }

                INTENT_OFF -> disableWithAutoEnable(context, "widget")

                INTENT_LOCKDOWN_ON,
                INTENT_LOCKDOWN_OFF -> {
                    val lockdown = INTENT_LOCKDOWN_ON == intent.action
                    context.preferences().putBoolean("lockdown", lockdown)
                    ServiceSinkhole.reload("widget", context, false)
                    Widgets.updateLockdown(context)
                }
            }
        } catch (ex: Throwable) {
            Log.e(TAG, ex.toString() + "\n" + Log.getStackTraceString(ex))
        }
    }

    companion object {
        private const val TAG = "NetGuard.Widget"

        private fun enableAlarm(context: Context): PendingIntent {
            val intent = Intent(INTENT_ON).setPackage(context.packageName)
            return PendingIntentCompat.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT)
        }

        fun cancelAutoEnable(context: Context) {
            val alarms = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            alarms.cancel(enableAlarm(context))
        }

        fun disableWithAutoEnable(context: Context, reason: String) {
            val prefs = context.preferences()
            val alarms = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val alarm = enableAlarm(context)
            alarms.cancel(alarm)
            prefs.putBoolean(PreferenceKeys.ENABLED, false)
            ServiceSinkhole.stop(reason, context, false)
            val minutes = prefs.getString(PreferenceKeys.AUTO_ENABLE, "0")?.toIntOrNull() ?: 0
            if (minutes > 0) {
                alarms.setAndAllowWhileIdle(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    SystemClock.elapsedRealtime() + minutes * 60_000L,
                    alarm,
                )
            }
            Widgets.updateFirewall(context)
        }

        const val INTENT_ON = "com.bernaferrari.quietguard.ON"
        const val INTENT_OFF = "com.bernaferrari.quietguard.OFF"
        const val INTENT_LOCKDOWN_ON = "com.bernaferrari.quietguard.LOCKDOWN_ON"
        const val INTENT_LOCKDOWN_OFF = "com.bernaferrari.quietguard.LOCKDOWN_OFF"
    }
}
