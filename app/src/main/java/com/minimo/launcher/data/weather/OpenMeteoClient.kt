package com.minimo.launcher.data.weather

import com.minimo.launcher.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Fetches the current weather and today's high and low from Open-Meteo's free forecast API
 * (https://open-meteo.com). One request per refresh; the data is CC BY 4.0, credited in the UI.
 */
@Singleton
class OpenMeteoClient @Inject constructor() {

    /** Throws [IOException] when the request fails or the response cannot be read. */
    suspend fun fetch(
        latitude: Double,
        longitude: Double,
        unit: WeatherUnit,
        nowMillis: Long
    ): WeatherData = withContext(Dispatchers.IO) {
        val connection =
            URL(buildUrl(latitude, longitude, unit)).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MILLIS
            connection.readTimeout = TIMEOUT_MILLIS
            connection.setRequestProperty("User-Agent", USER_AGENT)
            connection.setRequestProperty("Accept", "application/json")

            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) throw IOException("Open-Meteo returned HTTP $code")

            val body = connection.inputStream.bufferedReader().use { it.readText() }
            parse(body, latitude, longitude, unit, nowMillis)
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        private const val BASE_URL = "https://api.open-meteo.com/v1/forecast"
        private const val TIMEOUT_MILLIS = 10_000
        private val USER_AGENT = "MinimoLauncher/${BuildConfig.VERSION_NAME}"

        // Nine variables: Open-Meteo counts a request of up to ten as a single call.
        private const val CURRENT =
            "temperature_2m,apparent_temperature,relative_humidity_2m,is_day,weather_code,wind_speed_10m"
        private const val DAILY = "temperature_2m_max,temperature_2m_min"

        internal fun buildUrl(latitude: Double, longitude: Double, unit: WeatherUnit): String {
            val temperatureUnit = when (unit) {
                WeatherUnit.Celsius -> "celsius"
                WeatherUnit.Fahrenheit -> "fahrenheit"
            }
            val windUnit = when (unit) {
                WeatherUnit.Celsius -> "kmh"
                WeatherUnit.Fahrenheit -> "mph"
            }
            // Locale.ROOT keeps "." as the decimal separator whatever the device language.
            return String.format(
                Locale.ROOT,
                "%s?latitude=%.2f&longitude=%.2f&current=%s&daily=%s&timezone=auto" +
                        "&forecast_days=1&temperature_unit=%s&wind_speed_unit=%s",
                BASE_URL, latitude, longitude, CURRENT, DAILY, temperatureUnit, windUnit
            )
        }

        internal fun parse(
            body: String,
            latitude: Double,
            longitude: Double,
            unit: WeatherUnit,
            nowMillis: Long
        ): WeatherData {
            try {
                val json = JSONObject(body)
                val current = json.getJSONObject("current")
                val daily = json.getJSONObject("daily")
                return WeatherData(
                    temperature = current.getDouble("temperature_2m"),
                    feelsLike = current.getDouble("apparent_temperature"),
                    high = daily.getJSONArray("temperature_2m_max").getDouble(0),
                    low = daily.getJSONArray("temperature_2m_min").getDouble(0),
                    humidity = current.getInt("relative_humidity_2m"),
                    windSpeed = current.getDouble("wind_speed_10m"),
                    weatherCode = current.getInt("weather_code"),
                    isDay = current.getInt("is_day") == 1,
                    unit = unit,
                    latitude = latitude,
                    longitude = longitude,
                    fetchedAtMillis = nowMillis
                )
            } catch (exception: Exception) {
                throw IOException("Unexpected Open-Meteo response", exception)
            }
        }
    }
}
