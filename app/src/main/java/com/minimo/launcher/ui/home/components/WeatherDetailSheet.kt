package com.minimo.launcher.ui.home.components

import android.graphics.Paint
import android.graphics.Rect
import android.icu.text.DisplayContext
import android.icu.text.RelativeDateTimeFormatter
import android.icu.util.ULocale
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.resolveAsTypeface
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.ConfigurationCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.minimo.launcher.R
import com.minimo.launcher.data.weather.WeatherData
import com.minimo.launcher.data.weather.WeatherState
import com.minimo.launcher.data.weather.WeatherUnit
import com.minimo.launcher.data.weather.toDisplayDegrees
import com.minimo.launcher.ui.components.AppBottomSheetDialog
import com.minimo.launcher.ui.components.WeatherAttribution
import com.minimo.launcher.ui.theme.Dimens
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/** Opened by tapping Home's weather: today's details, when they were fetched, and a refresh. */
@Composable
fun WeatherDetailSheet(
    weatherState: StateFlow<WeatherState>,
    statusBarVisible: Boolean,
    navigationBarVisible: Boolean,
    useDarkStatusBarIcons: Boolean,
    useDarkNavigationBarIcons: Boolean,
    onRefresh: () -> Unit,
    onSettingsClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val state by weatherState.collectAsStateWithLifecycle()
    val weather = state.data
    if (weather == null) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    AppBottomSheetDialog(
        appName = null,
        onDismiss = onDismiss,
        statusBarVisible = statusBarVisible,
        navigationBarVisible = navigationBarVisible,
        useDarkStatusBarIcons = useDarkStatusBarIcons,
        useDarkNavigationBarIcons = useDarkNavigationBarIcons
    ) {
        // Scrolls when the sheet is taller than the screen, such as a phone in landscape. The
        // weight leaves room for the sheet's navigation bar spacer below it.
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimens.APP_HORIZONTAL_SPACING)
                .padding(top = 4.dp, bottom = 24.dp)
        ) {
            CurrentConditions(weather)
            Spacer(modifier = Modifier.height(20.dp))
            DetailTiles(weather)
            Spacer(modifier = Modifier.height(20.dp))
            UpdatedLine(weather, refreshFailed = state.lastRefreshFailed)
            Spacer(modifier = Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = onSettingsClick,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_settings),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(R.string.settings), fontSize = 15.sp)
                }
                Button(
                    onClick = onRefresh,
                    enabled = !state.isRefreshing,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_refresh),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(
                            if (state.isRefreshing) R.string.refreshing else R.string.refresh
                        ),
                        fontSize = 15.sp
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            WeatherAttribution()
        }
    }
}

@Composable
private fun CurrentConditions(weather: WeatherData) {
    val temperature = stringResource(
        R.string.weather_temperature_value,
        weather.temperature.toDisplayDegrees()
    )
    val label = stringResource(weather.condition.label)
    val textStyle = LocalTextStyle.current
    val temperatureStyle = textStyle.copy(fontSize = 64.sp, lineHeight = 64.sp)
    val labelStyle = textStyle.copy(fontSize = 20.sp)

    // A glyph's side bearing grows with its size, so the large digits would start visibly after
    // the label below. Shifts them so the drawn edges line up, whatever the font.
    val shift = startInkInset(temperature, temperatureStyle) - startInkInset(label, labelStyle)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = temperature,
            style = temperatureStyle,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                val shiftPx = shift.roundToPx()
                layout(placeable.width - shiftPx, placeable.height) {
                    placeable.placeRelative(-shiftPx, 0)
                }
            }
        )
        Spacer(modifier = Modifier.width(12.dp))
        Icon(
            painter = painterResource(weather.condition.icon(weather.isDay)),
            // The condition is written out just below.
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(48.dp)
        )
    }
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = label,
        style = labelStyle,
        color = MaterialTheme.colorScheme.onSurface
    )
}

