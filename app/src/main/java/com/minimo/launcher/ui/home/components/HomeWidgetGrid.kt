package com.minimo.launcher.ui.home.components

import android.view.View
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.minimo.launcher.R
import com.minimo.launcher.ui.settings.widgets.WidgetsState
import com.minimo.launcher.ui.settings.widgets.WidgetsViewModel
import com.minimo.launcher.widgets.GRID_HORIZONTAL_PADDING
import com.minimo.launcher.widgets.GridWidget
import com.minimo.launcher.widgets.HomeWidget
import com.minimo.launcher.widgets.SpanLimits
import com.minimo.launcher.widgets.WidgetEdge
import com.minimo.launcher.widgets.WidgetGrid
import com.minimo.launcher.widgets.portraitColumnDp
import com.minimo.launcher.widgets.resizeLimits
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

/** The grid's key in Home's list. */
const val WIDGET_GRID_KEY = "widgets"

private val ROW_HEIGHT = WidgetGrid.ROW_HEIGHT_DP.dp
private val HALF_GAP = (WidgetGrid.GAP_DP / 2).dp

// A resize handle's touch area: along the widget's edge, and how far it reaches past and into it.
// Mostly into it, away from the screen edge that a wide widget touches.
private val HANDLE_TOUCH_LENGTH = 160.dp
private val HANDLE_TOUCH_OUTSIDE = 16.dp
private val HANDLE_TOUCH_INSIDE = 32.dp
private val HANDLE_LENGTH = 40.dp
private val HANDLE_THICKNESS = 10.dp
private val HANDLE_INSET = 6.dp

// While editing, dragging this close to the top or bottom scrolls Home by this much a second.
private val AUTO_SCROLL_EDGE = 24.dp
private val AUTO_SCROLL_SPEED = 360.dp

/**
 * A widget being moved (no [edge]) or resized by one edge, in [widgets]. It cannot be moved below
 * [maxRow], as only empty rows would follow.
 */
private class WidgetDrag(
    val widgets: List<GridWidget>,
    val start: GridWidget,
    val edge: WidgetEdge?,
    val limits: SpanLimits
) {
    val maxRow = WidgetGrid.lowestRowFor(widgets, start)

    /** How far the finger went, in pixels; a positive x is towards the end edge. */
    var offset by mutableStateOf(Offset.Zero)

    /** The cells under the finger. */
    var target by mutableStateOf(start)

    /** The layout to show meanwhile. */
    val layout by derivedStateOf {
        if (edge == null) {
            WidgetGrid.moveTo(widgets, target)
        } else {
            WidgetGrid.resizeKeepingRows(widgets, target)
        }
    }

    /** The layout once it is dropped. */
    val result: List<GridWidget> get() = WidgetGrid.compact(layout)

    /** Whether going further down still changes something, so Home should scroll along. */
    val canGoDown: Boolean
        get() = when (edge) {
            null -> target.row < maxRow
            WidgetEdge.Top -> target.rowSpan > limits.rows.first
            else -> target.rowSpan < limits.rows.last
        }

    /** The same for going up. */
    val canGoUp: Boolean
        get() = edge != WidgetEdge.Top || target.rowSpan < limits.rows.last
}

/**
 * The widgets, as one item at the top of Home's list: they scroll with the apps, and the apps
 * follow right below them. [bottomInset] is the part of the list covered from below.
 */
