package com.minimo.launcher.ui.favourite_apps.reorder_apps

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

// How fast the list scrolls while an item is held past its edge, per second, as a multiple of how
// far past it the item is.
private const val EDGE_SCROLL_SPEED = 12f

/**
 * Reorders a [LazyListState]'s items by dragging them. Every item in the list must be one that can
 * be moved, so that the list's indices are those of the data, and must have a key.
 */
@Stable
class DragReorderState internal constructor(
    val listState: LazyListState,
    private val scope: CoroutineScope,
    private val onMove: (from: Int, to: Int) -> Unit,
    private val onDrop: () -> Unit
) {
    /** The item under the finger, or the one dropped last while it still slides into place. */
    var liftedKey by mutableStateOf<Any?>(null)
        private set

    var isDragging by mutableStateOf(false)
        private set

    // Where the finger holds the item, in the list's viewport. The item's own place in the list
    // jumps each time it is moved.
    private var top by mutableFloatStateOf(0f)
    private var size = 0
    private var index = 0

    // Goes from 1 to 0 as the dropped item slides into place.
    private var settle by mutableFloatStateOf(1f)
    private var settleJob: Job? = null

    /**
     * How far the lifted item is drawn from its place. It stays in view while the finger holds it
     * past the list's edge. Read only in graphics-layer lambdas.
     */
    val liftedOffset: Float
        get() {
            val item = itemInfo(liftedKey) ?: return 0f
            val layout = listState.layoutInfo
            val start = layout.viewportStartOffset.toFloat()
            val end = (layout.viewportEndOffset - size).toFloat().coerceAtLeast(start)
            return (top.coerceIn(start, end) - item.offset) * settle
        }

    private fun itemInfo(key: Any?) =
        listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }

    /** False if the item cannot be dragged now, as another finger already drags one. */
    internal fun start(key: Any): Boolean {
        if (isDragging) return false
        val item = itemInfo(key) ?: return false
        settleJob?.cancel()
        // An item caught while it slides into place stays where it is drawn.
        top = item.offset + if (key == liftedKey) liftedOffset else 0f
        settle = 1f
        size = item.size
        index = item.index
        liftedKey = key
        isDragging = true
        return true
    }

    internal fun dragBy(delta: Float) {
        top += delta
        moveToFinger()
    }

    internal fun drop() {
        isDragging = false
        onDrop()
        settleJob = scope.launch {
            animate(
                initialValue = 1f,
                targetValue = 0f,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
            ) { value, _ -> settle = value }
            liftedKey = null
        }
    }

    // An item is passed once the dragged one covers half of it. Measured from the leading edge, so
    // items of different heights cannot swap back and forth under a still finger.
    private fun moveToFinger() {
        val items = listState.layoutInfo.visibleItemsInfo
        val target = items.lastOrNull { it.index > index && top + size > it.offset + it.size / 2f }
            ?: items.firstOrNull { it.index < index && top < it.offset + it.size / 2f }
            ?: return
        val from = index
        index = target.index
        // The list keeps its first visible item in place by key, so it would scroll along with
        // that item when it is moved.
        val first = listState.firstVisibleItemIndex
        if (from == first || target.index == first) {
            listState.requestScrollToItem(first, listState.firstVisibleItemScrollOffset)
        }
        onMove(from, target.index)
    }

    /** Scrolls the list while the item is held past its top or bottom. */
    internal suspend fun scrollAtEdges() {
        var lastFrame = withFrameNanos { it }
        while (true) {
            val frame = withFrameNanos { it }
            val seconds = (frame - lastFrame) / 1_000_000_000f
            lastFrame = frame

            val layout = listState.layoutInfo
            val pastTop = top - layout.viewportStartOffset
            val pastBottom = top + size - layout.viewportEndOffset
            val past = when {
                pastTop < 0f -> pastTop.coerceAtLeast(-size.toFloat())
                pastBottom > 0f -> pastBottom.coerceAtMost(size.toFloat())
                else -> continue
            }
            if (listState.dispatchRawDelta(past * EDGE_SCROLL_SPEED * seconds) != 0f) {
                moveToFinger()
            }
        }
    }
}

/**
 * [onMove] runs each time the dragged item passes others, and must move it in the list's data at
 * once. [onDrop] runs when it is let go.
 */
@Composable
fun rememberDragReorderState(
    onMove: (from: Int, to: Int) -> Unit,
    onDrop: () -> Unit
): DragReorderState {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val move by rememberUpdatedState(onMove)
    val drop by rememberUpdatedState(onDrop)
    val state = remember(listState, scope) {
        DragReorderState(listState, scope, { from, to -> move(from, to) }, { drop() })
    }
    LaunchedEffect(state, state.isDragging) {
        if (state.isDragging) state.scrollAtEdges()
    }
    return state
}

/** Drags the item with this [key] from the moment it is touched, without waiting for a long press. */
fun Modifier.dragReorderHandle(state: DragReorderState, key: Any): Modifier =
    pointerInput(state, key) {
        awaitEachGesture {
            val down = awaitFirstDown()
            if (!state.start(key)) return@awaitEachGesture
            down.consume()
            try {
                drag(down.id) { change ->
                    state.dragBy(change.positionChange().y)
                    change.consume()
                }
            } finally {
                // Also when the screen goes away mid-drag, e.g. as the device is rotated.
                state.drop()
            }
        }
    }
