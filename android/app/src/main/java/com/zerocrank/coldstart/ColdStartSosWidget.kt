package com.zerocrank.coldstart

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

class ColdStartSosWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    companion object {
        const val EXTRA_OPEN_SOS = "com.zerocrank.coldstart.OPEN_SOS"
        private const val PREFS_NAME = "coldstart_widget"
        private const val KEY_RISK_TEXT = "risk_text"

        fun saveLastRisk(context: Context, score: Int, level: String) {
            val label = when (level.uppercase()) {
                "HIGH" -> "High Risk"
                "MEDIUM" -> "Medium Risk"
                else -> "Low Risk"
            }
            val text = "$score/100 · $label"
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_RISK_TEXT, text)
                .apply()

            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, ColdStartSosWidget::class.java))
            for (id in ids) updateWidget(context, manager, id)
        }

        private fun updateWidget(context: Context, manager: AppWidgetManager, appWidgetId: Int) {
            val riskText = context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_RISK_TEXT, "78/100 · High Risk")
                ?: "78/100 · High Risk"

            val sosIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_SOS, true)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                appWidgetId,
                sosIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val views = RemoteViews(context.packageName, R.layout.widget_coldstart_sos).apply {
                setTextViewText(R.id.widget_risk_text, riskText)
                setOnClickPendingIntent(R.id.widget_sos_button, pendingIntent)
            }
            manager.updateAppWidget(appWidgetId, views)
        }
    }
}
