package com.minimo.launcher.ui.home.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.minimo.launcher.R
import com.minimo.launcher.ui.components.ShadowedIcon
import com.minimo.launcher.ui.theme.Dimens

@Composable
fun AppDrawerSearch(
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester,
    searchState: TextFieldState,
    searchBarBorderPercent: Int,
    searchBarBackground: Boolean,
    onKeyboardDone: (() -> Unit)? = null,
    onSettingsClick: () -> Unit,
    showSettingsIcon: Boolean = true,
    wallpaperContentColor: Color? = null,
    wallpaperTextShadow: Shadow? = null
) {
    val settingsIconColor = wallpaperContentColor ?: MaterialTheme.colorScheme.onSurface

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        SearchItem(
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester),
            searchState = searchState,
            searchBarBorderPercent = searchBarBorderPercent,
            searchBarBackground = searchBarBackground,
            onKeyboardDone = onKeyboardDone,
            endPadding = if (showSettingsIcon) 0.dp else Dimens.APP_HORIZONTAL_SPACING,
            wallpaperContentColor = wallpaperContentColor,
            wallpaperTextShadow = wallpaperTextShadow
        )
        if (showSettingsIcon) {
            IconButton(
                onClick = onSettingsClick
            ) {
                ShadowedIcon(
                    iconRes = R.drawable.ic_settings,
                    size = 24.dp,
                    tint = settingsIconColor,
                    shadow = wallpaperTextShadow,
                    contentDescription = stringResource(R.string.settings)
                )
            }
        }
    }
}
