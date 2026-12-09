package com.minimo.launcher.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minimo.launcher.R
import com.minimo.launcher.data.weather.WeatherData
import com.minimo.launcher.data.weather.toDisplayDegrees

/** Home's weather: the temperature followed by the condition icon, styled like screen time. */
@Composable
fun WeatherView(
    weather: WeatherData,
    onClick: () -> Unit,
    textColor: Color,
    textShadow: Shadow?
) {
    Row(
        modifier = Modifier.clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(
                R.string.weather_temperature_value,
                weather.temperature.toDisplayDegrees()
            ),
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            color = textColor,
            style = LocalTextStyle.current.copy(shadow = textShadow)
        )
        Spacer(modifier = Modifier.width(6.dp))
        ShadowedIcon(
            iconRes = weather.condition.icon(weather.isDay),
            // In sp so it follows the font size: the drawn part then matches the digits' height.
            size = with(LocalDensity.current) { 16.sp.toDp() },
            tint = textColor,
            shadow = textShadow,
            contentDescription = stringResource(weather.condition.label)
        )
    }
}
