package com.televault.aakif.system

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.televault.aakif.MainActivity
import com.televault.aakif.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Ultra-lightweight XML AppWidgetProvider + RemoteViews (zero Jetpack Glance bloat)
 * displaying live TeleVault backup status and one-tap launch/sync shortcut.
 */
class TeleVaultStatusWidget : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        appWidgetIds.forEach { widgetId ->
            updateWidgetView(context, appWidgetManager, widgetId, "Tap to open & sync")
        }
    }

    companion object {
        fun refreshAll(context: Context, lastBackupTimestampMillis: Long, linked: Boolean) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, TeleVaultStatusWidget::class.java))
            if (ids.isEmpty()) return
            val subtitle = when {
                !linked -> "Sign in to Telegram"
                lastBackupTimestampMillis > 0L -> "Backed up ${SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(lastBackupTimestampMillis))}"
                else -> "Unlimited cloud ready"
            }
            ids.forEach { updateWidgetView(context, manager, it, subtitle) }
        }

        private fun updateWidgetView(
            context: Context,
            manager: AppWidgetManager,
            widgetId: Int,
            subtitle: String
        ) {
            val intent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val pi = PendingIntent.getActivity(
                context,
                widgetId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val views = RemoteViews(context.packageName, R.layout.widget_televault_status).apply {
                setTextViewText(R.id.widget_status_subtitle, subtitle)
                setOnClickPendingIntent(R.id.widget_root_container, pi)
            }
            manager.updateAppWidget(widgetId, views)
        }
    }
}
