package com.mohar.app.service

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mohar.app.data.db.MoharDatabase
import com.mohar.app.util.bsdate.BsDateConverter
import com.mohar.app.util.bsdate.CalendarMode
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/**
 * Local WorkManager worker that checks recurring Nepali bills (Rent, NEA, Khanepani, ISP, SIP)
 * daily and fires an on-device reminder notification when a bill is upcoming or due.
 */
class RecurringBillReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val db = MoharDatabase.getInstance(applicationContext)
        val billDao = db.recurringBillDao()
        val activeBills = billDao.getActiveOnce()

        val todayAd = LocalDate.now(BsDateConverter.NEPAL_ZONE)
        val todayBs = BsDateConverter.adToBs(todayAd)

        for (bill in activeBills) {
            val (currentYear, currentMonth, currentDay) = when (bill.calendarMode) {
                CalendarMode.BS -> Triple(todayBs.year, todayBs.month, todayBs.day)
                CalendarMode.AD -> Triple(todayAd.year, todayAd.monthValue, todayAd.dayOfMonth)
            }
            val periodKey = "%s-%04d-%02d".format(bill.calendarMode.name, currentYear, currentMonth)
            if (bill.lastPaidPeriodKey == periodKey || bill.lastRemindedPeriodKey == periodKey) {
                continue
            }

            val daysUntilDue = bill.dayOfMonth - currentDay
            if (daysUntilDue in 0..bill.reminderDaysBefore) {
                val dueLabel = when (daysUntilDue) {
                    0 -> "Due today"
                    1 -> "Due tomorrow"
                    else -> "Due in $daysUntilDue days"
                }
                MoharNotificationHelper.postBillReminder(
                    context = applicationContext,
                    notificationId = (bill.id.hashCode() and 0x7FFFFFFF),
                    title = bill.title,
                    amountPaisa = bill.amountPaisa,
                    dueText = dueLabel
                )
                billDao.upsert(bill.copy(lastRemindedPeriodKey = periodKey))
            }
        }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "mohar_recurring_bill_reminders"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<RecurringBillReminderWorker>(
                12, TimeUnit.HOURS
            ).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
