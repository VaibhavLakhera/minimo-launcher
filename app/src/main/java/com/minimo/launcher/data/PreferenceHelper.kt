package com.minimo.launcher.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.minimo.launcher.BuildConfig
import com.minimo.launcher.data.weather.WeatherSettings
import com.minimo.launcher.data.weather.WeatherUnit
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
import kotlin.enums.enumEntries

/** Reads and writes the settings declared in [Prefs]. */
@Singleton
class PreferenceHelper @Inject constructor(
    private val preferences: DataStore<Preferences>
) {
    suspend fun <T> set(pref: Pref<T, *>, value: T) {
        preferences.edit { pref.write(it, value) }
    }

    /** Emits the current value, then each change. */
    fun <T> observe(pref: Pref<T, *>): Flow<T> = observe(pref::read)

    fun getMainPreferencesFlow(): Flow<MainPreferences> = observe { it.toMain() }

    fun getHomePreferencesFlow(): Flow<HomePreferences> = observe { it.toHome() }

    fun getSearchPreferencesFlow(): Flow<SearchPreferences> = observe { it.toSearch() }

    fun getWeatherSettingsFlow(): Flow<WeatherSettings> = observe { it.toWeatherSettings() }

    /**
     * Turns the weather on or off. The first time it is turned on without a chosen unit, the unit
     * of the device's region is saved, and from then on only the user changes it.
     */
    suspend fun setWeatherEnabled(enabled: Boolean) {
        preferences.edit {
            Prefs.showWeatherWidget.write(it, enabled)
            if (enabled && it[Prefs.weatherUnit] == null) {
                Prefs.weatherUnit.write(it, WeatherUnit.forCurrentLocale())
            }
        }
    }

    /**
     * Saves both coordinates in one write, so observers never see half of a location. Coordinates
     * the user typed also turn off [Prefs.weatherUseDeviceLocation], which would replace them.
     */
    suspend fun setWeatherLocation(
        latitude: String?,
        longitude: String?,
        stopUsingDeviceLocation: Boolean = false
    ) {
        preferences.edit {
            Prefs.weatherLatitude.write(it, latitude)
            Prefs.weatherLongitude.write(it, longitude)
            if (stopUsingDeviceLocation) Prefs.weatherUseDeviceLocation.write(it, false)
        }
    }

    fun getCustomisationPreferencesFlow(): Flow<CustomisationPreferences> = observe {
        CustomisationPreferences(
            main = it.toMain(),
            home = it.toHome(),
            notificationDot = it[Prefs.notificationDot],
            weatherHasLocation = it.toWeatherSettings().hasLocation
        )
    }

    // Every flow skips emissions that leave its value unchanged, so writing one setting does not
    // wake screens that do not show it.
    private fun <T> observe(read: (Preferences) -> T): Flow<T> =
        preferences.data.map(read).distinctUntilChanged()

    suspend fun completeIntro(showQuickButtons: Boolean) {
        preferences.edit {
            Prefs.showQuickButtons.write(it, showQuickButtons)
            Prefs.introCompleted.write(it, true)
            val handledBuild = it[Prefs.whatsNewHandledBuild] ?: 0
            Prefs.whatsNewHandledBuild.write(it, maxOf(handledBuild, BuildConfig.VERSION_CODE))
        }
    }

    /** Atomically claims this build before showing it, including migration for existing users. */
    suspend fun claimWhatsNew(buildNumber: Int, description: String): Boolean {
        var shouldShow = false
        preferences.edit {
            val handledBuild = it[Prefs.whatsNewHandledBuild]
            if (handledBuild == null || buildNumber > handledBuild) {
                shouldShow = it[Prefs.introCompleted] && description.isNotBlank()
                Prefs.whatsNewHandledBuild.write(it, buildNumber)
            }
        }
        return shouldShow
    }

    suspend fun remapAppPreferences(
        replacements: Map<AppPreferenceTarget, AppPreferenceTarget>
    ) {
        if (replacements.isEmpty()) return

        preferences.edit { prefs ->
            Prefs.appTargets.forEach { pref ->
                val currentTarget = prefs[pref].toAppPreferenceTarget() ?: return@forEach
                val replacement = replacements[currentTarget] ?: return@forEach
                pref.write(prefs, replacement.preferenceValue)
            }
        }
    }

    /**
     * Clears every app target that still holds one of [staleValues], in one write. A target the
     * user changed since [staleValues] was read is left alone.
     */
    suspend fun clearAppTargets(staleValues: Set<String>) {
        if (staleValues.isEmpty()) return

        preferences.edit { prefs ->
            Prefs.appTargets.forEach { pref ->
                if (prefs[pref] in staleValues) pref.write(prefs, "")
            }
        }
    }

    /** Switches back to the default icons when the selected pack is no longer installed. */
    suspend fun clearIconPackIfUnavailable(installedPacks: Set<String>) {
        preferences.edit { prefs ->
            val selected = prefs[Prefs.iconPack]
            if (selected.isNotEmpty() && selected !in installedPacks) {
                prefs.remove(Prefs.iconPack.key)
            }
        }
    }

    // Switches every setting that uses [font] back to its default.
    suspend fun clearFontPreferences(font: String) {
        preferences.edit {
            if (it[Prefs.fontPreference] == font) Prefs.fontPreference.write(it, "")
            if (it[Prefs.homeTimeFont] == font) Prefs.homeTimeFont.write(it, null)
        }
    }

    private fun Preferences.toSearch() = SearchPreferences(
        searchMode = this[Prefs.searchMode],
        searchBarBackground = this[Prefs.searchBarBackground],
        searchBarBorderPercent = this[Prefs.searchBarBorderPercent]
    )

    private fun Preferences.toMain() = MainPreferences(
        themeMode = this[Prefs.themeMode],
        fontPreference = this[Prefs.fontPreference],
        screenOrientation = this[Prefs.screenOrientation],
        showStatusBar = this[Prefs.showStatusBar],
        showNavigationBar = this[Prefs.showNavigationBar],
        dynamicTheme = this[Prefs.dynamicTheme],
        blackTheme = this[Prefs.blackTheme],
        setWallpaperToThemeColor = this[Prefs.setWallpaperToThemeColor],
        enableWallpaper = this[Prefs.enableWallpaper],
        enableWallpaperOnDrawer = this[Prefs.enableWallpaperOnDrawer],
        dimWallpaper = this[Prefs.dimWallpaper],
        dimWallpaperPercentage = this[Prefs.dimWallpaperPercentage],
        lightTextOnWallpaper = this[Prefs.lightTextOnWallpaper]
    )

    private fun Preferences.toHome() = HomePreferences(
        homeAppsAlignmentHorizontal = this[Prefs.homeAppsAlignmentHorizontal],
        drawerAppsAlignmentHorizontal = this[Prefs.drawerAppsAlignmentHorizontal],
        homeAppsAlignmentVertical = this[Prefs.homeAppsAlignmentVertical],
        drawerAppsAlignmentVertical = this[Prefs.drawerAppsAlignmentVertical],
        homeClockAlignment = this[Prefs.homeClockAlignment],
        showHomeClock = this[Prefs.showHomeClock],
        showQuickButtons = this[Prefs.showQuickButtons],
        quickButtons = Prefs.quickButtons.map { this[it] },
        homeTimeTextSize = this[Prefs.homeTimeTextSize],
        homeDateTextSize = this[Prefs.homeDateTextSize],
        homeTimeFont = this[Prefs.homeTimeFont],
        homeDateFormat = this[Prefs.homeDateFormat],
        homeTextSize = this[Prefs.homeTextSize],
        drawerTextSize = this[Prefs.drawerTextSize],
        autoOpenKeyboardAllApps = this[Prefs.autoOpenKeyboardAllApps],
        homeClockMode = this[Prefs.homeClockMode],
        doubleTapToLock = this[Prefs.doubleTapToLock],
        timeFormat = this[Prefs.timeFormat],
        showBatteryLevel = this[Prefs.showBatteryLevel],
        showHiddenAppsInSearch = this[Prefs.showHiddenAppsInSearch],
        drawerSearchBarAtBottom = this[Prefs.drawerSearchBarAtBottom],
        showAppIconInHome = this[Prefs.showAppIconInHome],
        showAppIconInDrawer = this[Prefs.showAppIconInDrawer],
        homeAppIconAlignment = this[Prefs.homeAppIconAlignment],
        drawerAppIconAlignment = this[Prefs.drawerAppIconAlignment],
        homeAppIconSizePercent = this[Prefs.homeAppIconSizePercent],
        drawerAppIconSizePercent = this[Prefs.drawerAppIconSizePercent],
        iconPack = this[Prefs.iconPack],
        autoOpenApp = this[Prefs.autoOpenApp],
        homeAppVerticalPadding = this[Prefs.homeAppVerticalPadding],
        drawerAppVerticalPadding = this[Prefs.drawerAppVerticalPadding],
        ignoreSpecialCharacters = this[Prefs.ignoreSpecialCharacters],
        searchMode = this[Prefs.searchMode],
        searchBarBorderPercent = this[Prefs.searchBarBorderPercent],
        searchBarBackground = this[Prefs.searchBarBackground],
        hideAppDrawerSearch = this[Prefs.hideAppDrawerSearch],
        hideSettingsIcon = this[Prefs.hideSettingsIcon],
        minimoSettingsPosition = this[Prefs.minimoSettingsPosition],
        enableWallpaper = this[Prefs.enableWallpaper],
        enableWallpaperOnDrawer = this[Prefs.enableWallpaperOnDrawer],
        showScreenTimeWidget = this[Prefs.showScreenTimeWidget],
        showWeatherWidget = this[Prefs.showWeatherWidget],
        lightTextOnWallpaper = this[Prefs.lightTextOnWallpaper],
        clockAppPreference = this[Prefs.clockApp],
        batteryAppPreference = this[Prefs.batteryApp],
        calendarAppPreference = this[Prefs.calendarApp],
        screenTimeAppPreference = this[Prefs.screenTimeApp],
        swipeLeftAppPreference = this[Prefs.swipeLeftApp],
        swipeRightAppPreference = this[Prefs.swipeRightApp],
        keyboardOpenDelay = this[Prefs.keyboardOpenDelay],
        enableFastScroller = this[Prefs.enableFastScroller],
        fastScrollerAlignment = this[Prefs.fastScrollerAlignment],
        compactAppTouchArea = this[Prefs.compactAppTouchArea],
        keyboardDoneOpensFirstApp = this[Prefs.keyboardDoneOpensFirstApp]
    )
}

