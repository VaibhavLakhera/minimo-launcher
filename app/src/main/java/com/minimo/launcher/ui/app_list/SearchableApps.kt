package com.minimo.launcher.ui.app_list

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.snapshotFlow
import com.minimo.launcher.data.PreferenceHelper
import com.minimo.launcher.data.SearchPreferences
import com.minimo.launcher.ui.entities.AppInfo
import com.minimo.launcher.utils.AppUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

data class SearchableAppsState(
    /** The apps to list: those matching the search, and only the selected ones if asked for. */
    val shownApps: List<AppInfo> = emptyList(),
    /** How many of all the apps are selected, whatever the search. */
    val selectedCount: Int = 0,
    val showSelectedOnly: Boolean = false,
    /** Null until loaded; the search bar waits for it, so it never changes its look. */
    val searchPreferences: SearchPreferences? = null
)

/** A list of [apps] with a search bar, for the screens that pick, favourite or hide apps. */
@Stable
class SearchableApps(
    scope: CoroutineScope,
    apps: Flow<List<AppInfo>>,
    preferenceHelper: PreferenceHelper,
    appUtils: AppUtils,
    private val isSelected: (AppInfo) -> Boolean = { false }
) {
    val searchState = TextFieldState()
    private val showSelectedOnly = MutableStateFlow(false)

    val state: StateFlow<SearchableAppsState> = combine(
        // The search bar shows without waiting for the apps.
        apps.onStart { emit(emptyList()) },
        preferenceHelper.getSearchPreferencesFlow(),
        snapshotFlow { searchState.text.toString().trim() },
        showSelectedOnly
    ) { allApps, preferences, searchText, selectedOnly ->
        val selectedApps = allApps.filter(isSelected)
        SearchableAppsState(
            shownApps = appUtils.getAppsWithSearch(
                searchText = searchText,
                apps = if (selectedOnly) selectedApps else allApps,
                searchMode = preferences.searchMode
            ),
            selectedCount = selectedApps.size,
            showSelectedOnly = selectedOnly,
            searchPreferences = preferences
        )
    }.stateIn(scope, SharingStarted.Eagerly, SearchableAppsState())

    fun toggleSelectedOnly() = showSelectedOnly.update { !it }
}
