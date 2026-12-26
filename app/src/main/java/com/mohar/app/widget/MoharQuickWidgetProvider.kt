package com.mohar.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.mohar.app.MainActivity
import com.mohar.app.R
import com.mohar.app.util.bsdate.BsDateConverter

/**
 * Lightweight Home Screen Widget for 1-tap physical cash logging & receipt scanning.
 */
class MoharQuickWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    companion object {
        fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_mohar_quick)
            val todayBs = BsDateConverter.epochMillisToBsDate(System.currentTimeMillis())
            views.setTextViewText(R.id.widget_bs_date, todayBs.toShortDisplayString())

            views.setOnClickPendingIntent(
                R.id.widget_btn_cash,
                launchPendingIntent(context, MainActivity.DEST_ADD_CASH, 101)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_scan,
                launchPendingIntent(context, MainActivity.DEST_SCAN_BILL, 102)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_entry,
                launchPendingIntent(context, MainActivity.DEST_ADD_ENTRY, 103)
            )

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        private fun launchPendingIntent(
            context: Context,
            destination: String,
            requestCode: Int
        ): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_LAUNCH_DESTINATION, destination)
            }
            return PendingIntent.getActivity(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
