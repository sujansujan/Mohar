package com.mohar.app.service

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * Optional weekly local WorkManager reminder prompting the user to import their latest
 * bank PDF/CSV statement or reconcile physical cash before small spends are forgotten.
 */
class WeeklyCheckInWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        MoharNotificationHelper.postWeeklyCheckIn(applicationContext)
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "mohar_weekly_reconcile_nudge"

        fun setEnabled(context: Context, enabled: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (enabled) {
                val request = PeriodicWorkRequestBuilder<WeeklyCheckInWorker>(
                    7, TimeUnit.DAYS
                )
                    .setInitialDelay(7, TimeUnit.DAYS)
                    .build()
                wm.enqueueUniquePeriodicWork(
                    WORK_NAME,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    request
                )
            } else {
                wm.cancelUniqueWork(WORK_NAME)
            }
        }
    }
}
