package com.minimo.launcher.ui.settings.widgets

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.minimo.launcher.data.PreferenceHelper
import com.minimo.launcher.data.SearchPreferences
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
    val apps: List<WidgetApp>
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
        WidgetPickerState(preferences, search(apps, searchText, preferences))
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** An app that matches keeps all its widgets; otherwise only its matching widgets stay. */
    private fun search(
        apps: List<WidgetApp>,
        searchText: String,
        preferences: SearchPreferences
    ): List<WidgetApp> {
        if (searchText.isEmpty()) return apps
        val matches = StringUtils.appSearchMatcher(searchText, preferences.searchMode)
        return apps.mapNotNull { app ->
            if (matches(app.name)) return@mapNotNull app
            app.providers.filter { matches(it.label) }
                .takeIf { it.isNotEmpty() }
                ?.let { app.copy(providers = it) }
        }
    }
}
