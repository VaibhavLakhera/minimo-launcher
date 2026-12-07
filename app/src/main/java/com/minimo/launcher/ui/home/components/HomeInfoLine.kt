package com.minimo.launcher.ui.home.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.minimo.launcher.data.weather.WeatherData
import com.minimo.launcher.ui.components.ScreenTimeView
import com.minimo.launcher.ui.components.WeatherView
import kotlinx.coroutines.flow.StateFlow

/**
 * The line under the clock: screen time, then the weather, each shown when enabled and loaded.
 * The weather is collected here, so its updates recompose only this line.
 */
@Composable
fun HomeInfoLine(
    horizontalAlignment: Alignment.Horizontal,
    screenTime: String?,
    refreshScreenTime: () -> Unit,
    onScreenTimeClick: () -> Unit,
    weatherData: StateFlow<WeatherData?>?,
    onWeatherClick: () -> Unit,
    textColor: Color,
    textShadow: Shadow?
) {
    val weather = weatherData?.collectAsStateWithLifecycle()?.value

    Row(
        // Placed like the clock above it.
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentWidth(horizontalAlignment),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (screenTime != null) {
            ScreenTimeView(
                screenTime = screenTime,
                refreshScreenTime = refreshScreenTime,
                onClick = onScreenTimeClick,
                textColor = textColor,
                textShadow = textShadow
            )
        }

        if (weather != null) {
            if (screenTime != null) {
                // Matches the separator between the date and the battery level.
                Text(
                    text = "  |  ",
                    fontSize = 18.sp,
                    color = textColor,
                    style = LocalTextStyle.current.copy(shadow = textShadow)
                )
            }
            WeatherView(
                weather = weather,
                onClick = onWeatherClick,
                textColor = textColor,
                textShadow = textShadow
            )
        }
    }
}
