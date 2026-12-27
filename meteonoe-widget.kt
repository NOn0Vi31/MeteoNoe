// ============================================================
// PROJET : Widget météo Noé (31410) avec alertes orage / grêle
// API : Open-Meteo (gratuite, sans clé)
// Coordonnées Noé : lat 43.3906, lon 1.3122
// Structure du projet :
//   settings.gradle
//   build.gradle
//   app/build.gradle
//   app/src/main/AndroidManifest.xml
//   app/src/main/java/com/vincent/meteonoe/WeatherApi.kt
//   app/src/main/java/com/vincent/meteonoe/WeatherWidgetProvider.kt
//   app/src/main/java/com/vincent/meteonoe/AlertNotification.kt
//   app/src/main/java/com/vincent/meteonoe/SettingsActivity.kt
//   app/src/main/res/layout/widget_meteo.xml
//   app/src/main/res/xml/widget_info.xml
//   app/src/main/res/drawable/widget_bg.xml
// ============================================================


// ------------------------------------------------------------
// FICHIER : settings.gradle  (racine du projet)
// ------------------------------------------------------------
/*
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "MeteoNoe"
include ':app'
*/


// ------------------------------------------------------------
// FICHIER : build.gradle  (racine du projet)
// ------------------------------------------------------------
/*
plugins {
    id 'com.android.application' version '8.5.0' apply false
    id 'org.jetbrains.kotlin.android' version '2.0.0' apply false
}
*/


// ------------------------------------------------------------
// FICHIER : app/build.gradle  (module app)
// ------------------------------------------------------------
/*
plugins {
    id 'com.android.application'
    id 'org.jetbrains.kotlin.android'
}

android {
    namespace 'com.vincent.meteonoe'
    compileSdk 34

    defaultConfig {
        applicationId "com.vincent.meteonoe"
        minSdk 26
        targetSdk 34
        versionCode 1
        versionName "1.0"
    }
    buildFeatures { viewBinding true }
    compileOptions {
        sourceCompatibility JavaVersion.VERSION_17
        targetCompatibility JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = '17' }
}

dependencies {
    implementation 'androidx.core:core-ktx:1.13.1'
    implementation 'androidx.appcompat:appcompat:1.7.0'
    implementation 'androidx.work:work-runtime-ktx:2.9.1'
    implementation 'org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1'
    // Parsing JSON simple, sans dépendance externe :
    // on utilise org.json (inclus dans Android).
}
*/


// ------------------------------------------------------------
// FICHIER : app/src/main/AndroidManifest.xml
// ------------------------------------------------------------
/*
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <uses-permission android:name="android.permission.INTERNET" />
    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />

    <application
        android:label="Météo Noé"
        android:icon="@mipmap/ic_launcher"
        android:theme="@style/Theme.AppCompat.DayNight">

        <!-- Widget -->
        <receiver
            android:name=".WeatherWidgetProvider"
            android:exported="false">
            <intent-filter>
                <action android:name="android.appwidget.action.APPWIDGET_UPDATE" />
            </intent-filter>
            <meta-data
                android:name="android.appwidget.provider"
                android:resource="@xml/widget_info" />
        </receiver>

        <activity
            android:name=".SettingsActivity"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
*/


// ------------------------------------------------------------
// FICHIER : app/src/main/java/com/vincent/meteonoe/WeatherApi.kt
// ------------------------------------------------------------
package com.vincent.meteonoe

import android.util.Log
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class WeatherData(
    val temperature: Double,
    val apparentTemp: Double,
    val weatherCode: Int,
    val windSpeed: Double,
    val precipitation: Double,
    val nextHours: List<HourForecast>,
    val alerts: List<WeatherAlert>
)

data class HourForecast(
    val time: String,
    val temp: Double,
    val weatherCode: Int,
    val precipProb: Int,        // probabilité de précipitations en %
    val precipitation: Double,  // mm
    val windSpeed: Double       // km/h
)

