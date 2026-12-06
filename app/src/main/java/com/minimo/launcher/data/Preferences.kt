package com.minimo.launcher.data

import com.minimo.launcher.ui.theme.ThemeMode
import com.minimo.launcher.utils.AppIconAlignment
import com.minimo.launcher.utils.Constants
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

data class SearchPreferences(
    val searchMode: SearchMode = SearchMode.Contains,
    val searchBarBackground: Boolean = false,
    val searchBarBorderPercent: Int = Constants.DEFAULT_SEARCH_BAR_BORDER_PERCENT
)

data class MainPreferences(
    val themeMode: ThemeMode = ThemeMode.System,
    val fontPreference: String = "",
    val screenOrientation: ScreenOrientation = ScreenOrientation.Portrait,
    val showStatusBar: Boolean = true,
    val showNavigationBar: Boolean = true,
    val dynamicTheme: Boolean = false,
    val blackTheme: Boolean = false,
    val setWallpaperToThemeColor: Boolean = false,
    val enableWallpaper: Boolean = false,
    val enableWallpaperOnDrawer: Boolean = false,
    val dimWallpaper: Boolean = false,
    val dimWallpaperPercentage: Int = Constants.DEFAULT_DIM_WALLPAPER_PERCENTAGE,
    val lightTextOnWallpaper: Boolean = true
)

data class HomePreferences(
    val homeAppsAlignmentHorizontal: HomeAppsAlignmentHorizontal = HomeAppsAlignmentHorizontal.Start,
    val drawerAppsAlignmentHorizontal: HomeAppsAlignmentHorizontal = HomeAppsAlignmentHorizontal.Start,
    val homeAppsAlignmentVertical: HomeAppsAlignmentVertical = HomeAppsAlignmentVertical.Center,
    val drawerAppsAlignmentVertical: HomeAppsAlignmentVertical = HomeAppsAlignmentVertical.Top,
    val homeClockAlignment: HomeClockAlignment = HomeClockAlignment.Start,
    val showHomeClock: Boolean = false,
    val homeTimeTextSize: Int? = null,
    val homeDateTextSize: Int? = null,
    val homeTimeFont: String? = null,
    val homeDateFormat: HomeDateFormat = HomeDateFormat.Default,
    val homeTextSize: Int = Constants.DEFAULT_HOME_TEXT_SIZE,
    val drawerTextSize: Int = Constants.DEFAULT_HOME_TEXT_SIZE,
    val autoOpenKeyboardAllApps: Boolean = false,
    val homeClockMode: HomeClockMode = HomeClockMode.Full,
    val doubleTapToLock: Boolean = false,
    val timeFormat: HomeTimeFormat = HomeTimeFormat.TwelveHour,
    val showBatteryLevel: Boolean = false,
    val showHiddenAppsInSearch: Boolean = true,
    val drawerSearchBarAtBottom: Boolean = false,
    val showAppIconInHome: Boolean = false,
    val showAppIconInDrawer: Boolean = false,
    val homeAppIconAlignment: AppIconAlignment = AppIconAlignment.Left,
    val drawerAppIconAlignment: AppIconAlignment = AppIconAlignment.Left,
    val homeAppIconSizePercent: Int = Constants.DEFAULT_APP_ICON_SIZE_PERCENT,
    val drawerAppIconSizePercent: Int = Constants.DEFAULT_APP_ICON_SIZE_PERCENT,
    val iconPack: String = "",
    val autoOpenApp: Boolean = false,
    val homeAppVerticalPadding: Int = Constants.DEFAULT_HOME_VERTICAL_PADDING,
    val drawerAppVerticalPadding: Int = Constants.DEFAULT_HOME_VERTICAL_PADDING,
    val ignoreSpecialCharacters: String = "",
    val searchMode: SearchMode = SearchMode.Contains,
    val searchBarBorderPercent: Int = Constants.DEFAULT_SEARCH_BAR_BORDER_PERCENT,
    val searchBarBackground: Boolean = false,
    val hideAppDrawerSearch: Boolean = false,
    val hideSettingsIcon: Boolean = false,
    val minimoSettingsPosition: MinimoSettingsPosition = MinimoSettingsPosition.Auto,
    val enableWallpaper: Boolean = false,
    val enableWallpaperOnDrawer: Boolean = false,
    val showScreenTimeWidget: Boolean = false,
    val lightTextOnWallpaper: Boolean = true,
    val clockAppPreference: String = "",
    val batteryAppPreference: String = "",
    val calendarAppPreference: String = "",
    val screenTimeAppPreference: String = "",
    val swipeLeftAppPreference: String = "",
    val swipeRightAppPreference: String = "",
    val keyboardOpenDelay: Long = Constants.DEFAULT_KEYBOARD_OPEN_DELAY,
    val enableFastScroller: Boolean = false,
    val fastScrollerAlignment: FastScrollerAlignment = FastScrollerAlignment.Right,
    val compactAppTouchArea: Boolean = false,
    val keyboardDoneOpensFirstApp: Boolean = false
)