/**
 * One stored setting: its DataStore key, its default, and how its value is stored. A stored value
 * that cannot be decoded (for example an enum entry that no longer exists) reads as [default].
 * Writing a value that encodes to null removes the key.
 */
class Pref<T, S>(
    val key: Preferences.Key<S>,
    private val default: T,
    private val decode: (S) -> T?,
    private val encode: (T) -> S?
) {
    fun read(prefs: Preferences): T = prefs[key]?.let(decode) ?: default

    fun write(prefs: MutablePreferences, value: T) {
        val stored = encode(value)
        if (stored == null) prefs.remove(key) else prefs[key] = stored
    }
}

operator fun <T> Preferences.get(pref: Pref<T, *>): T = pref.read(this)

private fun <T> sameAsStored(key: Preferences.Key<T>, default: T): Pref<T, T> =
    Pref(key, default, { it }, { it })

private fun boolPref(name: String, default: Boolean) =
    sameAsStored(booleanPreferencesKey(name), default)

private fun intPref(name: String, default: Int) = sameAsStored(intPreferencesKey(name), default)
private fun longPref(name: String, default: Long) = sameAsStored(longPreferencesKey(name), default)
private fun stringPref(name: String, default: String = "") =
    sameAsStored(stringPreferencesKey(name), default)

