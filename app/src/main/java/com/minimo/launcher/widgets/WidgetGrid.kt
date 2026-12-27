package com.minimo.launcher.widgets

import kotlin.math.ceil

/** A widget's cells in the grid. Column 0 is at the start edge, so right to left layouts mirror. */
data class GridWidget(
    val id: Int,
    val column: Int,
    val row: Int,
    val columnSpan: Int,
    val rowSpan: Int
) {
    val endColumn: Int get() = column + columnSpan
    val bottomRow: Int get() = row + rowSpan

    fun overlaps(other: GridWidget): Boolean =
        column < other.endColumn && other.column < endColumn &&
                row < other.bottomRow && other.row < bottomRow
}

/** The sizes a widget supports, in cells. */
data class SpanLimits(val columns: IntRange, val rows: IntRange) {
    val canResizeColumns: Boolean get() = columns.first < columns.last
    val canResizeRows: Boolean get() = rows.first < rows.last

    /**
     * Widened to the size [widget] already has. A size outside the limits must stay as it is when
     * the resize starts, rather than jump to the nearest allowed one.
     */
    fun including(widget: GridWidget): SpanLimits = SpanLimits(
        columns = minOf(columns.first, widget.columnSpan)..maxOf(columns.last, widget.columnSpan),
        rows = minOf(rows.first, widget.rowSpan)..maxOf(rows.last, widget.rowSpan)
    )
}

enum class WidgetEdge { Start, Top, End, Bottom }

/**
 * The rules of Home's widget grid. The columns stretch to the screen width and the rows have a
 * fixed height, so one layout suits both orientations.
 */
object WidgetGrid {
    const val COLUMNS = 8
    const val ROW_HEIGHT_DP = 44
    const val MAX_ROW_SPAN = 20

    /** How many cells of [cellDp] it takes to fit [sizeDp], at least 1 and at most [max]. */
    fun spanFor(sizeDp: Float, cellDp: Float, max: Int): Int =
        if (cellDp <= 0f) 1 else ceil(sizeDp / cellDp).toInt().coerceIn(1, max)

    fun rowCount(widgets: List<GridWidget>): Int = widgets.maxOfOrNull { it.bottomRow } ?: 0

    /** Puts [widget] in the topmost gap it fits in, or below all the others. */
    fun placeInFreeSpot(widgets: List<GridWidget>, widget: GridWidget): GridWidget {
        val columnSpan = widget.columnSpan.coerceIn(1, COLUMNS)
        for (row in 0..rowCount(widgets)) {
            for (column in 0..COLUMNS - columnSpan) {
                val candidate = widget.copy(column = column, row = row, columnSpan = columnSpan)
                if (widgets.none { it.id != widget.id && it.overlaps(candidate) }) return candidate
            }
        }
        // Not reached: the row below all widgets is always free.
        return widget.copy(column = 0, row = rowCount(widgets), columnSpan = columnSpan)
    }

    /** [widget] moved by whole cells, kept inside the grid. */
    fun move(widget: GridWidget, columns: Int, rows: Int, maxRow: Int = Int.MAX_VALUE): GridWidget =
        widget.copy(
            column = (widget.column + columns).coerceIn(0, COLUMNS - widget.columnSpan),
            row = (widget.row + rows).coerceIn(0, maxRow.coerceAtLeast(0))
        )

    /** [widget] with one [edge] moved by [cells] (positive is towards the end or down). */
    fun resize(widget: GridWidget, edge: WidgetEdge, cells: Int, limits: SpanLimits): GridWidget =
        when (edge) {
            WidgetEdge.End -> widget.copy(
                columnSpan = clampSpan(
                    widget.columnSpan + cells, limits.columns, COLUMNS - widget.column
                )
            )

            WidgetEdge.Bottom -> widget.copy(
                rowSpan = clampSpan(widget.rowSpan + cells, limits.rows, Int.MAX_VALUE)
            )

            WidgetEdge.Start -> {
                val span = clampSpan(widget.columnSpan - cells, limits.columns, widget.endColumn)
                widget.copy(column = widget.endColumn - span, columnSpan = span)
            }

            WidgetEdge.Top -> {
                val span = clampSpan(widget.rowSpan - cells, limits.rows, widget.bottomRow)
                widget.copy(row = widget.bottomRow - span, rowSpan = span)
            }
        }

    // The space left wins over the widget's own minimum: it must never leave the grid.
    private fun clampSpan(span: Int, limits: IntRange, available: Int): Int =
        span.coerceIn(limits.first, limits.last.coerceAtLeast(limits.first)).coerceAtMost(available)

    /**
     * The layout with [changed] where it was put. Widgets in its way move down just far enough, and
     * may push others in turn. The rest stay put, gaps included.
     */
    fun apply(widgets: List<GridWidget>, changed: GridWidget): List<GridWidget> {
        val placed = mutableListOf(changed)
        widgets.filter { it.id != changed.id }
            .sortedWith(compareBy({ it.row }, { it.column }))
            .forEach { widget ->
                var candidate = widget
                while (true) {
                    val obstacle = placed.filter { it.overlaps(candidate) }
                        .maxOfOrNull { it.bottomRow } ?: break
                    candidate = candidate.copy(row = obstacle)
                }
                placed += candidate
            }
        val byId = placed.associateBy { it.id }
        return widgets.mapNotNull { byId[it.id] }
    }
}
