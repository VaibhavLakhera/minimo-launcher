package com.minimo.launcher.ui.app_list

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.minimo.launcher.data.SearchPreferences
import com.minimo.launcher.ui.home.components.SearchItem

/** The search bar of an app list, shown once its [preferences] are loaded. */
@Composable
fun AppSearchBar(preferences: SearchPreferences?, searchState: TextFieldState) {
    if (preferences == null) return
    SearchItem(
        modifier = Modifier.fillMaxWidth(),
        searchState = searchState,
        searchBarBorderPercent = preferences.searchBarBorderPercent,
        searchBarBackground = preferences.searchBarBackground
    )
}
