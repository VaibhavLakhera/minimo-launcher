package com.minimo.launcher.ui.settings.customisation

import com.minimo.launcher.data.CustomFont
import com.minimo.launcher.data.CustomisationPreferences
import com.minimo.launcher.utils.Constants
import com.minimo.launcher.utils.IconPackOption

data class CustomisationState(
    val initialLoaded: Boolean = false,
    val prefs: CustomisationPreferences = CustomisationPreferences.Default,
    /** Names of the chosen apps that still exist, by the saved value of their setting. */
    val appNames: Map<String, String> = emptyMap(),
    val iconPacks: List<IconPackOption> = emptyList(),
    val loadingIconPacks: Boolean = true,
    val customFonts: List<CustomFont> = emptyList(),
    val importingFont: Boolean = false,
    val fontError: Int? = null
) {
    val main get() = prefs.main
    val home get() = prefs.home

    // Tapping the screen time on Home opens Minimo's screen time details.
    val screenTimeOpensDetails: Boolean
        get() = home.screenTimeAppPreference == Constants.SCREEN_TIME_DETAILS_TARGET

    /** The name of the app saved as [preference], or empty when none is chosen or it is gone. */
    fun appName(preference: String): String = appNames[preference].orEmpty()
}
