@file:SuppressLint("InlinedApi") // hasFeature checks the version for the feature constants.

package com.minimo.launcher.widgets

import android.annotation.SuppressLint
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.os.Build
import androidx.compose.ui.unit.dp
import com.minimo.launcher.data.entities.WidgetEntity
import com.minimo.launcher.ui.theme.Dimens
import kotlin.math.roundToInt

/** A widget added to Home. */
data class HomeWidget(
    val entity: WidgetEntity,
    /** Null while its app is not available, such as in a paused work profile. */
    val info: AppWidgetProviderInfo?,
    val label: String,
    val appName: String,
    val isWorkProfile: Boolean
) {
    val id: Int get() = entity.appWidgetId
    val cells: GridWidget
        get() = GridWidget(id, entity.column, entity.row, entity.columnSpan, entity.rowSpan)
    val canReconfigure: Boolean get() = info?.canReconfigure == true
}

/** A widget that can be added. */
data class WidgetProvider(
    val info: AppWidgetProviderInfo,
    val label: String,
    val description: String?,
    val columnSpan: Int,
    val rowSpan: Int
) {
    val key: String get() = "${info.provider.flattenToString()}/${info.profile.hashCode()}"
}

/** An app and the widgets it offers. */
data class WidgetApp(
    val packageName: String,
    val userHandle: Int,
    val name: String,
    val isWorkProfile: Boolean,
    val providers: List<WidgetProvider>
) {
    val key: String get() = "$packageName/$userHandle"
}

private fun AppWidgetProviderInfo.hasFeature(feature: Int): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && widgetFeatures and feature != 0

val AppWidgetProviderInfo.canReconfigure: Boolean
    get() = configure != null && hasFeature(AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE)

/** Whether its settings must be shown when it is added, rather than only on request. */
val AppWidgetProviderInfo.needsConfiguration: Boolean
    get() = configure != null &&
            !(canReconfigure &&
                    hasFeature(AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL))

/**
 * Whether [other] describes the same widget in the same way. The system hands out a new object
 * each time, and it does not compare by value.
 */
fun AppWidgetProviderInfo.isSameAs(other: AppWidgetProviderInfo): Boolean =
    provider == other.provider && profile == other.profile && configure == other.configure &&
            sizes() == other.sizes() && widgetCategory == other.widgetCategory &&
            initialLayout == other.initialLayout && previewImage == other.previewImage &&
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.P ||
                    widgetFeatures == other.widgetFeatures)

private fun AppWidgetProviderInfo.sizes(): List<Int> = buildList {
    addAll(listOf(minWidth, minHeight, minResizeWidth, minResizeHeight, resizeMode))
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        addAll(listOf(maxResizeWidth, maxResizeHeight, targetCellWidth, targetCellHeight))
    }
}

val AppWidgetProviderInfo.isListedInPickers: Boolean
    get() = widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0 &&
            !hasFeature(AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER)

/**
 * The space at each side of the grid. With the half gap inside its outer cells, widgets start and
 * end where Home's apps do.
 */
val GRID_HORIZONTAL_PADDING = Dimens.APP_HORIZONTAL_SPACING - (WidgetGrid.GAP_DP / 2).dp

/**
 * A column's width in portrait. Sizes are always worked out for it, whatever the rotation: both
 * orientations share one layout, and portrait has the narrower columns.
 */
fun portraitColumnDp(context: Context): Float =
    (context.resources.configuration.smallestScreenWidthDp - 2 * GRID_HORIZONTAL_PADDING.value) /
            WidgetGrid.COLUMNS

/** The cells it takes to show a size in pixels, with the gap around it. */
private fun cellsFor(sizePx: Int, density: Float, cellDp: Float): Float =
    (sizePx / density + WidgetGrid.GAP_DP) / cellDp

/** The sizes the provider allows, for columns of [columnDp]. Its own sizes are in pixels. */
fun AppWidgetProviderInfo.spanLimits(columnDp: Float, density: Float): SpanLimits {
    fun range(
        minPx: Int, minResizePx: Int, maxResizePx: Int, cellDp: Float, max: Int
    ): IntRange {
        val smallest = if (minResizePx in 1 until minPx) minResizePx else minPx
        val min = WidgetGrid.spanFor(cellsFor(smallest, density, cellDp), max)
        // A maximum below the default size is a mistake of the provider, and ignored.
        val largest = if (maxResizePx > 0 && maxResizePx >= minPx) {
            cellsFor(maxResizePx, density, cellDp).roundToInt().coerceIn(min, max)
        } else {
            max
        }
        return min..largest
    }

    val hasMaximum = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    return SpanLimits(
        columns = range(
            minWidth, minResizeWidth, if (hasMaximum) maxResizeWidth else 0,
            columnDp, WidgetGrid.COLUMNS
        ),
        rows = range(
            minHeight, minResizeHeight, if (hasMaximum) maxResizeHeight else 0,
            WidgetGrid.ROW_HEIGHT_DP.toFloat(), WidgetGrid.MAX_ROW_SPAN
        )
    )
}

/** What [current] can be resized to: only in the directions the provider allows. */
fun AppWidgetProviderInfo.resizeLimits(
    current: GridWidget,
    columnDp: Float,
    density: Float
): SpanLimits {
    val limits = spanLimits(columnDp, density).including(current)
    return SpanLimits(
        columns = if (resizeMode and AppWidgetProviderInfo.RESIZE_HORIZONTAL != 0) {
            limits.columns
        } else {
            current.columnSpan..current.columnSpan
        },
        rows = if (resizeMode and AppWidgetProviderInfo.RESIZE_VERTICAL != 0) {
            limits.rows
        } else {
            current.rowSpan..current.rowSpan
        }
    )
}

/** The columns and rows it is added with. */
fun AppWidgetProviderInfo.defaultSpans(
    columnDp: Float,
    density: Float
): Pair<Int, Int> {
    var columns =
        WidgetGrid.spanFor(cellsFor(minWidth, density, columnDp), WidgetGrid.COLUMNS)
    var rows = WidgetGrid.spanFor(
        cellsFor(minHeight, density, WidgetGrid.ROW_HEIGHT_DP.toFloat()), WidgetGrid.MAX_ROW_SPAN
    )
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        // Counted in the cells of a usual launcher grid, which are about two of Minimo's each way.
        columns = maxOf(columns, (targetCellWidth * 2).coerceAtMost(WidgetGrid.COLUMNS))
        rows = maxOf(rows, (targetCellHeight * 2).coerceAtMost(WidgetGrid.MAX_ROW_SPAN))
    }
    return columns to rows
}
