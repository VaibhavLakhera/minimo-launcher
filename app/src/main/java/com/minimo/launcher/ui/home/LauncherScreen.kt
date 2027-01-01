package com.minimo.launcher.ui.home

import androidx.activity.BackEventCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.minimo.launcher.ui.components.LocalBottomSheetsEnabled
import com.minimo.launcher.ui.entities.AppInfo
import com.minimo.launcher.ui.settings.widgets.WidgetsViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow

// Home fades out over the first half of the swipe and the drawer fades in over the second, as
// the lockscreen and bouncer do, so their contents never overlap. Both drift by 1/8 of the height.
private const val FADE_SPLIT = 0.5f
private const val SLIDE_FRACTION = 1f / 8f

/**
 * Home and the App Drawer as two layers of one screen, so the transition between them can follow
 * the finger. Both stay composed: building the drawer when a swipe starts would drop frames.
 */
@Composable
fun LauncherScreen(
    drawerState: LauncherDrawerState,
    viewModel: HomeViewModel,
    enableWallpaper: Boolean,
    statusBarVisible: Boolean,
    navigationBarVisible: Boolean,
    homeBackground: Color,
    drawerBackground: Color,
    onSettingsClick: () -> Unit,
    onSupporterClick: () -> Unit,
    onWeatherSettingsClick: () -> Unit,
    onScreenTimeDetailsClick: () -> Unit,
    widgetsViewModel: WidgetsViewModel,
    onAddWidgetClick: () -> Unit,
    onChangeIconClick: (AppInfo) -> Unit
) {
    val showsDrawer = drawerState.showsDrawer

    // A drag whose fling never arrives (the launcher went to the background mid-swipe) must not
    // leave the drawer half open, so settle it to the nearer state.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (drawerState.isDragging) drawerState.release(0f)
    }

    // Back on Home does nothing; a launcher has nowhere to go back to.
    BackHandler(enabled = !drawerState.isOpen) {}

    PredictiveBackHandler(enabled = drawerState.isOpen) { backEvents: Flow<BackEventCompat> ->
        // Start from where the drawer is: it may still be springing open.
        val start = drawerState.progress.coerceIn(0f, 1f)
        try {
            backEvents.collect { drawerState.previewBack(start * (1f - it.progress)) }
            drawerState.close()
        } catch (e: CancellationException) {
            drawerState.open()
            throw e
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .observeLauncherTouches(drawerState)
            .drawBehind {
                drawRect(
                    crossFade(
                        homeBackground,
                        drawerBackground,
                        drawerState.progress.coerceIn(0f, 1f)
                    )
                )
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                // The layer in front is on top, so only it receives touches.
                .zIndex(if (showsDrawer) 0f else 1f)
                .hiddenLayer(showsDrawer)
                .graphicsLayer {
                    val progress = drawerState.progress
                    alpha = 1f - (progress / FADE_SPLIT).coerceIn(0f, 1f)
                    translationY = -progress * size.height * SLIDE_FRACTION
                }
        ) {
            // A menu left open on the layer going to the back closes, as if its screen was left.
            CompositionLocalProvider(LocalBottomSheetsEnabled provides !showsDrawer) {
                HomeScreen(
                    viewModel = viewModel,
                    drawerState = drawerState,
                    active = !showsDrawer,
                    enableWallpaper = enableWallpaper,
                    statusBarVisible = statusBarVisible,
                    navigationBarVisible = navigationBarVisible,
                    onSettingsClick = onSettingsClick,
                    onSupporterClick = onSupporterClick,
                    onWeatherSettingsClick = onWeatherSettingsClick,
                    onScreenTimeDetailsClick = onScreenTimeDetailsClick,
                    widgetsViewModel = widgetsViewModel,
                    onAddWidgetClick = onAddWidgetClick,
                    onChangeIconClick = onChangeIconClick
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(if (showsDrawer) 1f else 0f)
                .hiddenLayer(!showsDrawer)
                .graphicsLayer {
                    val progress = drawerState.progress
                    alpha = ((progress - FADE_SPLIT) / (1f - FADE_SPLIT)).coerceIn(0f, 1f)
                    translationY = (1f - progress) * size.height * SLIDE_FRACTION
                }
        ) {
            // Rebuilt each time the drawer finishes closing, so the next open starts fresh (search,
            // scroll, keyboard, app menus), as a newly opened screen would.
            key(drawerState.session) {
                CompositionLocalProvider(LocalBottomSheetsEnabled provides showsDrawer) {
                    AppDrawerScreen(
                        viewModel = viewModel,
                        drawerState = drawerState,
                        active = showsDrawer,
                        statusBarVisible = statusBarVisible,
                        navigationBarVisible = navigationBarVisible,
                        onSettingsClick = onSettingsClick,
                        onChangeIconClick = onChangeIconClick
                    )
                }
            }
        }
    }
}

/**
 * Keeps the layer behind out of reach of TalkBack, and of Tab and D-pad focus. Code can still
 * focus it (requestFocus enters with [FocusDirection.Enter]), so the drawer's keyboard can open
 * while the drawer is still fading in. The focus group stays either way, so the focused search
 * field keeps its focus when the layers swap.
 */
private fun Modifier.hiddenLayer(hidden: Boolean): Modifier =
    then(if (hidden) Modifier.clearAndSetSemantics {} else Modifier)
        .focusProperties {
            if (hidden) {
                onEnter =
                    { if (requestedFocusDirection != FocusDirection.Enter) cancelFocusChange() }
            }
        }
        .focusGroup()

/**
 * Blends two backgrounds as two fading layers would. A plain lerp treats transparent as black,
 * so a fade between the wallpaper and a light surface would pass through gray.
 */
private fun crossFade(from: Color, to: Color, fraction: Float): Color {
    val fromAlpha = from.alpha * (1f - fraction)
    val toAlpha = to.alpha * fraction
    val alpha = fromAlpha + toAlpha
    if (alpha == 0f) return Color.Transparent
    // Each channel weighted by how opaque its layer is; never leaves 0..1.
    fun mix(fromChannel: Float, toChannel: Float) =
        (fromChannel * fromAlpha + toChannel * toAlpha) / alpha
    return Color(
        red = mix(from.red, to.red),
        green = mix(from.green, to.green),
        blue = mix(from.blue, to.blue),
        alpha = alpha.coerceAtMost(1f)
    )
}
