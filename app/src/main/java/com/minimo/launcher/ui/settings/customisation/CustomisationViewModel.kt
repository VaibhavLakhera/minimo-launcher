package com.minimo.launcher.ui.settings.customisation

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.minimo.launcher.R
import com.minimo.launcher.data.AppInfoDao
import com.minimo.launcher.data.CustomFont
import com.minimo.launcher.data.CustomFonts
import com.minimo.launcher.data.FontImportException
import com.minimo.launcher.data.HomePreferences
import com.minimo.launcher.data.Pref
import com.minimo.launcher.data.PreferenceHelper
import com.minimo.launcher.data.Prefs
import com.minimo.launcher.ui.entities.toAppPreferenceTarget
import com.minimo.launcher.ui.theme.AvailableFonts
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
import com.minimo.launcher.utils.IconPackRepository
import com.minimo.launcher.utils.MinimoSettingsPosition
import com.minimo.launcher.utils.ScreenOrientation
import com.minimo.launcher.utils.SearchMode
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject

@HiltViewModel
class CustomisationViewModel @Inject constructor(
    private val preferenceHelper: PreferenceHelper,
    private val appInfoDao: AppInfoDao,
    private val iconPackRepository: IconPackRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {
    private val _state = MutableStateFlow(
        iconPackRepository.lastInstalledPacks.let { packs ->
            CustomisationState(iconPacks = packs.orEmpty(), loadingIconPacks = packs == null)
        }
    )
    val state: StateFlow<CustomisationState> = _state

    private var iconPacksJob: Job? = null
    private var resolvedTargets: Set<String>? = null
    private var resolvedAppNames: Map<String, String> = emptyMap()

    init {
        viewModelScope.launch {
            val fonts = withContext(Dispatchers.IO) { CustomFonts.list(context) }
            _state.update { it.copy(customFonts = fonts) }
            preferenceHelper.getCustomisationPreferencesFlow().collect { prefs ->
                val main = prefs.main
                val home = prefs.home
                val appNames = resolveAppNames(home)

                // A target is shown only while its app still exists.
                fun target(value: String) = if (value in appNames) value else ""
                _state.update { state ->
                    state.copy(
                        initialLoaded = true,
                        themeMode = main.themeMode,
                        fontPreference = main.fontPreference,
                        iconPack = home.iconPack,
                        screenOrientation = main.screenOrientation,
                        homeAppsAlignmentHorizontal = home.homeAppsAlignmentHorizontal,
                        drawerAppsAlignmentHorizontal = home.drawerAppsAlignmentHorizontal,
                        homeAppsAlignmentVertical = home.homeAppsAlignmentVertical,
                        drawerAppsAlignmentVertical = home.drawerAppsAlignmentVertical,
                        homeClockAlignment = home.homeClockAlignment,
                        showHomeClock = home.showHomeClock,
                        showQuickButtons = home.showQuickButtons,
                        homeTimeTextSize = home.homeTimeTextSize,
                        homeDateTextSize = home.homeDateTextSize,
                        homeTimeFont = home.homeTimeFont,
                        homeDateFormat = home.homeDateFormat,
                        showStatusBar = main.showStatusBar,
                        showNavigationBar = main.showNavigationBar,
                        homeTextSize = home.homeTextSize.toFloat(),
                        drawerTextSize = home.drawerTextSize.toFloat(),
                        autoOpenKeyboardAllApps = home.autoOpenKeyboardAllApps,
                        dynamicTheme = main.dynamicTheme,
                        homeClockMode = home.homeClockMode,
                        doubleTapToLock = home.doubleTapToLock,
                        timeFormat = home.timeFormat,
                        showBatteryLevel = home.showBatteryLevel,
                        showHiddenAppsInSearch = home.showHiddenAppsInSearch,
                        drawerSearchBarAtBottom = home.drawerSearchBarAtBottom,
                        showAppIconInHome = home.showAppIconInHome,
                        showAppIconInDrawer = home.showAppIconInDrawer,
                        homeAppIconAlignment = home.homeAppIconAlignment,
                        drawerAppIconAlignment = home.drawerAppIconAlignment,
                        homeAppIconSizePercent = home.homeAppIconSizePercent.toFloat(),
                        drawerAppIconSizePercent = home.drawerAppIconSizePercent.toFloat(),
                        blackTheme = main.blackTheme,
                        setWallpaperToThemeColor = main.setWallpaperToThemeColor,
                        enableWallpaper = main.enableWallpaper,
                        enableWallpaperOnDrawer = main.enableWallpaperOnDrawer,
                        lightTextOnWallpaper = main.lightTextOnWallpaper,
                        dimWallpaper = main.dimWallpaper,
                        dimWallpaperPercentage = main.dimWallpaperPercentage.toFloat(),
                        autoOpenApp = home.autoOpenApp,
                        notificationDot = prefs.notificationDot,
                        weatherHasLocation = prefs.weatherHasLocation,
                        homeAppVerticalPadding = home.homeAppVerticalPadding.toFloat(),
                        drawerAppVerticalPadding = home.drawerAppVerticalPadding.toFloat(),
                        ignoreSpecialCharacters = home.ignoreSpecialCharacters,
                        searchMode = home.searchMode,
                        searchBarBackground = home.searchBarBackground,
                        searchBarBorderPercent = home.searchBarBorderPercent.toFloat(),
                        hideAppDrawerSearch = home.hideAppDrawerSearch,
                        hideSettingsIcon = home.hideSettingsIcon,
                        minimoSettingsPosition = home.minimoSettingsPosition,
                        showScreenTimeWidget = home.showScreenTimeWidget,
                        showWeatherWidget = home.showWeatherWidget,
                        clockAppPreference = target(home.clockAppPreference),
                        clockAppName = appNames[home.clockAppPreference].orEmpty(),
                        batteryAppPreference = target(home.batteryAppPreference),
                        batteryAppName = appNames[home.batteryAppPreference].orEmpty(),
                        calendarAppPreference = target(home.calendarAppPreference),
                        calendarAppName = appNames[home.calendarAppPreference].orEmpty(),
                        screenTimeAppPreference = target(home.screenTimeAppPreference),
                        screenTimeAppName = appNames[home.screenTimeAppPreference].orEmpty(),
                        screenTimeOpensDetails =
                            home.screenTimeAppPreference == Constants.SCREEN_TIME_DETAILS_TARGET,
                        swipeLeftAppPreference = target(home.swipeLeftAppPreference),
                        swipeLeftAppName = appNames[home.swipeLeftAppPreference].orEmpty(),
                        swipeRightAppPreference = target(home.swipeRightAppPreference),
                        swipeRightAppName = appNames[home.swipeRightAppPreference].orEmpty(),
                        keyboardOpenDelay = home.keyboardOpenDelay,
                        enableFastScroller = home.enableFastScroller,
                        fastScrollerAlignment = home.fastScrollerAlignment,
                        compactAppTouchArea = home.compactAppTouchArea,
                        keyboardDoneOpensFirstApp = home.keyboardDoneOpensFirstApp
                    )
                }
            }
        }
    }

    /**
     * Names of the apps the app-target settings point at, keyed by target, for targets whose app
     * still exists. Looked up only when a target changes, not on every settings write. Targets
     * whose app is gone are cleared in one write.
     */
    private suspend fun resolveAppNames(home: HomePreferences): Map<String, String> {
        val targets = listOf(
            home.clockAppPreference,
            home.batteryAppPreference,
            home.calendarAppPreference,
            home.screenTimeAppPreference,
            home.swipeLeftAppPreference,
            home.swipeRightAppPreference
        ).filterTo(mutableSetOf()) {
            it.isNotBlank() && it != Constants.SCREEN_TIME_DETAILS_TARGET
        }
        if (targets != resolvedTargets) {
            val names = targets.associateWith { getAppNameFromPref(it) }
            resolvedTargets = targets
            resolvedAppNames = names.filterValues { it.isNotEmpty() }
            preferenceHelper.clearAppTargets(targets - resolvedAppNames.keys)
        }
        return resolvedAppNames
    }

    private fun <T> save(pref: Pref<T, *>, value: T) {
        viewModelScope.launch { preferenceHelper.set(pref, value) }
    }

    private suspend fun getAppNameFromPref(pref: String): String {
        if (pref.isBlank()) return ""
        val target = pref.toAppPreferenceTarget() ?: return ""
        val entity = appInfoDao.getApp(
            target.itemType,
            target.targetId,
            target.packageName,
            target.userHandle
        )
        if (entity != null) {
            return entity.alternateAppName.ifEmpty { entity.appName }
        }
        return ""
    }

    fun onThemeModeChanged(mode: ThemeMode) = save(Prefs.themeMode, mode)
    fun onFontPreferenceChanged(font: String) = save(Prefs.fontPreference, font)

    fun refreshIconPacks() {
        // A refresh that is still running lists the same packs, and two could finish out of order.
        if (iconPacksJob?.isActive == true) return
        iconPacksJob = viewModelScope.launch {
            try {
                val packs = iconPackRepository.installedPacks()
                // Checked inside the preference edit, so it works before the saved pack has loaded.
                val installed = packs.mapTo(HashSet()) { it.packageName }
                preferenceHelper.clearIconPackIfUnavailable(installed)
                _state.update { it.copy(iconPacks = packs) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Timber.w(error, "Unable to list icon packs")
            } finally {
                _state.update { it.copy(loadingIconPacks = false) }
            }
        }
    }

    fun onIconPackChanged(packageName: String) = save(Prefs.iconPack, packageName)
    fun onScreenOrientationChanged(orientation: ScreenOrientation) =
        save(Prefs.screenOrientation, orientation)

    fun onHomeAppsAlignmentHorizontalChanged(alignment: HomeAppsAlignmentHorizontal) =
        save(Prefs.homeAppsAlignmentHorizontal, alignment)

    fun onDrawerAppsAlignmentHorizontalChanged(alignment: HomeAppsAlignmentHorizontal) =
        save(Prefs.drawerAppsAlignmentHorizontal, alignment)

    fun onHomeAppsAlignmentVerticalChanged(alignment: HomeAppsAlignmentVertical) =
        save(Prefs.homeAppsAlignmentVertical, alignment)

    fun onDrawerAppsAlignmentVerticalChanged(alignment: HomeAppsAlignmentVertical) =
        save(Prefs.drawerAppsAlignmentVertical, alignment)

    fun onHomeClockAlignmentChanged(alignment: HomeClockAlignment) =
        save(Prefs.homeClockAlignment, alignment)

    fun onHomeClockModeChanged(mode: HomeClockMode) = save(Prefs.homeClockMode, mode)
    fun onHomeTimeTextSizeChanged(size: Int?) = save(Prefs.homeTimeTextSize, size)
    fun onHomeDateTextSizeChanged(size: Int?) = save(Prefs.homeDateTextSize, size)

    fun importFont(uri: Uri, forTime: Boolean) {
        if (_state.value.importingFont) return
        _state.update { it.copy(importingFont = true, fontError = null) }
        viewModelScope.launch {
            try {
                // Keep imported names distinct from the other entries in the font list.
                val reservedNames = AvailableFonts + listOf(
                    context.getString(R.string.system),
                    context.getString(R.string.use_app_font)
                )
                val font = withContext(Dispatchers.IO) {
                    CustomFonts.importFont(context, uri, reservedNames)
                }
                val fonts = withContext(Dispatchers.IO) { CustomFonts.list(context) }
                _state.update { it.copy(customFonts = fonts) }
                // Awaited here, so a failed write shows the import error.
                if (forTime) preferenceHelper.set(Prefs.homeTimeFont, font.value)
                else preferenceHelper.set(Prefs.fontPreference, font.value)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        fontError = (error as? FontImportException)?.messageRes
                            ?: R.string.font_import_failed
                    )
                }
            } finally {
                _state.update { it.copy(importingFont = false) }
            }
        }
    }

    fun deleteFont(font: CustomFont) {
        if (_state.value.importingFont) return
        viewModelScope.launch {
            try {
                // Switch settings away from the font before its file disappears.
                preferenceHelper.clearFontPreferences(font.value)
                val fonts = withContext(Dispatchers.IO) {
                    CustomFonts.delete(context, font.value)
                    CustomFonts.list(context)
                }
                _state.update { it.copy(customFonts = fonts) }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _state.update { it.copy(fontError = R.string.font_delete_failed) }
            }
        }
    }

    fun clearFontError() {
        _state.update { it.copy(fontError = null) }
    }

    fun onHomeTimeFontChanged(font: String?) = save(Prefs.homeTimeFont, font)
    fun onHomeTimeFormatChanged(format: HomeTimeFormat) = save(Prefs.timeFormat, format)
    fun onHomeDateFormatChanged(format: HomeDateFormat) = save(Prefs.homeDateFormat, format)
    fun onToggleQuickButtons() = save(Prefs.showQuickButtons, !_state.value.showQuickButtons)
    fun onToggleShowHomeClock() = save(Prefs.showHomeClock, !_state.value.showHomeClock)
    fun onToggleShowBatteryLevel() = save(Prefs.showBatteryLevel, !_state.value.showBatteryLevel)
    fun onToggleShowStatusBar() = save(Prefs.showStatusBar, !_state.value.showStatusBar)
    fun onToggleShowNavigationBar() = save(Prefs.showNavigationBar, !_state.value.showNavigationBar)
    fun onHomeTextSizeChanged(size: Int) = save(Prefs.homeTextSize, size)
    fun onDrawerTextSizeChanged(size: Int) = save(Prefs.drawerTextSize, size)
    fun onToggleAutoOpenKeyboardAllApps() =
        save(Prefs.autoOpenKeyboardAllApps, !_state.value.autoOpenKeyboardAllApps)

    fun onToggleDynamicTheme() = save(Prefs.dynamicTheme, !_state.value.dynamicTheme)
    fun onToggleBlackTheme() = save(Prefs.blackTheme, !_state.value.blackTheme)
    fun onToggleSetWallpaperToThemeColor() =
        save(Prefs.setWallpaperToThemeColor, !_state.value.setWallpaperToThemeColor)

    fun onToggleEnableWallpaper() = save(Prefs.enableWallpaper, !_state.value.enableWallpaper)
    fun onToggleEnableWallpaperOnDrawer() =
        save(Prefs.enableWallpaperOnDrawer, !_state.value.enableWallpaperOnDrawer)

    fun onToggleLightTextOnWallpaper() =
        save(Prefs.lightTextOnWallpaper, !_state.value.lightTextOnWallpaper)

    fun onToggleDimWallpaper() = save(Prefs.dimWallpaper, !_state.value.dimWallpaper)
    fun onDimWallpaperPercentageChanged(percentage: Int) =
        save(Prefs.dimWallpaperPercentage, percentage)

    fun onDoubleTapToLockChanged(enabled: Boolean) = save(Prefs.doubleTapToLock, enabled)
    fun onToggleShowHiddenAppsInSearch() =
        save(Prefs.showHiddenAppsInSearch, !_state.value.showHiddenAppsInSearch)

    fun onToggleDrawerSearchBarAtBottom() =
        save(Prefs.drawerSearchBarAtBottom, !_state.value.drawerSearchBarAtBottom)

    fun onToggleShowAppIconInHome() = save(Prefs.showAppIconInHome, !_state.value.showAppIconInHome)
    fun onToggleShowAppIconInDrawer() =
        save(Prefs.showAppIconInDrawer, !_state.value.showAppIconInDrawer)

    fun onHomeAppIconAlignmentChanged(alignment: AppIconAlignment) =
        save(Prefs.homeAppIconAlignment, alignment)

    fun onDrawerAppIconAlignmentChanged(alignment: AppIconAlignment) =
        save(Prefs.drawerAppIconAlignment, alignment)

    fun onSearchModeChanged(mode: SearchMode) = save(Prefs.searchMode, mode)
    fun onToggleSearchBarBackground() =
        save(Prefs.searchBarBackground, !_state.value.searchBarBackground)

    fun onSearchBarBorderPercentChanged(percent: Int) = save(Prefs.searchBarBorderPercent, percent)
    fun onHomeAppIconSizePercentChanged(percent: Int) = save(Prefs.homeAppIconSizePercent, percent)
    fun onDrawerAppIconSizePercentChanged(percent: Int) =
        save(Prefs.drawerAppIconSizePercent, percent)

    fun onToggleAutoOpenApp() = save(Prefs.autoOpenApp, !_state.value.autoOpenApp)
    fun onToggleNotificationDot() = save(Prefs.notificationDot, !_state.value.notificationDot)
    fun onNotificationPermissionNotGrantedOnStarted() = save(Prefs.notificationDot, false)
    fun onHomeVerticalPaddingChanged(padding: Int) = save(Prefs.homeAppVerticalPadding, padding)
    fun onDrawerVerticalPaddingChanged(padding: Int) = save(Prefs.drawerAppVerticalPadding, padding)
    fun onUpdateIgnoreSpecialCharacters(characters: String) =
        save(Prefs.ignoreSpecialCharacters, characters)

    fun onToggleHideAppDrawerSearch() =
        save(Prefs.hideAppDrawerSearch, !_state.value.hideAppDrawerSearch)

    fun onToggleHideSettingsIcon() = save(Prefs.hideSettingsIcon, !_state.value.hideSettingsIcon)
    fun onToggleShowScreenTimeWidget() =
        save(Prefs.showScreenTimeWidget, !_state.value.showScreenTimeWidget)

    fun onAppUsagePermissionNotGrantedOnStarted() = save(Prefs.showScreenTimeWidget, false)

    fun onToggleShowWeatherWidget() {
        val enable = !_state.value.showWeatherWidget
        viewModelScope.launch { preferenceHelper.setWeatherEnabled(enable) }
    }

    fun onClockAppChanged(appData: String) = save(Prefs.clockApp, appData)
    fun onBatteryAppChanged(appData: String) = save(Prefs.batteryApp, appData)
    fun onCalendarAppChanged(appData: String) = save(Prefs.calendarApp, appData)
    fun onScreenTimeAppChanged(appData: String) = save(Prefs.screenTimeApp, appData)
    fun onScreenTimeDetailsSelected() =
        save(Prefs.screenTimeApp, Constants.SCREEN_TIME_DETAILS_TARGET)
    fun onSwipeLeftAppChanged(appData: String) = save(Prefs.swipeLeftApp, appData)
    fun onSwipeRightAppChanged(appData: String) = save(Prefs.swipeRightApp, appData)
    fun onMinimoSettingsPositionChanged(position: MinimoSettingsPosition) =
        save(Prefs.minimoSettingsPosition, position)

    fun onKeyboardOpenDelayChanged(delay: Long) = save(Prefs.keyboardOpenDelay, delay)
    fun onToggleFastScroller() = save(Prefs.enableFastScroller, !_state.value.enableFastScroller)
    fun onFastScrollerAlignmentChanged(alignment: FastScrollerAlignment) =
        save(Prefs.fastScrollerAlignment, alignment)

    fun onToggleCompactAppTouchArea() =
        save(Prefs.compactAppTouchArea, !_state.value.compactAppTouchArea)

    fun onToggleKeyboardDoneOpensFirstApp() =
        save(Prefs.keyboardDoneOpensFirstApp, !_state.value.keyboardDoneOpensFirstApp)
}
