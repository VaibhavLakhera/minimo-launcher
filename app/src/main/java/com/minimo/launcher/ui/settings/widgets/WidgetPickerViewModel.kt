package com.minimo.launcher.ui.settings.widgets

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.minimo.launcher.data.PreferenceHelper
import com.minimo.launcher.data.SearchPreferences
import com.minimo.launcher.utils.SearchMode
import com.minimo.launcher.utils.StringUtils
import com.minimo.launcher.widgets.WidgetApp
import com.minimo.launcher.widgets.WidgetRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class WidgetPickerState(
    val searchPreferences: SearchPreferences,
    val apps: List<WidgetApp>,
    val searching: Boolean
)

@HiltViewModel
class WidgetPickerViewModel @Inject constructor(
    repository: WidgetRepository,
    preferenceHelper: PreferenceHelper
) : ViewModel() {
    val searchState = TextFieldState()

    /** Null until the widgets are listed. */
    val state: StateFlow<WidgetPickerState?> = combine(
        repository.providersRevision.map { repository.loadWidgetApps() },
        preferenceHelper.getSearchPreferencesFlow(),
        snapshotFlow { searchState.text.toString().trim() }
    ) { apps, preferences, searchText ->
        WidgetPickerState(
            searchPreferences = preferences,
            apps = searchWidgets(apps, searchText, preferences.searchMode),
            searching = searchText.isNotEmpty()
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/**
 * The apps matching [searchText] by their name, or by a widget's name or description. An app that
 * matches by name keeps all its widgets; otherwise only its matching widgets stay.
 */
internal fun searchWidgets(
    apps: List<WidgetApp>,
    searchText: String,
    searchMode: SearchMode
): List<WidgetApp> {
    if (searchText.isEmpty()) return apps
    val matches = StringUtils.appSearchMatcher(searchText, searchMode)
    // A description is a sentence, so nobody searches for how it starts.
    val matchesText = StringUtils.appSearchMatcher(searchText, SearchMode.Contains)
    return apps.mapNotNull { app ->
        if (matches(app.name)) return@mapNotNull app
        app.providers.filter { matches(it.label) || it.description?.let(matchesText) == true }
            .takeIf { it.isNotEmpty() }
            ?.let { app.copy(providers = it) }
    }
}
