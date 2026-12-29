package com.minimo.launcher.ui.home

import android.os.Build
import android.view.View
import android.view.WindowInsetsAnimation
import android.view.WindowManager
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.imeAnimationSource
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

// The App Drawer's search keyboard. The rule throughout: hide the keyboard first, and drop the
// search field's focus only once the keyboard is gone. Dropping focus while the keyboard is still
// on screen makes it redraw in its plain layout as it slides away.

// A keyboard animation whose inset stops changing for this long was interrupted (e.g. by an app
// launch) and its in-between value is no longer trusted. Measured as a stall rather than a total
// duration, so slow animations (long system animation scales, slow keyboards) still play out.
private const val IME_STALL_TIMEOUT_MILLIS = 500L

/**
 * Shows and hides the drawer's keyboard, and gives the drawer content's bottom inset,
 * which follows the keyboard frame by frame. Also hides the keyboard as soon as the drawer starts
 * closing (Home, Back, a swipe), so it slides away together with the drawer, not after it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun rememberDrawerKeyboard(drawerState: LauncherDrawerState): DrawerKeyboard {
    val controller = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val imeSource = WindowInsets.imeAnimationSource
    val imeTarget = WindowInsets.imeAnimationTarget
    val density = LocalDensity.current
    val insets = rememberDrawerImeInsets()
    val keyboard =
        remember(controller, focusManager, scope, imeSource, imeTarget, density, insets) {
            DrawerKeyboard(controller, focusManager, scope, imeSource, imeTarget, density, insets)
        }

    // A rebuilt drawer starts closed and has no keyboard to hide yet. Settling closed rebuilds
    // the drawer, which drops focus sooner.
    var openedOnce by remember { mutableStateOf(false) }
    LaunchedEffect(drawerState.isOpen) {
        if (drawerState.isOpen) {
            openedOnce = true
        } else if (openedOnce) {
            keyboard.hideThenClearFocusOnClose()
        }
    }
    return keyboard
}

/**
 * Opens the keyboard once per drawer session when [autoOpen] is on, [delayMillis] after the drawer
 * opens. Waits until the finger lets go towards open, so the keyboard never appears mid-swipe.
 */
@Composable
fun AutoOpenDrawerKeyboard(
    keyboard: DrawerKeyboard,
    drawerState: LauncherDrawerState,
    searchVisible: Boolean,
    autoOpen: Boolean,
    delayMillis: Long
) {
    var handled by rememberSaveable { mutableStateOf(false) }
    val isOpen = drawerState.isOpen
    // A drawer caught on its way closed and pulled open again is a new open, though it keeps its
    // content (only a finished close rebuilds it).
    LaunchedEffect(isOpen) {
        if (!isOpen) handled = false
    }
    val committedOpen = isOpen && !drawerState.isDragging
    val windowInfo = LocalWindowInfo.current
    LaunchedEffect(searchVisible, autoOpen, committedOpen) {
        if (!committedOpen || !searchVisible || handled) return@LaunchedEffect
        if (autoOpen) {
            delay(delayMillis.milliseconds)
            // Just back from an app, the launcher may not have window focus yet, and a keyboard
            // requested before it does never shows.
            snapshotFlow { windowInfo.isWindowFocused }.first { it }
            keyboard.show()
        }
        handled = true
    }
}

@Stable
class DrawerKeyboard internal constructor(
    private val controller: SoftwareKeyboardController?,
    private val focusManager: FocusManager,
    private val scope: CoroutineScope,
    private val imeSource: WindowInsets,
    private val imeTarget: WindowInsets,
    private val density: Density,
    /** The drawer content's bottom inset; see [rememberDrawerImeInsets]. */
    val insets: WindowInsets
) {
    /** For the search field. */
    val focusRequester = FocusRequester()
    private var clearFocusJob: Job? = null

    fun show() {
        // A focus drop still waiting for an earlier hide must not take this keyboard away.
        clearFocusJob?.cancel()
        focusRequester.requestFocus()
        controller?.show()
    }

    /** Hides the keyboard but keeps focus: for a drag that may still be reversed. */
    fun hide() {
        controller?.hide()
    }

    /** Drops focus and hides the keyboard at once: for when the drawer goes away. */
    fun hideAndClearFocus() {
        focusManager.clearFocus(force = true)
        controller?.hide()
    }

    /**
     * Hides the keyboard while the drawer stays on screen (scrolling the list, menus, dialogs), and
     * drops focus once it is gone. Tapping the search field again before then brings the keyboard
     * back and keeps the focus, unless [always] (an app was launched).
     */
    fun hideThenClearFocus(always: Boolean = false) {
        controller?.hide()
        clearFocusJob?.cancel()
        clearFocusJob = scope.launch {
            awaitHidden()
            if (always || imeTarget.getBottom(density) == 0) focusManager.clearFocus(force = true)
        }
    }

    internal suspend fun hideThenClearFocusOnClose() {
        controller?.hide()
        awaitHidden()
        focusManager.clearFocus(force = true)
    }

    // Waits for the hide animation to end, not just for its last frame: the keyboard is still on
    // screen until then.
    private suspend fun awaitHidden() = awaitImeSettled(insets, density) {
        imeSource.getBottom(density) == 0 && imeTarget.getBottom(density) == 0
    }
}

