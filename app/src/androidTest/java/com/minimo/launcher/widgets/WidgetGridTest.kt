package com.minimo.launcher.widgets

import android.appwidget.AppWidgetProviderInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.minimo.launcher.ui.settings.widgets.searchWidgets
import com.minimo.launcher.utils.SearchMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.random.Random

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
        assertEquals(1, WidgetGrid.spanFor(0f, 8))
        assertEquals(1, WidgetGrid.spanFor(1f, 8))
        assertEquals(2, WidgetGrid.spanFor(1.02f, 8))
        assertEquals(8, WidgetGrid.spanFor(20f, 8))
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
            WidgetGrid.resizeTo(listOf(first, second, third), first.copy(rowSpan = 3))
        )
    }

    @Test
    fun rowsWithoutWidgetsCloseUpButGapsBesideOnesStay() {
        val tall = GridWidget(1, 0, 2, 4, 4)
        val lower = GridWidget(2, 4, 4, 4, 2)
        val last = GridWidget(3, 0, 9, 8, 1)
        assertEquals(
            listOf(tall.copy(row = 0), lower.copy(row = 2), last.copy(row = 4)),
            WidgetGrid.compact(listOf(tall, lower, last))
        )
        assertEquals(emptyList<GridWidget>(), WidgetGrid.compact(emptyList()))
    }

    @Test
    fun anAddedWidgetIgnoresRowsARemovedOneLeft() {
        // The widget that was in rows 0 to 3 is gone, and Home shows this one at the top.
        val left = GridWidget(2, 0, 4, 8, 4)
        val new = GridWidget(3, 0, 0, 8, 2)
        assertEquals(
            listOf(left.copy(row = 0), new.copy(row = 4)), WidgetGrid.add(listOf(left), new)
        )
        // Free cells beside a widget are still used.
        val narrow = GridWidget(2, 0, 4, 4, 4)
        assertEquals(
            listOf(narrow.copy(row = 0), new.copy(column = 4, columnSpan = 4)),
            WidgetGrid.add(listOf(narrow), new.copy(columnSpan = 4))
        )
        assertEquals(listOf(new), WidgetGrid.add(emptyList(), new))
    }

    @Test
    fun shrinkingAWidgetPullsUpWhatIsBelow() {
        val first = GridWidget(1, 0, 0, 8, 4)
        val second = GridWidget(2, 0, 4, 8, 2)
        assertEquals(
            listOf(first.copy(rowSpan = 2), second.copy(row = 2)),
            WidgetGrid.resizeTo(listOf(first, second), first.copy(rowSpan = 2))
        )
    }

    @Test
    fun theTopEdgeGrowsIntoFreeRowsAndThenDownwards() {
        val above = GridWidget(1, 0, 0, 4, 2)
        val beside = GridWidget(2, 4, 0, 4, 8)
        val widget = GridWidget(3, 0, 4, 4, 2)
        val below = GridWidget(4, 0, 8, 8, 2)
        val widgets = listOf(above, beside, widget, below)
        fun drag(rows: Int) = WidgetGrid.resizeTo(
            widgets, WidgetGrid.resize(widget, WidgetEdge.Top, rows, anySize)
        )

        // Rows 2 and 3 are free, so its bottom stays.
        assertEquals(
            listOf(above, beside, widget.copy(row = 2, rowSpan = 4), below), drag(-2)
        )
        // The widget above stays, and the one below makes room.
        assertEquals(
            listOf(above, beside, widget.copy(row = 2, rowSpan = 8), below.copy(row = 10)),
            drag(-6)
        )
        assertEquals(listOf(above, beside, widget.copy(row = 5, rowSpan = 1), below), drag(1))
        assertEquals(drag(1), drag(5))
    }

    @Test
    fun shrinkingFromTheTopClosesUpOnceDropped() {
        val first = GridWidget(1, 0, 0, 8, 4)
        val second = GridWidget(2, 0, 4, 8, 2)
        val widgets = listOf(first, second)
        val resized = WidgetGrid.resize(first, WidgetEdge.Top, 3, anySize)
        assertEquals(
            listOf(first.copy(row = 3, rowSpan = 1), second),
            WidgetGrid.resizeKeepingRows(widgets, resized)
        )
        assertEquals(
            listOf(first.copy(rowSpan = 1), second.copy(row = 1)),
            WidgetGrid.resizeTo(widgets, resized)
        )
    }

    @Test
    fun draggingHalfwayPastAWidgetTradesPlaces() {
        // Different heights, so each direction has its own halfway point.
        val top = GridWidget(1, 0, 0, 8, 2)
        val bottom = GridWidget(2, 0, 2, 8, 6)
        val widgets = listOf(top, bottom)
        val swapped = listOf(top.copy(row = 6), bottom.copy(row = 0))
        for (row in 0..8) {
            assertEquals(
                "down to $row", if (row >= 3) swapped else widgets,
                WidgetGrid.moveTo(widgets, top.copy(row = row))
            )
        }
        for (row in 0..2) {
            assertEquals(
                "up to $row", if (row <= 1) swapped else widgets,
                WidgetGrid.moveTo(widgets, bottom.copy(row = row))
            )
        }
    }

    @Test
    fun widgetsSideBySideTradePlaces() {
        val start = GridWidget(1, 0, 0, 3, 4)
        val end = GridWidget(2, 3, 0, 5, 4)
        val widgets = listOf(start, end)
        val swapped = listOf(start.copy(column = 5), end.copy(column = 0))
        assertEquals(widgets, WidgetGrid.moveTo(widgets, start.copy(column = 2)))
        assertEquals(swapped, WidgetGrid.moveTo(widgets, start.copy(column = 3)))
        assertEquals(widgets, WidgetGrid.moveTo(widgets, end.copy(column = 2)))
        assertEquals(swapped, WidgetGrid.moveTo(widgets, end.copy(column = 1)))
    }

    @Test
    fun aWidgetCanGoBelowTheOneBesideIt() {
        val start = GridWidget(1, 0, 0, 4, 5)
        val end = GridWidget(2, 4, 0, 4, 5)
        val widgets = listOf(start, end)
        assertEquals(5, WidgetGrid.lowestRowFor(widgets, start))
        assertEquals(
            listOf(start.copy(row = 5), end), WidgetGrid.moveTo(widgets, start.copy(row = 5))
        )
    }

    @Test
    fun stepsSkipMovesThatChangeNothing() {
        val top = GridWidget(1, 0, 0, 8, 4)
        val bottom = GridWidget(2, 0, 4, 8, 4)
        val widgets = listOf(top, bottom)
        val swapped = listOf(top.copy(row = 4), bottom.copy(row = 0))
        assertEquals(swapped, WidgetGrid.step(widgets, top, 0, 1))
        assertEquals(swapped, WidgetGrid.step(widgets, bottom, 0, -1))
        assertEquals(null, WidgetGrid.step(widgets, top, 0, -1))
        assertEquals(null, WidgetGrid.step(widgets, bottom, 0, 1))
        assertEquals(null, WidgetGrid.step(widgets, top, 1, 0))
    }

    @Test
    fun layoutsStayValid() {
        val random = Random(158)
        repeat(300) {
            // Built up the way widgets are added.
            var widgets = emptyList<GridWidget>()
            repeat(random.nextInt(1, 7)) { id ->
                val new =
                    GridWidget(id, 0, 0, random.nextInt(1, 9), random.nextInt(1, 7))
                widgets = widgets + WidgetGrid.placeInFreeSpot(widgets, new)
            }
            assertValid(widgets, widgets)
            repeat(20) {
                val widget = widgets.random(random)
                assertEquals(widgets, WidgetGrid.moveTo(widgets, widget))
                val next = if (random.nextBoolean()) {
                    val target = WidgetGrid.move(
                        widget, random.nextInt(-8, 9), random.nextInt(-12, 13),
                        WidgetGrid.lowestRowFor(widgets, widget)
                    )
                    WidgetGrid.moveTo(widgets, target)
                } else {
                    WidgetGrid.resizeTo(
                        widgets,
                        WidgetGrid.resize(
                            widget,
                            WidgetEdge.entries.random(random),
                            random.nextInt(-6, 7),
                            anySize
                        )
                    )
                }
                assertValid(widgets, next)
                widgets = next
            }
        }
    }

    /** No widget lost, none overlapping or outside the grid, and no empty rows. */
    private fun assertValid(before: List<GridWidget>, layout: List<GridWidget>) {
        val message = "$before -> $layout"
        assertEquals(message, before.map { it.id }, layout.map { it.id })
        layout.forEach { a ->
            assertTrue(message, a.column >= 0 && a.endColumn <= WidgetGrid.COLUMNS && a.row >= 0)
            assertTrue(message, layout.none { it.id != a.id && it.overlaps(a) })
        }
        for (row in 0 until WidgetGrid.rowCount(layout)) {
            assertTrue(message, layout.any { row >= it.row && row < it.bottomRow })
        }
    }

    @Test
    fun theGapCountsTowardsTheSizeAWidgetNeeds() {
        val info = AppWidgetProviderInfo().apply {
            minWidth = 110
            minHeight = 40
        }
        assertEquals(4 to 2, info.defaultSpans(39f, 1f))
        val limits = info.spanLimits(39f, 1f)
        assertEquals(4, limits.columns.first)
        assertEquals(2, limits.rows.first)
    }

    @Test
    fun searchLooksAtAppsWidgetsAndDescriptions() {
        fun widget(label: String, description: String?) =
            WidgetProvider(AppWidgetProviderInfo(), label, description, 4, 2)

        val month = widget("Month view", "See your events at a glance")
        val agenda = widget("Schedule", null)
        val calendar = WidgetApp("a", 0, "Calendar", false, listOf(month, agenda))
        val clock = WidgetApp("b", 0, "Clock", false, listOf(widget("Digital", "Shows the time")))
        val apps = listOf(calendar, clock)
        fun search(text: String, mode: SearchMode = SearchMode.Contains) =
            searchWidgets(apps, text, mode)

        assertEquals(apps, search(""))
        assertEquals(listOf(calendar), search("calen"))
        assertEquals(listOf(calendar.copy(providers = listOf(agenda))), search("sched"))
        assertEquals(listOf(calendar.copy(providers = listOf(month))), search("EVENTS"))
        assertEquals(
            listOf(calendar.copy(providers = listOf(month))),
            search("events", SearchMode.StartsWith)
        )
        assertEquals(emptyList<WidgetApp>(), search("view of", SearchMode.StartsWith))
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
