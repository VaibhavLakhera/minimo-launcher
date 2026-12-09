package com.minimo.launcher.data.weather

import androidx.core.text.util.LocalePreferences
import java.math.BigDecimal
import java.math.RoundingMode

/** Stored by entry name: never rename an entry. */
enum class WeatherUnit {
    Celsius,
    Fahrenheit;

    companion object {
        /** The unit the user's region uses, including Android 14's regional preference. */
        fun forCurrentLocale(): WeatherUnit =
            if (LocalePreferences.getTemperatureUnit() == LocalePreferences.TemperatureUnit.FAHRENHEIT) {
                Fahrenheit
            } else {
                Celsius
            }
    }
}

/** The weather settings, as the repository and the Weather settings screen read them. */
data class WeatherSettings(
    val enabled: Boolean,
    val latitude: Double?,
    val longitude: Double?,
    val useDeviceLocation: Boolean,
    val unit: WeatherUnit,
    val refreshIntervalMinutes: Int
) {
    val hasLocation: Boolean get() = latitude != null && longitude != null

    companion object {
        const val DEFAULT_REFRESH_INTERVAL_MINUTES = 60
        val REFRESH_INTERVAL_OPTIONS_MINUTES = listOf(30, 60, 120, 180, 240, 300, 360)
    }
}

object WeatherCoordinates {
    /** Decimals kept for a saved coordinate (about 11 m). */
    private const val STORED_DECIMALS = 4

    /** Decimals sent to the weather service (about 1 km), finer than its forecast grid anyway. */
    private const val REQUEST_DECIMALS = 2

    /** The value of a typed latitude, or null when it is not a number between -90 and 90. */
    fun parseLatitude(text: String): Double? = parse(text, 90.0)

    /** The value of a typed longitude, or null when it is not a number between -180 and 180. */
    fun parseLongitude(text: String): Double? = parse(text, 180.0)

    /** How a coordinate is saved: at most four decimals, without trailing zeros. */
    fun format(value: Double): String =
        BigDecimal.valueOf(value).setScale(STORED_DECIMALS, RoundingMode.HALF_UP)
            .stripTrailingZeros()
            .toPlainString()
            .let { if (it == "-0") "0" else it }

    fun forRequest(value: Double): Double =
        BigDecimal.valueOf(value).setScale(REQUEST_DECIMALS, RoundingMode.HALF_UP).toDouble()

    private fun parse(text: String, limit: Double): Double? {
        // Some keyboards only offer a comma as the decimal separator.
        val value = text.trim().replace(',', '.').toDoubleOrNull() ?: return null
        return value.takeIf { it.isFinite() && it in -limit..limit }
    }
}
