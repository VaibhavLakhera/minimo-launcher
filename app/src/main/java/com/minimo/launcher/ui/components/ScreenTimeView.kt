package com.minimo.launcher.ui.components

import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import android.icu.util.ULocale
import androidx.compose.foundation.clickable
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Today's screen time, in the language's short units, like "2h 5m". */
@Composable
fun ScreenTimeView(
    minutes: Long,
    onClick: () -> Unit,
    textColor: Color,
    textShadow: Shadow?
) {
    val format = rememberScreenTimeFormat()

    Text(
        modifier = Modifier.clickable(onClick = onClick),
        text = remember(format, minutes) { formatScreenTime(format, minutes) },
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        color = textColor,
        style = LocalTextStyle.current.copy(shadow = textShadow)
    )
}

/** The language's short units, like "2h 5m", for [formatScreenTime]. */
@Composable
fun rememberScreenTimeFormat(): MeasureFormat {
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale) {
        MeasureFormat.getInstance(ULocale.forLocale(locale), MeasureFormat.FormatWidth.NARROW)
    }
}

/** Hours and minutes, or only minutes below an hour, in [format]'s units. */
internal fun formatScreenTime(format: MeasureFormat, minutes: Long): String {
    val hours = minutes / 60
    val remainder = Measure(minutes % 60, MeasureUnit.MINUTE)
    return if (hours > 0) {
        format.formatMeasures(Measure(hours, MeasureUnit.HOUR), remainder)
    } else {
        format.formatMeasures(remainder)
    }
}
