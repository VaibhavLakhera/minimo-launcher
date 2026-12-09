package com.minimo.launcher.ui.screen_time

import android.icu.text.DateIntervalFormat
import android.icu.text.MeasureFormat
import android.icu.util.DateInterval
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import android.text.format.DateFormat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.minimo.launcher.R
import com.minimo.launcher.ui.components.formatScreenTime
import com.minimo.launcher.ui.components.rememberScreenTimeFormat
import com.minimo.launcher.ui.theme.Dimens
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min

// Apps below MIN_LISTED_MILLIS go into "Other apps", as do any past this many.
private const val MAX_LISTED_APPS = 8

// The chart has a bar for each two hours, on a scale to the most a bar can be: 0h, 1h and 2h.
private const val HOURS_PER_BAR = 2
private const val BAR_COUNT = 24 / HOURS_PER_BAR
private const val GRID_LINES = HOURS_PER_BAR
private val CHART_HEIGHT = 96.dp
private val SELECTION_ROW_HEIGHT = 32.dp
private val MIN_BAR_HEIGHT = 3.dp
private val BAR_CORNER_RADIUS = 4.dp

// The apps are a column of tiles, each with the same small corners.
private val TileShape = RoundedCornerShape(4.dp)
private val TILE_GAP = 2.dp
private val TILE_MIN_HEIGHT = 58.dp
private val APPS_TOP_SPACING = 24.dp

private val BarEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

// Digits of one width, so times don't jitter from day to day.
private val TabularNumbers = TextStyle(fontFeatureSettings = "tnum")