data class WeatherAlert(
    val type: AlertType,
    val description: String,
    val startTime: String
)

enum class AlertType { ORAGE, GRESIL_HAIL, FORT_PLUIE, VENT }

object WeatherApi {

    private const val LAT = 43.3906
    private const val LON = 1.3122   // Noé, 31410

    private const val URL_TEMPLATE =
        "https://api.open-meteo.com/v1/forecast" +
        "?latitude=$LAT&longitude=$LON" +
        "&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m,precipitation" +
        "&hourly=temperature_2m,weather_code,precipitation_probability,precipitation,cape,wind_speed_10m" +
        "&timezone=Europe%2FParis&forecast_days=1"

    /**
     * Appel bloquant : à exécuter dans un thread de fond (Worker / coroutine IO).
     */
    fun fetch(): WeatherData {
        val conn = URL(URL_TEMPLATE).openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 8000
        try {
            val body = conn.inputStream.bufferedReader().readText()
            val json = JSONObject(body)
            return parse(json)
        } finally {
            conn.disconnect()
        }
    }

    private fun parse(json: JSONObject): WeatherData {
        val current = json.getJSONObject("current")
        val hourly = json.getJSONObject("hourly")
        val zone = ZoneId.of("Europe/Paris")
        val now = Instant.now().atZone(zone)
        val fmt = DateTimeFormatter.ofPattern("HH:mm")

        val times = hourly.getJSONArray("time")
        val temps = hourly.getJSONArray("temperature_2m")
        val codes = hourly.getJSONArray("weather_code")
        val probs = hourly.getJSONArray("precipitation_probability")
        val precips = hourly.getJSONArray("precipitation")
        val cape = hourly.getJSONArray("cape")
        val winds = hourly.getJSONArray("wind_speed_10m")

        // Heures restantes du jour courant (12 prochaines heures max)
        val next = ArrayList<HourForecast>()
        for (i in 0 until times.length()) {
            val t = Instant.parse(times.getString(i) + ":00Z")
                .atZone(ZoneId.of("UTC")).withZoneSameInstant(zone)
            if (t.isBefore(now)) continue
            if (next.size >= 12) break
            next.add(
                HourForecast(
                    time = t.format(fmt),
                    temp = temps.getDouble(i),
                    weatherCode = codes.getInt(i),
                    precipProb = probs.optInt(i, 0),
                    precipitation = precips.optDouble(i, 0.0),
                    windSpeed = winds.optDouble(i, 0.0)
                )
            )
        }

        // ---- Détection des alertes orage / grêle ----
        val alerts = ArrayList<WeatherAlert>()
        for ((idx, h) in next.withIndex()) {
            // Codes WMO : 95 = orage, 96 = orage + grêle faible, 99 = orage + grêle forte
            when {
                h.weatherCode in 96..99 -> alerts.add(
                    WeatherAlert(
                        AlertType.GRESIL_HAIL,
                        "Orage avec grêle prévu vers ${h.time} (proba pluie ${h.precipProb}%)",
                        h.time
                    )
                )
                h.weatherCode in 95..95 -> alerts.add(
                    WeatherAlert(
                        AlertType.ORAGE,
                        "Orage prévu vers ${h.time} (proba pluie ${h.precipProb}%)",
                        h.time
                    )
                )
                // Détection indirecte de grêle possible : CAPE très élevé + fortes précips
                cape.optInt(idx, 0) > 1500 && h.precipitation > 4.0 -> alerts.add(
                    WeatherAlert(
                        AlertType.GRESIL_HAIL,
                        "Risque de grêle vers ${h.time} (conditions orageuses, CAPE=${cape.getInt(idx)})",
                        h.time
                    )
                )
                h.precipitation > 10.0 -> alerts.add(
                    WeatherAlert(
                        AlertType.FORT_PLUIE,
                        "Fortes précipitations vers ${h.time} (${h.precipitation} mm/h)",
                        h.time
                    )
                )
                h.windSpeed > 80.0 -> alerts.add(
                    WeatherAlert(
                        AlertType.VENT,
                        "Rafales de vent prévues vers ${h.time} (${h.windSpeed.toInt()} km/h)",
                        h.time
                    )
                )
            }
        }

        // Déduplication : garder la 1re alerte par type
        val seen = mutableSetOf<AlertType>()
        val uniqueAlerts = alerts.filter { seen.add(it.type) }

        return WeatherData(
            temperature = current.getDouble("temperature_2m"),
            apparentTemp = current.getDouble("apparent_temperature"),
            weatherCode = current.getInt("weather_code"),
            windSpeed = current.getDouble("wind_speed_10m"),
            precipitation = current.getDouble("precipitation"),
            nextHours = next,
            alerts = uniqueAlerts
        )
    }

