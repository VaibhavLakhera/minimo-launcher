package com.minimo.launcher.ui.home.components

import android.view.View
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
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
import com.minimo.launcher.R
import com.minimo.launcher.ui.settings.widgets.WidgetsState
import com.minimo.launcher.ui.settings.widgets.WidgetsViewModel
import com.minimo.launcher.widgets.GRID_HORIZONTAL_PADDING_DP
import com.minimo.launcher.widgets.GridWidget
import com.minimo.launcher.widgets.HomeWidget
import com.minimo.launcher.widgets.SpanLimits
import com.minimo.launcher.widgets.WidgetEdge
import com.minimo.launcher.widgets.WidgetGrid
import com.minimo.launcher.widgets.hostPadding
import com.minimo.launcher.widgets.portraitColumnDp
import com.minimo.launcher.widgets.resizeLimits
import kotlin.math.roundToInt

private val ROW_HEIGHT = WidgetGrid.ROW_HEIGHT_DP.dp
private val VERTICAL_PADDING = 8.dp

// A resize handle's touch area: along the widget's edge, and how far it reaches past and into it.
// Mostly into it, away from the screen edge that a wide widget touches.
private val HANDLE_TOUCH_LENGTH = 160.dp
private val HANDLE_TOUCH_OUTSIDE = 16.dp
private val HANDLE_TOUCH_INSIDE = 32.dp
private val HANDLE_LENGTH = 40.dp
private val HANDLE_THICKNESS = 10.dp
private val HANDLE_INSET = 6.dp

// Empty rows below the widgets while editing, to drop widgets into.
private const val EXTRA_ROWS = 3
private const val MIN_EDIT_ROWS = 8

// While editing, dragging this close to the top or bottom scrolls the grid by this much a second.
private val AUTO_SCROLL_EDGE = 24.dp
private val AUTO_SCROLL_SPEED = 360.dp

/** A widget being moved (no [edge]) or resized by one edge. */
private class WidgetDrag(val start: GridWidget, val edge: WidgetEdge?, val limits: SpanLimits) {
    /** How far the finger went, in pixels; a positive x is towards the end edge. */
    var offset by mutableStateOf(Offset.Zero)

    /** The cells it would take if dropped now. */
    var target by mutableStateOf(start)
}

/**
 * The widgets, between Home's header and its apps. As tall as the widgets need, up to
 * [maxHeight]; beyond that it scrolls.
 */
