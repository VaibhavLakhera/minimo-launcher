package com.minimo.launcher.data

import androidx.datastore.preferences.core.emptyPreferences
import com.minimo.launcher.ui.theme.ThemeMode
import com.minimo.launcher.utils.AppIconAlignment
import com.minimo.launcher.utils.FastScrollerAlignment
import com.minimo.launcher.utils.HomeAppsAlignmentHorizontal
import com.minimo.launcher.utils.HomeAppsAlignmentVertical
import com.minimo.launcher.utils.HomeClockAlignment
import com.minimo.launcher.utils.HomeClockMode
import com.minimo.launcher.utils.HomeDateFormat
import com.minimo.launcher.utils.HomeTimeFormat
import com.minimo.launcher.utils.MinimoSettingsPosition
import com.minimo.launcher.utils.ScreenOrientation
import com.minimo.launcher.utils.SearchMode

// Snapshots of the settings each screen reads. Defaults live in Prefs only: each Default here is
// what an empty store reads as, for a screen to start from until its settings are loaded.

data class SearchPreferences(
    val searchMode: SearchMode,
    val searchBarBackground: Boolean,
    val searchBarBorderPercent: Int
)

data class MainPreferences(
    val themeMode: ThemeMode,
    val fontPreference: String,
    val screenOrientation: ScreenOrientation,
    val showStatusBar: Boolean,
    val showNavigationBar: Boolean,
    val dynamicTheme: Boolean,
    val blackTheme: Boolean,
    val setWallpaperToThemeColor: Boolean,
    val enableWallpaper: Boolean,
    val enableWallpaperOnDrawer: Boolean,
    val dimWallpaper: Boolean,
    val dimWallpaperPercentage: Int,
    val lightTextOnWallpaper: Boolean
) {
    companion object {
        val Default = emptyPreferences().toMain()
    }
}

data class HomePreferences(
    val homeAppsAlignmentHorizontal: HomeAppsAlignmentHorizontal,
    val drawerAppsAlignmentHorizontal: HomeAppsAlignmentHorizontal,
    val homeAppsAlignmentVertical: HomeAppsAlignmentVertical,
    val drawerAppsAlignmentVertical: HomeAppsAlignmentVertical,
    val homeClockAlignment: HomeClockAlignment,
    val showHomeClock: Boolean,
    val homeTimeTextSize: Int?,
    val homeDateTextSize: Int?,
    val homeTimeFont: String?,
    val homeDateFormat: HomeDateFormat,
    val homeTextSize: Int,
    val drawerTextSize: Int,
    val autoOpenKeyboardAllApps: Boolean,
    val homeClockMode: HomeClockMode,
    val doubleTapToLock: Boolean,
    val timeFormat: HomeTimeFormat,
    val showBatteryLevel: Boolean,
    val showHiddenAppsInSearch: Boolean,
    val drawerSearchBarAtBottom: Boolean,
    val showAppIconInHome: Boolean,
    val hideAppLabelInHome: Boolean,
    val showAppIconInDrawer: Boolean,
    val homeAppIconAlignment: AppIconAlignment,
    val drawerAppIconAlignment: AppIconAlignment,
    val homeAppIconSizePercent: Int,
    val drawerAppIconSizePercent: Int,
    val iconPack: String,
    val folderIcon: String,
    val autoOpenApp: Boolean,
    val homeAppVerticalPadding: Int,
    val drawerAppVerticalPadding: Int,
    val ignoreSpecialCharacters: String,
    val searchMode: SearchMode,
    val searchBarBorderPercent: Int,
    val searchBarBackground: Boolean,
    val hideAppDrawerSearch: Boolean,
    val hideSettingsIcon: Boolean,
    val minimoSettingsPosition: MinimoSettingsPosition,
    val enableWallpaper: Boolean,
    val enableWallpaperOnDrawer: Boolean,
    val showScreenTimeWidget: Boolean,
    val showWeatherWidget: Boolean,
    val lightTextOnWallpaper: Boolean,
    val clockAppPreference: String,
    val batteryAppPreference: String,
    val calendarAppPreference: String,
    val screenTimeAppPreference: String,
    val swipeLeftAppPreference: String,
    val swipeRightAppPreference: String,
    val keyboardOpenDelay: Long,
    val enableFastScroller: Boolean,
    val fastScrollerAlignment: FastScrollerAlignment,
    val compactAppTouchArea: Boolean,
    val keyboardDoneOpensFirstApp: Boolean
) {
    /** Home shows apps as icons only. Without icons there would be nothing left to show. */
    val showsOnlyIconsInHome: Boolean
        get() = showAppIconInHome && hideAppLabelInHome

    companion object {
        val Default = emptyPreferences().toHome()
    }
}

data class CustomisationPreferences(
    val main: MainPreferences,
    val home: HomePreferences,
    val notificationDot: Boolean,
    val weatherHasLocation: Boolean
) {
    companion object {
        val Default = emptyPreferences().toCustomisation()
    }
}
