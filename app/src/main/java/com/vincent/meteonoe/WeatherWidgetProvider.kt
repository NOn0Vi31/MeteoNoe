package com.vincent.meteonoe

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

class WeatherWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) {
            manager.updateAppWidget(id, buildViews(context, "…", "Chargement", emptyList(), emptyList()))
            refresh(context)
        }
        schedulePeriodicWork(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) refresh(context)
    }

    private fun refresh(context: Context) {
        val request = OneTimeWorkRequestBuilder<WeatherWorker>().build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "weather-refresh", ExistingWorkPolicy.REPLACE, request
        )
    }

    private fun schedulePeriodicWork(context: Context) {
        val request = PeriodicWorkRequestBuilder<WeatherWorker>(30, TimeUnit.MINUTES)
            .setConstraints(
                Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            )
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "weather-periodic", ExistingPeriodicWorkPolicy.KEEP, request
        )
    }

    companion object {
        const val ACTION_REFRESH = "com.vincent.meteonoe.REFRESH"

        fun buildViews(
            context: Context,
            temp: String,
            condition: String,
            hours: List<HourForecast>,
            alerts: List<WeatherAlert>
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_meteo)
            views.setTextViewText(R.id.tv_city, "Noé (31410)")
            views.setTextViewText(R.id.tv_temp, temp)
            views.setTextViewText(R.id.tv_condition, condition)

            val hourIds = intArrayOf(R.id.h1, R.id.h2, R.id.h3, R.id.h4)
            hourIds.forEachIndexed { i, resId ->
                if (i < hours.size) {
                    val h = hours[i]
                    views.setTextViewText(
                        resId,
                        "${h.time} ${WeatherApi.weatherEmoji(h.weatherCode)} ${h.temp.toInt()}°"
                    )
                } else {
                    views.setTextViewText(resId, "")
                }
            }

            val alert = alerts.firstOrNull()
            if (alert != null) {
                views.setTextViewText(
                    R.id.tv_alert,
                    when (alert.type) {
                        AlertType.ORAGE -> "⛈️ Orage vers ${alert.startTime}"
                        AlertType.GRESIL_HAIL -> "🧊 Orage / grêle vers ${alert.startTime}"
                        AlertType.FORT_PLUIE -> "🌧️ Fortes pluies vers ${alert.startTime}"
                        AlertType.VENT -> "💨 Vent fort"
                    }
                )
                views.setInt(R.id.alert_bar, "setBackgroundColor", 0xFFE53935.toInt())
            } else {
                views.setTextViewText(R.id.tv_alert, "Aucune alerte orage / grêle (12 h)")
                views.setInt(R.id.alert_bar, "setBackgroundColor", 0xFF2E7D32.toInt())
            }

            val refreshIntent = Intent(context, WeatherWidgetProvider::class.java).apply {
                action = ACTION_REFRESH
            }
            views.setOnClickPendingIntent(
                R.id.widget_root,
                PendingIntent.getBroadcast(
                    context, 0, refreshIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            return views
        }

        fun pushUpdate(context: Context, data: WeatherData) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, WeatherWidgetProvider::class.java)
            )
            val views = buildViews(
                context,
                "${data.temperature.toInt()}°",
                "${WeatherApi.weatherEmoji(data.weatherCode)} ${WeatherApi.weatherText(data.weatherCode)}",
                data.nextHours,
                data.alerts
            )
            manager.updateAppWidget(ids, views)

            data.alerts
                .filter {
                    it.type == AlertType.ORAGE || it.type == AlertType.GRESIL_HAIL ||
                        it.type == AlertType.VENT
                }
                .forEach { AlertNotification.notify(context, it) }
        }
    }
}

class WeatherWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return try {
            val data = WeatherApi.fetch()
            WeatherWidgetProvider.pushUpdate(applicationContext, data)
            Result.success()
        } catch (_: Exception) {
            val manager = AppWidgetManager.getInstance(applicationContext)
            val ids = manager.getAppWidgetIds(
                ComponentName(applicationContext, WeatherWidgetProvider::class.java)
            )
            manager.updateAppWidget(
                ids,
                WeatherWidgetProvider.buildViews(
                    applicationContext, "--", "Erreur réseau", emptyList(), emptyList()
                )
            )
            Result.retry()
        }
    }
}