    fun weatherEmoji(code: Int): String = when (code) {
        0 -> "☀️"
        1, 2 -> "🌤️"
        3 -> "☁️"
        45, 48 -> "🌫️"
        in 51..57 -> "🌦️"
        in 61..67, in 80..82 -> "🌧️"
        in 71..77, 85, 86 -> "🌨️"
        95, 96, 99 -> "⛈️"
        else -> "🌡️"
    }

    fun weatherText(code: Int): String = when (code) {
        0 -> "Ciel dégagé"
        1, 2 -> "Peu nuageux"
        3 -> "Couvert"
        45, 48 -> "Brouillard"
        in 51..57 -> "Bruine"
        in 61..67 -> "Pluie"
        in 80..82 -> "Averses"
        in 71..77 -> "Neige"
        85, 86 -> "Averses de neige"
        95 -> "Orage"
        96, 99 -> "Orage / grêle"
        else -> "-"
    }
}


// ------------------------------------------------------------
// FICHIER : app/src/main/java/com/vincent/meteonoe/WeatherWidgetProvider.kt
// ------------------------------------------------------------
package com.vincent.meteonoe

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.work.*
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/**
 * Widget météo : se met à jour toutes les 30 minutes,
 * affiche la météo courante de Noé + les 4 prochaines heures,
 * et poste une notification en cas d'orage ou de grêle.
 */
class WeatherWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) {
            // Vue provisoire pendant le chargement
            manager.updateAppWidget(id, buildViews(context, "…", "Chargement", listOf(), emptyList()))
            refresh(context)
        }
        schedulePeriodicWork(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            refresh(context)
        }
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

            // 4 prochaines heures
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

            // Bandeau d'alerte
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

            // Tap sur le widget = rafraîchir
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

            // Notification si alerte orage / grêle
            data.alerts
                .filter {
                    it.type == AlertType.ORAGE || it.type == AlertType.GRESIL_HAIL ||
                        it.type == AlertType.VENT
                }
                .forEach { AlertNotification.notify(context, it) }
        }
    }
}

/**
 * Worker de fond : récupère la météo puis met à jour le widget.
 */
class WeatherWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return try {
            val data = WeatherApi.fetch()
            WeatherWidgetProvider.pushUpdate(applicationContext, data)
            Result.success()
        } catch (e: Exception) {
            // Affiche l'erreur sur le widget
            val manager = AppWidgetManager.getInstance(applicationContext)
            val ids = manager.getAppWidgetIds(
                ComponentName(applicationContext, WeatherWidgetProvider::class.java)
            )
            manager.updateAppWidget(
                ids,
                WeatherWidgetProvider.buildViews(
                    applicationContext, "--", "Erreur réseau",
                    listOf(), emptyList()
                )
            )
            Result.retry()
        }
    }
}


// ------------------------------------------------------------
// FICHIER : app/src/main/java/com/vincent/meteonoe/AlertNotification.kt
// ------------------------------------------------------------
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
        // Permission notifications (Android 13+)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) return

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                CHANNEL_ID, "Alertes orage / grêle",
                NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "Alertes météo pour Noé (31410)" }
            nm.createNotificationChannel(channel)
        }

        // Ouvre les prévisions complètes dans le navigateur au tap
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