private data class AppRow(
    val key: String,
    val name: String,
    val millis: Long,
    val opens: Int,
    // "Other apps" is a sum, not an app: quieter than the rows above it.
    val isOther: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenTimeScreen(
    viewModel: ScreenTimeViewModel,
    onBackClick: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LifecycleResumeEffect(viewModel) {
        viewModel.onResume()
        onPauseOrDispose { }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    DaySwitcher(
                        daysAgo = state.daysAgo,
                        canGoBack = state.canGoBack,
                        canGoForward = state.canGoForward,
                        onPreviousDay = viewModel::onPreviousDay,
                        onNextDay = viewModel::onNextDay
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = "Back"
                        )
                    }
                }
            )
        },
        containerColor = MaterialTheme.colorScheme.surface
    ) { paddingValues ->
        val day = state.day
        val otherAppsName = stringResource(R.string.other_apps)
        val rows = remember(day, otherAppsName) {
            day?.let { appRows(it, otherAppsName) }.orEmpty()
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentPadding = PaddingValues(
                start = Dimens.APP_HORIZONTAL_SPACING,
                end = Dimens.APP_HORIZONTAL_SPACING,
                bottom = 32.dp
            )
        ) {
            when {
                // Counting takes a few milliseconds: show nothing rather than a flash of a spinner.
                !state.loaded -> Unit
                // No data: in practice only today, just after a restart and before the first unlock.
                day == null -> item("empty") {
                    Text(
                        text = stringResource(R.string.screen_time_no_data),
                        modifier = Modifier.padding(top = 24.dp),
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                else -> {
                    item("summary") { Summary(day) }
                    item("chart") { Chart(day) }
                    // Keyed by app, so switching days moves the apps that stay and fades the rest.
                    items(rows, key = { it.key }) { row ->
                        AppUsageRow(
                            row = row,
                            modifier = Modifier.animateItem()
                        )
                    }
                }
            }
        }
    }
}

private fun appRows(day: ScreenTimeDay, otherAppsName: String): List<AppRow> {
    val details = day.details
    val listed = details.apps
        .filter { it.millis >= MIN_LISTED_MILLIS }
        .take(MAX_LISTED_APPS)
    val rows = listed.mapTo(ArrayList()) {
        AppRow(
            key = it.packageName,
            name = day.labels[it.packageName] ?: it.packageName,
            millis = it.millis,
            opens = it.opens,
            isOther = false
        )
    }
    val otherMillis = details.screenTime.millis - listed.sumOf { it.millis }
    if (otherMillis >= MIN_LISTED_MILLIS) {
        rows += AppRow(
            key = OTHER_APPS_KEY,
            name = otherAppsName,
            millis = otherMillis,
            // The rest of the day's opens, so the tiles add up to the total above.
            opens = (details.opens - listed.sumOf { it.opens }).coerceAtLeast(0),
            isOther = true
        )
    }
    return rows
}

// Not a package name, which always has a dot.
private const val OTHER_APPS_KEY = "other"

@Composable
private fun DaySwitcher(
    daysAgo: Int,
    canGoBack: Boolean,
    canGoForward: Boolean,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onPreviousDay, enabled = canGoBack) {
            Icon(
                painter = painterResource(R.drawable.ic_chevron_left),
                contentDescription = stringResource(R.string.previous_day)
            )
        }
        // Every day's label in one place, all but this day's unseen: the place is as wide as the
        // longest, so no date is cut short and the arrows stay put from day to day.
        Box(contentAlignment = Alignment.Center) {
            for (labelDaysAgo in 0..MAX_DAYS_AGO) {
                val shown = labelDaysAgo == daysAgo
                Text(
                    text = dayLabel(labelDaysAgo),
                    modifier = if (shown) {
                        Modifier
                    } else {
                        Modifier
                            .alpha(0f)
                            .clearAndSetSemantics { }
                    },
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        IconButton(onClick = onNextDay, enabled = canGoForward) {
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = stringResource(R.string.next_day)
            )
        }
    }
}

@Composable
private fun dayLabel(daysAgo: Int): String = when (daysAgo) {
    0 -> stringResource(R.string.today)
    1 -> stringResource(R.string.yesterday)
    else -> {
        val locale = currentLocale()
        val formatter = remember(locale) {
            DateTimeFormatter.ofPattern(
                DateFormat.getBestDateTimePattern(locale, "EEEMMMd"),
                locale
            )
        }
        LocalDate.now().minusDays(daysAgo.toLong()).format(formatter)
    }
}

@Composable
private fun Summary(day: ScreenTimeDay) {
    val format = rememberScreenTimeFormat()
    val details = day.details
    Column(modifier = Modifier.padding(top = 24.dp)) {
        Text(
            text = stringResource(R.string.screen_time),
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = formatMillis(format, details.screenTime.millis),
            modifier = Modifier.padding(top = 4.dp),
            fontSize = 40.sp,
            lineHeight = 48.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        val counts = listOfNotNull(
            details.unlocks.takeIf { it > 0 }
                ?.let { pluralStringResource(R.plurals.screen_time_unlocks, it, it) },
            details.opens.takeIf { it > 0 }
                ?.let { pluralStringResource(R.plurals.screen_time_app_opens, it, it) }
        )
        if (counts.isNotEmpty()) {
            Text(
                text = counts.joinToString(" · "),
                modifier = Modifier.padding(top = 4.dp),
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * A bar for each two hours, against a line for each hour, the top one a whole two hours on screen.
 * A tapped bar shows its time above the chart.
 */
@Composable
private fun Chart(day: ScreenTimeDay) {
    val format = rememberScreenTimeFormat()
    val details = day.details
    val barMillis = remember(details) {
        details.hours.chunked(HOURS_PER_BAR) { it.sum() }
    }
    val scaleMillis = TimeUnit.HOURS.toMillis(HOURS_PER_BAR.toLong())
    // A bar with any time is at least a sliver tall. That minimum is part of the value animated,
    // so a bar going to nothing shrinks all the way in one move.
    val minFraction = MIN_BAR_HEIGHT / CHART_HEIGHT
    val fractions = barMillis.map {
        if (it > 0) min(1f, max(minFraction, it.toFloat() / scaleMillis)) else 0f
    }

    // Each bar moves from what it shows to the new day's value; the first time, from nothing.
    val bars = remember { List(BAR_COUNT) { Animatable(0f) } }
    LaunchedEffect(fractions) {
        fractions.forEachIndexed { index, fraction ->
            launch { bars[index].animateTo(fraction, tween(450, easing = BarEasing)) }
        }
    }

    var selected by remember(day.daysAgo) { mutableStateOf<Int?>(null) }
    val barRange = rememberBarRangeFormat()
    val barLabels = remember(details, barRange, format) {
        val date = details.screenTime.dayStart
        List(BAR_COUNT) { index ->
            val startHour = index * HOURS_PER_BAR
            // Both ends on the same date, the last one's midnight too, so the range is only times
            // ("10 PM – 12 AM") and never dates.
            val from = date.withHour(startHour).toInstant().toEpochMilli()
            val to = date.withHour((startHour + HOURS_PER_BAR) % 24).toInstant().toEpochMilli()
            "${barRange.format(DateInterval(from, to))} · ${formatMillis(format, barMillis[index])}"
        }
    }

    val barColor = MaterialTheme.colorScheme.onSurface
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        // Half the gap between tiles is above the first one.
        modifier = Modifier.padding(top = 24.dp, bottom = APPS_TOP_SPACING - TILE_GAP / 2),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            PlacedLabels(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(SELECTION_ROW_HEIGHT),
                fractions = listOfNotNull(selected?.let { (it + 0.5f) / BAR_COUNT })
            ) {
                selected?.let { index ->
                    Text(
                        text = barLabels[index],
                        modifier = Modifier
                            .background(barColor, RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.surface,
                        maxLines = 1
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(CHART_HEIGHT)
            ) {
                GridLines(color = gridColor)
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    bars.forEachIndexed { index, bar ->
                        val alpha by animateFloatAsState(
                            targetValue = if (selected == null || selected == index) 1f else 0.35f,
                            label = "barAlpha"
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .semantics { contentDescription = barLabels[index] }
                                .clickable(
                                    interactionSource = null,
                                    indication = null,
                                    role = Role.Button
                                ) { selected = if (selected == index) null else index }
                                .graphicsLayer { this.alpha = alpha }
                                .drawWithCache {
                                    val path = Path()
                                    onDrawBehind { drawBar(path, bar.value, barColor) }
                                }
                        )
                    }
                }
            }
            HourLabels(color = labelColor)
        }
        val hourLabels = remember(format) {
            List(GRID_LINES + 1) { line -> format.formatMeasures(Measure(line, MeasureUnit.HOUR)) }
        }
        PlacedLabels(
            modifier = Modifier
                .padding(top = SELECTION_ROW_HEIGHT)
                .height(CHART_HEIGHT),
            fractions = List(GRID_LINES + 1) { 1f - it.toFloat() / GRID_LINES },
            vertical = true
        ) {
            hourLabels.forEach { Text(text = it, fontSize = 11.sp, color = labelColor) }
        }
    }
}

// A bar from the bottom, [fraction] of the height, with its top corners rounded: no more than
// it is tall, so a shrinking bar keeps its shape to the end.
private fun DrawScope.drawBar(path: Path, fraction: Float, color: Color) {
    val height = fraction * size.height
    if (height <= 0f) return
    val radius = CornerRadius(min(BAR_CORNER_RADIUS.toPx(), min(height, size.width / 2)))
    path.reset()
    path.addRoundRect(
        RoundRect(
            left = 0f,
            top = size.height - height,
            right = size.width,
            bottom = size.height,
            topLeftCornerRadius = radius,
            topRightCornerRadius = radius
        )
    )
    drawPath(path, color)
}

@Composable
private fun GridLines(color: Color) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val stroke = 1.dp.toPx()
        val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
        for (line in 0 until GRID_LINES) {
            val y = size.height * line / GRID_LINES + stroke / 2
            drawLine(color, Offset(0f, y), Offset(size.width, y), stroke, pathEffect = dash)
        }
        val bottom = size.height - stroke / 2
        drawLine(color, Offset(0f, bottom), Offset(size.width, bottom), stroke)
    }
}

/** Midnight, 6, noon, 6 and midnight, on the lines between bars. */
@Composable
private fun HourLabels(color: Color) {
    val context = LocalContext.current
    val locale = currentLocale()
    val is24Hour = DateFormat.is24HourFormat(context)
    val labels = remember(locale, is24Hour) {
        val formatter = DateTimeFormatter.ofPattern(
            DateFormat.getBestDateTimePattern(locale, if (is24Hour) "HH" else "h a"),
            locale
        )
        listOf(0, 6, 12, 18, 0).map { LocalTime.of(it, 0).format(formatter) }
    }
    PlacedLabels(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        fractions = listOf(0f, 0.25f, 0.5f, 0.75f, 1f)
    ) {
        labels.forEach { Text(text = it, fontSize = 11.sp, color = color, maxLines = 1) }
    }
}

/** "12 – 2 PM", or "12–14" with the 24-hour clock, in the language's own form. */
@Composable
private fun rememberBarRangeFormat(): DateIntervalFormat {
    val context = LocalContext.current
    val locale = currentLocale()
    val is24Hour = DateFormat.is24HourFormat(context)
    return remember(locale, is24Hour) {
        DateIntervalFormat.getInstance(if (is24Hour) "H" else "h", locale)
    }
}

/**
 * Places each child centred on its fraction of the width, kept inside it; or, [vertical], centred
 * on its fraction of the height, so a label sits on its line.
 */
@Composable
private fun PlacedLabels(
    modifier: Modifier,
    fractions: List<Float>,
    vertical: Boolean = false,
    content: @Composable () -> Unit
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val placeables = measurables.map { it.measure(loose) }
        val width = if (vertical) {
            placeables.maxOfOrNull { it.width } ?: 0
        } else {
            constraints.maxWidth
        }
        val height = if (vertical) {
            constraints.maxHeight
        } else {
            max(constraints.minHeight, placeables.maxOfOrNull { it.height } ?: 0)
        }
        layout(width, height) {
            placeables.forEachIndexed { index, placeable ->
                val fraction = fractions.getOrElse(index) { 0f }
                if (vertical) {
                    placeable.placeRelative(0, (fraction * height - placeable.height / 2f).toInt())
                } else {
                    val x = (fraction * width - placeable.width / 2f)
                        .coerceIn(0f, max(0, width - placeable.width).toFloat())
                    placeable.placeRelative(x.toInt(), 0)
                }
            }
        }
    }
}

/** An app's tile: the name over its opens, the time at the end. */
@Composable
private fun AppUsageRow(row: AppRow, modifier: Modifier) {
    val format = rememberScreenTimeFormat()
    val color = if (row.isOther) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = TILE_GAP / 2)
            .background(MaterialTheme.colorScheme.surfaceContainer, TileShape)
            .semantics(mergeDescendants = true) { }
            .heightIn(min = TILE_MIN_HEIGHT)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = row.name,
                fontSize = 16.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Medium,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = pluralStringResource(
                    R.plurals.screen_time_opens_count,
                    row.opens,
                    row.opens
                ),
                fontSize = 14.sp,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = LocalTextStyle.current.merge(TabularNumbers),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = formatMillis(format, row.millis),
            fontSize = 16.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.Medium,
            color = color,
            style = LocalTextStyle.current.merge(TabularNumbers),
            maxLines = 1
        )
    }
}

private fun formatMillis(format: MeasureFormat, millis: Long): String =
    formatScreenTime(format, TimeUnit.MILLISECONDS.toMinutes(millis))

@Composable
private fun currentLocale(): Locale = LocalConfiguration.current.locales[0]
