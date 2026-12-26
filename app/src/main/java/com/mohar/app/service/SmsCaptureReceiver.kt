package com.mohar.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.mohar.app.MoharApplication
import com.mohar.app.data.db.TransactionSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Optional SMS BroadcastReceiver for Nepali bank/wallet transaction alerts.
 * Gracefully skipped if user disables SMS capture or only grants Notification Access.
 */
class SmsCaptureReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (messages.isEmpty()) return

        val sender = messages.firstOrNull()?.displayOriginatingAddress.orEmpty()
        val fullBody = messages.joinToString(separator = "") { it.displayMessageBody.orEmpty() }.trim()
        val timestamp = messages.firstOrNull()?.timestampMillis?.takeIf { it > 0L } ?: System.currentTimeMillis()
        if (fullBody.length < 10) return

        val app = context.applicationContext as? MoharApplication ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = app.container.repository.preferences.getSnapshot()
                if (prefs.smsCaptureEnabled) {
                    app.container.repository.ingestCapturedMessage(
                        sender = sender,
                        body = fullBody,
                        source = TransactionSource.SMS,
                        timestamp = timestamp
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
