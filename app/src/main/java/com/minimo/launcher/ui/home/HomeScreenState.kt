package com.minimo.launcher.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.Alignment
import com.minimo.launcher.data.FolderError
import com.minimo.launcher.ui.entities.AppInfo
import com.minimo.launcher.utils.AppIconAlignment
import com.minimo.launcher.utils.Constants
import com.minimo.launcher.utils.FastScrollerAlignment
import com.minimo.launcher.utils.HomeClockMode
import com.minimo.launcher.utils.HomeDateFormat
import com.minimo.launcher.utils.HomeTimeFormat
import com.minimo.launcher.utils.MinimoSettingsPosition
import com.minimo.launcher.utils.PrivateSpaceState
import com.minimo.launcher.utils.SearchMode

data class PendingAppLaunch(
    val app: AppInfo,
    val deadlineElapsedRealtimeMillis: Long,
    val action: android.content.Intent? = null
)

data class HomeScreenState(
    val folders: List<FolderInfo> = emptyList(),
    val privateSpace: PrivateSpaceState = PrivateSpaceState(),
    /** Visible (not hidden) private space apps, sorted like folder members. */
    val privateSpaceApps: List<AppInfo> = emptyList(),
    // Session-only, like folder expansion.
    val privateSpaceExpanded: Boolean = false,
    /** Settings opened the private space, so the drawer should scroll its row into view once. */
    val privateSpaceScrollPending: Boolean = false,
    val folderDialog: FolderDialog? = null,
    val folderError: FolderError? = null,
    val folderSaving: Boolean = false,
    val whatsNewDescription: String? = null,
    val initialLoaded: Boolean = false,
    val favouriteApps: List<AppInfo> = emptyList(),
    val allApps: List<AppInfo> = emptyList(),
    val filteredAllApps: List<AppInfo> = emptyList(),
    val renameAppDialog: AppInfo? = null,
    val launchDelayDialog: AppInfo? = null,
    val launchConfirmDialog: PendingAppLaunch? = null,
    val searchText: String = "",
    val appsArrangementHorizontal: Arrangement.Horizontal = Arrangement.Start,
    val drawerAppsArrangementHorizontal: Arrangement.Horizontal = Arrangement.Start,
    val appsArrangementVertical: Arrangement.Vertical = Arrangement.Center,
    val drawerAppsArrangementVertical: Arrangement.Vertical = Arrangement.Top,
    val showHomeClock: Boolean = false,
    val showQuickButtons: Boolean = false,
    val quickButtons: List<String> = List(3) { "" },
    val homeTimeTextSize: Int? = null,
    val homeDateTextSize: Int? = null,
    val homeTimeFont: String? = null,
    val homeDateFormat: HomeDateFormat = HomeDateFormat.Default,
    val homeClockAlignment: Alignment.Horizontal = Alignment.Start,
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
    val searchBarBackground: Boolean = false,
    val searchPreferencesLoaded: Boolean = false,
    val searchBarBorderPercent: Int = Constants.DEFAULT_SEARCH_BAR_BORDER_PERCENT,
    val hideAppDrawerSearch: Boolean = false,
    val hideSettingsIcon: Boolean = false,
    val showScreenTimeWidget: Boolean = false,
    // Today's screen time; null until counted.
    val screenTimeMinutes: Long? = null,
    val showWeatherWidget: Boolean = false,
    val enableWallpaper: Boolean = false,
    val enableWallpaperOnDrawer: Boolean = false,
    val lightTextOnWallpaper: Boolean = true,
    val clockAppPreference: String = "",
    val batteryAppPreference: String = "",
    val calendarAppPreference: String = "",
    val screenTimeAppPreference: String = "",
    val swipeLeftAppPreference: String = "",
    val swipeRightAppPreference: String = "",
    val minimoSettingsPosition: MinimoSettingsPosition = MinimoSettingsPosition.Auto,
    val keyboardOpenDelay: Long = Constants.DEFAULT_KEYBOARD_OPEN_DELAY,
    val enableFastScroller: Boolean = false,
    val fastScrollerAlignment: FastScrollerAlignment = FastScrollerAlignment.Right,
    val compactAppTouchArea: Boolean = false,
    val keyboardDoneOpensFirstApp: Boolean = false
) {
    val homeRows: List<LauncherRow>
        get() = launcherRows(
            folders.filter { it.folder.isFavourite },
            favouriteApps.filter { it.folderId == null }
        )
    val drawerRows: List<LauncherRow>
        get() = launcherRows(
            if (searchText.isBlank()) folders.filterNot { it.folder.isFavourite } else emptyList(),
            filteredAllApps,
            privateSpaceSection
        )

    /** The private space row, or null when it is not shown. Also the drawer's cache key for it. */
    val privateSpaceSection: PrivateSpaceSection?
        get() {
            // Search results list unlocked private apps on their own, so the row stays out of them.
            if (!privateSpace.isAvailable || searchText.isNotBlank()) return null
            // "Hide private space when locked" keeps it out of the drawer. Settings opens it instead.
            if (privateSpace.isLocked && privateSpace.isEntryHidden) return null
            return PrivateSpaceSection(
                isLocked = privateSpace.isLocked,
                isExpanded = privateSpaceExpanded,
                apps = privateSpaceApps,
                canAddFiles = privateSpace.canAddFiles
            )
        }
}
