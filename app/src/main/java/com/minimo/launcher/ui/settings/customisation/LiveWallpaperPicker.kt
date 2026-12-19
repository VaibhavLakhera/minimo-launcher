package com.minimo.launcher.ui.settings.customisation

import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.minimo.launcher.R

internal fun openLiveWallpaperPicker(context: Context) {
    for (action in listOf(
        WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER,
        Intent.ACTION_SET_WALLPAPER
    )) {
        try {
            context.startActivity(Intent(action))
            return
        } catch (_: ActivityNotFoundException) {
            // Some vendors only expose their general wallpaper picker.
        } catch (_: SecurityException) {
            // Skip vendor-only activities.
        }
    }
    Toast.makeText(context, R.string.live_wallpaper_unavailable, Toast.LENGTH_LONG).show()
}
