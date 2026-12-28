package com.minimo.launcher.utils

import android.app.ActivityOptions
import android.os.Build
import android.os.Bundle


object AndroidUtils {
    fun isDynamicThemeSupported() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
}

/**
 * For senders created by the system: opting in lets Android start them from Minimo's foreground.
 */
@Suppress("DEPRECATION")
fun backgroundStartOptions(): Bundle? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return null
    return ActivityOptions.makeBasic()
        .setPendingIntentBackgroundActivityStartMode(
            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
        )
        .toBundle()
}
