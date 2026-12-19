package com.minimo.launcher.ui.home

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.minimo.launcher.BuildConfig
import com.minimo.launcher.R
import com.minimo.launcher.data.AppInfoDao
import com.minimo.launcher.data.CustomFonts
import com.minimo.launcher.data.FolderError
import com.minimo.launcher.data.FolderOperationException
import com.minimo.launcher.data.FolderRepository
import com.minimo.launcher.data.FontUse
import com.minimo.launcher.data.PreferenceHelper
import com.minimo.launcher.data.Prefs
import com.minimo.launcher.data.entities.AppItemType
import com.minimo.launcher.data.entities.FolderEntity
import com.minimo.launcher.data.usecase.AddUpdateAppsUseCase
import com.minimo.launcher.data.usecase.UpdateAllAppsUseCase
import com.minimo.launcher.data.usecase.UpdateAllShortcutsUseCase
import com.minimo.launcher.data.weather.WeatherData
import com.minimo.launcher.data.weather.WeatherRepository
import com.minimo.launcher.data.weather.WeatherState
import com.minimo.launcher.ui.entities.AppInfo
import com.minimo.launcher.ui.entities.toAppPreferenceTarget
import com.minimo.launcher.utils.AppIconRepository
import com.minimo.launcher.utils.AppUtils
import com.minimo.launcher.utils.Constants
import com.minimo.launcher.utils.HomeAppsAlignmentHorizontal
import com.minimo.launcher.utils.HomeAppsAlignmentVertical
import com.minimo.launcher.utils.HomeClockAlignment
import com.minimo.launcher.utils.MinimoSettingsPosition
import com.minimo.launcher.utils.NotificationDotsNotifier
import com.minimo.launcher.utils.PrivateSpaceManager
import com.minimo.launcher.utils.ProfileType
import com.minimo.launcher.utils.ScreenTime
import com.minimo.launcher.utils.ScreenTimeHelper
import com.minimo.launcher.utils.SearchMode
import com.minimo.launcher.utils.ShortcutsUtils
import com.minimo.launcher.utils.StringUtils
import com.minimo.launcher.utils.isAppUsagePermissionGranted
import com.minimo.launcher.utils.launchApp
import com.minimo.launcher.utils.startShortcut
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val updateAllAppsUseCase: UpdateAllAppsUseCase,
    private val addUpdateAppsUseCase: AddUpdateAppsUseCase,
    private val appInfoDao: AppInfoDao,
    private val folderRepository: FolderRepository,
    private val appUtils: AppUtils,
    private val preferenceHelper: PreferenceHelper,
    private val notificationDotsNotifier: NotificationDotsNotifier,
    @ApplicationContext
    private val applicationContext: Context,
    private val screenTimeHelper: ScreenTimeHelper,
    private val updateAllShortcutsUseCase: UpdateAllShortcutsUseCase,
    private val shortcutsUtils: ShortcutsUtils,
    private val appIconRepository: AppIconRepository,
    private val privateSpaceManager: PrivateSpaceManager,
    private val weatherRepository: WeatherRepository
) : ViewModel() {
    private val _state = MutableStateFlow(HomeScreenState())
    val state: StateFlow<HomeScreenState> = _state
    val searchState = TextFieldState()
    val iconCacheRevision = appIconRepository.cacheRevision

    // Kept out of HomeScreenState, so a weather update recomposes only the weather views.
    val weatherState: StateFlow<WeatherState> = weatherRepository.state

    /** Just the forecast, for Home's line: a refresh that changes nothing else redraws nothing. */
    val weatherData: StateFlow<WeatherData?> = weatherState
        .map { it.data }
        .stateIn(viewModelScope, SharingStarted.Eagerly, weatherState.value.data)

    /** Whether there is weather to show; Home's layout only depends on this. */
    val hasWeatherData: StateFlow<Boolean> = weatherData
        .map { it != null }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, weatherData.value != null)

    // Launches that start without a tap (auto open, gestures) must still drop the search focus,
    // otherwise Android restores the keyboard when the launcher regains window focus.
    private val _appLaunchEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val appLaunchEvent: SharedFlow<Unit> = _appLaunchEvent.asSharedFlow()

    // The screen time on Home, kept so a lower count for the same day never replaces it.
    private var shownScreenTime: ScreenTime? = null

    // When shownScreenTime was last counted, in SystemClock.elapsedRealtime().
    private var screenTimeCountedAt = 0L
    private var screenTimeJob: Job? = null

    // Set when the user asks to open the locked private space, so it opens once Android unlocks it.
    private var expandPrivateSpaceOnUnlock = false

    // Set when that request came from Settings, whose drawer may be scrolled away from the row.
    private var scrollToPrivateSpaceOnUnlock = false

    init {
        viewModelScope.launch {
            snapshotFlow { searchState.text.toString().trim() }.collect(::onSearchTextChange)
        }

        // Counts made elsewhere, such as on the details screen, so the two agree.
        viewModelScope.launch {
            screenTimeHelper.todayCounts.collect { screenTime ->
                if (_state.value.showScreenTimeWidget && screenTime.isToday()) {
                    showScreenTime(screenTime)
                }
            }
        }

        viewModelScope.launch {
            val description = applicationContext.getString(R.string.whats_new_description)
            if (preferenceHelper.claimWhatsNew(BuildConfig.VERSION_CODE, description)) {
                _state.update { it.copy(whatsNewDescription = description) }
            }
        }

        viewModelScope.launch {
            updateAllAppsUseCase.invoke()
        }

        viewModelScope.launch {
            updateAllShortcutsUseCase.invoke()
        }

        viewModelScope.launch {
            // Mapping every app runs on each notification and catalog change, so keep it off Main.
            // Conflated, so a burst of updates reaches Main as its latest result only.
            combine(
                folderRepository.observeCatalog(),
                notificationDotsNotifier.notificationDots,
                privateSpaceManager.loadedState
            ) { catalog, dots, privateSpace ->
                Triple(
                    catalog,
                    appUtils.mapToAppInfo(catalog.apps, dots, privateSpace),
                    privateSpace
                )
            }.flowOn(Dispatchers.Default).conflate()
                .collect { (catalog, mappedApps, privateSpace) ->
                // Private apps stay out of Home and folders. They reach search only while unlocked.
                // Filtering in place keeps the database's name order, so search stays sorted.
                val unlockedHandle = privateSpace.userHandle.takeIf { privateSpace.isUnlocked }
                val dbApps = mappedApps.filter {
                    !it.isPrivateSpace || it.userHandle == unlockedHandle
                }
                val (privateApps, mainApps) = dbApps.partition { it.isPrivateSpace }
                val expandPrivateSpace = expandPrivateSpaceOnUnlock && privateSpace.isUnlocked
                val scrollToPrivateSpace = expandPrivateSpace && scrollToPrivateSpaceOnUnlock
                if (expandPrivateSpace || !privateSpace.isAvailable) {
                    expandPrivateSpaceOnUnlock = false
                    scrollToPrivateSpaceOnUnlock = false
                }
                _state.update { state ->
                    val allApps = getCombinedAllApps(
                        dbApps = dbApps,
                        hideAppDrawerSearch = state.hideAppDrawerSearch,
                        minimoSettingsPosition = state.minimoSettingsPosition
                    )
                    state.copy(
                        initialLoaded = true,
                        allApps = allApps,
                        favouriteApps = mainApps.filter { it.isFavourite }
                            .sortedBy { it.orderIndex },
                        folders = projectFolders(catalog.folders, mainApps, state.folders),
                        privateSpace = privateSpace,
                        privateSpaceApps = privateApps.filterNot { it.isHidden }.sortedWith(
                            compareBy<AppInfo, String>(String.CASE_INSENSITIVE_ORDER) { it.name }
                                .thenBy { it.id }
                        ),
                        // Locking always closes it, so unlocking never reveals apps unasked.
                        privateSpaceExpanded = privateSpace.isUnlocked &&
                                (state.privateSpaceExpanded || expandPrivateSpace),
                        privateSpaceScrollPending = state.privateSpaceScrollPending ||
                                scrollToPrivateSpace,
                        filteredAllApps = filterDrawerApps(
                            state.searchText, allApps, state.showHiddenAppsInSearch,
                            state.ignoreSpecialCharacters, state.searchMode
                        )
                    )
                }
            }
        }

        viewModelScope.launch {
            preferenceHelper.getHomePreferencesFlow()
                .collect { prefs ->
                    // Load a custom clock font before publishing it so the clock never flashes the default.
                    CustomFonts.activate(applicationContext, FontUse.Clock, prefs.homeTimeFont)

                    if (prefs.hideAppDrawerSearch) {
                        searchState.clearText()
                    }

                    if (!prefs.showAppIconInHome &&
                        !prefs.showAppIconInDrawer &&
                        (_state.value.showAppIconInHome || _state.value.showAppIconInDrawer)
                    ) {
                        appIconRepository.release()
                    } else if (prefs.iconPack != _state.value.iconPack) {
                        appIconRepository.onIconPackSelected(prefs.iconPack)
                    }

                    // Outside the update below: its lambda may run more than once.
                    if (!prefs.showScreenTimeWidget) {
                        screenTimeJob?.cancel()
                        shownScreenTime = null
                    }

                    _state.update { state ->
                        val homeAppsArrangementHorizontal =
                            when (prefs.homeAppsAlignmentHorizontal) {
                                HomeAppsAlignmentHorizontal.Start -> Arrangement.Start
                                HomeAppsAlignmentHorizontal.Center -> Arrangement.Center
                                HomeAppsAlignmentHorizontal.End -> Arrangement.End
                            }

                        val drawerAppsArrangementHorizontal =
                            when (prefs.drawerAppsAlignmentHorizontal) {
                                HomeAppsAlignmentHorizontal.Start -> Arrangement.Start
                                HomeAppsAlignmentHorizontal.Center -> Arrangement.Center
                                HomeAppsAlignmentHorizontal.End -> Arrangement.End
                            }

                        val homeAppsArrangementVertical =
                            prefs.homeAppsAlignmentVertical.toArrangement()
                        val drawerAppsArrangementVertical =
                            prefs.drawerAppsAlignmentVertical.toArrangement()

                        val homeClockAlignment = when (prefs.homeClockAlignment) {
                            HomeClockAlignment.Start -> Alignment.Start
                            HomeClockAlignment.Center -> Alignment.CenterHorizontally
                            HomeClockAlignment.End -> Alignment.End
                        }

                        var newAllApps = state.allApps
                        var newFilteredApps = state.filteredAllApps
                        var clearSearchText = state.searchText

                        if (state.hideAppDrawerSearch != prefs.hideAppDrawerSearch || state.minimoSettingsPosition != prefs.minimoSettingsPosition) {
                            val dbApps =
                                state.allApps.filterNot { it.packageName == Constants.MINIMO_SETTINGS_PACKAGE }
                            newAllApps = getCombinedAllApps(
                                dbApps = dbApps,
                                hideAppDrawerSearch = prefs.hideAppDrawerSearch,
                                minimoSettingsPosition = prefs.minimoSettingsPosition
                            )
                            if (prefs.hideAppDrawerSearch) {
                                clearSearchText = ""
                            }
                            newFilteredApps = filterDrawerApps(
                                searchText = clearSearchText,
                                apps = newAllApps,
                                includeHiddenApps = prefs.showHiddenAppsInSearch,
                                ignoreSpecialCharacters = prefs.ignoreSpecialCharacters,
                                searchMode = prefs.searchMode
                            )
                        } else if (
                            state.showHiddenAppsInSearch != prefs.showHiddenAppsInSearch ||
                            state.ignoreSpecialCharacters != prefs.ignoreSpecialCharacters ||
                            state.searchMode != prefs.searchMode
                        ) {
                            newFilteredApps = filterDrawerApps(
                                searchText = clearSearchText,
                                apps = newAllApps,
                                includeHiddenApps = prefs.showHiddenAppsInSearch,
                                ignoreSpecialCharacters = prefs.ignoreSpecialCharacters,
                                searchMode = prefs.searchMode
                            )
                        }

                        state.copy(
                            searchPreferencesLoaded = true,
                            appsArrangementHorizontal = homeAppsArrangementHorizontal,
                            drawerAppsArrangementHorizontal = drawerAppsArrangementHorizontal,
                            appsArrangementVertical = homeAppsArrangementVertical,
                            drawerAppsArrangementVertical = drawerAppsArrangementVertical,
                            homeClockAlignment = homeClockAlignment,
                            showHomeClock = prefs.showHomeClock,
                            showQuickButtons = prefs.showQuickButtons,
                            quickButtons = prefs.quickButtons,
                            homeTimeTextSize = prefs.homeTimeTextSize,
                            homeDateTextSize = prefs.homeDateTextSize,
                            homeTimeFont = prefs.homeTimeFont,
                            homeDateFormat = prefs.homeDateFormat,
                            homeTextSize = prefs.homeTextSize,
                            drawerTextSize = prefs.drawerTextSize,
                            autoOpenKeyboardAllApps = prefs.autoOpenKeyboardAllApps,
                            homeClockMode = prefs.homeClockMode,
                            doubleTapToLock = prefs.doubleTapToLock,
                            timeFormat = prefs.timeFormat,
                            showBatteryLevel = prefs.showBatteryLevel,
                            showHiddenAppsInSearch = prefs.showHiddenAppsInSearch,
                            drawerSearchBarAtBottom = prefs.drawerSearchBarAtBottom,
                            showAppIconInHome = prefs.showAppIconInHome,
                            showAppIconInDrawer = prefs.showAppIconInDrawer,
                            homeAppIconAlignment = prefs.homeAppIconAlignment,
                            drawerAppIconAlignment = prefs.drawerAppIconAlignment,
                            homeAppIconSizePercent = prefs.homeAppIconSizePercent,
                            drawerAppIconSizePercent = prefs.drawerAppIconSizePercent,
                            iconPack = prefs.iconPack,
                            autoOpenApp = prefs.autoOpenApp,
                            homeAppVerticalPadding = prefs.homeAppVerticalPadding,
                            drawerAppVerticalPadding = prefs.drawerAppVerticalPadding,
                            ignoreSpecialCharacters = prefs.ignoreSpecialCharacters,
                            searchMode = prefs.searchMode,
                            searchBarBackground = prefs.searchBarBackground,
                            searchBarBorderPercent = prefs.searchBarBorderPercent,
                            hideAppDrawerSearch = prefs.hideAppDrawerSearch,
                            hideSettingsIcon = prefs.hideSettingsIcon,
                            minimoSettingsPosition = prefs.minimoSettingsPosition,
                            enableWallpaper = prefs.enableWallpaper,
                            enableWallpaperOnDrawer = prefs.enableWallpaperOnDrawer,
                            showScreenTimeWidget = prefs.showScreenTimeWidget,
                            // Turned back on, it shows nothing until counted again.
                            screenTimeMinutes = state.screenTimeMinutes
                                .takeIf { prefs.showScreenTimeWidget },
                            showWeatherWidget = prefs.showWeatherWidget,
                            lightTextOnWallpaper = prefs.lightTextOnWallpaper,
                            clockAppPreference = prefs.clockAppPreference,
                            batteryAppPreference = prefs.batteryAppPreference,
                            calendarAppPreference = prefs.calendarAppPreference,
                            screenTimeAppPreference = prefs.screenTimeAppPreference,
                            swipeLeftAppPreference = prefs.swipeLeftAppPreference,
                            swipeRightAppPreference = prefs.swipeRightAppPreference,
                            keyboardOpenDelay = prefs.keyboardOpenDelay,
                            enableFastScroller = prefs.enableFastScroller,
                            fastScrollerAlignment = prefs.fastScrollerAlignment,
                            compactAppTouchArea = prefs.compactAppTouchArea,
                            keyboardDoneOpensFirstApp = prefs.keyboardDoneOpensFirstApp,
                            allApps = newAllApps,
                            filteredAllApps = newFilteredApps,
                            searchText = clearSearchText
                        )
                    }
                }
        }
    }

    /** Refreshes the weather if due, then suspends until cancelled. Run it while Home is resumed. */
    suspend fun refreshWeatherWhileShown() = weatherRepository.refreshWhileHomeShown()

    fun onRefreshWeather() = weatherRepository.refreshNow()

    fun toggleFolderExpanded(id: String) {
        _state.update { state ->
            state.copy(folders = state.folders.map { info ->
                if (info.folder.id == id) info.copy(isExpanded = !info.isExpanded) else info
            })
        }
    }

    fun collapseAllFolders() {
        _state.update { state ->
            if (state.folders.none { it.isExpanded } && !state.privateSpaceExpanded) {
                return@update state
            }
            state.copy(
                folders = state.folders.map { it.copy(isExpanded = false) },
                privateSpaceExpanded = false
            )
        }
    }

    /** The drawer row: opens or closes the private space, asking Android to unlock it when locked. */
    fun onPrivateSpaceClick() = showPrivateSpace(toggle = true)

    /** The settings entry: opens the private space in the drawer, unlocking it first when locked. */
    fun openPrivateSpace() = showPrivateSpace(toggle = false)

    private fun showPrivateSpace(toggle: Boolean) {
        viewModelScope.launch {
            // The system calls stay off the main thread; the flag below is set back on it.
            val privateSpace = withContext(Dispatchers.IO) { privateSpaceManager.refresh() }
            if (!privateSpace.isAvailable) return@launch
            if (privateSpace.isLocked) {
                expandPrivateSpaceOnUnlock = true
                scrollToPrivateSpaceOnUnlock = !toggle
                // Android shows its own unlock screen when a PIN, pattern or biometric is needed.
                privateSpaceManager.unlock()
            } else {
                _state.update {
                    it.copy(
                        privateSpaceExpanded = !toggle || !it.privateSpaceExpanded,
                        // The drawer row is already on screen when tapped; Settings may not be.
                        privateSpaceScrollPending = it.privateSpaceScrollPending || !toggle
                    )
                }
            }
        }
    }

    fun onPrivateSpaceScrolled() {
        _state.update { it.copy(privateSpaceScrollPending = false) }
    }

    fun onLockPrivateSpaceClick() {
        expandPrivateSpaceOnUnlock = false
        scrollToPrivateSpaceOnUnlock = false
        _state.update { it.copy(privateSpaceExpanded = false) }
        viewModelScope.launch { privateSpaceManager.lock() }
    }

    fun onPrivateSpaceInstallAppsClick(activity: Activity) =
        privateSpaceManager.openInstallApps(activity)

    fun onPrivateSpaceAddFilesClick() = privateSpaceManager.openAddFiles()

    fun onPrivateSpaceSettingsClick(activity: Activity) =
        privateSpaceManager.openSettings(activity)

    fun showFolderPicker(app: AppInfo, fromHome: Boolean) =
        setFolderDialog(FolderDialog.Picker(app, fromHome))

    fun showCreateFolder(app: AppInfo, fromHome: Boolean) =
        setFolderDialog(FolderDialog.Create(app, fromHome))

    fun showRenameFolder(folder: FolderEntity) = setFolderDialog(FolderDialog.Rename(folder))
    fun showDeleteFolder(folder: FolderEntity) = setFolderDialog(FolderDialog.Delete(folder))

    private fun setFolderDialog(dialog: FolderDialog?) {
        if (!_state.value.folderSaving) {
            _state.update { it.copy(folderDialog = dialog, folderError = null) }
        }
    }

    fun dismissFolderDialog() = setFolderDialog(null)
    fun clearFolderError() {
        _state.update { it.copy(folderError = null) }
    }

    fun assignToFolder(app: AppInfo, id: String) =
        folderOperation { folderRepository.assign(app, id) }

    fun removeFromFolder(app: AppInfo) = folderOperation { folderRepository.remove(app) }
    fun toggleFolderFavourite(id: String) = folderOperation { folderRepository.toggleFavourite(id) }
    fun deleteFolder(id: String) = folderOperation { folderRepository.delete(id) }
    fun saveFolderName(name: String) {
        when (val dialog = _state.value.folderDialog) {
            is FolderDialog.Create -> folderOperation {
                folderRepository.createWithApp(
                    name,
                    dialog.app,
                    isFavourite = dialog.fromHome
                )
            }

            is FolderDialog.Rename -> folderOperation {
                folderRepository.rename(
                    dialog.folder.id,
                    name
                )
            }

            else -> Unit
        }
    }

    private fun folderOperation(operation: suspend () -> Unit) {
        if (_state.value.folderSaving) return
        _state.update { it.copy(folderSaving = true, folderError = null) }
        viewModelScope.launch {
            try {
                operation()
                _state.update {
                    it.copy(
                        folderSaving = false,
                        folderDialog = null,
                        folderError = null
                    )
                }
            } catch (cancelled: CancellationException) {
                _state.update { it.copy(folderSaving = false) }
                throw cancelled
            } catch (error: Exception) {
                Timber.e(error, "Folder operation failed")
                val reason = (error as? FolderOperationException)?.error ?: FolderError.SAVE_FAILED
                _state.update { it.copy(folderSaving = false, folderError = reason) }
                if (_state.value.folderDialog == null) {
                    Toast.makeText(applicationContext, reason.messageRes, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun cachedAppIcon(app: AppInfo, iconPack: String, sizePx: Int) = appIconRepository.cachedIcon(
        packageName = app.packageName,
        itemType = app.itemType,
        targetId = app.targetId,
        userHandle = app.userHandle,
        iconPack = iconPack,
        sizePx = sizePx
    )

    suspend fun loadAppIcon(app: AppInfo, iconPack: String, sizePx: Int) =
        appIconRepository.loadIcon(
        packageName = app.packageName,
        itemType = app.itemType,
        targetId = app.targetId,
        userHandle = app.userHandle,
            iconPack = iconPack,
        sizePx = sizePx
    )

    private fun getCombinedAllApps(
        dbApps: List<AppInfo>,
        hideAppDrawerSearch: Boolean,
        minimoSettingsPosition: MinimoSettingsPosition
    ): List<AppInfo> {
        return if (hideAppDrawerSearch) {
            val settingsAppInfo = AppInfo(
                packageName = Constants.MINIMO_SETTINGS_PACKAGE,
                itemType = AppItemType.APP,
                targetId = "",
                userHandle = 0,
                appName = applicationContext.getString(R.string.minimo_settings),
                alternateAppName = "",
                isFavourite = false,
                isHidden = false,
                profileType = ProfileType.MAIN,
                showNotificationDot = false,
                orderIndex = 0
            )
            when (minimoSettingsPosition) {
                MinimoSettingsPosition.Top -> listOf(settingsAppInfo) + dbApps
                MinimoSettingsPosition.Bottom -> dbApps + listOf(settingsAppInfo)
                MinimoSettingsPosition.Hidden -> dbApps
                MinimoSettingsPosition.Auto -> (dbApps + settingsAppInfo).sortedWith(
                    compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
            }
        } else {
            dbApps
        }
    }

    fun onAppDrawerClosed() {
        searchState.clearText()
        collapseAllFolders()
        expandPrivateSpaceOnUnlock = false
        scrollToPrivateSpaceOnUnlock = false
        // Reset the results now rather than when the search flow catches up, so the next drawer
        // starts from the full list instead of keeping the last result scrolled into view.
        _state.update {
            if (it.searchText.isEmpty()) it.copy(privateSpaceScrollPending = false)
            else it.copy(
                searchText = "",
                filteredAllApps = it.searchResults(""),
                privateSpaceScrollPending = false
            )
        }
    }

    fun onToggleFavouriteAppClick(app: AppInfo) {
        viewModelScope.launch {
            appInfoDao.setIndividualFavourite(
                app.itemType,
                app.targetId,
                app.packageName,
                app.userHandle,
                isFavourite = !app.isFavourite
            )
        }
    }

    fun onToggleHideClick(app: AppInfo) {
        viewModelScope.launch {
            if (app.isHidden) {
                appInfoDao.removeAppFromHidden(
                    app.itemType,
                    app.targetId,
                    app.packageName,
                    app.userHandle
                )
            } else {
                appInfoDao.addAppToHiddenTransaction(
                    app.itemType,
                    app.targetId,
                    app.packageName,
                    app.userHandle
                )
            }
        }
    }

    fun onRenameAppClick(app: AppInfo) {
        _state.update {
            it.copy(
                renameAppDialog = app
            )
        }
    }

    fun onRenameApp(newName: String) {
        val app = _state.value.renameAppDialog ?: return
        onDismissRenameAppDialog()
        viewModelScope.launch {
            val name = newName.trim().takeUnless { it.isBlank() || it == app.appName }.orEmpty()
            appInfoDao.renameApp(
                app.itemType,
                app.targetId,
                app.packageName,
                app.userHandle,
                name
            )
        }
    }

    fun onDismissRenameAppDialog() {
        _state.update {
            it.copy(
                renameAppDialog = null
            )
        }
    }

    fun onLaunchDelayClick(app: AppInfo) {
        _state.update {
            it.copy(launchDelayDialog = app)
        }
    }

    fun onUpdateLaunchDelay(delaySeconds: Int) {
        val app = _state.value.launchDelayDialog ?: return
        onDismissLaunchDelayDialog()
        viewModelScope.launch {
            appInfoDao.updateLaunchDelay(
                itemType = app.itemType,
                targetId = app.targetId,
                packageName = app.packageName,
                userHandle = app.userHandle,
                delaySeconds = delaySeconds
            )
        }
    }

    fun onDismissLaunchDelayDialog() {
        _state.update {
            it.copy(launchDelayDialog = null)
        }
    }

    fun setQuickButton(index: Int, value: String) {
        viewModelScope.launch { preferenceHelper.set(Prefs.quickButtons[index], value) }
    }

    fun onAppLaunchRequest(app: AppInfo) {
        requestLaunch(app, null)
    }

    /** Keep the original action (for example a calendar insert) through the countdown. */
    fun requestHomeAction(intent: Intent) {
        val target = intent.resolveActivity(applicationContext.packageManager)?.packageName
        val app = _state.value.allApps.firstOrNull {
            it.packageName == target && !it.isShortcut &&
                it.userHandle == android.os.Process.myUserHandle().hashCode()
        }
        if (app == null) startHomeAction(intent) else requestLaunch(app, intent)
    }

    private fun startHomeAction(intent: Intent) {
        fun start(action: Intent) = runCatching {
            applicationContext.startActivity(action.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
        if (start(intent)) return
        if (intent.action == Intent.ACTION_CALL && start(Intent(Intent.ACTION_DIAL, intent.data))) return
        Toast.makeText(applicationContext, R.string.quick_unavailable, Toast.LENGTH_SHORT).show()
    }

    private fun requestLaunch(app: AppInfo, action: Intent?) {
        if (app.launchDelaySeconds > 0) {
            _state.update {
                it.copy(
                    launchConfirmDialog = PendingAppLaunch(
                        app = app,
                        action = action,
                        deadlineElapsedRealtimeMillis = SystemClock.elapsedRealtime() +
                                app.launchDelaySeconds.toLong() * 1_000L
                    )
                )
            }
        } else {
            if (action == null) launchApp(app) else startHomeAction(action)
        }
    }

    /** A left or right swipe on Home launches the app chosen for it. */
    fun onHorizontalSwipe(toRight: Boolean) {
        val state = _state.value
        onPreferenceAppLaunchRequest(
            if (toRight) state.swipeRightAppPreference else state.swipeLeftAppPreference
        )
    }

    fun onPreferenceAppLaunchRequest(preference: String): Boolean {
        val target = preference.toAppPreferenceTarget() ?: return false
        val app = _state.value.allApps.find(target::matches) ?: return false

        onAppLaunchRequest(app)
        return true
    }

    fun onConfirmAppLaunch() {
        val pending = _state.value.launchConfirmDialog ?: return
        val app = pending.app
        onDismissAppLaunch()
        if (pending.action == null) launchApp(app) else startHomeAction(pending.action)
    }

    fun onDismissAppLaunch() {
        _state.update {
            it.copy(launchConfirmDialog = null)
        }
    }

    private fun launchApp(app: AppInfo) {
        // Returning from the app should show the launcher with its folders closed.
        collapseAllFolders()
        _appLaunchEvent.tryEmit(Unit)
        when (app.itemType) {
            AppItemType.APP -> {
                val launched = applicationContext.launchApp(
                    app.packageName,
                    app.targetId,
                    app.userHandle
                )
                if (!launched) onAppLaunchFailed(app)
            }

            AppItemType.SHORTCUT -> applicationContext.startShortcut(
                app.packageName,
                app.targetId,
                app.userHandle
            )
        }
    }

    private fun onAppLaunchFailed(app: AppInfo) {
        Toast.makeText(applicationContext, R.string.app_launch_failed, Toast.LENGTH_SHORT).show()
        viewModelScope.launch {
            addUpdateAppsUseCase.resyncAfterFailedLaunch(app.packageName, app.userHandle)
        }
    }

    fun onConfirmDeleteShortcut(shortcut: AppInfo) {
        if (!shortcut.isShortcut) return
        viewModelScope.launch {
            val removed = withContext(Dispatchers.IO) {
                shortcutsUtils.deleteShortcut(
                    shortcut.packageName,
                    shortcut.targetId,
                    shortcut.userHandle
                )
            }
            if (removed) {
                appInfoDao.deleteAppTransaction(
                    shortcut.itemType,
                    shortcut.targetId,
                    shortcut.packageName,
                    shortcut.userHandle
                )
                appIconRepository.removeIcon(shortcut.packageName, shortcut.userHandle)
            } else {
                Toast.makeText(
                    applicationContext,
                    applicationContext.getString(R.string.failed_to_delete_shortcut),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    // searchText arrives trimmed from the search flow.
    private fun onSearchTextChange(searchText: String) {
        val state = _state.updateAndGet {
            it.copy(searchText = searchText, filteredAllApps = it.searchResults(searchText))
        }
        val results = state.filteredAllApps
        if (state.autoOpenApp && searchText.isNotEmpty() && results.size == 1) {
            onAppLaunchRequest(results[0])
        }
    }

    fun onKeyboardDone() {
        // The search flow may not have updated screen state before the keyboard action arrives.
        val searchText = searchState.text.toString().trim()
        if (searchText.isEmpty()) return

        _state.value.searchResults(searchText).firstOrNull()?.let(::onAppLaunchRequest)
    }

    /**
     * Counts today's screen time, at most once a minute within a day. Run it each time Home is
     * resumed, and when the day changes.
     */
    fun refreshScreenTime() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            !applicationContext.isAppUsagePermissionGranted()
        ) {
            viewModelScope.launch { preferenceHelper.set(Prefs.showScreenTimeWidget, false) }
            return
        }

        // It is shown in whole minutes: counted less than a minute ago, it is a minute behind at
        // most. Both triggers fire on the first resume of a day; the second one finds the first.
        val shown = shownScreenTime
        if (screenTimeJob?.isActive == true || shown != null && shown.isToday() &&
            SystemClock.elapsedRealtime() - screenTimeCountedAt < SCREEN_TIME_MIN_INTERVAL_MILLIS
        ) {
            return
        }

        screenTimeJob = viewModelScope.launch {
            val screenTime = withContext(Dispatchers.IO) { screenTimeHelper.today() }
                ?: run {
                    // Just after a restart, Android may not have taken the unlock in yet.
                    delay(SCREEN_TIME_RETRY_DELAY)
                    withContext(Dispatchers.IO) { screenTimeHelper.today() }
                }
            when {
                screenTime != null -> showScreenTime(screenTime)

                // Without data, what is shown stays, as no data is not the same as no use; but
                // not another day's count.
                shownScreenTime?.isToday() == false -> {
                    shownScreenTime = null
                    _state.update { it.copy(screenTimeMinutes = null) }
                }
            }
        }
    }

    private fun showScreenTime(screenTime: ScreenTime) {
        val shown = shownScreenTime
        // A day's screen time only grows, so a lower count for the same day means data went
        // missing: keep what is shown rather than drop back, possibly to 0.
        val kept = if (
            shown != null && shown.dayStart == screenTime.dayStart &&
            screenTime.millis < shown.millis
        ) {
            // A few milliseconds come and go as the last events arrive; only a real drop is news.
            if (shown.millis - screenTime.millis >= TimeUnit.MINUTES.toMillis(1)) {
                Timber.w(
                    "Screen time since %s went down from %d to %d ms; keeping the higher",
                    screenTime.dayStart, shown.millis, screenTime.millis
                )
            }
            shown
        } else {
            screenTime
        }
        shownScreenTime = kept
        screenTimeCountedAt = SystemClock.elapsedRealtime()
        _state.update {
            it.copy(screenTimeMinutes = TimeUnit.MILLISECONDS.toMinutes(kept.millis))
        }
    }

    fun onDismissWhatsNew() {
        _state.update { it.copy(whatsNewDescription = null) }
    }
}

private val SCREEN_TIME_RETRY_DELAY = 2.seconds
private val SCREEN_TIME_MIN_INTERVAL_MILLIS = TimeUnit.MINUTES.toMillis(1)

private fun HomeAppsAlignmentVertical.toArrangement(): Arrangement.Vertical = when (this) {
    HomeAppsAlignmentVertical.Top -> Arrangement.Top
    HomeAppsAlignmentVertical.Center -> Arrangement.Center
    HomeAppsAlignmentVertical.Bottom -> Arrangement.Bottom
}

private fun HomeScreenState.searchResults(searchText: String): List<AppInfo> =
    filterDrawerApps(
        searchText, allApps, showHiddenAppsInSearch, ignoreSpecialCharacters, searchMode
    )

private fun filterDrawerApps(
    searchText: String,
    apps: List<AppInfo>,
    includeHiddenApps: Boolean,
    ignoreSpecialCharacters: String,
    searchMode: SearchMode
): List<AppInfo> {
    // Outside search, folder members, private space apps and favourites stay in their own sections.
    if (searchText.isBlank()) {
        return apps.filterNot {
            it.isFavourite || it.isHidden || it.folderId != null || it.isPrivateSpace
        }
    }
    val matchesSearch = StringUtils.appSearchMatcher(searchText, searchMode)
    return apps.filter {
        (includeHiddenApps || !it.isHidden) && matchesSearch(
            if (ignoreSpecialCharacters.isEmpty()) {
                it.name
            } else {
                it.name.filterNot(ignoreSpecialCharacters::contains)
            }
        )
    }
}
