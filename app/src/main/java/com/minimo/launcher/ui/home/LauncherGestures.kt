package com.minimo.launcher.ui.home

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

// Swipes on Home and the App Drawer. The screens only attach these: the connections to their
// lists, the modifiers to their roots.

// How long after the last finger lifts the drawer still counts as touched (see isTouching).
private const val TOUCH_GRACE_MILLIS = 150L

// A downward swipe past the top of the Home list opens the notification shade once it is dragged
// this fraction of the screen height, or flung faster than this.
private const val SHADE_DRAG_FRACTION = 0.8f
private const val SHADE_FLING_VELOCITY = 1000f

// A Home left or right swipe launches its app once dragged this fraction of the screen width.
private const val HORIZONTAL_SWIPE_FRACTION = 0.15f

/**
 * Sees every touch on the launcher first, without consuming it: starts each one afresh for
 * [LauncherDrawerState.onNewGesture] and keeps [LauncherDrawerState.isTouching] up to date.
 */
fun Modifier.observeLauncherTouches(drawerState: LauncherDrawerState): Modifier =
    pointerInput(drawerState) {
        coroutineScope {
            // The grace timer outlives each touch, so it runs in this scope, not the gesture's.
            val timerScope = this
            var releaseJob: Job? = null
            try {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    drawerState.onNewGesture()
                    // A touch that lands within the grace period of the last one still counts, or
                    // a quick second swipe down would only scroll the drawer list.
                    releaseJob?.cancel()
                    drawerState.isTouching = true
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                    } while (event.changes.any { it.pressed })
                    releaseJob = timerScope.launch {
                        delay(TOUCH_GRACE_MILLIS.milliseconds)
                        drawerState.isTouching = false
                    }
                }
            } finally {
                // The launcher left the screen mid-touch (e.g. a long press opened Settings).
                drawerState.isTouching = false
            }
        }
    }

/**
 * Home's list or its widgets: swiping up past the end pulls the drawer open with the finger;
 * swiping down past the top opens the notification shade. [onDrawerOpen] runs when such a swipe
 * lets go open; one that falls back closed changes nothing on Home.
 */
@Composable
fun rememberHomeSwipeConnection(
    drawerState: LauncherDrawerState,
    scrollState: ScrollableState,
    onDrawerOpen: () -> Unit,
    onShadeSwipe: () -> Unit
): NestedScrollConnection {
    val shadeDragPx = LocalWindowInfo.current.containerSize.height * SHADE_DRAG_FRACTION
    val drawerOpen = rememberUpdatedState(onDrawerOpen)
    val shadeSwipe = rememberUpdatedState(onShadeSwipe)
    return remember(drawerState, scrollState, shadeDragPx) {
        HomeSwipeConnection(drawerState, scrollState, shadeDragPx, drawerOpen, shadeSwipe)
    }
}

/** The drawer's list: pulling down past its top with a finger pulls the drawer closed. */
@Composable
fun rememberDrawerSwipeConnection(
    drawerState: LauncherDrawerState,
    listState: LazyListState,
    onCloseDragStart: () -> Unit
): NestedScrollConnection {
    val dragStart = rememberUpdatedState(onCloseDragStart)
    return remember(drawerState, listState) {
        DrawerSwipeConnection(drawerState, listState, dragStart)
    }
}

/**
 * Home's left and right swipes. [onSwipe] gets whether it went right; keep it stable (e.g. a
 * function reference), as a new one restarts the gesture detection.
 */
fun Modifier.horizontalSwipes(windowWidthPx: Int, onSwipe: (toRight: Boolean) -> Unit): Modifier =
    pointerInput(windowWidthPx, onSwipe) {
        val thresholdPx = windowWidthPx * HORIZONTAL_SWIPE_FRACTION
        var dragX = 0f
        detectHorizontalDragGestures(
            onDragStart = { dragX = 0f },
            onDragEnd = {
                if (dragX > thresholdPx) onSwipe(true) else if (dragX < -thresholdPx) onSwipe(false)
                dragX = 0f
            },
            onHorizontalDrag = { _, dragAmount -> dragX += dragAmount }
        )
    }

/** Lets a list's finger scrolls move the drawer: [drag] starts that, the rest follows the finger. */
private abstract class DrawerDragConnection(
    protected val drawerState: LauncherDrawerState
) : NestedScrollConnection {
    /** Whether the drawer springs away from this list's screen; a drag then catches it. */
    protected abstract val settlingAway: Boolean

    // Once the drawer follows the finger, reversing moves it back before the list scrolls. While
    // it springs towards the other screen, a new drag catches it and follows the finger again, as
    // on the lockscreen, instead of scrolling a screen (or opening the shade) on its way out.
    // Only a finger catches it: a mouse wheel sends no fling to release the drag.
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
        if (source == NestedScrollSource.UserInput &&
            (drawerState.isDragging || (settlingAway && drawerState.isTouching))
        ) {
            drag(available)
        } else {
            Offset.Zero
        }

    /** Ends a drawer drag with the fling's velocity; false if the drawer was not dragged. */
    protected fun release(available: Velocity): Boolean {
        if (!drawerState.isDragging) return false
        drawerState.release(available.y)
        return true
    }

    protected fun drag(available: Offset): Offset {
        drawerState.dragBy(available.y)
        return Offset(0f, available.y)
    }
}

private class HomeSwipeConnection(
    drawerState: LauncherDrawerState,
    private val scrollState: ScrollableState,
    private val shadeDragPx: Float,
    private val onDrawerOpen: State<() -> Unit>,
    private val onShadeSwipe: State<() -> Unit>
) : DrawerDragConnection(drawerState) {
    // How far this swipe went down past the top of the list, towards the shade.
    private var shadeDrag = 0f

    override val settlingAway get() = drawerState.isSettlingOpen

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource
    ): Offset {
        if (source != NestedScrollSource.UserInput) {
            shadeDrag = 0f
            return Offset.Zero
        }
        // Only with a finger on the screen: a mouse wheel sends no fling to release the drag.
        if (available.y < 0 &&
            drawerState.isTouching &&
            !scrollState.canScrollForward &&
            !drawerState.isOpen
        ) {
            shadeDrag = 0f
            return drag(available)
        }
        shadeDrag =
            if (available.y > 0 && !scrollState.canScrollBackward) shadeDrag + available.y else 0f
        return Offset.Zero
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        val swipedDown = shadeDrag
        shadeDrag = 0f
        if (release(available)) {
            if (drawerState.isOpen) onDrawerOpen.value()
            return available
        }
        if (swipedDown > shadeDragPx ||
            (available.y > SHADE_FLING_VELOCITY && !scrollState.canScrollBackward)
        ) {
            onShadeSwipe.value()
        }
        return Velocity.Zero
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        shadeDrag = 0f
        return Velocity.Zero
    }
}

private class DrawerSwipeConnection(
    drawerState: LauncherDrawerState,
    private val listState: LazyListState,
    private val onCloseDragStart: State<() -> Unit>
) : DrawerDragConnection(drawerState) {
    override val settlingAway get() = drawerState.isSettlingClosed

    // Only with a finger on the screen: not a mouse wheel, nor a fling's overscroll.
    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource
    ): Offset =
        if (source == NestedScrollSource.UserInput &&
            drawerState.isTouching &&
            available.y > 0 &&
            !listState.canScrollBackward &&
            drawerState.isOpen
        ) {
            if (!drawerState.isDragging) onCloseDragStart.value()
            drag(available)
        } else {
            Offset.Zero
        }

    override suspend fun onPreFling(available: Velocity): Velocity =
        if (release(available)) available else Velocity.Zero
}