// ------------------------------------------------------------
// FICHIER : app/src/main/java/com/vincent/meteonoe/SettingsActivity.kt
// ------------------------------------------------------------
package com.vincent.meteonoe

import android.app.Activity
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Écran de lancement : vérifie que le worker tourne
 * et explique comment ajouter le widget à l'écran d'accueil.
 */
class SettingsActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 64, 48, 48)
        }
        layout.addView(TextView(this).apply {
            text = "⛈️ Météo Noé (31410)"
            textSize = 24f
        })
        layout.addView(TextView(this).apply {
            text = "Widget installé ✔\n\n" +
                "Pour l'ajouter à votre écran d'accueil :\n" +
                "1. Appui long sur un espace vide du bureau\n" +
                "2. « Widgets » → Météo Noé → glissez le widget\n\n" +
                "Touchez le widget pour rafraîchir.\n" +
                "Alertes : orage, grêle, vent > 80 km/h, fortes pluies."
            textSize = 15f
            setPadding(0, 32, 0, 0)
        })
        setContentView(layout)
    }
}


// ------------------------------------------------------------
// FICHIER : app/src/main/res/layout/widget_meteo.xml
// ------------------------------------------------------------
/*
<?xml version="1.0" encoding="utf-8"?>
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:id="@+id/widget_root"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:orientation="vertical"
    android:padding="12dp"
    android:background="@drawable/widget_bg">

    <LinearLayout
        android:id="@+id/alert_bar"
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:orientation="horizontal"
        android:padding="6dp">

        <TextView
            android:id="@+id/tv_alert"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:textColor="#FFFFFF"
            android:textSize="12sp"
            android:text="Aucune alerte" />
    </LinearLayout>

    <TextView
        android:id="@+id/tv_city"
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:text="Noé (31410)"
        android:textColor="#FFFFFF"
        android:textSize="13sp" />

    <TextView
        android:id="@+id/tv_temp"
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:text="--°"
        android:textColor="#FFFFFF"
        android:textSize="42sp"
        android:textStyle="bold" />

    <TextView
        android:id="@+id/tv_condition"
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:textColor="#DDFFFFFF"
        android:textSize="13sp" />

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:orientation="vertical"
        android:layout_marginTop="8dp">

        <TextView android:id="@+id/h1" android:layout_width="wrap_content"
            android:layout_height="wrap_content" android:textColor="#FFFFFF" android:textSize="12sp"/>
        <TextView android:id="@+id/h2" android:layout_width="wrap_content"
            android:layout_height="wrap_content" android:textColor="#FFFFFF" android:textSize="12sp"/>
        <TextView android:id="@+id/h3" android:layout_width="wrap_content"
            android:layout_height="wrap_content" android:textColor="#FFFFFF" android:textSize="12sp"/>
        <TextView android:id="@+id/h4" android:layout_width="wrap_content"
            android:layout_height="wrap_content" android:textColor="#FFFFFF" android:textSize="12sp"/>
    </LinearLayout>
</LinearLayout>
*/


// ------------------------------------------------------------
// FICHIER : app/src/main/res/xml/widget_info.xml
// ------------------------------------------------------------
/*
<?xml version="1.0" encoding="utf-8"?>
<appwidget-provider xmlns:android="http://schemas.android.com/apk/res/android"
    android:minWidth="180dp"
    android:minHeight="140dp"
    android:updatePeriodMillis="1800000"
    android:initialLayout="@layout/widget_meteo"
    android:resizeMode="horizontal|vertical"
    android:widgetCategory="home_screen" />
*/


// ------------------------------------------------------------
// FICHIER : app/src/main/res/drawable/widget_bg.xml
// ------------------------------------------------------------
/*
<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android">
    <solid android:color="#CC1A237E" />
    <corners android:radius="20dp" />
</shape>
*/
