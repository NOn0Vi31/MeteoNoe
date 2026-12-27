package com.vincent.meteonoe

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

object AlertNotification {

    private const val CHANNEL_ID = "meteo_noe_alertes"
    private const val NOTIF_ID = 1001

    fun notify(context: Context, alert: WeatherAlert) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) return

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                CHANNEL_ID, "Alertes orage / grêle", NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "Alertes météo pour Noé (31410)" }
            nm.createNotificationChannel(channel)
        }

        val intent = Intent(Intent.ACTION_VIEW).apply {
            data = android.net.Uri.parse(
                "https://www.meteofrance.com/previsions-meteo-france/noe/31410"
            )
        }
        val pending = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = when (alert.type) {
            AlertType.GRESIL_HAIL -> "🧊 Noé : risque de grêle"
            AlertType.ORAGE -> "⛈️ Noé : orage en approche"
            AlertType.VENT -> "💨 Noé : vent fort (rafales > 80 km/h)"
            else -> "🌧️ Noé : fortes précipitations"
        }

        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(alert.description)
            .setStyle(NotificationCompat.BigTextStyle().bigText(alert.description))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

        nm.notify(NOTIF_ID, notif)
    }
}