/** Unset by default; writing null removes the key. */
private fun optionalIntPref(name: String): Pref<Int?, Int> =
    Pref(intPreferencesKey(name), null, { it }, { it })

private fun Preferences.toWeatherSettings() = WeatherSettings(
    enabled = this[Prefs.showWeatherWidget],
    latitude = this[Prefs.weatherLatitude]?.toDoubleOrNull(),
    longitude = this[Prefs.weatherLongitude]?.toDoubleOrNull(),
    useDeviceLocation = this[Prefs.weatherUseDeviceLocation],
    // Saved when the weather is first turned on; the region's unit only stands in until then.
    unit = this[Prefs.weatherUnit] ?: WeatherUnit.forCurrentLocale(),
    // Only the offered intervals are valid; anything else falls back to the default.
    refreshIntervalMinutes = this[Prefs.weatherRefreshIntervalMinutes]
        .takeIf { it in WeatherSettings.REFRESH_INTERVAL_OPTIONS_MINUTES }
        ?: WeatherSettings.DEFAULT_REFRESH_INTERVAL_MINUTES
)

private fun optionalStringPref(name: String): Pref<String?, String> =
    Pref(stringPreferencesKey(name), null, { it }, { it })

/** Unset (null) by default; writing null removes the key. */
private inline fun <reified E : Enum<E>> optionalEnumPref(name: String): Pref<E?, String> = Pref(
    key = stringPreferencesKey(name),
    default = null,
    decode = { stored -> enumEntries<E>().firstOrNull { it.name == stored } },
    encode = { it?.name }
)

