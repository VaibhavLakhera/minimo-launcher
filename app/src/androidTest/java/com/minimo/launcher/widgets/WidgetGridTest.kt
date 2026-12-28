package com.minimo.launcher.widgets

import android.appwidget.AppWidgetProviderInfo
import android.graphics.Rect
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WidgetGridTest {
    private val anySize = SpanLimits(1..WidgetGrid.COLUMNS, 1..WidgetGrid.MAX_ROW_SPAN)

    @Test
    fun overlapNeedsASharedCell() {
        val widget = GridWidget(1, 0, 0, 4, 2)
        assertTrue(widget.overlaps(GridWidget(2, 3, 1, 4, 2)))
        assertFalse(widget.overlaps(GridWidget(2, 4, 0, 4, 2)))
        assertFalse(widget.overlaps(GridWidget(2, 0, 2, 4, 2)))
    }

    @Test
    fun spanRoundsUpAndStaysInRange() {
        assertEquals(1, WidgetGrid.spanFor(0f, 44f, 8))
        assertEquals(1, WidgetGrid.spanFor(44f, 44f, 8))
        assertEquals(2, WidgetGrid.spanFor(45f, 44f, 8))
        assertEquals(8, WidgetGrid.spanFor(900f, 44f, 8))
    }

    @Test
    fun newWidgetTakesTheTopmostGap() {
        val widgets = listOf(GridWidget(1, 0, 0, 4, 2), GridWidget(2, 0, 2, 8, 2))
        val new = GridWidget(3, 0, 0, 4, 2)
        assertEquals(new.copy(column = 4), WidgetGrid.placeInFreeSpot(widgets, new))
        val wide = new.copy(columnSpan = 8)
        assertEquals(wide.copy(row = 4), WidgetGrid.placeInFreeSpot(widgets, wide))
        assertEquals(new, WidgetGrid.placeInFreeSpot(emptyList(), new))
    }

    @Test
    fun moveStaysInsideTheGrid() {
        val widget = GridWidget(1, 2, 2, 4, 2)
        assertEquals(widget.copy(column = 4, row = 5), WidgetGrid.move(widget, 9, 9, maxRow = 5))
        assertEquals(widget.copy(column = 0, row = 0), WidgetGrid.move(widget, -9, -9))
    }

    @Test
    fun resizeKeepsTheOppositeEdge() {
        val widget = GridWidget(1, 2, 2, 4, 2)
        assertEquals(
            widget.copy(columnSpan = 6), WidgetGrid.resize(widget, WidgetEdge.End, 9, anySize)
        )
        assertEquals(
            widget.copy(column = 0, columnSpan = 6),
            WidgetGrid.resize(widget, WidgetEdge.Start, -9, anySize)
        )
        assertEquals(
            widget.copy(row = 0, rowSpan = 4),
            WidgetGrid.resize(widget, WidgetEdge.Top, -9, anySize)
        )
        assertEquals(
            widget.copy(rowSpan = 5), WidgetGrid.resize(widget, WidgetEdge.Bottom, 3, anySize)
        )
    }

    @Test
    fun resizeStopsAtTheWidgetsLimits() {
        val widget = GridWidget(1, 2, 2, 4, 3)
        val limits = SpanLimits(3..5, 2..3)
        assertEquals(3, WidgetGrid.resize(widget, WidgetEdge.End, -9, limits).columnSpan)
        assertEquals(5, WidgetGrid.resize(widget, WidgetEdge.End, 9, limits).columnSpan)
        assertEquals(
            widget.copy(column = 3, columnSpan = 3),
            WidgetGrid.resize(widget, WidgetEdge.Start, 9, limits)
        )
        assertEquals(3, WidgetGrid.resize(widget, WidgetEdge.Bottom, 9, limits).rowSpan)
    }

    @Test
    fun widgetsInTheWayMoveDownInTurn() {
        val first = GridWidget(1, 0, 0, 8, 2)
        val second = GridWidget(2, 0, 2, 4, 2)
        val third = GridWidget(3, 0, 4, 8, 1)
        assertEquals(
            listOf(first.copy(rowSpan = 3), second.copy(row = 3), third.copy(row = 5)),
            WidgetGrid.apply(listOf(first, second, third), first.copy(rowSpan = 3))
        )
    }

    @Test
    fun widgetsOutOfTheWayKeepTheirGaps() {
        val moved = GridWidget(1, 0, 0, 4, 2)
        val other = GridWidget(2, 0, 6, 4, 2)
        assertEquals(
            listOf(moved.copy(column = 4, row = 6), other),
            WidgetGrid.apply(listOf(moved, other), moved.copy(column = 4, row = 6))
        )
    }

    @Test
    fun layoutsNeverOverlap() {
        val widgets = listOf(
            GridWidget(1, 0, 0, 5, 2), GridWidget(2, 5, 0, 3, 4),
            GridWidget(3, 0, 2, 3, 3), GridWidget(4, 3, 4, 5, 2), GridWidget(5, 0, 6, 8, 1)
        )
        widgets.forEach { widget ->
            for (row in 0..8) for (column in 0..WidgetGrid.COLUMNS - widget.columnSpan) {
                val changed = widget.copy(column = column, row = row)
                val layout = WidgetGrid.apply(widgets, changed)
                assertEquals(widgets.size, layout.size)
                assertTrue(changed in layout)
                layout.forEach { a ->
                    assertTrue(layout.none { it.id != a.id && it.overlaps(a) })
                }
            }
        }
    }

    @Test
    fun paddingCountsTowardsTheSizeAWidgetNeeds() {
        val info = AppWidgetProviderInfo().apply {
            minWidth = 110
            minHeight = 40
        }
        val padding = Rect(8, 8, 8, 8)
        assertEquals(3 to 1, info.defaultSpans(41f, 1f, Rect()))
        assertEquals(4 to 2, info.defaultSpans(41f, 1f, padding))
        val limits = info.spanLimits(41f, 1f, padding)
        assertEquals(4, limits.columns.first)
        assertEquals(2, limits.rows.first)
    }

    @Test
    fun resizeNeverJumpsFromASizeOutsideTheLimits() {
        val widget = GridWidget(1, 0, 0, 7, 1)
        val limits = SpanLimits(3..4, 2..5).including(widget)
        assertEquals(SpanLimits(3..7, 1..5), limits)
        assertEquals(widget, WidgetGrid.resize(widget, WidgetEdge.End, 0, limits))
        assertEquals(widget, WidgetGrid.resize(widget, WidgetEdge.Bottom, 0, limits))
    }
}