@Composable
fun HomeWidgetArea(
    viewModel: WidgetsViewModel,
    state: WidgetsState,
    active: Boolean,
    maxHeight: Dp,
    scrollState: ScrollState,
    nestedScrollConnection: NestedScrollConnection,
    contentColor: Color
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val editing = state.editing
    var drag by remember { mutableStateOf<WidgetDrag?>(null) }
    // Leaving edit mode mid-drag drops the widget back where it was.
    LaunchedEffect(editing) { if (!editing) drag = null }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = maxHeight)
            // While editing the grid only scrolls itself: no drawer or notification shade.
            .then(if (editing) Modifier else Modifier.nestedScroll(nestedScrollConnection))
            .verticalScroll(scrollState)
            .padding(
                horizontal = GRID_HORIZONTAL_PADDING_DP.dp,
                vertical = VERTICAL_PADDING
            )
    ) {
        val columnDp = maxWidth / WidgetGrid.COLUMNS
        val columnPx = with(density) { columnDp.toPx() }
        val rowPx = with(density) { ROW_HEIGHT.toPx() }

        val saved = remember(state.widgets) { state.widgets.map { it.cells } }
        val target = drag?.target
        val layout = remember(saved, target) {
            if (target == null) saved else WidgetGrid.apply(saved, target)
        }
        val usedRows = WidgetGrid.rowCount(saved)
        val maxRow = usedRows + EXTRA_ROWS
        val rows = if (editing) {
            maxOf(usedRows + EXTRA_ROWS, WidgetGrid.rowCount(layout) + 1, MIN_EDIT_ROWS)
        } else {
            usedRows
        }

        fun updateDrag(current: WidgetDrag, delta: Offset) {
            current.offset += delta
            val columns = (current.offset.x / columnPx).roundToInt()
            val movedRows = (current.offset.y / rowPx).roundToInt()
            current.target = when (val edge = current.edge) {
                null -> WidgetGrid.move(current.start, columns, movedRows, maxRow)
                WidgetEdge.Start, WidgetEdge.End ->
                    WidgetGrid.resize(current.start, edge, columns, current.limits)

                WidgetEdge.Top, WidgetEdge.Bottom ->
                    WidgetGrid.resize(current.start, edge, movedRows, current.limits)
            }
        }

        AutoScroll(drag, scrollState, rowPx, ::updateDrag)
        SnapHaptics(target)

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
            if (target != null) {
                // Where the widget lands when it is let go.
                Box(
                    Modifier
                        .cells(target, columnDp)
                        .background(
                            contentColor.copy(alpha = 0.2f), RoundedCornerShape(12.dp)
                        )
                )
            }

            state.widgets.forEach { widget ->
                key(widget.id) {
                    val cells = layout.firstOrNull { it.id == widget.id } ?: widget.cells
                    val limits = remember(widget, context, density) {
                        val current = widget.cells
                        widget.info?.resizeLimits(
                            current, portraitColumnDp(context), density.density,
                            widget.info.hostPadding(context)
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
                    ) {
                        WidgetContent(
                            viewModel = viewModel,
                            widget = widget,
                            interactive = active && !editing,
                            widthDp = columnDp.value * widget.entity.columnSpan,
                            contentColor = contentColor
                        )
                        if (editing) {
                            WidgetEditOverlay(
                                widget = widget,
                                selected = widget.id == state.selectedId,
                                limits = limits,
                                maxRow = maxRow,
                                width = columnDp * cells.columnSpan,
                                height = ROW_HEIGHT * cells.rowSpan,
                                contentColor = contentColor,
                                // A second tap lets go of it, so swipes over it scroll again.
                                onTap = {
                                    viewModel.onSelect(
                                        widget.id.takeIf { it != state.selectedId }
                                    )
                                },
                                onRemove = { viewModel.onRemove(widget.id) },
                                onDragStart = { edge ->
                                    // One at a time: a second finger does not start another.
                                    if (drag != null) {
                                        null
                                    } else {
                                        WidgetDrag(widget.cells, edge, limits).also { drag = it }
                                    }
                                },
                                onDrag = { own, delta -> if (own === drag) updateDrag(own, delta) },
                                onDragEnd = { own, dropped ->
                                    if (own === drag) {
                                        drag = null
                                        if (dropped && own.target != widget.cells) {
                                            viewModel.onLayoutChange(
                                                WidgetGrid.apply(saved, own.target)
                                            )
                                        }
                                    }
                                },
                                onChange = { changed ->
                                    viewModel.onLayoutChange(WidgetGrid.apply(saved, changed))
                                }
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

/** Scrolls the grid while a widget is held against its top or bottom. */
@Composable
private fun AutoScroll(
    drag: WidgetDrag?,
    scrollState: ScrollState,
    rowPx: Float,
    onScrolled: (WidgetDrag, Offset) -> Unit
) {
    val density = LocalDensity.current
    val scrolled by rememberUpdatedState(onScrolled)
    LaunchedEffect(drag) {
        if (drag == null || drag.edge == WidgetEdge.Start || drag.edge == WidgetEdge.End) {
            return@LaunchedEffect
        }
        val edgePx = with(density) { AUTO_SCROLL_EDGE.toPx() }
        val paddingPx = with(density) { VERTICAL_PADDING.toPx() }
        val pxPerNano = with(density) { AUTO_SCROLL_SPEED.toPx() } / 1_000_000_000f
        var lastFrame = withFrameNanos { it }
        while (true) {
            val frame = withFrameNanos { it }
            val step = (frame - lastFrame) * pxPerNano
            lastFrame = frame

            val top = paddingPx + drag.start.row * rowPx +
                    if (drag.edge != WidgetEdge.Bottom) drag.offset.y else 0f
            val bottom = paddingPx + drag.start.bottomRow * rowPx +
                    if (drag.edge != WidgetEdge.Top) drag.offset.y else 0f
            val viewTop = scrollState.value
            val viewBottom = viewTop + scrollState.viewportSize
            // Only the way it is dragged, as a tall widget can touch both ends at once.
            val scroll = when {
                drag.offset.y > 0 && drag.edge != WidgetEdge.Top &&
                        bottom > viewBottom - edgePx -> step

                drag.offset.y < 0 && drag.edge != WidgetEdge.Bottom &&
                        top < viewTop + edgePx -> -step

                else -> 0f
            }
            if (scroll != 0f) {
                val consumed = scrollState.scrollBy(scroll)
                // The finger did not move, so the widget moves over the scrolled grid instead.
                if (consumed != 0f) scrolled(drag, Offset(0f, consumed))
            }
        }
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
    // The info is read again each time Home comes back, so a view that failed gets another try.
    LaunchedEffect(info) {
        if (view == null) view = viewModel.createView(context, widget.id, info)
    }
    val hostView = view
    if (hostView == null) {
        UnavailableWidget(widget, interactive, contentColor, startEditing)
        return
    }

    // The saved size only, not each step of a resize: every change makes the provider redraw.
    val heightDp = (WidgetGrid.ROW_HEIGHT_DP * widget.entity.rowSpan).toFloat()
    LaunchedEffect(hostView, widthDp, heightDp) {
        viewModel.reportSize(hostView, widthDp, heightDp)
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
            .padding(4.dp)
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
    selected: Boolean,
    limits: SpanLimits,
    maxRow: Int,
    width: Dp,
    height: Dp,
    contentColor: Color,
    onTap: () -> Unit,
    onRemove: () -> Unit,
    onDragStart: (WidgetEdge?) -> WidgetDrag?,
    onDrag: (WidgetDrag, Offset) -> Unit,
    onDragEnd: (WidgetDrag, dropped: Boolean) -> Unit,
    onChange: (GridWidget) -> Unit
) {
    val tap by rememberUpdatedState(onTap)
    val actions = widgetEditActions(widget, limits, maxRow, onChange, onRemove)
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
    widget: HomeWidget,
    limits: SpanLimits,
    maxRow: Int,
    onChange: (GridWidget) -> Unit,
    onRemove: () -> Unit
): List<CustomAccessibilityAction> {
    val cells = widget.cells
    // Columns count from the start edge, so left and right swap in right to left layouts.
    val right = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    val changes = listOf(
        stringResource(R.string.move_up) to WidgetGrid.move(cells, 0, -1, maxRow),
        stringResource(R.string.move_down) to WidgetGrid.move(cells, 0, 1, maxRow),
        stringResource(R.string.move_left) to WidgetGrid.move(cells, -right, 0, maxRow),
        stringResource(R.string.move_right) to WidgetGrid.move(cells, right, 0, maxRow),
        stringResource(R.string.make_wider) to
                WidgetGrid.resize(cells, WidgetEdge.End, 1, limits),
        stringResource(R.string.make_narrower) to
                WidgetGrid.resize(cells, WidgetEdge.End, -1, limits),
        stringResource(R.string.make_taller) to
                WidgetGrid.resize(cells, WidgetEdge.Bottom, 1, limits),
        stringResource(R.string.make_shorter) to
                WidgetGrid.resize(cells, WidgetEdge.Bottom, -1, limits)
    )
    // Only what would change something.
    return changes.filter { (_, changed) -> changed != cells }.map { (label, changed) ->
        CustomAccessibilityAction(label) {
            onChange(changed)
            true
        }
    } + CustomAccessibilityAction(stringResource(R.string.remove)) {
        onRemove()
        true
    }
}
