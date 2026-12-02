package com.bernaferrari.quietguard

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

object WorkScheduler {
    private const val WORK_WATCHDOG = "netguard_watchdog"
    private const val WORK_HOUSEKEEPING = "netguard_housekeeping"

    fun scheduleHousekeeping(context: Context) {
        val wm = WorkManager.getInstance(context)
        wm.cancelUniqueWork(WORK_WATCHDOG)
        val request =
            PeriodicWorkRequestBuilder<HousekeepingWorker>(12, TimeUnit.HOURS)
                .setConstraints(Constraints.NONE)
                .build()

        wm.enqueueUniquePeriodicWork(WORK_HOUSEKEEPING, ExistingPeriodicWorkPolicy.UPDATE, request)
    }
}
