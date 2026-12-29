package com.minimo.launcher.ui.home

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

// Gesture feel follows Android's lockscreen-to-bouncer swipe (SystemUI ToBouncerTransition and
// DraggableHandler): a full open takes half the screen height, a 125dp/s fling or a 56dp drag
// commits, and a slightly bouncy medium-low spring settles the rest.
private const val SWIPE_DISTANCE_FRACTION = 0.5f
private val VELOCITY_THRESHOLD = 125.dp
internal val POSITIONAL_THRESHOLD = 56.dp

/**
 * Drives the Home to App Drawer transition. [progress] is 0 on Home and 1 in the drawer, and is
 * moved directly by the finger so the screens follow it, then settled by a spring on release. With
 * animations turned off in Android's settings the screens stay still under the finger instead, and
 * switch at once on release.
 *
 * Read [progress] only in draw or graphics-layer lambdas; composition should read the derived
 * flags, which change only a few times per gesture.
 */
@Stable
class LauncherDrawerState internal constructor(
    initiallyOpen: Boolean,
    initialSession: Int,
    private val scope: CoroutineScope
) {
    private val progressState = mutableFloatStateOf(if (initiallyOpen) 1f else 0f)

    /**
     * Moves on each time the drawer finishes closing after being opened. The drawer content is
     * keyed on it, so the next open starts fresh. Counted here rather than watched from a screen,
     * so a close while the launcher is off screen (Home pressed in Settings) still counts.
     */
    var session by mutableIntStateOf(initialSession)
        private set

    /** Runs when the drawer finishes closing after being opened, just before [session] moves on. */
    internal var onClosed: () -> Unit = {}

    // A swipe from Home that falls back never opens the drawer, so it resets nothing.
    private var openedSinceClosed = initiallyOpen

    /** Can overshoot 0..1 slightly while the spring settles. */
    val progress: Float get() = progressState.floatValue

    private var target by mutableFloatStateOf(if (initiallyOpen) 1f else 0f)
    private var animating by mutableStateOf(false)
    private var settleJob: Job? = null

    // Where the current drag started, to measure the positional threshold from.
    private var dragStartProgress = 0f

    // Where the finger has pulled the drawer to. Equals progress, unless animations are off.
    private var dragProgress = 0f
    private var dragging by mutableStateOf(false)

    // Set when Home or Back settles the drawer while a finger is still moving it. The rest of that
    // touch must not move it again: its late deltas and lift-off speed would reopen it.
    private var interrupted by mutableStateOf(false)

    internal var swipeDistancePx = 1f
    internal var velocityThresholdPx = 0f
    internal var positionalThresholdPx = 0f

    val isOpen: Boolean get() = target == 1f

    /** Which screen is in front: the one that owns input, system bar colours and the wallpaper. */
    val showsDrawer by derivedStateOf { progressState.floatValue >= 0.5f }

    /**
     * Whether a finger owns the drawer; flips only at gesture start and end. Stays true for the
     * rest of an interrupted touch, so callers keep consuming it and still call [release].
     */
    val isDragging: Boolean get() = dragging || interrupted

    // While the drawer springs towards one screen, a drag that starts on the other one catches it
    // and follows the finger again, as on the lockscreen, instead of scrolling a screen (or
    // opening the notification shade) that is on its way out.
    val isSettlingOpen: Boolean get() = animating && target == 1f
    val isSettlingClosed: Boolean get() = animating && target == 0f

    /**
     * Whether a finger is on the screen, or lifted moments ago. Kept by observeLauncherTouches and
     * read only by gestures, so it is not observable state.
     */
    internal var isTouching = false

    // Read each time, as it can change while the launcher runs. The scope's value is the one that
    // the settling spring follows.
    private val animationsOff: Boolean
        get() = scope.coroutineContext[MotionDurationScale]?.scaleFactor == 0f

    /** Called when any new touch starts, so an interrupted touch can never block the next one. */
    fun onNewGesture() {
        interrupted = false
    }

    /** Moves the drawer by a vertical finger delta: negative (up) opens it. */
    fun dragBy(deltaPx: Float) {
        if (interrupted) return
        if (!dragging) {
            settleJob?.cancel()
            animating = false
            dragging = true
            dragStartProgress = progressState.floatValue.coerceIn(0f, 1f)
            dragProgress = dragStartProgress
        }
        dragProgress = (dragProgress - deltaPx / swipeDistancePx).coerceIn(0f, 1f)
        if (!animationsOff) progressState.floatValue = dragProgress
    }

    /** Ends a drag with the vertical fling velocity: negative (up) opens it. */
    fun release(velocityPxPerSec: Float) {
        if (interrupted) {
            interrupted = false
            return
        }
        if (!dragging) return
        dragging = false
        val current = dragProgress
        val opening = -velocityPxPerSec
        val dragPx = (current - dragStartProgress) * swipeDistancePx
        val open = when {
            opening >= velocityThresholdPx -> true
            opening <= -velocityThresholdPx -> false
            dragStartProgress < 0.5f -> dragPx >= positionalThresholdPx || current > 0.5f
            else -> !(-dragPx >= positionalThresholdPx || current < 0.5f)
        }
        settleTo(if (open) 1f else 0f, opening / swipeDistancePx)
    }

    /** Follows the predictive Back gesture; like a drag, it moves nothing with animations off. */
    fun previewBack(value: Float) {
        if (!animationsOff) snapTo(value)
    }

    private fun snapTo(value: Float) {
        settleJob?.cancel()
        animating = false
        progressState.floatValue = value.coerceIn(0f, 1f)
    }

    fun open() = settleTo(1f, 0f)

    fun close() = settleTo(0f, 0f)

    /** Shows the drawer open at once, with no animation. */
    fun snapOpen() = snapSettled(1f)

    /** Shows Home at once, with no animation. */
    fun snapClosed() = snapSettled(0f)

    private fun snapSettled(value: Float) {
        if (dragging) interrupted = true
        dragging = false
        updateTarget(value)
        snapTo(value)
        onSettled(value)
    }

    private fun settleTo(value: Float, initialVelocity: Float) {
        // release() clears dragging first, so this only fires for Home, Back and the like.
        if (dragging) interrupted = true
        dragging = false
        settleJob?.cancel()
        updateTarget(value)
        if (progressState.floatValue == value) {
            animating = false
            onSettled(value)
            return
        }
        animating = true
        settleJob = scope.launch {
            try {
                animate(
                    initialValue = progressState.floatValue,
                    targetValue = value,
                    initialVelocity = initialVelocity,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                        visibilityThreshold = 0.001f
                    )
                ) { animatedValue, _ ->
                    progressState.floatValue = animatedValue
                }
                progressState.floatValue = value
                onSettled(value)
            } finally {
                // A newer drag or settle cancels this one and owns these flags from then on.
                if (settleJob?.isActive != true || abs(progressState.floatValue - value) < 0.001f) {
                    animating = false
                }
            }
        }
    }

    private fun updateTarget(value: Float) {
        target = value
        if (value == 1f) openedSinceClosed = true
    }

    private fun onSettled(value: Float) {
        if (value != 0f || !openedSinceClosed) return
        openedSinceClosed = false
        onClosed()
        session++
    }

    companion object {
        internal fun saver(scope: CoroutineScope) = listSaver<LauncherDrawerState, Any>(
            save = { listOf(it.isOpen, it.session) },
            restore = { LauncherDrawerState(it[0] as Boolean, it[1] as Int, scope) }
        )
    }
}

/** [onClosed] runs each time the drawer finishes closing after being opened. */
@Composable
fun rememberLauncherDrawerState(onClosed: () -> Unit): LauncherDrawerState {
    val scope = rememberCoroutineScope()
    val state = rememberSaveable(saver = LauncherDrawerState.saver(scope)) {
        LauncherDrawerState(initiallyOpen = false, initialSession = 0, scope = scope)
    }
    val density = LocalDensity.current
    val height = LocalWindowInfo.current.containerSize.height
    // Applied after each composition, so before any gesture can reach the state.
    SideEffect {
        state.onClosed = onClosed
        with(density) {
            state.swipeDistancePx = (height * SWIPE_DISTANCE_FRACTION).coerceAtLeast(1f)
            state.velocityThresholdPx = VELOCITY_THRESHOLD.toPx()
            state.positionalThresholdPx = POSITIONAL_THRESHOLD.toPx()
        }
    }
    return state
}
