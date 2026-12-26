package com.mohar.app.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.mohar.app.MoharApplication
import com.mohar.app.data.db.TransactionSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 100% on-device NotificationListenerService that listens for Nepali bank, wallet,
 * and SMS notifications, parses them locally, deduplicates against SMS alerts, and
 * drops auto-captured items into Mohar's Inbox / Review queue.
 */
class MoharNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    companion object {
        private val WATCHED_PACKAGE_HINTS = listOf(
            "esewa", "f1soft", "khalti", "imepay", "fonepay", "connectips", "nchl", "nepalpay",
            "nabil", "globalime", "nicasia", "everest", "standardchartered", "nimb", "nibl",
            "siddhartha", "sanima", "kumari", "prabhu", "himalayan", "laxmi", "sunrise",
            "bank", "wallet", "messaging", "mms", "sms"
        )
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn?.notification ?: return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty().trim()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty().trim()
        val body = bigText.ifBlank { text }
        if (body.length < 10) return

        val pkgLower = pkg.lowercase()
        val isWatchedPackage = WATCHED_PACKAGE_HINTS.any { pkgLower.contains(it) }
        val looksFinancial = body.contains("NPR", ignoreCase = true) ||
            body.contains("Rs.", ignoreCase = true) ||
            body.contains("NRs", ignoreCase = true) ||
            body.contains("रू")

        if (!isWatchedPackage && !looksFinancial) return

        val sender = title.ifBlank { pkg }
        val timestamp = sbn.postTime.takeIf { it > 0L } ?: System.currentTimeMillis()

        val app = application as? MoharApplication ?: return
        serviceScope.launch {
            runCatching {
                app.container.repository.ingestCapturedMessage(
                    sender = sender,
                    body = "$title $body".trim(),
                    source = TransactionSource.NOTIFICATION,
                    timestamp = timestamp
                )
            }
        }
    }
}