/** Stored as [storedAs], the entry name unless the enum persists something else. */
private inline fun <reified E : Enum<E>> enumPref(
    name: String,
    default: E,
    crossinline storedAs: (E) -> String = { it.name }
): Pref<E, String> = Pref(
    key = stringPreferencesKey(name),
    default = default,
    decode = { stored -> enumEntries<E>().firstOrNull { storedAs(it) == stored } },
    encode = { storedAs(it) }
)

/**
 * Every setting the app stores. Key names are what existing installs have on disk: never rename
 * one, and never change a setting's stored type or encoding without a DataMigration.
 */
object Prefs {
    val introCompleted = boolPref("KEY_INTRO_COMPLETED", false)
    val whatsNewHandledBuild = optionalIntPref("KEY_WHATS_NEW_HANDLED_BUILD")

    // Main
    val themeMode = enumPref("KEY_THEME_MODE", ThemeMode.System)
    val fontPreference = stringPref("KEY_FONT_PREFERENCE")
    val screenOrientation =
        enumPref("KEY_SCREEN_ORIENTATION", ScreenOrientation.Portrait, storedAs = { it.label })
    val showStatusBar = boolPref("KEY_SHOW_STATUS_BAR", true)
    val showNavigationBar = boolPref("KEY_SHOW_NAVIGATION_BAR", true)
    val dynamicTheme = boolPref("KEY_DYNAMIC_THEME", false)
    val blackTheme = boolPref("KEY_BLACK_THEME", false)
    val setWallpaperToThemeColor = boolPref("KEY_SET_WALLPAPER_TO_THEME_COLOR", false)
    val enableWallpaper = boolPref("KEY_ENABLE_WALLPAPER", false)
    val enableWallpaperOnDrawer = boolPref("KEY_ENABLE_WALLPAPER_ON_DRAWER", false)
    val dimWallpaper = boolPref("KEY_DIM_WALLPAPER", false)
    val dimWallpaperPercentage =
        intPref("KEY_DIM_WALLPAPER_PERCENTAGE", Constants.DEFAULT_DIM_WALLPAPER_PERCENTAGE)
    val lightTextOnWallpaper = boolPref("KEY_LIGHT_TEXT_ON_WALLPAPER", true)