/** How far [text]'s first drawn pixel is from its start edge, in [style]'s font and size. */
@Composable
private fun startInkInset(text: String, style: TextStyle): Dp {
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val typeface by LocalFontFamilyResolver.current.resolveAsTypeface(
        fontFamily = style.fontFamily,
        fontWeight = style.fontWeight ?: FontWeight.Normal,
        fontStyle = style.fontStyle ?: FontStyle.Normal
    )
    return remember(text, style.fontSize, typeface, density, isRtl) {
        val paint = Paint().apply {
            this.typeface = typeface
            textSize = with(density) { style.fontSize.toPx() }
        }
        val bounds = Rect()
        paint.getTextBounds(text, 0, text.length, bounds)
        val insetPx = if (isRtl) paint.measureText(text) - bounds.right else bounds.left.toFloat()
        with(density) { insetPx.toDp() }
    }
}

@Composable
private fun DetailTiles(weather: WeatherData) {
    val high = stringResource(R.string.weather_temperature_value, weather.high.toDisplayDegrees())
    val low = stringResource(R.string.weather_temperature_value, weather.low.toDisplayDegrees())
    val wind = weather.windSpeed.roundToInt()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DetailTile(
                label = stringResource(R.string.weather_feels_like),
                value = stringResource(
                    R.string.weather_temperature_value,
                    weather.feelsLike.toDisplayDegrees()
                ),
                modifier = Modifier.weight(1f)
            )
            DetailTile(
                label = stringResource(R.string.weather_high_low),
                value = stringResource(R.string.weather_high_low_value, high, low),
                modifier = Modifier.weight(1f)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DetailTile(
                label = stringResource(R.string.weather_humidity),
                value = stringResource(R.string.weather_humidity_value, weather.humidity),
                modifier = Modifier.weight(1f)
            )
            DetailTile(
                label = stringResource(R.string.weather_wind),
                value = when (weather.unit) {
                    WeatherUnit.Celsius -> stringResource(R.string.weather_wind_kmh, wind)
                    WeatherUnit.Fahrenheit -> stringResource(R.string.weather_wind_mph, wind)
                },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun DetailTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                shape = RoundedCornerShape(16.dp)
            )
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            fontSize = 20.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun UpdatedLine(weather: WeatherData, refreshFailed: Boolean) {
    // Taken when the sheet opens and after each refresh: the sheet is only open for a moment.
    val now = remember(weather.fetchedAtMillis) { System.currentTimeMillis() }
    val locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0]
    val formatter = remember(locale) {
        RelativeDateTimeFormatter.getInstance(
            locale?.let(ULocale::forLocale) ?: ULocale.getDefault(),
            null,
            RelativeDateTimeFormatter.Style.LONG,
            DisplayContext.CAPITALIZATION_FOR_MIDDLE_OF_SENTENCE
        )
    }

    val age = now - weather.fetchedAtMillis
    val updated = if (age < TimeUnit.MINUTES.toMillis(1)) {
        stringResource(R.string.weather_updated_just_now)
    } else {
        val (quantity, unit) = when {
            age < TimeUnit.HOURS.toMillis(1) ->
                TimeUnit.MILLISECONDS.toMinutes(age) to RelativeDateTimeFormatter.RelativeUnit.MINUTES

            age < TimeUnit.DAYS.toMillis(1) ->
                TimeUnit.MILLISECONDS.toHours(age) to RelativeDateTimeFormatter.RelativeUnit.HOURS

            else -> TimeUnit.MILLISECONDS.toDays(age) to RelativeDateTimeFormatter.RelativeUnit.DAYS
        }
        val relative = formatter.format(
            quantity.toDouble(),
            RelativeDateTimeFormatter.Direction.LAST,
            unit
        )
        stringResource(R.string.weather_updated, relative)
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painter = painterResource(R.drawable.ic_schedule),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = if (refreshFailed) {
                stringResource(R.string.weather_refresh_failed, updated)
            } else {
                updated
            },
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
