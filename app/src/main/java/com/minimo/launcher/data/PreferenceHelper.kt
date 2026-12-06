package com.minimo.launcher.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.minimo.launcher.BuildConfig
import com.minimo.launcher.ui.entities.AppPreferenceTarget
import com.minimo.launcher.ui.entities.toAppPreferenceTarget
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PreferenceHelper @Inject constructor(
    private val preferences: DataStore<Preferences>
) {
    companion object {
        private val KEY_WHATS_NEW_HANDLED_BUILD = intPreferencesKey("KEY_WHATS_NEW_HANDLED_BUILD")
        private val KEY_INTRO_COMPLETED = booleanPreferencesKey("KEY_INTRO_COMPLETED")
        private val KEY_THEME_MODE = stringPreferencesKey("KEY_THEME_MODE")
        private val KEY_SET_WALLPAPER_TO_THEME_COLOR =
            booleanPreferencesKey("KEY_SET_WALLPAPER_TO_THEME_COLOR")
        private val KEY_ENABLE_WALLPAPER = booleanPreferencesKey("KEY_ENABLE_WALLPAPER")
        private val KEY_ENABLE_WALLPAPER_ON_DRAWER =
            booleanPreferencesKey("KEY_ENABLE_WALLPAPER_ON_DRAWER")
        private val KEY_LIGHT_TEXT_ON_WALLPAPER =
            booleanPreferencesKey("KEY_LIGHT_TEXT_ON_WALLPAPER")
        private val KEY_DIM_WALLPAPER = booleanPreferencesKey("KEY_DIM_WALLPAPER")
        private val KEY_DIM_WALLPAPER_PERCENTAGE =
            intPreferencesKey("KEY_DIM_WALLPAPER_PERCENTAGE")
        internal val KEY_HOME_APPS_ALIGN_HORIZONTAL = stringPreferencesKey("KEY_HOME_APPS_ALIGN")
        internal val KEY_DRAWER_APPS_ALIGN_HORIZONTAL =
            stringPreferencesKey("KEY_DRAWER_APPS_ALIGN_HORIZONTAL")
        private val KEY_HOME_APPS_ALIGN_VERTICAL =
            stringPreferencesKey("KEY_HOME_APPS_ALIGN_VERTICAL")
        private val KEY_DRAWER_APPS_ALIGN_VERTICAL =
            stringPreferencesKey("KEY_DRAWER_APPS_ALIGN_VERTICAL")
        private val KEY_HOME_CLOCK_ALIGNMENT = stringPreferencesKey("KEY_HOME_CLOCK_ALIGNMENT")
        private val KEY_HOME_CLOCK_MODE = stringPreferencesKey("KEY_HOME_CLOCK_MODE")
        private val KEY_HOME_TIME_TEXT_SIZE = intPreferencesKey("KEY_HOME_TIME_TEXT_SIZE")
        private val KEY_HOME_DATE_TEXT_SIZE = intPreferencesKey("KEY_HOME_DATE_TEXT_SIZE")
        private val KEY_HOME_TIME_FONT = stringPreferencesKey("KEY_HOME_TIME_FONT")
        private val KEY_HOME_DATE_FORMAT = stringPreferencesKey("KEY_HOME_DATE_FORMAT")
        private val KEY_SHOW_HOME_CLOCK = booleanPreferencesKey("KEY_SHOW_HOME_CLOCK")
        private val KEY_SHOW_STATUS_BAR = booleanPreferencesKey("KEY_SHOW_STATUS_BAR")
        private val KEY_SHOW_NAVIGATION_BAR = booleanPreferencesKey("KEY_SHOW_NAVIGATION_BAR")
        internal val KEY_HOME_TEXT_SIZE = intPreferencesKey("KEY_HOME_TEXT_SIZE")
        internal val KEY_DRAWER_TEXT_SIZE = intPreferencesKey("KEY_DRAWER_TEXT_SIZE")
        private val KEY_AUTO_OPEN_KEYBOARD_ALL_APPS =
            booleanPreferencesKey("KEY_AUTO_OPEN_KEYBOARD_ALL_APPS")
        private val KEY_DYNAMIC_THEME = booleanPreferencesKey("KEY_DYNAMIC_THEME")
        private val KEY_DOUBLE_TAP_TO_LOCK = booleanPreferencesKey("KEY_DOUBLE_TAP_TO_LOCK")
        internal val KEY_TIME_FORMAT = stringPreferencesKey("KEY_TIME_FORMAT")
        private val KEY_SHOW_BATTERY_LEVEL = booleanPreferencesKey("KEY_SHOW_BATTERY_LEVEL")
        private val KEY_SHOW_HIDDEN_APPS_IN_SEARCH =
            booleanPreferencesKey("KEY_SHOW_HIDDEN_APPS_IN_SEARCH")
        private val KEY_DRAWER_SEARCH_BAR_AT_BOTTOM =
            booleanPreferencesKey("KEY_DRAWER_SEARCH_BAR_AT_BOTTOM")
        private val KEY_SHOW_APP_ICON_IN_HOME =
            booleanPreferencesKey("KEY_SHOW_APP_ICON_IN_HOME")
        private val KEY_SHOW_APP_ICON_IN_DRAWER =
            booleanPreferencesKey("KEY_SHOW_APP_ICON_IN_DRAWER")
        private val KEY_HOME_APP_ICON_ALIGNMENT =
            stringPreferencesKey("KEY_HOME_APP_ICON_ALIGNMENT")
        private val KEY_DRAWER_APP_ICON_ALIGNMENT =
            stringPreferencesKey("KEY_DRAWER_APP_ICON_ALIGNMENT")

        // The key predates the drawer icon size, so it keeps its original name for home.
        internal val KEY_HOME_APP_ICON_SIZE_PERCENT =
            intPreferencesKey("KEY_APP_ICON_SIZE_PERCENT")
        internal val KEY_DRAWER_APP_ICON_SIZE_PERCENT =
            intPreferencesKey("KEY_DRAWER_APP_ICON_SIZE_PERCENT")
        private val KEY_BLACK_THEME = booleanPreferencesKey("KEY_BLACK_THEME")
        private val KEY_AUTO_OPEN_APP = booleanPreferencesKey("KEY_AUTO_OPEN_APP")
        private val KEY_NOTIFICATION_DOT = booleanPreferencesKey("KEY_NOTIFICATION_DOT")
        internal val KEY_HOME_APP_VERTICAL_PADDING =
            intPreferencesKey("KEY_HOME_APP_VERTICAL_PADDING")
        internal val KEY_DRAWER_APP_VERTICAL_PADDING =
            intPreferencesKey("KEY_DRAWER_APP_VERTICAL_PADDING")
        private val KEY_IGNORE_SPECIAL_CHARACTERS_IN_SEARCH =
            stringPreferencesKey("KEY_IGNORE_SPECIAL_CHARACTERS_IN_SEARCH")
        private val KEY_HIDE_APP_DRAWER_SEARCH = booleanPreferencesKey("KEY_HIDE_APP_DRAWER_SEARCH")
        private val KEY_SEARCH_MODE = stringPreferencesKey("KEY_SEARCH_MODE")
        private val KEY_SEARCH_BAR_BACKGROUND = booleanPreferencesKey("KEY_SEARCH_BAR_BACKGROUND")
        private val KEY_SEARCH_BAR_BORDER_PERCENT =
            intPreferencesKey("KEY_SEARCH_BAR_BORDER_PERCENT")
        private val KEY_HIDE_SETTINGS_ICON = booleanPreferencesKey("KEY_HIDE_SETTINGS_ICON")
        private val KEY_SHOW_SCREEN_TIME_WIDGET =
            booleanPreferencesKey("KEY_SHOW_SCREEN_TIME_WIDGET")
        private val KEY_CLOCK_APP_PREFERENCE = stringPreferencesKey("KEY_CLOCK_APP_PREFERENCE")
        private val KEY_BATTERY_APP_PREFERENCE =
            stringPreferencesKey("KEY_BATTERY_APP_PREFERENCE")
        private val KEY_CALENDAR_APP_PREFERENCE =
            stringPreferencesKey("KEY_CALENDAR_APP_PREFERENCE")
        private val KEY_SCREEN_TIME_APP_PREFERENCE =
            stringPreferencesKey("KEY_SCREEN_TIME_APP_PREFERENCE")
        private val KEY_SWIPE_LEFT_APP_PREFERENCE =
            stringPreferencesKey("KEY_SWIPE_LEFT_APP_PREFERENCE")
        private val KEY_SWIPE_RIGHT_APP_PREFERENCE =
            stringPreferencesKey("KEY_SWIPE_RIGHT_APP_PREFERENCE")
        private val APP_TARGET_PREFERENCE_KEYS = listOf(
            KEY_CLOCK_APP_PREFERENCE,
            KEY_BATTERY_APP_PREFERENCE,
            KEY_CALENDAR_APP_PREFERENCE,
            KEY_SCREEN_TIME_APP_PREFERENCE,
            KEY_SWIPE_LEFT_APP_PREFERENCE,
            KEY_SWIPE_RIGHT_APP_PREFERENCE
        )
        private val KEY_ICON_PACK = stringPreferencesKey("KEY_ICON_PACK")
        private val KEY_FONT_PREFERENCE = stringPreferencesKey("KEY_FONT_PREFERENCE")
        private val KEY_MINIMO_SETTINGS_POSITION =
            stringPreferencesKey("KEY_MINIMO_SETTINGS_POSITION")
        private val KEY_KEYBOARD_OPEN_DELAY = longPreferencesKey("KEY_KEYBOARD_OPEN_DELAY")
        private val KEY_ENABLE_FAST_SCROLLER = booleanPreferencesKey("KEY_ENABLE_FAST_SCROLLER")
        private val KEY_FAST_SCROLLER_ALIGNMENT =
            stringPreferencesKey("KEY_FAST_SCROLLER_ALIGNMENT")
        private val KEY_COMPACT_APP_TOUCH_AREA =
            booleanPreferencesKey("KEY_COMPACT_APP_TOUCH_AREA")
        private val KEY_KEYBOARD_DONE_OPENS_FIRST_APP =
            booleanPreferencesKey("KEY_KEYBOARD_DONE_OPENS_FIRST_APP")
        private val KEY_SCREEN_ORIENTATION = stringPreferencesKey("KEY_SCREEN_ORIENTATION")
    }

    suspend fun setIsIntroCompleted(isCompleted: Boolean) {
        preferences.edit {
            it[KEY_INTRO_COMPLETED] = isCompleted
            if (isCompleted) {
                it[KEY_WHATS_NEW_HANDLED_BUILD] = maxOf(
                    it[KEY_WHATS_NEW_HANDLED_BUILD] ?: 0,
                    BuildConfig.VERSION_CODE
                )
            }
        }
    }

    /** Atomically claims this build before showing it, including migration for existing users. */
    suspend fun claimWhatsNew(buildNumber: Int, description: String): Boolean {
        var shouldShow = false
        preferences.edit {
            val handledBuild = it[KEY_WHATS_NEW_HANDLED_BUILD]
            if (handledBuild == null || buildNumber > handledBuild) {
                shouldShow = it[KEY_INTRO_COMPLETED] == true && description.isNotBlank()
                it[KEY_WHATS_NEW_HANDLED_BUILD] = buildNumber
            }
        }
        return shouldShow
    }

    fun getIsIntroCompletedFlow(): Flow<Boolean> {
        return preferences.data.map { it[KEY_INTRO_COMPLETED] ?: false }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        preferences.edit {
            it[KEY_THEME_MODE] = mode.name
        }
    }

    suspend fun setHomeAppsAlignmentHorizontal(alignment: HomeAppsAlignmentHorizontal) {
        preferences.edit {
            it[KEY_HOME_APPS_ALIGN_HORIZONTAL] = alignment.name
        }
    }

    suspend fun setDrawerAppsAlignmentHorizontal(alignment: HomeAppsAlignmentHorizontal) {
        preferences.edit {
            it[KEY_DRAWER_APPS_ALIGN_HORIZONTAL] = alignment.name
        }
    }

    suspend fun setDrawerAppsAlignmentVertical(alignment: HomeAppsAlignmentVertical) {
        preferences.edit {
            it[KEY_DRAWER_APPS_ALIGN_VERTICAL] = alignment.name
        }
    }

    suspend fun setHomeAppsAlignmentVertical(alignment: HomeAppsAlignmentVertical) {
        preferences.edit {
            it[KEY_HOME_APPS_ALIGN_VERTICAL] = alignment.name
        }
    }

    suspend fun setHomeClockAlignment(alignment: HomeClockAlignment) {
        preferences.edit {
            it[KEY_HOME_CLOCK_ALIGNMENT] = alignment.name
        }
    }

    suspend fun setShowHomeClock(show: Boolean) {
        preferences.edit {
            it[KEY_SHOW_HOME_CLOCK] = show
        }
    }

    suspend fun setHomeTimeTextSize(size: Int?) {
        preferences.edit {
            if (size == null) it.remove(KEY_HOME_TIME_TEXT_SIZE)
            else it[KEY_HOME_TIME_TEXT_SIZE] = size
        }
    }

    suspend fun setHomeDateTextSize(size: Int?) {
        preferences.edit {
            if (size == null) it.remove(KEY_HOME_DATE_TEXT_SIZE)
            else it[KEY_HOME_DATE_TEXT_SIZE] = size
        }
    }

    suspend fun setHomeTimeFont(font: String?) {
        preferences.edit {
            if (font == null) it.remove(KEY_HOME_TIME_FONT)
            else it[KEY_HOME_TIME_FONT] = font
        }
    }

    suspend fun setHomeDateFormat(format: HomeDateFormat) {
        preferences.edit { it[KEY_HOME_DATE_FORMAT] = format.name }
    }

    suspend fun setShowStatusBar(show: Boolean) {
        preferences.edit {
            it[KEY_SHOW_STATUS_BAR] = show
        }
    }

    suspend fun setShowNavigationBar(show: Boolean) {
        preferences.edit {
            it[KEY_SHOW_NAVIGATION_BAR] = show
        }
    }

    suspend fun setHomeTextSize(size: Int) {
        preferences.edit { preferences ->
            preferences[KEY_HOME_TEXT_SIZE] = size
        }
    }

    suspend fun setDrawerTextSize(size: Int) {
        preferences.edit { preferences ->
            preferences[KEY_DRAWER_TEXT_SIZE] = size
        }
    }

    suspend fun setAutoOpenKeyboardAllApps(open: Boolean) {
        preferences.edit {
            it[KEY_AUTO_OPEN_KEYBOARD_ALL_APPS] = open
        }
    }

    suspend fun setDynamicTheme(enable: Boolean) {
        preferences.edit {
            it[KEY_DYNAMIC_THEME] = enable
        }
    }

    suspend fun setHomeClockMode(mode: HomeClockMode) {
        preferences.edit {
            it[KEY_HOME_CLOCK_MODE] = mode.name
        }
    }

    suspend fun setDoubleTapToLock(enable: Boolean) {
        preferences.edit {
            it[KEY_DOUBLE_TAP_TO_LOCK] = enable
        }
    }

    suspend fun setTimeFormat(format: HomeTimeFormat) {
        preferences.edit { it[KEY_TIME_FORMAT] = format.name }
    }

    suspend fun setShowBatteryLevel(enable: Boolean) {
        preferences.edit {
            it[KEY_SHOW_BATTERY_LEVEL] = enable
        }
    }

    suspend fun setShowHiddenAppsInSearch(enable: Boolean) {
        preferences.edit {
            it[KEY_SHOW_HIDDEN_APPS_IN_SEARCH] = enable
        }
    }

    suspend fun setDrawerSearchBarAtBottom(enable: Boolean) {
        preferences.edit {
            it[KEY_DRAWER_SEARCH_BAR_AT_BOTTOM] = enable
        }
    }

    suspend fun setShowAppIconInHome(enable: Boolean) {
        preferences.edit {
            it[KEY_SHOW_APP_ICON_IN_HOME] = enable
        }
    }

    suspend fun setShowAppIconInDrawer(enable: Boolean) {
        preferences.edit {
            it[KEY_SHOW_APP_ICON_IN_DRAWER] = enable
        }
    }

    suspend fun setHomeAppIconAlignment(alignment: AppIconAlignment) {
        preferences.edit {
            it[KEY_HOME_APP_ICON_ALIGNMENT] = alignment.name
        }
    }

    suspend fun setDrawerAppIconAlignment(alignment: AppIconAlignment) {
        preferences.edit {
            it[KEY_DRAWER_APP_ICON_ALIGNMENT] = alignment.name
        }
    }

    suspend fun setHomeAppIconSizePercent(percent: Int) {
        preferences.edit {
            it[KEY_HOME_APP_ICON_SIZE_PERCENT] = percent
        }
    }

    suspend fun setDrawerAppIconSizePercent(percent: Int) {
        preferences.edit {
            it[KEY_DRAWER_APP_ICON_SIZE_PERCENT] = percent
        }
    }

    suspend fun setBlackTheme(enable: Boolean) {
        preferences.edit {
            it[KEY_BLACK_THEME] = enable
        }
    }

    suspend fun setSetWallpaperToThemeColor(enable: Boolean) {
        preferences.edit {
            it[KEY_SET_WALLPAPER_TO_THEME_COLOR] = enable
        }
    }

    suspend fun setEnableWallpaper(enable: Boolean) {
        preferences.edit {
            it[KEY_ENABLE_WALLPAPER] = enable
        }
    }

    suspend fun setEnableWallpaperOnDrawer(enable: Boolean) {
        preferences.edit {
            it[KEY_ENABLE_WALLPAPER_ON_DRAWER] = enable
        }
    }

    suspend fun setLightTextOnWallpaper(enable: Boolean) {
        preferences.edit {
            it[KEY_LIGHT_TEXT_ON_WALLPAPER] = enable
        }
    }

    suspend fun setDimWallpaper(enable: Boolean) {
        preferences.edit {
            it[KEY_DIM_WALLPAPER] = enable
        }
    }

    suspend fun setDimWallpaperPercentage(percentage: Int) {
        preferences.edit {
            it[KEY_DIM_WALLPAPER_PERCENTAGE] = percentage
        }
    }

    suspend fun setAutoOpenApp(enable: Boolean) {
        preferences.edit {
            it[KEY_AUTO_OPEN_APP] = enable
        }
    }

    suspend fun setNotificationDot(enable: Boolean) {
        preferences.edit {
            it[KEY_NOTIFICATION_DOT] = enable
        }
    }

    fun getNotificationDot(): Flow<Boolean> {
        return preferences.data.map { it[KEY_NOTIFICATION_DOT] ?: false }
    }

    suspend fun setHomeAppVerticalPadding(padding: Int) {
        preferences.edit {
            it[KEY_HOME_APP_VERTICAL_PADDING] = padding
        }
    }

    suspend fun setDrawerAppVerticalPadding(padding: Int) {
        preferences.edit {
            it[KEY_DRAWER_APP_VERTICAL_PADDING] = padding
        }
    }

    suspend fun setIgnoreSpecialCharacters(characters: String) {
        preferences.edit {
            it[KEY_IGNORE_SPECIAL_CHARACTERS_IN_SEARCH] = characters
        }
    }

    suspend fun hideAppDrawerSearch(enable: Boolean) {
        preferences.edit {
            it[KEY_HIDE_APP_DRAWER_SEARCH] = enable
        }
    }

    suspend fun setHideSettingsIcon(hide: Boolean) {
        preferences.edit {
            it[KEY_HIDE_SETTINGS_ICON] = hide
        }
    }

    suspend fun showScreenTimeWidget(enable: Boolean) {
        preferences.edit {
            it[KEY_SHOW_SCREEN_TIME_WIDGET] = enable
        }
    }

    suspend fun setClockAppPreference(appData: String) {
        preferences.edit {
            it[KEY_CLOCK_APP_PREFERENCE] = appData
        }
    }

    suspend fun setBatteryAppPreference(appData: String) {
        preferences.edit {
            it[KEY_BATTERY_APP_PREFERENCE] = appData
        }
    }

    suspend fun setCalendarAppPreference(appData: String) {
        preferences.edit {
            it[KEY_CALENDAR_APP_PREFERENCE] = appData
        }
    }

    suspend fun setScreenTimeAppPreference(appData: String) {
        preferences.edit {
            it[KEY_SCREEN_TIME_APP_PREFERENCE] = appData
        }
    }

    suspend fun setSwipeLeftAppPreference(appData: String) {
        preferences.edit {
            it[KEY_SWIPE_LEFT_APP_PREFERENCE] = appData
        }
    }

    suspend fun setSwipeRightAppPreference(appData: String) {
        preferences.edit {
            it[KEY_SWIPE_RIGHT_APP_PREFERENCE] = appData
        }
    }

    suspend fun remapAppPreferences(
        replacements: Map<AppPreferenceTarget, AppPreferenceTarget>
    ) {
        if (replacements.isEmpty()) return

        preferences.edit { prefs ->
            APP_TARGET_PREFERENCE_KEYS.forEach { key ->
                val currentValue = prefs[key] ?: return@forEach
                val currentTarget = currentValue.toAppPreferenceTarget() ?: return@forEach
                val replacement = replacements[currentTarget] ?: return@forEach
                prefs[key] = replacement.preferenceValue
            }
        }
    }

    suspend fun setIconPack(packageName: String) {
        preferences.edit {
            it[KEY_ICON_PACK] = packageName
        }
    }

    /** Switches back to the default icons when the selected pack is no longer installed. */
    suspend fun clearIconPackIfUnavailable(installedPacks: Set<String>) {
        preferences.edit { prefs ->
            val selected = prefs[KEY_ICON_PACK]
            if (!selected.isNullOrEmpty() && selected !in installedPacks) {
                prefs.remove(KEY_ICON_PACK)
            }
        }
    }

    suspend fun setFontPreference(font: String) {
        preferences.edit {
            it[KEY_FONT_PREFERENCE] = font
        }
    }

    // Switches every setting that uses [font] back to its default.
    suspend fun clearFontPreferences(font: String) {
        preferences.edit {
            if (it[KEY_FONT_PREFERENCE] == font) it[KEY_FONT_PREFERENCE] = ""
            if (it[KEY_HOME_TIME_FONT] == font) it.remove(KEY_HOME_TIME_FONT)
        }
    }

    suspend fun setScreenOrientation(orientation: ScreenOrientation) {
        preferences.edit {
            it[KEY_SCREEN_ORIENTATION] = orientation.label
        }
    }

    suspend fun setKeyboardOpenDelay(delay: Long) {
        preferences.edit {
            it[KEY_KEYBOARD_OPEN_DELAY] = delay
        }
    }

    suspend fun setEnableFastScroller(enable: Boolean) {
        preferences.edit {
            it[KEY_ENABLE_FAST_SCROLLER] = enable
        }
    }

    suspend fun setFastScrollerAlignment(alignment: FastScrollerAlignment) {
        preferences.edit {
            it[KEY_FAST_SCROLLER_ALIGNMENT] = alignment.name
        }
    }

    suspend fun setCompactAppTouchArea(enable: Boolean) {
        preferences.edit {
            it[KEY_COMPACT_APP_TOUCH_AREA] = enable
        }
    }

    suspend fun setKeyboardDoneOpensFirstApp(enable: Boolean) {
        preferences.edit {
            it[KEY_KEYBOARD_DONE_OPENS_FIRST_APP] = enable
        }
    }

    suspend fun setMinimoSettingsPosition(position: MinimoSettingsPosition) {
        preferences.edit {
            it[KEY_MINIMO_SETTINGS_POSITION] = position.name
        }
    }

    suspend fun setSearchMode(mode: SearchMode) {
        preferences.edit {
            it[KEY_SEARCH_MODE] = mode.name
        }
    }

    suspend fun setSearchBarBorderPercent(percent: Int) {
        preferences.edit {
            it[KEY_SEARCH_BAR_BORDER_PERCENT] = percent
        }
    }

    suspend fun setSearchBarBackground(enable: Boolean) {
        preferences.edit {
            it[KEY_SEARCH_BAR_BACKGROUND] = enable
        }
    }

    fun getSearchPreferencesFlow(): Flow<SearchPreferences> {
        return preferences.data.map { prefs ->
            SearchPreferences(
                searchMode = getSearchModeFromPref(prefs[KEY_SEARCH_MODE]),
                searchBarBackground = prefs[KEY_SEARCH_BAR_BACKGROUND] ?: false,
                searchBarBorderPercent = prefs[KEY_SEARCH_BAR_BORDER_PERCENT]
                    ?: Constants.DEFAULT_SEARCH_BAR_BORDER_PERCENT
            )
        }.distinctUntilChanged()
    }

    fun getMainPreferencesFlow(): Flow<MainPreferences> {
        return preferences.data.map { prefs ->
            MainPreferences(
                themeMode = getThemeModeFromPref(prefs[KEY_THEME_MODE]),
                fontPreference = prefs[KEY_FONT_PREFERENCE] ?: "",
                screenOrientation = getScreenOrientationFromPref(prefs[KEY_SCREEN_ORIENTATION]),
                showStatusBar = prefs[KEY_SHOW_STATUS_BAR] ?: true,
                showNavigationBar = prefs[KEY_SHOW_NAVIGATION_BAR] ?: true,
                dynamicTheme = prefs[KEY_DYNAMIC_THEME] ?: false,
                blackTheme = getBlackThemeFromPref(prefs[KEY_BLACK_THEME], prefs[KEY_THEME_MODE]),
                setWallpaperToThemeColor = prefs[KEY_SET_WALLPAPER_TO_THEME_COLOR] ?: false,
                enableWallpaper = prefs[KEY_ENABLE_WALLPAPER] ?: false,
                enableWallpaperOnDrawer = prefs[KEY_ENABLE_WALLPAPER_ON_DRAWER] ?: false,
                dimWallpaper = prefs[KEY_DIM_WALLPAPER] ?: false,
                dimWallpaperPercentage = prefs[KEY_DIM_WALLPAPER_PERCENTAGE]
                    ?: Constants.DEFAULT_DIM_WALLPAPER_PERCENTAGE,
                lightTextOnWallpaper = prefs[KEY_LIGHT_TEXT_ON_WALLPAPER] ?: true
            )
        }
    }

    fun getHomePreferencesFlow(): Flow<HomePreferences> {
        return preferences.data.map { prefs ->
            HomePreferences(
                homeAppsAlignmentHorizontal = getHomeAppsAlignmentHorizontalFromPref(prefs[KEY_HOME_APPS_ALIGN_HORIZONTAL]),
                drawerAppsAlignmentHorizontal = getDrawerAppsAlignmentHorizontalFromPref(prefs[KEY_DRAWER_APPS_ALIGN_HORIZONTAL]),
                homeAppsAlignmentVertical = getHomeAppsAlignmentVerticalFromPref(prefs[KEY_HOME_APPS_ALIGN_VERTICAL]),
                drawerAppsAlignmentVertical = getDrawerAppsAlignmentVerticalFromPref(prefs[KEY_DRAWER_APPS_ALIGN_VERTICAL]),
                homeClockAlignment = getHomeClockAlignmentFromPref(prefs[KEY_HOME_CLOCK_ALIGNMENT]),
                showHomeClock = prefs[KEY_SHOW_HOME_CLOCK] ?: false,
                homeTimeTextSize = prefs[KEY_HOME_TIME_TEXT_SIZE],
                homeDateTextSize = prefs[KEY_HOME_DATE_TEXT_SIZE],
                homeTimeFont = prefs[KEY_HOME_TIME_FONT],
                homeDateFormat = HomeDateFormat.fromPreference(prefs[KEY_HOME_DATE_FORMAT]),
                homeTextSize = prefs[KEY_HOME_TEXT_SIZE] ?: Constants.DEFAULT_HOME_TEXT_SIZE,
                drawerTextSize = prefs[KEY_DRAWER_TEXT_SIZE] ?: Constants.DEFAULT_HOME_TEXT_SIZE,
                autoOpenKeyboardAllApps = prefs[KEY_AUTO_OPEN_KEYBOARD_ALL_APPS] ?: false,
                homeClockMode = getHomeClockModeFromPref(prefs[KEY_HOME_CLOCK_MODE]),
                doubleTapToLock = prefs[KEY_DOUBLE_TAP_TO_LOCK] ?: false,
                timeFormat = HomeTimeFormat.fromPreference(prefs[KEY_TIME_FORMAT]),
                showBatteryLevel = prefs[KEY_SHOW_BATTERY_LEVEL] ?: false,
                showHiddenAppsInSearch = prefs[KEY_SHOW_HIDDEN_APPS_IN_SEARCH] ?: true,
                drawerSearchBarAtBottom = prefs[KEY_DRAWER_SEARCH_BAR_AT_BOTTOM] ?: false,
                showAppIconInHome = prefs[KEY_SHOW_APP_ICON_IN_HOME] ?: false,
                showAppIconInDrawer = prefs[KEY_SHOW_APP_ICON_IN_DRAWER] ?: false,
                homeAppIconAlignment = getAppIconAlignmentFromPref(
                    prefs[KEY_HOME_APP_ICON_ALIGNMENT]
                ),
                drawerAppIconAlignment = getAppIconAlignmentFromPref(
                    prefs[KEY_DRAWER_APP_ICON_ALIGNMENT]
                ),
                homeAppIconSizePercent = prefs[KEY_HOME_APP_ICON_SIZE_PERCENT]
                    ?: Constants.DEFAULT_APP_ICON_SIZE_PERCENT,
                drawerAppIconSizePercent = prefs[KEY_DRAWER_APP_ICON_SIZE_PERCENT]
                    ?: Constants.DEFAULT_APP_ICON_SIZE_PERCENT,
                iconPack = prefs[KEY_ICON_PACK] ?: "",
                autoOpenApp = prefs[KEY_AUTO_OPEN_APP] ?: false,
                homeAppVerticalPadding = prefs[KEY_HOME_APP_VERTICAL_PADDING] ?: Constants.DEFAULT_HOME_VERTICAL_PADDING,
                drawerAppVerticalPadding = prefs[KEY_DRAWER_APP_VERTICAL_PADDING]
                    ?: Constants.DEFAULT_HOME_VERTICAL_PADDING,
                ignoreSpecialCharacters = prefs[KEY_IGNORE_SPECIAL_CHARACTERS_IN_SEARCH] ?: "",
                searchMode = getSearchModeFromPref(prefs[KEY_SEARCH_MODE]),
                searchBarBorderPercent = prefs[KEY_SEARCH_BAR_BORDER_PERCENT]
                    ?: Constants.DEFAULT_SEARCH_BAR_BORDER_PERCENT,
                searchBarBackground = prefs[KEY_SEARCH_BAR_BACKGROUND] ?: false,
                hideAppDrawerSearch = prefs[KEY_HIDE_APP_DRAWER_SEARCH] ?: false,
                hideSettingsIcon = prefs[KEY_HIDE_SETTINGS_ICON] ?: false,
                minimoSettingsPosition = getMinimoSettingsPositionFromPref(prefs[KEY_MINIMO_SETTINGS_POSITION]),
                enableWallpaper = prefs[KEY_ENABLE_WALLPAPER] ?: false,
                enableWallpaperOnDrawer = prefs[KEY_ENABLE_WALLPAPER_ON_DRAWER] ?: false,
                showScreenTimeWidget = prefs[KEY_SHOW_SCREEN_TIME_WIDGET] ?: false,
                lightTextOnWallpaper = prefs[KEY_LIGHT_TEXT_ON_WALLPAPER] ?: true,
                clockAppPreference = prefs[KEY_CLOCK_APP_PREFERENCE] ?: "",
                batteryAppPreference = prefs[KEY_BATTERY_APP_PREFERENCE] ?: "",
                calendarAppPreference = prefs[KEY_CALENDAR_APP_PREFERENCE] ?: "",
                screenTimeAppPreference = prefs[KEY_SCREEN_TIME_APP_PREFERENCE] ?: "",
                swipeLeftAppPreference = prefs[KEY_SWIPE_LEFT_APP_PREFERENCE] ?: "",
                swipeRightAppPreference = prefs[KEY_SWIPE_RIGHT_APP_PREFERENCE] ?: "",
                keyboardOpenDelay = prefs[KEY_KEYBOARD_OPEN_DELAY]
                    ?: Constants.DEFAULT_KEYBOARD_OPEN_DELAY,
                enableFastScroller = prefs[KEY_ENABLE_FAST_SCROLLER] ?: false,
                fastScrollerAlignment = getFastScrollerAlignmentFromPref(
                    prefs[KEY_FAST_SCROLLER_ALIGNMENT]
                ),
                compactAppTouchArea = prefs[KEY_COMPACT_APP_TOUCH_AREA] ?: false,
                keyboardDoneOpensFirstApp =
                    prefs[KEY_KEYBOARD_DONE_OPENS_FIRST_APP] ?: false
            )
        }
    }

    fun getCustomisationPreferencesFlow(): Flow<CustomisationPreferences> {
        return preferences.data.map { prefs ->
            CustomisationPreferences(
                themeMode = getThemeModeFromPref(prefs[KEY_THEME_MODE]),
                fontPreference = prefs[KEY_FONT_PREFERENCE] ?: "",
                screenOrientation = getScreenOrientationFromPref(prefs[KEY_SCREEN_ORIENTATION]),
                homeAppsAlignmentHorizontal = getHomeAppsAlignmentHorizontalFromPref(prefs[KEY_HOME_APPS_ALIGN_HORIZONTAL]),
                drawerAppsAlignmentHorizontal = getDrawerAppsAlignmentHorizontalFromPref(prefs[KEY_DRAWER_APPS_ALIGN_HORIZONTAL]),
                homeAppsAlignmentVertical = getHomeAppsAlignmentVerticalFromPref(prefs[KEY_HOME_APPS_ALIGN_VERTICAL]),
                drawerAppsAlignmentVertical = getDrawerAppsAlignmentVerticalFromPref(prefs[KEY_DRAWER_APPS_ALIGN_VERTICAL]),
                homeClockAlignment = getHomeClockAlignmentFromPref(prefs[KEY_HOME_CLOCK_ALIGNMENT]),
                showHomeClock = prefs[KEY_SHOW_HOME_CLOCK] ?: false,
                homeTimeTextSize = prefs[KEY_HOME_TIME_TEXT_SIZE],
                homeDateTextSize = prefs[KEY_HOME_DATE_TEXT_SIZE],
                homeTimeFont = prefs[KEY_HOME_TIME_FONT],
                homeDateFormat = HomeDateFormat.fromPreference(prefs[KEY_HOME_DATE_FORMAT]),
                showStatusBar = prefs[KEY_SHOW_STATUS_BAR] ?: true,
                showNavigationBar = prefs[KEY_SHOW_NAVIGATION_BAR] ?: true,
                homeTextSize = prefs[KEY_HOME_TEXT_SIZE] ?: Constants.DEFAULT_HOME_TEXT_SIZE,
                drawerTextSize = prefs[KEY_DRAWER_TEXT_SIZE] ?: Constants.DEFAULT_HOME_TEXT_SIZE,
                autoOpenKeyboardAllApps = prefs[KEY_AUTO_OPEN_KEYBOARD_ALL_APPS] ?: false,
                dynamicTheme = prefs[KEY_DYNAMIC_THEME] ?: false,
                homeClockMode = getHomeClockModeFromPref(prefs[KEY_HOME_CLOCK_MODE]),
                doubleTapToLock = prefs[KEY_DOUBLE_TAP_TO_LOCK] ?: false,
                timeFormat = HomeTimeFormat.fromPreference(prefs[KEY_TIME_FORMAT]),
                showBatteryLevel = prefs[KEY_SHOW_BATTERY_LEVEL] ?: false,
                showHiddenAppsInSearch = prefs[KEY_SHOW_HIDDEN_APPS_IN_SEARCH] ?: true,
                drawerSearchBarAtBottom = prefs[KEY_DRAWER_SEARCH_BAR_AT_BOTTOM] ?: false,
                showAppIconInHome = prefs[KEY_SHOW_APP_ICON_IN_HOME] ?: false,
                showAppIconInDrawer = prefs[KEY_SHOW_APP_ICON_IN_DRAWER] ?: false,
                homeAppIconAlignment = getAppIconAlignmentFromPref(
                    prefs[KEY_HOME_APP_ICON_ALIGNMENT]
                ),
                drawerAppIconAlignment = getAppIconAlignmentFromPref(
                    prefs[KEY_DRAWER_APP_ICON_ALIGNMENT]
                ),
                homeAppIconSizePercent = prefs[KEY_HOME_APP_ICON_SIZE_PERCENT]
                    ?: Constants.DEFAULT_APP_ICON_SIZE_PERCENT,
                drawerAppIconSizePercent = prefs[KEY_DRAWER_APP_ICON_SIZE_PERCENT]
                    ?: Constants.DEFAULT_APP_ICON_SIZE_PERCENT,
                iconPack = prefs[KEY_ICON_PACK] ?: "",
                blackTheme = getBlackThemeFromPref(prefs[KEY_BLACK_THEME], prefs[KEY_THEME_MODE]),
                setWallpaperToThemeColor = prefs[KEY_SET_WALLPAPER_TO_THEME_COLOR] ?: false,
                enableWallpaper = prefs[KEY_ENABLE_WALLPAPER] ?: false,
                enableWallpaperOnDrawer = prefs[KEY_ENABLE_WALLPAPER_ON_DRAWER] ?: false,
                lightTextOnWallpaper = prefs[KEY_LIGHT_TEXT_ON_WALLPAPER] ?: true,
                dimWallpaper = prefs[KEY_DIM_WALLPAPER] ?: false,
                dimWallpaperPercentage = prefs[KEY_DIM_WALLPAPER_PERCENTAGE]
                    ?: Constants.DEFAULT_DIM_WALLPAPER_PERCENTAGE,
                autoOpenApp = prefs[KEY_AUTO_OPEN_APP] ?: false,
                notificationDot = prefs[KEY_NOTIFICATION_DOT] ?: false,
                homeAppVerticalPadding = prefs[KEY_HOME_APP_VERTICAL_PADDING] ?: Constants.DEFAULT_HOME_VERTICAL_PADDING,
                drawerAppVerticalPadding = prefs[KEY_DRAWER_APP_VERTICAL_PADDING]
                    ?: Constants.DEFAULT_HOME_VERTICAL_PADDING,
                ignoreSpecialCharacters = prefs[KEY_IGNORE_SPECIAL_CHARACTERS_IN_SEARCH] ?: "",
                searchMode = getSearchModeFromPref(prefs[KEY_SEARCH_MODE]),
                searchBarBorderPercent = prefs[KEY_SEARCH_BAR_BORDER_PERCENT]
                    ?: Constants.DEFAULT_SEARCH_BAR_BORDER_PERCENT,
                searchBarBackground = prefs[KEY_SEARCH_BAR_BACKGROUND] ?: false,
                hideAppDrawerSearch = prefs[KEY_HIDE_APP_DRAWER_SEARCH] ?: false,
                hideSettingsIcon = prefs[KEY_HIDE_SETTINGS_ICON] ?: false,
                minimoSettingsPosition = getMinimoSettingsPositionFromPref(prefs[KEY_MINIMO_SETTINGS_POSITION]),
                showScreenTimeWidget = prefs[KEY_SHOW_SCREEN_TIME_WIDGET] ?: false,
                clockAppPreference = prefs[KEY_CLOCK_APP_PREFERENCE] ?: "",
                batteryAppPreference = prefs[KEY_BATTERY_APP_PREFERENCE] ?: "",
                calendarAppPreference = prefs[KEY_CALENDAR_APP_PREFERENCE] ?: "",
                screenTimeAppPreference = prefs[KEY_SCREEN_TIME_APP_PREFERENCE] ?: "",
                swipeLeftAppPreference = prefs[KEY_SWIPE_LEFT_APP_PREFERENCE] ?: "",
                swipeRightAppPreference = prefs[KEY_SWIPE_RIGHT_APP_PREFERENCE] ?: "",
                keyboardOpenDelay = prefs[KEY_KEYBOARD_OPEN_DELAY]
                    ?: Constants.DEFAULT_KEYBOARD_OPEN_DELAY,
                enableFastScroller = prefs[KEY_ENABLE_FAST_SCROLLER] ?: false,
                fastScrollerAlignment = getFastScrollerAlignmentFromPref(
                    prefs[KEY_FAST_SCROLLER_ALIGNMENT]
                ),
                compactAppTouchArea = prefs[KEY_COMPACT_APP_TOUCH_AREA] ?: false,
                keyboardDoneOpensFirstApp =
                    prefs[KEY_KEYBOARD_DONE_OPENS_FIRST_APP] ?: false
            )
        }
    }

    private fun getSearchModeFromPref(mode: String?): SearchMode {
        return SearchMode.entries.find { it.name == mode } ?: SearchMode.Contains
    }

    private fun getThemeModeFromPref(mode: String?): ThemeMode {
        // Preserve the old Black mode, which predates the separate Black Theme toggle.
        return when (mode) {
            "Black" -> ThemeMode.Dark
            else -> ThemeMode.entries.find { it.name == mode } ?: ThemeMode.System
        }
    }

    private fun getBlackThemeFromPref(blackTheme: Boolean?, themeMode: String?): Boolean {
        return themeMode == "Black" || blackTheme ?: false
    }

    private fun getScreenOrientationFromPref(orientation: String?): ScreenOrientation {
        return ScreenOrientation.entries.find { entry -> entry.label == orientation }
            ?: ScreenOrientation.Portrait
    }

    private fun getHomeAppsAlignmentHorizontalFromPref(alignment: String?): HomeAppsAlignmentHorizontal {
        if (!alignment.isNullOrBlank() && HomeAppsAlignmentHorizontal.entries.any { entry -> entry.name == alignment }) {
            return HomeAppsAlignmentHorizontal.valueOf(alignment)
        }
        return HomeAppsAlignmentHorizontal.Start
    }

    private fun getDrawerAppsAlignmentHorizontalFromPref(alignment: String?): HomeAppsAlignmentHorizontal {
        if (!alignment.isNullOrBlank() && HomeAppsAlignmentHorizontal.entries.any { entry -> entry.name == alignment }) {
            return HomeAppsAlignmentHorizontal.valueOf(alignment)
        }
        return HomeAppsAlignmentHorizontal.Start
    }

    private fun getAppIconAlignmentFromPref(alignment: String?): AppIconAlignment {
        return AppIconAlignment.entries.find { it.name == alignment } ?: AppIconAlignment.Left
    }

    private fun getFastScrollerAlignmentFromPref(alignment: String?): FastScrollerAlignment {
        return FastScrollerAlignment.entries.find { it.name == alignment }
            ?: FastScrollerAlignment.Right
    }

    private fun getDrawerAppsAlignmentVerticalFromPref(alignment: String?): HomeAppsAlignmentVertical {
        return HomeAppsAlignmentVertical.entries.find { it.name == alignment }
            ?: HomeAppsAlignmentVertical.Top
    }

    private fun getHomeAppsAlignmentVerticalFromPref(alignment: String?): HomeAppsAlignmentVertical {
        if (!alignment.isNullOrBlank() && HomeAppsAlignmentVertical.entries.any { entry -> entry.name == alignment }) {
            return HomeAppsAlignmentVertical.valueOf(alignment)
        }
        return HomeAppsAlignmentVertical.Center
    }

    private fun getHomeClockAlignmentFromPref(alignment: String?): HomeClockAlignment {
        if (!alignment.isNullOrBlank() && HomeClockAlignment.entries.any { entry -> entry.name == alignment }) {
            return HomeClockAlignment.valueOf(alignment)
        }
        return HomeClockAlignment.Start
    }

    private fun getHomeClockModeFromPref(mode: String?): HomeClockMode {
        if (!mode.isNullOrBlank() && HomeClockMode.entries.any { entry -> entry.name == mode }) {
            return HomeClockMode.valueOf(mode)
        }
        return HomeClockMode.Full
    }

    private fun getMinimoSettingsPositionFromPref(position: String?): MinimoSettingsPosition {
        if (!position.isNullOrBlank() && MinimoSettingsPosition.entries.any { entry -> entry.name == position }) {
            return MinimoSettingsPosition.valueOf(position)
        }
        return MinimoSettingsPosition.Auto
    }
}
