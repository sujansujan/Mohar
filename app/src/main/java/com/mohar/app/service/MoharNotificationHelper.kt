package com.mohar.app.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.mohar.app.MainActivity
import com.mohar.app.R
import com.mohar.app.util.CurrencyFormatter

object MoharNotificationHelper {

    private const val CHANNEL_BUDGETS = "mohar_budget_alerts"
    private const val CHANNEL_BILLS = "mohar_bill_reminders"
    private const val CHANNEL_CAPTURE = "mohar_capture_inbox"

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channels = listOf(
            NotificationChannel(
                CHANNEL_BUDGETS,
                "Budget Alerts",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Local warnings when monthly spending reaches 80% or 100% of your budget."
            },
            NotificationChannel(
                CHANNEL_BILLS,
                "Recurring Bill Reminders",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Local reminders for monthly rent, ISP, NEA electricity, and SIP bills."
            },
            NotificationChannel(
                CHANNEL_CAPTURE,
                "Auto-Captured Transactions",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Quiet summary when bank/wallet transactions arrive for review."
            }
        )
        channels.forEach { manager.createNotificationChannel(it) }
    }

    fun postBudgetAlert(
        context: Context,
        notificationId: Int,
        label: String,
        percent: Int,
        spentPaisa: Long,
        limitPaisa: Long
    ) {
        if (!canPostNotifications(context)) return
        ensureChannels(context)

        val title = if (percent >= 100) {
            "Budget exceeded: $label"
        } else {
            "Budget warning ($percent%): $label"
        }
        val body = "${CurrencyFormatter.formatPaisa(spentPaisa)} spent of ${CurrencyFormatter.formatPaisa(limitPaisa)} limit."
        post(context, CHANNEL_BUDGETS, notificationId, title, body)
    }

    fun postBillReminder(
        context: Context,
        notificationId: Int,
        title: String,
        amountPaisa: Long,
        dueText: String
    ) {
        if (!canPostNotifications(context)) return
        ensureChannels(context)

        val body = "${CurrencyFormatter.formatPaisa(amountPaisa)} · $dueText"
        post(context, CHANNEL_BILLS, notificationId, "Bill Due: $title", body)
    }

    fun postWeeklyCheckIn(context: Context) {
        if (!canPostNotifications(context)) return
        ensureChannels(context)

        post(
            context = context,
            channelId = CHANNEL_BILLS,
            id = 908301,
            title = "Weekly Ledger Check-in",
            body = "Drop this week's bank statement or reconcile cash to catch any missed SMS."
        )
    }

    private fun post(
        context: Context,
        channelId: String,
        id: Int,
        title: String,
        body: String
    ) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(id, notification)
        }
    }

    private fun canPostNotifications(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }
}