@Composable
fun HomeWidgetGrid(
    viewModel: WidgetsViewModel,
    state: WidgetsState,
    active: Boolean,
    listState: LazyListState,
    bottomInset: Dp,
    contentColor: Color,
    onRemoveRequest: (widgetId: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val editing = state.editing
    var drag by remember { mutableStateOf<WidgetDrag?>(null) }
    // Leaving edit mode mid-drag drops the widget back where it was.
    LaunchedEffect(editing) { if (!editing) drag = null }

    // Kept while scrolled out of sight: building the widgets' views again would drop frames, lose
    // where their own lists were scrolled to, and end a drag that scrolls Home.
    val pinnable = LocalPinnableContainer.current
    DisposableEffect(pinnable) {
        val pin = pinnable?.pin()
        onDispose { pin?.release() }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = GRID_HORIZONTAL_PADDING, end = GRID_HORIZONTAL_PADDING, bottom = 8.dp)
    ) {
        val columnDp = maxWidth / WidgetGrid.COLUMNS
        val columnPx = with(density) { columnDp.toPx() }
        val rowPx = with(density) { ROW_HEIGHT.toPx() }

        val saved = remember(state.widgets) {
            WidgetGrid.compact(state.widgets.map { it.cells })
        }
        val layout = drag?.layout ?: saved
        val dropCells = drag?.let { own -> layout.firstOrNull { it.id == own.start.id } }
        // Never shorter during a drag, or the list could scroll away under the finger.
        val rows = maxOf(WidgetGrid.rowCount(saved), WidgetGrid.rowCount(layout))

        fun updateDrag(current: WidgetDrag, delta: Offset) {
            current.offset += delta
            val columns = (current.offset.x / columnPx).roundToInt()
            val movedRows = (current.offset.y / rowPx).roundToInt()
            current.target = when (val edge = current.edge) {
                null -> WidgetGrid.move(current.start, columns, movedRows, current.maxRow)
                WidgetEdge.Start, WidgetEdge.End ->
                    WidgetGrid.resize(current.start, edge, columns, current.limits)

                WidgetEdge.Top, WidgetEdge.Bottom ->
                    WidgetGrid.resize(current.start, edge, movedRows, current.limits)
            }
        }

        AutoScroll(drag, listState, rowPx, bottomInset, ::updateDrag)
        SnapHaptics(dropCells)
        if (editing) {
            ShowSelected(
                saved.firstOrNull { it.id == state.selectedId },
                listState,
                rowPx,
                bottomInset
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(ROW_HEIGHT * rows)
                .then(
                    if (editing) {
                        Modifier
                            .drawBehind {
                                for (row in 0..rows) for (column in 0..WidgetGrid.COLUMNS) {
                                    drawCircle(
                                        color = contentColor.copy(alpha = 0.35f),
                                        radius = 1.dp.toPx(),
                                        center = Offset(column * columnPx, row * rowPx)
                                    )
                                }
                            }
                            .pointerInput(Unit) { detectTapGestures { viewModel.onSelect(null) } }
                    } else {
                        Modifier
                    }
                )
        ) {
            if (dropCells != null) {
                // Where the widget lands when it is let go.
                Box(
                    Modifier
                        .cells(dropCells, columnDp)
                        .padding(HALF_GAP)
                        .background(
                            contentColor.copy(alpha = 0.2f), RoundedCornerShape(12.dp)
                        )
                )
            }

            state.widgets.forEach { widget ->
                key(widget.id) {
                    val savedCells = saved.firstOrNull { it.id == widget.id } ?: widget.cells
                    val cells = layout.firstOrNull { it.id == widget.id } ?: savedCells
                    val limits = remember(widget, context, density) {
                        val current = widget.cells
                        widget.info?.resizeLimits(
                            current, portraitColumnDp(context), density.density
                        )
                            ?: SpanLimits(
                                current.columnSpan..current.columnSpan,
                                current.rowSpan..current.rowSpan
                            )
                    }
                    val ownDrag = drag?.takeIf { it.start.id == widget.id }
                    val slot by animateIntOffsetAsState(
                        targetValue = IntOffset(
                            (cells.column * columnPx).roundToInt(), (cells.row * rowPx).roundToInt()
                        ),
                        label = "widget position"
                    )

                    Box(
                        modifier = Modifier
                            .zIndex(if (editing && widget.id == state.selectedId) 1f else 0f)
                            .offset {
                                // A moved widget follows the finger; a resized one snaps.
                                if (ownDrag != null && ownDrag.edge == null) {
                                    IntOffset(
                                        (ownDrag.start.column * columnPx + ownDrag.offset.x)
                                            .roundToInt(),
                                        (ownDrag.start.row * rowPx + ownDrag.offset.y).roundToInt()
                                    )
                                } else if (ownDrag != null) {
                                    IntOffset(
                                        (cells.column * columnPx).roundToInt(),
                                        (cells.row * rowPx).roundToInt()
                                    )
                                } else {
                                    slot
                                }
                            }
                            .size(columnDp * cells.columnSpan, ROW_HEIGHT * cells.rowSpan)
                            .padding(HALF_GAP)
                    ) {
                        WidgetContent(
                            viewModel = viewModel,
                            widget = widget,
                            interactive = active && !editing,
                            widthDp = (columnDp * widget.entity.columnSpan - HALF_GAP * 2).value,
                            contentColor = contentColor
                        )
                        if (editing) {
                            WidgetEditOverlay(
                                widget = widget,
                                cells = savedCells,
                                widgets = saved,
                                selected = widget.id == state.selectedId,
                                limits = limits,
                                width = columnDp * cells.columnSpan - HALF_GAP * 2,
                                height = ROW_HEIGHT * cells.rowSpan - HALF_GAP * 2,
                                contentColor = contentColor,
                                // A second tap lets go of it, so swipes over it scroll again.
                                onTap = {
                                    viewModel.onSelect(
                                        widget.id.takeIf { it != state.selectedId }
                                    )
                                },
                                onRemove = { onRemoveRequest(widget.id) },
                                onDragStart = { edge ->
                                    // One at a time: a second finger does not start another.
                                    if (drag != null) {
                                        null
                                    } else {
                                        WidgetDrag(saved, savedCells, edge, limits)
                                            .also { drag = it }
                                    }
                                },
                                onDrag = { own, delta -> if (own === drag) updateDrag(own, delta) },
                                onDragEnd = { own, dropped ->
                                    if (own === drag) {
                                        drag = null
                                        val result = own.result
                                        if (dropped && result != own.widgets) {
                                            viewModel.onLayoutChange(result)
                                        }
                                    }
                                },
                                onChange = viewModel::onLayoutChange
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Takes the size and place of [widget] in the grid. */
private fun Modifier.cells(widget: GridWidget, columnWidth: Dp): Modifier =
    offset(columnWidth * widget.column, ROW_HEIGHT * widget.row)
        .size(columnWidth * widget.columnSpan, ROW_HEIGHT * widget.rowSpan)

@Composable
private fun SnapHaptics(target: GridWidget?) {
    val haptics = LocalHapticFeedback.current
    var previous by remember { mutableStateOf<GridWidget?>(null) }
    LaunchedEffect(target) {
        if (target != null && previous != null) {
            haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
        }
        previous = target
    }
}

/** The part of the grid that is in view, in pixels from its top. Null while it is not placed. */
private fun LazyListState.visibleGrid(bottomInsetPx: Float): ClosedFloatingPointRange<Float>? {
    val grid = layoutInfo.visibleItemsInfo.firstOrNull { it.key == WIDGET_GRID_KEY } ?: return null
    val top = -grid.offset.toFloat()
    return top..top + layoutInfo.viewportSize.height - bottomInsetPx
}

/** Scrolls Home while a widget is held against its top or bottom. */
@Composable
private fun AutoScroll(
    drag: WidgetDrag?,
    listState: LazyListState,
    rowPx: Float,
    bottomInset: Dp,
    onScrolled: (WidgetDrag, Offset) -> Unit
) {
    val density = LocalDensity.current
    val scrolled by rememberUpdatedState(onScrolled)
    LaunchedEffect(drag) {
        if (drag == null || drag.edge == WidgetEdge.Start || drag.edge == WidgetEdge.End) {
            return@LaunchedEffect
        }
        val edgePx = with(density) { AUTO_SCROLL_EDGE.toPx() }
        val insetPx = with(density) { bottomInset.toPx() }
        val pxPerNano = with(density) { AUTO_SCROLL_SPEED.toPx() } / 1_000_000_000f
        var lastFrame = withFrameNanos { it }
        while (true) {
            val frame = withFrameNanos { it }
            val step = (frame - lastFrame) * pxPerNano
            lastFrame = frame

            val visible = listState.visibleGrid(insetPx) ?: continue
            // Resizing moves one edge only, which scrolls both ways.
            val top = drag.offset.y +
                    rowPx * if (drag.edge == WidgetEdge.Bottom) drag.start.bottomRow else drag.start.row
            val bottom = drag.offset.y +
                    rowPx * if (drag.edge == WidgetEdge.Top) drag.start.row else drag.start.bottomRow
            // Only the way it is dragged, as a tall widget can touch both ends at once.
            val scroll = when {
                drag.offset.y > 0 && drag.canGoDown && bottom > visible.endInclusive - edgePx -> step
                drag.offset.y < 0 && drag.canGoUp && top < visible.start + edgePx -> -step
                else -> 0f
            }
            if (scroll != 0f) {
                val consumed = listState.scrollBy(scroll)
                // The finger did not move, so the widget moves over the scrolled grid instead.
                if (consumed != 0f) scrolled(drag, Offset(0f, consumed))
            }
        }
    }
}

/** Scrolls to the selected widget if part of it is out of view, such as one just added below. */
@Composable
private fun ShowSelected(
    selected: GridWidget?,
    listState: LazyListState,
    rowPx: Float,
    bottomInset: Dp
) {
    val insetPx = with(LocalDensity.current) { bottomInset.toPx() }
    LaunchedEffect(selected?.id) {
        if (selected == null) return@LaunchedEffect
        // Home was only just opened when the widget comes from the picker.
        val visible = snapshotFlow { listState.visibleGrid(insetPx) }.filterNotNull().first()
        val top = selected.row * rowPx
        val bottom = selected.bottomRow * rowPx
        val height = visible.endInclusive - visible.start
        val distance = when {
            top < visible.start || bottom - top > height -> top - visible.start
            bottom > visible.endInclusive -> bottom - visible.endInclusive
            else -> 0f
        }
        if (distance != 0f) listState.animateScrollBy(distance)
    }
}

@Composable
private fun WidgetContent(
    viewModel: WidgetsViewModel,
    widget: HomeWidget,
    interactive: Boolean,
    widthDp: Float,
    contentColor: Color
) {
    val info = widget.info
    val startEditing by rememberUpdatedState { viewModel.startEditing(widget.id) }

    if (info == null) {
        UnavailableWidget(widget, interactive, contentColor, startEditing)
        return
    }

    val context = LocalContext.current
    // Created here rather than by AndroidView, so the size can be reported to it.
    var view by remember(context, widget.id, info.provider) {
        mutableStateOf(viewModel.createView(context, widget.id, info))
    }
    // A view that failed gets another try each time Home comes back.
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        if (view == null) view = viewModel.createView(context, widget.id, info)
    }
    val hostView = view
    if (hostView == null) {
        UnavailableWidget(widget, interactive, contentColor, startEditing)
        return
    }

    // The saved size only, not each step of a resize: every change makes the provider redraw.
    val heightDp = (ROW_HEIGHT * widget.entity.rowSpan - HALF_GAP * 2).value
    LaunchedEffect(hostView, widthDp, heightDp) {
        viewModel.reportSize(hostView, info, widthDp, heightDp)
    }

    key(hostView) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { hostView },
            update = {
                // Out of TalkBack's reach while Home is behind the drawer, or being edited.
                it.importantForAccessibility = if (interactive) {
                    View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
                } else {
                    View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                }
                it.onWidgetLongPress = { startEditing() }
            }
        )
    }
}

/** Stands in for a widget that cannot be shown, and can be edited like the others. */
@Composable
private fun UnavailableWidget(
    widget: HomeWidget,
    interactive: Boolean,
    contentColor: Color,
    onLongPress: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .border(1.dp, contentColor.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
            .combinedClickable(enabled = interactive, onLongClick = onLongPress, onClick = {}),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = stringResource(R.string.widget_unavailable_named, widget.appName),
            color = contentColor,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

/** Covers a widget while editing: takes its touches, and shows its outline and handles. */
@Composable
private fun BoxScope.WidgetEditOverlay(
    widget: HomeWidget,
    cells: GridWidget,
    widgets: List<GridWidget>,
    selected: Boolean,
    limits: SpanLimits,
    width: Dp,
    height: Dp,
    contentColor: Color,
    onTap: () -> Unit,
    onRemove: () -> Unit,
    onDragStart: (WidgetEdge?) -> WidgetDrag?,
    onDrag: (WidgetDrag, Offset) -> Unit,
    onDragEnd: (WidgetDrag, dropped: Boolean) -> Unit,
    onChange: (List<GridWidget>) -> Unit
) {
    val tap by rememberUpdatedState(onTap)
    val actions = widgetEditActions(cells, widgets, limits, onChange, onRemove)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(contentColor.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = contentColor.copy(alpha = if (selected) 1f else 0.5f),
                shape = RoundedCornerShape(12.dp)
            )
            .semantics {
                contentDescription = widget.label
                this.selected = selected
                customActions = actions
            }
            .pointerInput(Unit) { detectTapGestures { tap() } }
            // Only the selected widget moves; swipes over the others scroll the grid.
            .then(
                if (selected) {
                    Modifier.widgetDrag(null, onDragStart, onDrag, onDragEnd)
                } else {
                    Modifier
                }
            )
    )
    if (selected) {
        val edges = buildList {
            if (limits.canResizeColumns) {
                add(WidgetEdge.Start)
                add(WidgetEdge.End)
            }
            if (limits.canResizeRows) {
                add(WidgetEdge.Top)
                add(WidgetEdge.Bottom)
            }
        }
        edges.forEach { edge ->
            key(edge) { ResizeHandle(edge, width, height, onDragStart, onDrag, onDragEnd) }
        }
    }
}

/** A bar just inside one edge of a widget of [width] by [height], with a larger touch area. */
@Composable
private fun BoxScope.ResizeHandle(
    edge: WidgetEdge,
    width: Dp,
    height: Dp,
    onDragStart: (WidgetEdge?) -> WidgetDrag?,
    onDrag: (WidgetDrag, Offset) -> Unit,
    onDragEnd: (WidgetDrag, dropped: Boolean) -> Unit
) {
    val sideways = edge == WidgetEdge.Start || edge == WidgetEdge.End
    val along = if (sideways) height else width
    val across = if (sideways) width else height
    // On a small widget the handles shrink, so its middle third is left to move it by.
    val inside = min(HANDLE_TOUCH_INSIDE, across / 3)
    val touchLength = min(HANDLE_TOUCH_LENGTH, along)
    val touchDepth = HANDLE_TOUCH_OUTSIDE + inside
    val length = min(HANDLE_LENGTH, along / 2)
    val inset = min(HANDLE_INSET, (inside - HANDLE_THICKNESS) / 2).coerceAtLeast(0.dp)
    val barOffset = HANDLE_TOUCH_OUTSIDE + inset

    val (alignment, x, y) = when (edge) {
        WidgetEdge.Start -> Triple(Alignment.CenterStart, -HANDLE_TOUCH_OUTSIDE, 0.dp)
        WidgetEdge.End -> Triple(Alignment.CenterEnd, HANDLE_TOUCH_OUTSIDE, 0.dp)
        WidgetEdge.Top -> Triple(Alignment.TopCenter, 0.dp, -HANDLE_TOUCH_OUTSIDE)
        WidgetEdge.Bottom -> Triple(Alignment.BottomCenter, 0.dp, HANDLE_TOUCH_OUTSIDE)
    }
    val (barX, barY) = when (edge) {
        WidgetEdge.Start -> barOffset to 0.dp
        WidgetEdge.End -> -barOffset to 0.dp
        WidgetEdge.Top -> 0.dp to barOffset
        WidgetEdge.Bottom -> 0.dp to -barOffset
    }
    Box(
        modifier = Modifier
            .align(alignment)
            .offset(x, y)
            .size(
                width = if (sideways) touchDepth else touchLength,
                height = if (sideways) touchLength else touchDepth
            )
            .then(
                // Beside the screen edge, Android's back gesture would take the drag. Only the
                // handles are kept from it, as Android allows an app just 200dp on each side.
                if (sideways) Modifier.systemGestureExclusion() else Modifier
            )
            .widgetDrag(edge, onDragStart, onDrag, onDragEnd)
    ) {
        Box(
            Modifier
                .align(alignment)
                .offset(barX, barY)
                .size(
                    width = if (sideways) HANDLE_THICKNESS else length,
                    height = if (sideways) length else HANDLE_THICKNESS
                )
                .background(MaterialTheme.colorScheme.primary, CircleShape)
                .border(2.dp, MaterialTheme.colorScheme.onPrimary, CircleShape)
        )
    }
}

@Composable
private fun Modifier.widgetDrag(
    edge: WidgetEdge?,
    onDragStart: (WidgetEdge?) -> WidgetDrag?,
    onDrag: (WidgetDrag, Offset) -> Unit,
    onDragEnd: (WidgetDrag, dropped: Boolean) -> Unit
): Modifier {
    val start by rememberUpdatedState(onDragStart)
    val move by rememberUpdatedState(onDrag)
    val end by rememberUpdatedState(onDragEnd)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return pointerInput(edge, rtl) {
        var own: WidgetDrag? = null
        fun finish(dropped: Boolean) {
            own?.let { end(it, dropped) }
            own = null
        }
        try {
            detectDragGestures(
                onDragStart = { own = start(edge) },
                onDragEnd = { finish(true) },
                onDragCancel = { finish(false) },
                onDrag = { change, amount ->
                    change.consume()
                    // The grid's columns count from the start edge.
                    own?.let { move(it, if (rtl) Offset(-amount.x, amount.y) else amount) }
                }
            )
        } finally {
            // The widget was removed or deselected mid-drag, which reports no cancel.
            finish(false)
        }
    }
}

/** Moving, resizing and removing without dragging, for TalkBack and Switch Access. */
@Composable
private fun widgetEditActions(
    cells: GridWidget,
    widgets: List<GridWidget>,
    limits: SpanLimits,
    onChange: (List<GridWidget>) -> Unit,
    onRemove: () -> Unit
): List<CustomAccessibilityAction> {
    // Columns count from the start edge, so left and right swap in right to left layouts.
    val right = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    fun resize(edge: WidgetEdge, by: Int) =
        WidgetGrid.resizeTo(widgets, WidgetGrid.resize(cells, edge, by, limits))

    val changes = remember(cells, widgets, limits, right) {
        listOf(
            R.string.move_up to WidgetGrid.step(widgets, cells, 0, -1),
            R.string.move_down to WidgetGrid.step(widgets, cells, 0, 1),
            R.string.move_left to WidgetGrid.step(widgets, cells, -right, 0),
            R.string.move_right to WidgetGrid.step(widgets, cells, right, 0),
            R.string.make_wider to resize(WidgetEdge.End, 1),
            R.string.make_narrower to resize(WidgetEdge.End, -1),
            R.string.make_taller to resize(WidgetEdge.Bottom, 1),
            R.string.make_shorter to resize(WidgetEdge.Bottom, -1)
        ).mapNotNull { (label, layout) ->
            // Only what would change something.
            layout?.takeIf { it != widgets }?.let { label to it }
        }
    }
    return changes.map { (label, layout) ->
        CustomAccessibilityAction(stringResource(label)) {
            onChange(layout)
            true
        }
    } + CustomAccessibilityAction(stringResource(R.string.remove)) {
        onRemove()
        true
    }
}
