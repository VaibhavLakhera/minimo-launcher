package com.minimo.launcher.widgets

import kotlin.math.ceil
import kotlin.math.sign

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

/** The edges a widget is resized by. */
enum class WidgetEdge { Start, End, Top, Bottom }

/**
 * The rules of Home's widget grid. The columns stretch to the screen width and the rows have a
 * fixed height, so one layout suits both orientations. The apps follow right below it, so it is
 * only as tall as its widgets: rows without any are closed up.
 */
object WidgetGrid {
    const val COLUMNS = 8
    const val ROW_HEIGHT_DP = 44
    const val MAX_ROW_SPAN = 20

    /** The space between two widgets. Each keeps half of it free on every side of its cells. */
    const val GAP_DP = 16

    /** The whole cells it takes to fit [cells], at least 1 and at most [max]. */
    fun spanFor(cells: Float, max: Int): Int = ceil(cells).toInt().coerceIn(1, max)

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

    /**
     * The layout with [widget] added in a free spot. Rows left empty by a removed widget are closed
     * up first, as Home does not show them.
     */
    fun add(widgets: List<GridWidget>, widget: GridWidget): List<GridWidget> {
        val shown = compact(widgets)
        return shown + placeInFreeSpot(shown, widget)
    }

    /** [widget] moved by whole cells, kept inside the grid. */
    fun move(widget: GridWidget, columns: Int, rows: Int, maxRow: Int = Int.MAX_VALUE): GridWidget =
        widget.copy(
            column = (widget.column + columns).coerceIn(0, COLUMNS - widget.columnSpan),
            row = (widget.row + rows).coerceIn(0, maxRow.coerceAtLeast(0))
        )

    /**
     * [widget] with one [edge] moved by [cells] (positive is towards the end or down). Its top may
     * end up over other widgets or above the grid, which [resizeTo] solves.
     */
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

            WidgetEdge.Top -> {
                val span = clampSpan(widget.rowSpan - cells, limits.rows, Int.MAX_VALUE)
                widget.copy(row = widget.bottomRow - span, rowSpan = span)
            }

