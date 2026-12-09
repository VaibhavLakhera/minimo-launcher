package com.minimo.launcher.data.weather

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

// Instrumented because org.json is only a stub in local unit tests.
@RunWith(AndroidJUnit4::class)
class WeatherTest {

    private val sample = WeatherData(
        temperature = 18.4,
        feelsLike = 16.2,
        high = 21.0,
        low = 12.5,
        humidity = 72,
        windSpeed = 11.3,
        weatherCode = 2,
        isDay = true,
        unit = WeatherUnit.Celsius,
        latitude = 28.61,
        longitude = 77.21,
        fetchedAtMillis = 1_765_000_000_000L
    )

    @Test
    fun fromWmoCode_groupsEveryDocumentedCode() {
        val cases = mapOf(
            0 to WeatherCondition.Clear,
            1 to WeatherCondition.MainlyClear,
            2 to WeatherCondition.PartlyCloudy,
            3 to WeatherCondition.Cloudy,
            45 to WeatherCondition.Fog,
            48 to WeatherCondition.Fog,
            51 to WeatherCondition.Drizzle,
            57 to WeatherCondition.Drizzle,
            61 to WeatherCondition.Rain,
            67 to WeatherCondition.Rain,
            80 to WeatherCondition.Rain,
            82 to WeatherCondition.Rain,
            71 to WeatherCondition.Snow,
            77 to WeatherCondition.Snow,
            85 to WeatherCondition.Snow,
            86 to WeatherCondition.Snow,
            95 to WeatherCondition.Thunderstorm,
            99 to WeatherCondition.Thunderstorm,
            // Not in the table: shown as cloudy rather than crashing.
            4 to WeatherCondition.Cloudy,
            -1 to WeatherCondition.Cloudy,
        )
        for ((code, expected) in cases) {
            assertEquals("code $code", expected, WeatherCondition.fromWmoCode(code))
        }
    }

    @Test
    fun json_roundTripsEveryField() {
        assertEquals(sample, WeatherData.fromJson(sample.toJson()))
    }

    @Test
    fun fromJson_dropsMissingOrMalformedCache() {
        assertNull(WeatherData.fromJson(null))
        assertNull(WeatherData.fromJson(""))
        assertNull(WeatherData.fromJson("not json"))
        assertNull(WeatherData.fromJson("""{"v":1,"temperature":1.0}"""))
        // Another cache version is ignored instead of misread.
        assertNull(WeatherData.fromJson(sample.toJson().replace("\"v\":1", "\"v\":99")))
    }

    @Test
    fun coordinates_parseValidateAndFormat() {
        val latitudes = mapOf(
            "28.6139" to 28.6139,
            " -33.8688 " to -33.8688,
            "51,5072" to 51.5072,
            "90" to 90.0,
            "-90" to -90.0,
        )
        for ((text, expected) in latitudes) {
            assertEquals(text, expected, WeatherCoordinates.parseLatitude(text)!!, 0.0)
        }
        for (text in listOf("", "abc", "90.0001", "-91", "NaN", "Infinity")) {
            assertNull(text, WeatherCoordinates.parseLatitude(text))
        }
        assertEquals(-180.0, WeatherCoordinates.parseLongitude("-180")!!, 0.0)
        assertNull(WeatherCoordinates.parseLongitude("180.5"))

        val formatted = mapOf(
            28.613912 to "28.6139",
            77.2 to "77.2",
            -0.00001 to "0",
            10.0 to "10",
            -122.41942 to "-122.4194",
        )
        for ((value, expected) in formatted) {
            assertEquals(value.toString(), expected, WeatherCoordinates.format(value))
        }
        assertEquals(28.61, WeatherCoordinates.forRequest(28.6139), 0.0)
        assertEquals(-122.42, WeatherCoordinates.forRequest(-122.4194), 0.0)
    }

    @Test
    fun matches_comparesRequestCoordinatesAndUnit() {
        val settings = WeatherSettings(
            enabled = true,
            latitude = 28.6139,
            longitude = 77.209,
            useDeviceLocation = false,
            unit = WeatherUnit.Celsius,
            refreshIntervalMinutes = 60
        )
        assertTrue(sample.matches(settings))
        assertFalse(sample.matches(settings.copy(unit = WeatherUnit.Fahrenheit)))
        assertFalse(sample.matches(settings.copy(latitude = 28.7)))
        assertFalse(sample.matches(settings.copy(longitude = null)))
    }

    @Test
    fun buildUrl_usesDotDecimalsAndTheUnit() {
        val url = OpenMeteoClient.buildUrl(-33.87, 151.21, WeatherUnit.Fahrenheit)
        assertTrue(
            url,
            url.startsWith("https://api.open-meteo.com/v1/forecast?latitude=-33.87&longitude=151.21&")
        )
        assertTrue(url, url.contains("temperature_unit=fahrenheit"))
        assertTrue(url, url.contains("wind_speed_unit=mph"))
        assertTrue(url, url.contains("timezone=auto"))
    }

    @Test
    fun parse_readsAnOpenMeteoResponse() {
        val body = """
            {
              "latitude": 28.625, "longitude": 77.25,
              "current": {
                "time": "2026-12-07T14:00", "interval": 900,
                "temperature_2m": 18.4, "apparent_temperature": 16.2,
                "relative_humidity_2m": 72, "is_day": 0, "weather_code": 61,
                "wind_speed_10m": 11.3
              },
              "daily": {
                "time": ["2026-12-07"],
                "temperature_2m_max": [21.0], "temperature_2m_min": [12.5]
              }
            }
        """.trimIndent()
        val parsed = OpenMeteoClient.parse(body, 28.61, 77.21, WeatherUnit.Celsius, 42L)
        assertEquals(
            sample.copy(weatherCode = 61, isDay = false, fetchedAtMillis = 42L),
            parsed
        )
        assertEquals(WeatherCondition.Rain, parsed.condition)
    }

    @Test(expected = IOException::class)
    fun parse_rejectsAnErrorResponse() {
        OpenMeteoClient.parse(
            """{"error": true, "reason": "Latitude must be in range of -90 to 90°."}""",
            0.0, 0.0, WeatherUnit.Celsius, 0L
        )
    }
}