/**
 * The keyboard inset for the drawer: it follows the keyboard frame by frame, so the search bar and
 * list glide with it, but never trusts a value that has stopped short.
 *
 * While the platform runs a keyboard animation (Android 11+), its height is taken straight from
 * that animation ([ImeAnimationCallback]). At rest, and on older versions, it is
 * [WindowInsets.imeAnimationTarget], the settled height.
 *
 * `WindowInsets.ime` is never used. On some devices it stays stuck at an old height after the
 * keyboard is gone, which left a blank gap at the bottom of every screen reading it. And when any
 * other inset animation ends during a keyboard animation (e.g. the status bar hiding), it reports
 * the keyboard's final height for a frame, so the search bar would jump ahead of the keyboard.
 *
 * If an animation's height stops short of the target for [IME_STALL_TIMEOUT_MILLIS] (an animation
 * whose end never arrives), the target is used instead, until the height moves again.
 * Read during layout, so a keyboard animation re-lays out the drawer but never recomposes it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun rememberDrawerImeInsets(): WindowInsets {
    val target = WindowInsets.imeAnimationTarget
    val density = LocalDensity.current
    val tracker = rememberImeAnimationTracker()
    val insets = remember(target, tracker) { DrawerImeInsets(target, tracker) }
    LaunchedEffect(insets, density) {
        // Restarted by every change of either value, so the timer measures a stall.
        snapshotFlow { insets.followedBottom(density) to target.getBottom(density) }
            .collectLatest { (current, settled) ->
                insets.animationStuck = false
                if (current != settled) {
                    delay(IME_STALL_TIMEOUT_MILLIS.milliseconds)
                    insets.animationStuck = true
                }
            }
    }
    return insets
}

/**
 * Suspends until [done] is true, or the keyboard height [imeInsets] stops changing for
 * [IME_STALL_TIMEOUT_MILLIS], whichever comes first. [done] may read inset state.
 */
@OptIn(FlowPreview::class)
private suspend fun awaitImeSettled(
    imeInsets: WindowInsets,
    density: Density,
    done: () -> Boolean
) {
    merge(
        snapshotFlow { done() }.filter { it },
        snapshotFlow { imeInsets.getBottom(density) }
            .debounce(IME_STALL_TIMEOUT_MILLIS.milliseconds)
    ).first()
}

@Stable
private class DrawerImeInsets(
    private val target: WindowInsets,
    private val tracker: ImeAnimationState?
) : WindowInsets {
    var animationStuck by mutableStateOf(false)

    /** The keyboard height: from the running animation if any, else the settled [target]. */
    fun followedBottom(density: Density): Int =
        tracker?.animatedBottom ?: target.getBottom(density)

    override fun getLeft(density: Density, layoutDirection: LayoutDirection) = 0
    override fun getTop(density: Density) = 0
    override fun getRight(density: Density, layoutDirection: LayoutDirection) = 0

    override fun getBottom(density: Density): Int =
        if (animationStuck) target.getBottom(density) else followedBottom(density)
}

/** The keyboard height in the running keyboard animation's latest frame; null when none runs. */
@Stable
private class ImeAnimationState {
    var animatedBottom by mutableStateOf<Int?>(null)
}

/**
 * Follows the platform's keyboard animations on the view hosting the composition (its own
 * listener stays in place: dispatch continues to it). Null before Android 11, where keyboard
 * animations are not dispatched this way.
 */
@Composable
private fun rememberImeAnimationTracker(): ImeAnimationState? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
    val host = LocalView.current.parent as? View ?: return null
    val state = remember(host) { ImeAnimationState() }
    DisposableEffect(host, state) {
        host.setWindowInsetsAnimationCallback(ImeAnimationCallback(host, state))
        onDispose {
            host.setWindowInsetsAnimationCallback(null)
            state.animatedBottom = null
        }
    }
    return state
}

/**
 * Android animates the keyboard towards the height it had when the animation started. If the
 * keyboard is laid out again meanwhile (seen right after another app was opened), the new height
 * only arrives when the animation ends, so the search bar would travel to the old height and then
 * jump to the keyboard. The difference is therefore added while the keyboard opens; see
 * [heightCorrection].
 */
@RequiresApi(Build.VERSION_CODES.R)
private class ImeAnimationCallback(
    private val host: View,
    private val state: ImeAnimationState
) : WindowInsetsAnimation.Callback(DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
    private val windowManager = host.context.getSystemService(WindowManager::class.java)
    private var running = 0

    /** The height the running animation opens to; 0 when it does not start from hidden. */
    private var openHeight = 0

    override fun onStart(
        animation: WindowInsetsAnimation,
        bounds: WindowInsetsAnimation.Bounds
    ): WindowInsetsAnimation.Bounds {
        if (animation.isIme) {
            running++
            openHeight = if (bounds.lowerBound.bottom == 0) bounds.upperBound.bottom else 0
        }
        return bounds
    }

    override fun onProgress(
        insets: android.view.WindowInsets,
        runningAnimations: MutableList<WindowInsetsAnimation>
    ): android.view.WindowInsets {
        if (running > 0) {
            val animated = insets.getInsets(android.view.WindowInsets.Type.ime()).bottom
            state.animatedBottom =
                if (animated == 0) 0 else (animated + heightCorrection()).coerceAtLeast(0)
        }
        return insets
    }

    override fun onEnd(animation: WindowInsetsAnimation) {
        if (!animation.isIme) return
        running = (running - 1).coerceAtLeast(0)
        if (running == 0) state.animatedBottom = null
    }

    /**
     * How much the keyboard's real height differs from [openHeight]. The keyboard slides by moving
     * its whole window, so its top edge is off by this much in every frame. Only the window metrics
     * report the real height during the animation.
     */
    private fun heightCorrection(): Int {
        val ime = android.view.WindowInsets.Type.ime()
        val opening = host.rootWindowInsets?.isVisible(ime) == true
        if (!opening || openHeight == 0) return 0
        val realHeight = windowManager.currentWindowMetrics.windowInsets.getInsets(ime).bottom
        return if (realHeight == 0) 0 else realHeight - openHeight
    }

    private val WindowInsetsAnimation.isIme: Boolean
        get() = typeMask and android.view.WindowInsets.Type.ime() != 0
}