    // Home and drawer layout. The home keys predate the drawer's own settings, so two of them
    // keep names without "HOME".
    val homeAppsAlignmentHorizontal =
        enumPref("KEY_HOME_APPS_ALIGN", HomeAppsAlignmentHorizontal.Start)
    val drawerAppsAlignmentHorizontal =
        enumPref("KEY_DRAWER_APPS_ALIGN_HORIZONTAL", HomeAppsAlignmentHorizontal.Start)
    val homeAppsAlignmentVertical =
        enumPref("KEY_HOME_APPS_ALIGN_VERTICAL", HomeAppsAlignmentVertical.Center)
    val drawerAppsAlignmentVertical =
        enumPref("KEY_DRAWER_APPS_ALIGN_VERTICAL", HomeAppsAlignmentVertical.Top)
    val homeTextSize = intPref("KEY_HOME_TEXT_SIZE", Constants.DEFAULT_HOME_TEXT_SIZE)
    val drawerTextSize = intPref("KEY_DRAWER_TEXT_SIZE", Constants.DEFAULT_HOME_TEXT_SIZE)
    val homeAppVerticalPadding =
        intPref("KEY_HOME_APP_VERTICAL_PADDING", Constants.DEFAULT_HOME_VERTICAL_PADDING)
    val drawerAppVerticalPadding =
        intPref("KEY_DRAWER_APP_VERTICAL_PADDING", Constants.DEFAULT_HOME_VERTICAL_PADDING)
    val showAppIconInHome = boolPref("KEY_SHOW_APP_ICON_IN_HOME", false)
    val showAppIconInDrawer = boolPref("KEY_SHOW_APP_ICON_IN_DRAWER", false)
    val homeAppIconAlignment = enumPref("KEY_HOME_APP_ICON_ALIGNMENT", AppIconAlignment.Left)
    val drawerAppIconAlignment = enumPref("KEY_DRAWER_APP_ICON_ALIGNMENT", AppIconAlignment.Left)
    val homeAppIconSizePercent =
        intPref("KEY_APP_ICON_SIZE_PERCENT", Constants.DEFAULT_APP_ICON_SIZE_PERCENT)
    val drawerAppIconSizePercent =
        intPref("KEY_DRAWER_APP_ICON_SIZE_PERCENT", Constants.DEFAULT_APP_ICON_SIZE_PERCENT)
    val iconPack = stringPref("KEY_ICON_PACK")
    val compactAppTouchArea = boolPref("KEY_COMPACT_APP_TOUCH_AREA", false)
    val notificationDot = boolPref("KEY_NOTIFICATION_DOT", false)
    val minimoSettingsPosition =
        enumPref("KEY_MINIMO_SETTINGS_POSITION", MinimoSettingsPosition.Auto)
    val hideSettingsIcon = boolPref("KEY_HIDE_SETTINGS_ICON", false)

    // Clock and widgets
    val showHomeClock = boolPref("KEY_SHOW_HOME_CLOCK", false)
    val showQuickButtons = boolPref("KEY_SHOW_QUICK_BUTTONS", false)
    val quickButtons = List(3) { stringPref("KEY_QUICK_BUTTON_$it") }
    val homeClockAlignment = enumPref("KEY_HOME_CLOCK_ALIGNMENT", HomeClockAlignment.Start)
    val homeClockMode = enumPref("KEY_HOME_CLOCK_MODE", HomeClockMode.Full)
    val timeFormat = enumPref("KEY_TIME_FORMAT", HomeTimeFormat.TwelveHour)
    val homeDateFormat = enumPref("KEY_HOME_DATE_FORMAT", HomeDateFormat.Default)
    val homeTimeTextSize = optionalIntPref("KEY_HOME_TIME_TEXT_SIZE")
    val homeDateTextSize = optionalIntPref("KEY_HOME_DATE_TEXT_SIZE")
    val homeTimeFont = optionalStringPref("KEY_HOME_TIME_FONT")
    val showBatteryLevel = boolPref("KEY_SHOW_BATTERY_LEVEL", false)
    val showScreenTimeWidget = boolPref("KEY_SHOW_SCREEN_TIME_WIDGET", false)

