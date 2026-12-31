package com.minimo.launcher.ui.favourite_apps

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.minimo.launcher.R
import com.minimo.launcher.ui.app_list.ToggleAppsScreen
import com.minimo.launcher.ui.components.AppButton
import com.minimo.launcher.ui.entities.AppInfo
import com.minimo.launcher.ui.theme.Dimens

@Composable
fun FavouriteAppsScreen(
    viewModel: FavouriteAppsViewModel,
    onBackClick: () -> Unit,
    onReorderClick: () -> Unit
) {
    val state by viewModel.apps.state.collectAsStateWithLifecycle()

    ToggleAppsScreen(
        title = stringResource(R.string.favourite_apps),
        selectedOnlyLabel = stringResource(R.string.favourites_only),
        apps = viewModel.apps,
        state = state,
        isSelected = AppInfo::isFavourite,
        onToggleClick = viewModel::onToggleFavouriteAppClick,
        onBackClick = onBackClick,
        bottomContent = {
            AnimatedVisibility(
                visible = state.selectedCount > 1,
                enter = fadeIn() + slideInVertically(initialOffsetY = { it }),
                exit = fadeOut() + slideOutVertically(targetOffsetY = { it })
            ) {
                AppButton(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            top = 16.dp,
                            bottom = 8.dp,
                            start = Dimens.APP_HORIZONTAL_SPACING,
                            end = Dimens.APP_HORIZONTAL_SPACING
                        ),
                    onClick = onReorderClick,
                    text = stringResource(R.string.reorder_favourites)
                )
            }
        }
    )
}
