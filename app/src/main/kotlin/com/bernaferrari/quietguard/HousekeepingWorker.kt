package com.bernaferrari.quietguard

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.bernaferrari.quietguard.data.PreferenceKeys
import com.bernaferrari.quietguard.data.preferences
import com.bernaferrari.quietguard.service.ReleaseUpdateChecker
import com.bernaferrari.quietguard.service.SinkholeNotifications
import com.bernaferrari.quietguard.service.UpdateCheckStatus
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class HousekeepingWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result =
        withContext(Dispatchers.IO) {
            try {
                val prefs = applicationContext.preferences()
                val dao = AndroidFirewallDatabase.getInstance(applicationContext).dao
                val retentionDays =
                    (prefs.getString("log_retention_days", "3")?.toIntOrNull() ?: 3).coerceIn(0, 365)
                if (retentionDays > 0) {
                    val cutoff = Date().time - retentionDays * DAY_MS
                    dao.deleteLogsBefore(cutoff)
                    dao.pruneAccessHistory(cutoff)
                }
                dao.cleanupDns(Date().time)

                if (
                    !BuildConfig.PLAY_STORE_RELEASE &&
                        prefs.getBoolean(PreferenceKeys.UPDATE_CHECK, PreferenceKeys.UPDATE_CHECK_DEFAULT)
                ) {
                    val result =
                        ReleaseUpdateChecker.check(
                            apiUrl = BuildConfig.GITHUB_LATEST_API,
                            currentVersion = Util.getSelfVersionName(applicationContext),
                        )
                    if (
                        result.status == UpdateCheckStatus.available &&
                            result.assetName != null &&
                            result.releaseUrl != null
                    ) {
                        SinkholeNotifications(applicationContext, prefs)
                            .showUpdate(result.assetName, result.releaseUrl)
                    }
                }
                Result.success()
            } catch (error: Exception) {
                Log.w(TAG, "Housekeeping failed", error)
                Result.retry()
            }
        }

    private companion object {
        const val TAG = "NetGuard.Housekeeping"
        const val DAY_MS = 24L * 3600L * 1000L
    }
}