    // Weather. Coordinates are decimal strings, so "not set" stays distinct from 0.0.
    val showWeatherWidget = boolPref("KEY_SHOW_WEATHER_WIDGET", false)
    val weatherLatitude = optionalStringPref("KEY_WEATHER_LATITUDE")
    val weatherLongitude = optionalStringPref("KEY_WEATHER_LONGITUDE")
    val weatherUseDeviceLocation = boolPref("KEY_WEATHER_USE_DEVICE_LOCATION", false)

    /** Whether location permission was ever requested, to tell a dismissed prompt from a denial. */
    val locationPermissionRequested = boolPref("KEY_LOCATION_PERMISSION_REQUESTED", false)

    /** Unset until the weather is first turned on, which saves the unit of the device's region. */
    val weatherUnit = optionalEnumPref<WeatherUnit>("KEY_WEATHER_UNIT")
    val weatherRefreshIntervalMinutes = intPref(
        "KEY_WEATHER_REFRESH_INTERVAL_MINUTES",
        WeatherSettings.DEFAULT_REFRESH_INTERVAL_MINUTES
    )

    /**
     * The last weather fetched, as WeatherData JSON. A cache, not a setting: it is not part of
     * any screen's preferences, and a settings export or backup must leave it out.
     */
    val weatherCache = optionalStringPref("KEY_WEATHER_CACHE")

    // Gestures and behaviour
    val doubleTapToLock = boolPref("KEY_DOUBLE_TAP_TO_LOCK", false)
    val autoOpenApp = boolPref("KEY_AUTO_OPEN_APP", false)
    val autoOpenKeyboardAllApps = boolPref("KEY_AUTO_OPEN_KEYBOARD_ALL_APPS", false)
    val keyboardOpenDelay =
        longPref("KEY_KEYBOARD_OPEN_DELAY", Constants.DEFAULT_KEYBOARD_OPEN_DELAY)
    val keyboardDoneOpensFirstApp = boolPref("KEY_KEYBOARD_DONE_OPENS_FIRST_APP", false)

    // Search and drawer
    val searchMode = enumPref("KEY_SEARCH_MODE", SearchMode.Contains)
    val searchBarBackground = boolPref("KEY_SEARCH_BAR_BACKGROUND", false)
    val searchBarBorderPercent =
        intPref("KEY_SEARCH_BAR_BORDER_PERCENT", Constants.DEFAULT_SEARCH_BAR_BORDER_PERCENT)
    val ignoreSpecialCharacters = stringPref("KEY_IGNORE_SPECIAL_CHARACTERS_IN_SEARCH")
    val showHiddenAppsInSearch = boolPref("KEY_SHOW_HIDDEN_APPS_IN_SEARCH", true)
    val hideAppDrawerSearch = boolPref("KEY_HIDE_APP_DRAWER_SEARCH", false)
    val drawerSearchBarAtBottom = boolPref("KEY_DRAWER_SEARCH_BAR_AT_BOTTOM", false)
    val enableFastScroller = boolPref("KEY_ENABLE_FAST_SCROLLER", false)
    val fastScrollerAlignment =
        enumPref("KEY_FAST_SCROLLER_ALIGNMENT", FastScrollerAlignment.Right)

    // Apps opened by tapping a widget or swiping; each holds an AppPreferenceTarget value.
    val clockApp = stringPref("KEY_CLOCK_APP_PREFERENCE")
    val batteryApp = stringPref("KEY_BATTERY_APP_PREFERENCE")
    val calendarApp = stringPref("KEY_CALENDAR_APP_PREFERENCE")
    val screenTimeApp = stringPref("KEY_SCREEN_TIME_APP_PREFERENCE")
    val swipeLeftApp = stringPref("KEY_SWIPE_LEFT_APP_PREFERENCE")
    val swipeRightApp = stringPref("KEY_SWIPE_RIGHT_APP_PREFERENCE")
    val appTargets =
        listOf(clockApp, batteryApp, calendarApp, screenTimeApp, swipeLeftApp, swipeRightApp)
}
