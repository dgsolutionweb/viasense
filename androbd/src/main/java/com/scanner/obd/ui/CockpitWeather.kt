package com.scanner.obd.ui

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

/**
 * Lightweight keyless weather client using Open-Meteo (free public forecast API).
 */
object CockpitWeatherClient {
    private var lastFetchMs = 0L
    private var cached: WeatherState? = null
    private const val CACHE_TTL_MS = 30 * 60 * 1000L

    suspend fun fetchCurrent(lat: Double, lon: Double): WeatherState? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val prev = cached
        if (prev != null && now - lastFetchMs < CACHE_TTL_MS) {
            return@withContext prev
        }
        var conn: HttpURLConnection? = null
        try {
            val url = URL(
                "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                    "&current=temperature_2m,weather_code,is_day,apparent_temperature,relative_humidity_2m,wind_speed_10m" +
                    "&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max&forecast_days=1&timezone=auto",
            )
            conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 4_500
                readTimeout = 4_500
                requestMethod = "GET"
            }
            if (conn.responseCode != 200) return@withContext prev
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(body)
            val current = json.getJSONObject("current")
            val daily = json.optJSONObject("daily")
            fun today(key: String) = daily?.optJSONArray(key)?.optDouble(0)?.takeUnless { it.isNaN() }?.roundToInt()
            fun now(key: String) = current.optDouble(key).takeUnless { it.isNaN() }?.roundToInt()
            val temp = current.optDouble("temperature_2m", 24.0).roundToInt()
            val code = current.optInt("weather_code", 0)
            val isDay = current.optInt("is_day", 1) == 1
            val state = WeatherState(
                tempC = temp,
                condition = describeWmoCode(code, isDay),
                isDay = isDay,
                isLive = true,
                feelsC = now("apparent_temperature"),
                maxC = today("temperature_2m_max"),
                minC = today("temperature_2m_min"),
                humidityPct = now("relative_humidity_2m"),
                windKmh = now("wind_speed_10m"),
                rainChancePct = today("precipitation_probability_max"),
            )
            cached = state
            lastFetchMs = now
            state
        } catch (_: Exception) {
            prev
        } finally {
            conn?.disconnect()
        }
    }

    private fun describeWmoCode(code: Int, isDay: Boolean): String = when (code) {
        0 -> if (isDay) "Céu limpo" else "Noite limpa"
        1, 2 -> "Parcialmente nublado"
        3 -> "Nublado"
        45, 48 -> "Neblina"
        51, 53, 55, 56, 57 -> "Garoa"
        61, 63, 65, 66, 67 -> "Chuva"
        71, 73, 75, 77 -> "Neve"
        80, 81, 82 -> "Pancadas de chuva"
        95, 96, 99 -> "Tempestade"
        else -> "Clima local"
    }
}
