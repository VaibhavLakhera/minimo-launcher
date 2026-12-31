package com.minimo.launcher.ui.home.components

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val WallpaperTextShadow = Shadow(
    color = Color.Black.copy(alpha = 0.5f),
    offset = Offset(2f, 2f),
    blurRadius = 4f
)

/** The colour of text on Home or in the drawer, which may be drawn right on the wallpaper. */
@Composable
internal fun launcherTextColor(onWallpaper: Boolean, lightTextOnWallpaper: Boolean): Color = when {
    !onWallpaper -> MaterialTheme.colorScheme.onSurface
    lightTextOnWallpaper -> Color.White
    else -> Color.Black
}

/** Keeps light text readable on a bright wallpaper; null where none is needed. */
internal fun launcherTextShadow(onWallpaper: Boolean, lightTextOnWallpaper: Boolean): Shadow? =
    WallpaperTextShadow.takeIf { onWallpaper && lightTextOnWallpaper }

/** Whether system bar icons over the theme's surface, such as a bottom sheet, should be dark. */
@Composable
internal fun useDarkIconsOnSurface(): Boolean = MaterialTheme.colorScheme.surface.luminance() > 0.5f

/** Whether system bar icons over Home or the drawer should be dark. */
@Composable
internal fun useDarkLauncherIcons(onWallpaper: Boolean, lightTextOnWallpaper: Boolean): Boolean =
    if (onWallpaper) !lightTextOnWallpaper else useDarkIconsOnSurface()

/** Home sets only the navigation bar's icons; the theme already takes care of its status bar. */
@Composable
internal fun ApplySystemBarIconColor(useDarkIcons: Boolean, navigationBarOnly: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, useDarkIcons, navigationBarOnly) {
        if (!view.isInEditMode) {
            val window = (view.context as Activity).window
            val insetsController = WindowCompat.getInsetsController(window, view)
            // In Android's API, "light" bars means dark icons.
            if (!navigationBarOnly) insetsController.isAppearanceLightStatusBars = useDarkIcons
            insetsController.isAppearanceLightNavigationBars = useDarkIcons
        }
        onDispose { }
    }
}