data class CustomisationPreferences(
    val themeMode: ThemeMode = ThemeMode.System,
    val fontPreference: String = "",
    val iconPack: String = "",
    val screenOrientation: ScreenOrientation = ScreenOrientation.Portrait,
    val homeAppsAlignmentHorizontal: HomeAppsAlignmentHorizontal = HomeAppsAlignmentHorizontal.Start,
    val drawerAppsAlignmentHorizontal: HomeAppsAlignmentHorizontal = HomeAppsAlignmentHorizontal.Start,
    val homeAppsAlignmentVertical: HomeAppsAlignmentVertical = HomeAppsAlignmentVertical.Center,
    val drawerAppsAlignmentVertical: HomeAppsAlignmentVertical = HomeAppsAlignmentVertical.Top,
    val homeClockAlignment: HomeClockAlignment = HomeClockAlignment.Start,
    val showHomeClock: Boolean = false,
    val homeTimeTextSize: Int? = null,
    val homeDateTextSize: Int? = null,
    val homeTimeFont: String? = null,
    val homeDateFormat: HomeDateFormat = HomeDateFormat.Default,
    val showStatusBar: Boolean = true,
    val showNavigationBar: Boolean = true,
    val homeTextSize: Int = Constants.DEFAULT_HOME_TEXT_SIZE,
    val drawerTextSize: Int = Constants.DEFAULT_HOME_TEXT_SIZE,
    val autoOpenKeyboardAllApps: Boolean = false,
    val dynamicTheme: Boolean = false,
    val homeClockMode: HomeClockMode = HomeClockMode.Full,
    val doubleTapToLock: Boolean = false,
    val timeFormat: HomeTimeFormat = HomeTimeFormat.TwelveHour,
    val showBatteryLevel: Boolean = false,
    val showHiddenAppsInSearch: Boolean = true,
    val drawerSearchBarAtBottom: Boolean = false,
    val showAppIconInHome: Boolean = false,
    val showAppIconInDrawer: Boolean = false,
    val homeAppIconAlignment: AppIconAlignment = AppIconAlignment.Left,
    val drawerAppIconAlignment: AppIconAlignment = AppIconAlignment.Left,
    val homeAppIconSizePercent: Int = Constants.DEFAULT_APP_ICON_SIZE_PERCENT,
    val drawerAppIconSizePercent: Int = Constants.DEFAULT_APP_ICON_SIZE_PERCENT,
    val blackTheme: Boolean = false,
    val setWallpaperToThemeColor: Boolean = false,
    val enableWallpaper: Boolean = false,
    val enableWallpaperOnDrawer: Boolean = false,
    val lightTextOnWallpaper: Boolean = true,
    val dimWallpaper: Boolean = false,
    val dimWallpaperPercentage: Int = Constants.DEFAULT_DIM_WALLPAPER_PERCENTAGE,
    val autoOpenApp: Boolean = false,
    val notificationDot: Boolean = false,
    val homeAppVerticalPadding: Int = Constants.DEFAULT_HOME_VERTICAL_PADDING,
    val drawerAppVerticalPadding: Int = Constants.DEFAULT_HOME_VERTICAL_PADDING,
    val ignoreSpecialCharacters: String = "",
    val searchMode: SearchMode = SearchMode.Contains,
    val searchBarBorderPercent: Int = Constants.DEFAULT_SEARCH_BAR_BORDER_PERCENT,
    val searchBarBackground: Boolean = false,
    val hideAppDrawerSearch: Boolean = false,
    val hideSettingsIcon: Boolean = false,
    val minimoSettingsPosition: MinimoSettingsPosition = MinimoSettingsPosition.Auto,
    val showScreenTimeWidget: Boolean = false,
    val clockAppPreference: String = "",
    val batteryAppPreference: String = "",
    val calendarAppPreference: String = "",
    val screenTimeAppPreference: String = "",
    val swipeLeftAppPreference: String = "",
    val swipeRightAppPreference: String = "",
    val keyboardOpenDelay: Long = Constants.DEFAULT_KEYBOARD_OPEN_DELAY,
    val enableFastScroller: Boolean = false,
    val fastScrollerAlignment: FastScrollerAlignment = FastScrollerAlignment.Right,
    val compactAppTouchArea: Boolean = false,
    val keyboardDoneOpensFirstApp: Boolean = false
)