            WidgetEdge.Start -> {
                val span = clampSpan(widget.columnSpan - cells, limits.columns, widget.endColumn)
                widget.copy(column = widget.endColumn - span, columnSpan = span)
            }
        }

    // The space left wins over the widget's own minimum: it must never leave the grid.
    private fun clampSpan(span: Int, limits: IntRange, available: Int): Int =
        span.coerceIn(limits.first, limits.last.coerceAtLeast(limits.first)).coerceAtMost(available)

    /** The layout with [resized] at its new size. */
    fun resizeTo(widgets: List<GridWidget>, resized: GridWidget): List<GridWidget> =
        compact(resizeKeepingRows(widgets, resized))

    /**
     * As [resizeTo], but with the rows it empties, so the top edge stays under the finger while it
     * is dragged down. A widget only grows upwards into free rows: there is no room above the grid,
     * and the widgets above stay. The rest of its new height goes below.
     */
    fun resizeKeepingRows(
        widgets: List<GridWidget>, resized: GridWidget
    ): List<GridWidget> {
        val start = widgets.firstOrNull { it.id == resized.id } ?: return widgets
        val top = widgets.filter {
            it.id != start.id && it.bottomRow <= start.row &&
                    it.column < resized.endColumn && resized.column < it.endColumn
        }.maxOfOrNull { it.bottomRow } ?: 0
        return pushDown(widgets, resized.copy(row = maxOf(resized.row, top)))
    }

    /**
     * The layout after dragging a widget to [target]. Widgets it was dragged halfway past trade
     * places with it when there is room, and otherwise move down.
     */
    fun moveTo(widgets: List<GridWidget>, target: GridWidget): List<GridWidget> {
        val start = widgets.firstOrNull { it.id == target.id } ?: return widgets
        val others = widgets.filter { it.id != target.id }.associateByTo(LinkedHashMap()) { it.id }
        var moved = stopBeforeHalfway(others.values, start, target)

        others.values.filter { it.overlaps(moved) }
            .sortedWith(compareBy({ it.row }, { it.column }))
            .forEach { other ->
                fun fits(candidate: GridWidget) =
                    others.values.none { it.id != other.id && it.overlaps(candidate) }

                val vertical = sideOf(start.row, start.bottomRow, other.row, other.bottomRow)
                val horizontal =
                    sideOf(start.column, start.endColumn, other.column, other.endColumn)
                when {
                    // Dragged to its corner: neither has a place to trade.
                    vertical != 0 && horizontal != 0 -> Unit

                    vertical > 0 -> {
                        val lifted = (start.row until other.row).map { other.copy(row = it) }
                            .firstOrNull(::fits)
                        if (lifted != null) {
                            others[other.id] = lifted
                            if (moved.overlaps(lifted)) moved = moved.copy(row = lifted.bottomRow)
                        } else if (moved.row + moved.bottomRow > other.row + other.bottomRow) {
                            moved = moved.copy(row = maxOf(moved.row, other.bottomRow))
                        }
                    }

                    vertical < 0 -> moved = moved.copy(row = minOf(moved.row, other.row))

                    horizontal > 0 -> {
                        val shifted = (start.column until other.column)
                            .map { other.copy(column = it) }.firstOrNull(::fits)
                        if (shifted != null && shifted.endColumn + moved.columnSpan <= COLUMNS) {
                            others[other.id] = shifted
                            moved = moved.copy(column = maxOf(moved.column, shifted.endColumn))
                        }
                    }

                    horizontal < 0 -> {
                        val shifted =
                            (start.endColumn - other.columnSpan downTo other.column + 1)
                                .map { other.copy(column = it) }.firstOrNull(::fits)
                        if (shifted != null && shifted.column >= moved.columnSpan) {
                            others[other.id] = shifted
                            moved = moved.copy(
                                column = minOf(moved.column, shifted.column - moved.columnSpan)
                            )
                        }
                    }
                }
            }
        return compact(pushDown(widgets.map { others[it.id] ?: moved }, moved))
    }

    /**
     * The layout after moving [widget] the shortest way in one direction that changes anything, for
     * moving without dragging. Null when it cannot go there.
     */
    fun step(
        widgets: List<GridWidget>, widget: GridWidget, columns: Int, rows: Int
    ): List<GridWidget>? {
        val maxRow = lowestRowFor(widgets, widget)
        var previous = widget
        for (distance in 1..maxOf(COLUMNS, maxRow)) {
            val target = move(widget, columns * distance, rows * distance, maxRow)
            if (target == previous) return null
            previous = target
            val layout = moveTo(widgets, target)
            if (layout != widgets) return layout
        }
        return null
    }

    /** The lowest row [widget] can be dragged to: right below all the others. */
    fun lowestRowFor(widgets: List<GridWidget>, widget: GridWidget): Int =
        rowCount(widgets.filter { it.id != widget.id })

    /** Closes up the rows without any widget. Gaps beside a widget stay. */
    fun compact(widgets: List<GridWidget>): List<GridWidget> {
        val rows = rowCount(widgets)
        val emptyAbove = IntArray(rows + 1)
        for (row in 0 until rows) {
            val empty = widgets.none { row >= it.row && row < it.bottomRow }
            emptyAbove[row + 1] = emptyAbove[row] + if (empty) 1 else 0
        }
        return widgets.map {
            if (emptyAbove[it.row] == 0) it else it.copy(row = it.row - emptyAbove[it.row])
        }
    }

    /** [target], or the last cells on the way from [start] before it touches a widget too little. */
    private fun stopBeforeHalfway(
        others: Collection<GridWidget>, start: GridWidget, target: GridWidget
    ): GridWidget {
        var cells = target
        // Ends at [start] at the latest, as nothing overlaps there.
        while (true) {
            val touched = others.filter { it.overlaps(cells) }
            cells = when {
                touched.any {
                    !isHalfway(
                        sideOf(start.row, start.bottomRow, it.row, it.bottomRow),
                        cells.row, cells.bottomRow, it.row, it.bottomRow
                    )
                } -> cells.copy(row = cells.row + (start.row - cells.row).sign)

                touched.any {
                    !isHalfway(
                        sideOf(start.column, start.endColumn, it.column, it.endColumn),
                        cells.column, cells.endColumn, it.column, it.endColumn
                    )
                } -> cells.copy(column = cells.column + (start.column - cells.column).sign)

                else -> return cells
            }
        }
    }

    /** 1 when the other lies after these cells along one axis, -1 when before, 0 when beside. */
    private fun sideOf(from: Int, until: Int, otherFrom: Int, otherUntil: Int): Int = when {
        otherFrom >= until -> 1
        otherUntil <= from -> -1
        else -> 0
    }

    /** Whether the edge that leads on the way to [side] reached the middle of the other. */
    private fun isHalfway(
        side: Int, from: Int, until: Int, otherFrom: Int, otherUntil: Int
    ): Boolean = when {
        side > 0 -> 2 * until >= otherFrom + otherUntil
        side < 0 -> 2 * from <= otherFrom + otherUntil
        else -> true
    }

    /**
     * The layout with [changed] where it was put. Widgets in its way move down just far enough, and
     * may push others in turn. The rest stay put.
     */
    internal fun pushDown(widgets: List<GridWidget>, changed: GridWidget): List<GridWidget> {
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
