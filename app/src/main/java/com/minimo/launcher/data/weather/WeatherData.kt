package com.minimo.launcher.data.weather

import org.json.JSONException
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * One fetched forecast. [latitude] and [longitude] are the coordinates it was requested for
 * (already rounded for the request), so a change of location can be told from a refresh.
 */
data class WeatherData(
    val temperature: Double,
    val feelsLike: Double,
    val high: Double,
    val low: Double,
    val humidity: Int,
    val windSpeed: Double,
    val weatherCode: Int,
    val isDay: Boolean,
    val unit: WeatherUnit,
    val latitude: Double,
    val longitude: Double,
    val fetchedAtMillis: Long
) {
    val condition: WeatherCondition get() = WeatherCondition.fromWmoCode(weatherCode)

    /** Whether this forecast is for [settings]' location and unit. */
    fun matches(settings: WeatherSettings): Boolean {
        val latitude = settings.latitude ?: return false
        val longitude = settings.longitude ?: return false
        return unit == settings.unit &&
                this.latitude == WeatherCoordinates.forRequest(latitude) &&
                this.longitude == WeatherCoordinates.forRequest(longitude)
    }

    fun toJson(): String = JSONObject()
        .put(KEY_VERSION, VERSION)
        .put(KEY_TEMPERATURE, temperature)
        .put(KEY_FEELS_LIKE, feelsLike)
        .put(KEY_HIGH, high)
        .put(KEY_LOW, low)
        .put(KEY_HUMIDITY, humidity)
        .put(KEY_WIND_SPEED, windSpeed)
        .put(KEY_WEATHER_CODE, weatherCode)
        .put(KEY_IS_DAY, isDay)
        .put(KEY_UNIT, unit.name)
        .put(KEY_LATITUDE, latitude)
        .put(KEY_LONGITUDE, longitude)
        .put(KEY_FETCHED_AT, fetchedAtMillis)
        .toString()

    companion object {
        // Bump when the shape changes; an older cache is then dropped instead of misread.
        private const val VERSION = 1
        private const val KEY_VERSION = "v"
        private const val KEY_TEMPERATURE = "temperature"
        private const val KEY_FEELS_LIKE = "feelsLike"
        private const val KEY_HIGH = "high"
        private const val KEY_LOW = "low"
        private const val KEY_HUMIDITY = "humidity"
        private const val KEY_WIND_SPEED = "windSpeed"
        private const val KEY_WEATHER_CODE = "weatherCode"
        private const val KEY_IS_DAY = "isDay"
        private const val KEY_UNIT = "unit"
        private const val KEY_LATITUDE = "latitude"
        private const val KEY_LONGITUDE = "longitude"
        private const val KEY_FETCHED_AT = "fetchedAt"

        /** The cached forecast, or null when [json] is missing, malformed or from another version. */
        fun fromJson(json: String?): WeatherData? {
            if (json.isNullOrBlank()) return null
            return try {
                val obj = JSONObject(json)
                if (obj.optInt(KEY_VERSION) != VERSION) return null
                WeatherData(
                    temperature = obj.getDouble(KEY_TEMPERATURE),
                    feelsLike = obj.getDouble(KEY_FEELS_LIKE),
                    high = obj.getDouble(KEY_HIGH),
                    low = obj.getDouble(KEY_LOW),
                    humidity = obj.getInt(KEY_HUMIDITY),
                    windSpeed = obj.getDouble(KEY_WIND_SPEED),
                    weatherCode = obj.getInt(KEY_WEATHER_CODE),
                    isDay = obj.getBoolean(KEY_IS_DAY),
                    unit = WeatherUnit.entries.firstOrNull { it.name == obj.getString(KEY_UNIT) }
                        ?: return null,
                    latitude = obj.getDouble(KEY_LATITUDE),
                    longitude = obj.getDouble(KEY_LONGITUDE),
                    fetchedAtMillis = obj.getLong(KEY_FETCHED_AT)
                )
            } catch (_: JSONException) {
                null
            }
        }
    }
}

/** A temperature as shown: whole degrees. */
fun Double.toDisplayDegrees(): Int = roundToInt()
