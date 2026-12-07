package com.minimo.launcher.data.weather

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.minimo.launcher.R

/** Groups of WMO weather interpretation codes, as Open-Meteo reports them. */
enum class WeatherCondition(
    @StringRes val label: Int,
    @DrawableRes private val dayIcon: Int,
    @DrawableRes private val nightIcon: Int = dayIcon
) {
    Clear(
        R.string.weather_clear,
        R.drawable.ic_weather_clear_day,
        R.drawable.ic_weather_clear_night
    ),
    MainlyClear(
        R.string.weather_mainly_clear,
        R.drawable.ic_weather_clear_day,
        R.drawable.ic_weather_clear_night
    ),
    PartlyCloudy(
        R.string.weather_partly_cloudy,
        R.drawable.ic_weather_partly_cloudy_day,
        R.drawable.ic_weather_partly_cloudy_night
    ),
    Cloudy(R.string.weather_cloudy, R.drawable.ic_weather_cloudy),
    Fog(R.string.weather_fog, R.drawable.ic_weather_fog),
    Drizzle(R.string.weather_drizzle, R.drawable.ic_weather_drizzle),
    Rain(R.string.weather_rain, R.drawable.ic_weather_rain),
    Snow(R.string.weather_snow, R.drawable.ic_weather_snow),
    Thunderstorm(R.string.weather_thunderstorm, R.drawable.ic_weather_thunderstorm);

    @DrawableRes
    fun icon(isDay: Boolean): Int = if (isDay) dayIcon else nightIcon

    companion object {
        fun fromWmoCode(code: Int): WeatherCondition = when (code) {
            0 -> Clear
            1 -> MainlyClear
            2 -> PartlyCloudy
            3 -> Cloudy
            45, 48 -> Fog
            in 51..57 -> Drizzle
            in 61..67, in 80..82 -> Rain
            in 71..77, 85, 86 -> Snow
            in 95..99 -> Thunderstorm
            // Codes outside the WMO table Open-Meteo uses: show something neutral.
            else -> Cloudy
        }
    }
}
