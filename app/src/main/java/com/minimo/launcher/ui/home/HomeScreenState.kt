package com.minimo.launcher.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.Alignment
import com.minimo.launcher.data.FolderError
import com.minimo.launcher.data.HomePreferences
import com.minimo.launcher.ui.entities.AppInfo
import com.minimo.launcher.utils.HomeAppsAlignmentHorizontal
import com.minimo.launcher.utils.HomeAppsAlignmentVertical
import com.minimo.launcher.utils.HomeClockAlignment
import com.minimo.launcher.utils.PrivateSpaceState

data class PendingAppLaunch(
    val app: AppInfo,
    val deadlineElapsedRealtimeMillis: Long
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
    val prefs: HomePreferences = HomePreferences.Default,
    val searchPreferencesLoaded: Boolean = false,
    // Today's screen time; null until counted.
    val screenTimeMinutes: Long? = null
) {
    val appsArrangementHorizontal get() = prefs.homeAppsAlignmentHorizontal.toArrangement()
    val drawerAppsArrangementHorizontal get() = prefs.drawerAppsAlignmentHorizontal.toArrangement()
    val appsArrangementVertical get() = prefs.homeAppsAlignmentVertical.toArrangement()
    val drawerAppsArrangementVertical get() = prefs.drawerAppsAlignmentVertical.toArrangement()
    val homeClockAlignment: Alignment.Horizontal
        get() = when (prefs.homeClockAlignment) {
            HomeClockAlignment.Start -> Alignment.Start
            HomeClockAlignment.Center -> Alignment.CenterHorizontally
            HomeClockAlignment.End -> Alignment.End
        }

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

internal fun HomeAppsAlignmentHorizontal.toArrangement(): Arrangement.Horizontal = when (this) {
    HomeAppsAlignmentHorizontal.Start -> Arrangement.Start
    HomeAppsAlignmentHorizontal.Center -> Arrangement.Center
    HomeAppsAlignmentHorizontal.End -> Arrangement.End
}

private fun HomeAppsAlignmentVertical.toArrangement(): Arrangement.Vertical = when (this) {
    HomeAppsAlignmentVertical.Top -> Arrangement.Top
    HomeAppsAlignmentVertical.Center -> Arrangement.Center
    HomeAppsAlignmentVertical.Bottom -> Arrangement.Bottom
}
