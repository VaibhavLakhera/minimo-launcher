package com.minimo.launcher.ui.settings.customisation.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.minimo.launcher.R
import com.minimo.launcher.ui.home.components.SearchItem
import com.minimo.launcher.utils.Constants

@Composable
fun SearchBarBorderSlider(
    searchBarBorderPercent: Int,
    searchBarBackground: Boolean,
    onSearchBarBorderPercentChanged: (Int) -> Unit
) {
    SettingsSlider(
        title = stringResource(R.string.search_bar_border),
        value = searchBarBorderPercent,
        onValueChange = onSearchBarBorderPercentChanged,
        valueRange = Constants.SEARCH_BAR_BORDER_PERCENT_RANGE,
        steps = 49,
        valueLabel = "$searchBarBorderPercent%"
    )

    Spacer(modifier = Modifier.height(8.dp))

    SearchItem(
        modifier = Modifier.fillMaxWidth(),
        searchState = rememberTextFieldState(),
        searchBarBorderPercent = searchBarBorderPercent,
        searchBarBackground = searchBarBackground,
        enabled = false
    )
}
