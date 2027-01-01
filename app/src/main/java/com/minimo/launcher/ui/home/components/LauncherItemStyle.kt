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
    /** Without icons on Home or in the drawer, a changed icon would not be seen anywhere. */
    val canChangeIcon: Boolean,
    /** False shows apps as icons only. Folders always keep their name. */
    val showAppLabel: Boolean,
    val iconAlignment: AppIconAlignment,
    val arrangement: Arrangement.Horizontal,
    val iconScale: Float,
    val iconSizePx: Int,
    val iconPack: String,
    /** The icon of folders without one of their own, as a CustomIcon value. */
    val folderIcon: String,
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
    val textSize = (if (home) state.prefs.homeTextSize else state.prefs.drawerTextSize).sp
    val verticalPadding =
        (if (home) state.prefs.homeAppVerticalPadding else state.prefs.drawerAppVerticalPadding).dp
    val showIcon = if (home) state.prefs.showAppIconInHome else state.prefs.showAppIconInDrawer
    val canChangeIcon = state.prefs.showAppIconInHome || state.prefs.showAppIconInDrawer
    val showAppLabel = !(home && state.prefs.showsOnlyIconsInHome)
    val iconAlignment =
        if (home) state.prefs.homeAppIconAlignment else state.prefs.drawerAppIconAlignment
    val arrangement =
        if (home) state.appsArrangementHorizontal else state.drawerAppsArrangementHorizontal
    val iconScale =
        (if (home) state.prefs.homeAppIconSizePercent
        else state.prefs.drawerAppIconSizePercent) / 100f
    val density = LocalDensity.current
    val iconSizePx = remember(density, textSize, iconScale) {
        with(density) { (textSize * iconScale).toDp().roundToPx() }
    }
    return remember(
        textSize, verticalPadding, showIcon, canChangeIcon, showAppLabel, iconAlignment,
        arrangement, iconScale, iconSizePx, state.prefs.iconPack, state.prefs.folderIcon,
        state.prefs.compactAppTouchArea, textColor, textShadow, statusBarVisible,
        navigationBarVisible, useDarkStatusBarIcons, useDarkNavigationBarIcons
    ) {
        LauncherItemStyle(
            textSize = textSize,
            verticalPadding = verticalPadding,
            showIcon = showIcon,
            canChangeIcon = canChangeIcon,
            showAppLabel = showAppLabel,
            iconAlignment = iconAlignment,
            arrangement = arrangement,
            iconScale = iconScale,
            iconSizePx = iconSizePx,
            iconPack = state.prefs.iconPack,
            folderIcon = state.prefs.folderIcon,
            compactTouchArea = state.prefs.compactAppTouchArea,
            textColor = textColor,
            textShadow = textShadow,
            statusBarVisible = statusBarVisible,
            navigationBarVisible = navigationBarVisible,
            useDarkStatusBarIcons = useDarkStatusBarIcons,
            useDarkNavigationBarIcons = useDarkNavigationBarIcons
        )
    }
}
