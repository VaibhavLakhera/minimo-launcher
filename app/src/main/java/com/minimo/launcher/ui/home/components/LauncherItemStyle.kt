package com.minimo.launcher.ui.home.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minimo.launcher.ui.home.HomeScreenState
import com.minimo.launcher.utils.AppIconAlignment

/**
 * What a Home or App Drawer row needs from the screen state, worked out once per screen.
 *
 * Rows take this rather than the whole [HomeScreenState], which is a new instance on every
 * update (a search keystroke, a notification dot), so rows whose own data did not change skip.
 */
data class LauncherItemStyle(
    val textSize: TextUnit,
    val verticalPadding: Dp,
    val showIcon: Boolean,
    val iconAlignment: AppIconAlignment,
    val arrangement: Arrangement.Horizontal,
    val iconScale: Float,
    val iconSizePx: Int,
    val iconPack: String,
    val compactTouchArea: Boolean,
    val textColor: Color,
    val textShadow: Shadow?,
    val statusBarVisible: Boolean,
    val navigationBarVisible: Boolean,
    val useDarkStatusBarIcons: Boolean,
    val useDarkNavigationBarIcons: Boolean
)

@Composable
fun rememberLauncherItemStyle(
    state: HomeScreenState,
    home: Boolean,
    textColor: Color,
    textShadow: Shadow?,
    statusBarVisible: Boolean,
    navigationBarVisible: Boolean,
    useDarkStatusBarIcons: Boolean,
    useDarkNavigationBarIcons: Boolean
): LauncherItemStyle {
    val textSize = (if (home) state.homeTextSize else state.drawerTextSize).sp
    val verticalPadding =
        (if (home) state.homeAppVerticalPadding else state.drawerAppVerticalPadding).dp
    val showIcon = if (home) state.showAppIconInHome else state.showAppIconInDrawer
    val iconAlignment = if (home) state.homeAppIconAlignment else state.drawerAppIconAlignment
    val arrangement =
        if (home) state.appsArrangementHorizontal else state.drawerAppsArrangementHorizontal
    val iconScale =
        (if (home) state.homeAppIconSizePercent else state.drawerAppIconSizePercent) / 100f
    val density = LocalDensity.current
    val iconSizePx = remember(density, textSize, iconScale) {
        with(density) { (textSize * iconScale).toDp().roundToPx() }
    }
    return remember(
        textSize, verticalPadding, showIcon, iconAlignment, arrangement, iconScale, iconSizePx,
        state.iconPack, state.compactAppTouchArea, textColor, textShadow, statusBarVisible,
        navigationBarVisible, useDarkStatusBarIcons, useDarkNavigationBarIcons
    ) {
        LauncherItemStyle(
            textSize = textSize,
            verticalPadding = verticalPadding,
            showIcon = showIcon,
            iconAlignment = iconAlignment,
            arrangement = arrangement,
            iconScale = iconScale,
            iconSizePx = iconSizePx,
            iconPack = state.iconPack,
            compactTouchArea = state.compactAppTouchArea,
            textColor = textColor,
            textShadow = textShadow,
            statusBarVisible = statusBarVisible,
            navigationBarVisible = navigationBarVisible,
            useDarkStatusBarIcons = useDarkStatusBarIcons,
            useDarkNavigationBarIcons = useDarkNavigationBarIcons
        )
    }
}
