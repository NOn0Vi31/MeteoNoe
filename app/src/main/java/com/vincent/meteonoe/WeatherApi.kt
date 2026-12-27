package com.vincent.meteonoe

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
    val precipProb: Int,
    val precipitation: Double,
    val windSpeed: Double
)

data class WeatherAlert(
    val type: AlertType,
    val description: String,
    val startTime: String
)

enum class AlertType { ORAGE, GRESIL_HAIL, FORT_PLUIE, VENT }

object WeatherApi {

    private const val LAT = 43.3906
    private const val LON = 1.3122

    private const val URL_TEMPLATE =
        "https://api.open-meteo.com/v1/forecast" +
            "?latitude=$LAT&longitude=$LON" +
            "&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m,precipitation" +
            "&hourly=temperature_2m,weather_code,precipitation_probability,precipitation,cape,wind_speed_10m" +
            "&timezone=Europe%2FParis&forecast_days=1"

    fun fetch(): WeatherData {
        val conn = URL(URL_TEMPLATE).openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 8000
        try {
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            return parse(JSONObject(body))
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

        val alerts = ArrayList<WeatherAlert>()
        for ((idx, h) in next.withIndex()) {
            when {
                h.weatherCode in 96..99 -> alerts.add(
                    WeatherAlert(
                        AlertType.GRESIL_HAIL,
                        "Orage avec grêle prévu vers ${h.time} (proba pluie ${h.precipProb}%)",
                        h.time
                    )
                )
                h.weatherCode == 95 -> alerts.add(
                    WeatherAlert(
                        AlertType.ORAGE,
                        "Orage prévu vers ${h.time} (proba pluie ${h.precipProb}%)",
                        h.time
                    )
                )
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
