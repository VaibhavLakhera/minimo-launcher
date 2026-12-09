package com.minimo.launcher.ui.components

import android.icu.text.MeasureFormat
import android.icu.util.ULocale
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScreenTimeFormatTest {

    private fun format(locale: String) =
        MeasureFormat.getInstance(ULocale.forLanguageTag(locale), MeasureFormat.FormatWidth.NARROW)

    @Test
    fun english_matchesTheEarlierHandWrittenFormat() {
        for (locale in listOf("en-US", "en-GB")) {
            val format = format(locale)
            assertEquals("0m", formatScreenTime(format, 0))
            assertEquals("5m", formatScreenTime(format, 5))
            assertEquals("2h 0m", formatScreenTime(format, 120))
            assertEquals("2h 5m", formatScreenTime(format, 125))
        }
    }

    @Test
    fun otherLanguages_showBothNumbers() {
        for (locale in listOf("af", "ar", "de", "es", "it", "nl", "ru")) {
            val text = formatScreenTime(format(locale), 125)
            // The units come from the device's ICU version, so log them rather than pin them.
            Log.i("ScreenTimeFormatTest", "$locale: $text")
            assertTrue(text, text.contains("2") && text.contains("5"))
            assertEquals(text, "5", formatScreenTime(format(locale), 5).filter(Char::isDigit))
        }
    }
}
