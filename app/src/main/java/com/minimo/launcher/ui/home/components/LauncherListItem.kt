package com.minimo.launcher.ui.home.components

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.minimo.launcher.R
import com.minimo.launcher.data.IconTarget
import com.minimo.launcher.ui.entities.AppInfo
import com.minimo.launcher.ui.home.HomeViewModel
import com.minimo.launcher.ui.home.LauncherRow
import com.minimo.launcher.ui.home.PRIVATE_SPACE_ROW_ID
import com.minimo.launcher.ui.theme.Dimens
import com.minimo.launcher.utils.LoadedAppIcon
import com.minimo.launcher.utils.canUninstallApp
import com.minimo.launcher.utils.findActivity
import com.minimo.launcher.utils.launchAppInfo
import com.minimo.launcher.utils.uninstallApp

/** Changes when visible icons must load again. Lists without icons do not recompose for it. */
@Composable
internal fun iconCacheRevision(viewModel: HomeViewModel, showIcons: Boolean): Int =
    if (showIcons) viewModel.iconCacheRevision.collectAsStateWithLifecycle().value else 0

/** The icon of a row, loaded again when one of [keys] changes. Null without icons. */
@Composable
private fun rememberRowIcon(
    showIcon: Boolean,
    vararg keys: Any?,
    cached: () -> LoadedAppIcon?,
    load: suspend () -> LoadedAppIcon?
): LoadedAppIcon? {
    // Start from the cache so a row scrolling into view shows its icon in the first frame, not an
    // empty placeholder.
    var icon by remember { mutableStateOf(if (showIcon) cached() else null) }
    LaunchedEffect(showIcon, *keys) { icon = if (showIcon) load() else null }
    return icon
}

@Composable
fun LauncherListItem(
    modifier: Modifier,
    row: LauncherRow,
    style: LauncherItemStyle,
    viewModel: HomeViewModel,
    // Resolved once by the list, so rows do not each look it up.
    context: Context,
    home: Boolean,
    iconCacheRevision: Int,
    onBeforeInteraction: () -> Unit = {},
    onDeleteShortcut: (AppInfo) -> Unit,
    onChangeIcon: (IconTarget) -> Unit
) {
    val textSize = style.textSize
    val verticalPadding = style.verticalPadding
    val showIcon = style.showIcon
    val iconAlignment = style.iconAlignment
    val arrangement = style.arrangement
    val iconScale = style.iconScale
    val textColor = style.textColor
    val textShadow = style.textShadow
    val statusBarVisible = style.statusBarVisible
    val navigationBarVisible = style.navigationBarVisible
    val useDarkStatusBarIcons = style.useDarkStatusBarIcons
    val useDarkNavigationBarIcons = style.useDarkNavigationBarIcons
    val iconSizePx = style.iconSizePx
    when (row) {
        is LauncherRow.Folder -> {
            val folder = row.info.folder
            val icon = rememberRowIcon(
                showIcon, folder.customIcon, style.folderIcon, iconSizePx, iconCacheRevision,
                cached = { viewModel.cachedFolderIcon(folder, style.folderIcon, iconSizePx) },
                load = { viewModel.loadFolderIcon(folder, style.folderIcon, iconSizePx) }
            )
            FolderNameItem(
                modifier = modifier,
                info = row.info,
                appsArrangement = arrangement,
                textSize = textSize,
                verticalPadding = verticalPadding,
                compactTouchArea = style.compactTouchArea,
                showIcon = showIcon,
                icon = icon,
                iconAlignment = iconAlignment,
                iconSizeScale = iconScale,
                textColor = textColor,
                textShadow = textShadow,
                statusBarVisible = statusBarVisible,
                navigationBarVisible = navigationBarVisible,
                useDarkStatusBarIcons = useDarkStatusBarIcons,
                useDarkNavigationBarIcons = useDarkNavigationBarIcons,
                onToggleExpanded = {
                    onBeforeInteraction(); viewModel.toggleFolderExpanded(folder.id)
                },
                onLongClick = onBeforeInteraction,
                onToggleFavourite = { viewModel.toggleFolderFavourite(folder.id) },
                onRename = { viewModel.showRenameFolder(folder) },
                onChangeIcon = if (style.canChangeIcon) {
                    { onChangeIcon(IconTarget.Folder(folder.id)) }
                } else {
                    null
                },
                onDelete = { viewModel.showDeleteFolder(folder) }
            )
        }

        is LauncherRow.PrivateSpace -> {
            val activity = context.findActivity()
            PrivateSpaceItem(
                modifier = modifier,
                section = row.section,
                appsArrangement = arrangement,
                textSize = textSize,
                verticalPadding = verticalPadding,
                compactTouchArea = style.compactTouchArea,
                showIcon = showIcon,
                iconAlignment = iconAlignment,
                iconSizeScale = iconScale,
                textColor = textColor,
                textShadow = textShadow,
                statusBarVisible = statusBarVisible,
                navigationBarVisible = navigationBarVisible,
                useDarkStatusBarIcons = useDarkStatusBarIcons,
                useDarkNavigationBarIcons = useDarkNavigationBarIcons,
                onClick = { onBeforeInteraction(); viewModel.onPrivateSpaceClick() },
                onLongClick = onBeforeInteraction,
                onLock = viewModel::onLockPrivateSpaceClick,
                onInstallApps = { activity?.let(viewModel::onPrivateSpaceInstallAppsClick) },
                onAddFiles = viewModel::onPrivateSpaceAddFilesClick,
                onSettings = { activity?.let(viewModel::onPrivateSpaceSettingsClick) }
            )
        }

        is LauncherRow.Empty -> Text(
            stringResource(R.string.folder_no_apps),
            modifier = modifier
                .fillMaxWidth()
                .padding(
                    horizontal = Dimens.APP_HORIZONTAL_SPACING + 16.dp,
                    vertical = verticalPadding
                ),
            color = textColor,
            fontSize = textSize,
            style = LocalTextStyle.current.copy(shadow = textShadow),
            textAlign = when (arrangement) {
                Arrangement.Center -> TextAlign.Center
                Arrangement.End -> TextAlign.End
                else -> TextAlign.Start
            }
        )

        is LauncherRow.App -> {
            val app = row.app
            val icon = rememberRowIcon(
                showIcon, app.id, app.customIcon, style.iconPack, iconSizePx, iconCacheRevision,
                cached = { viewModel.cachedAppIcon(app, style.iconPack, iconSizePx) },
                load = { viewModel.loadAppIcon(app, style.iconPack, iconSizePx) }
            )
            AppNameItem(
                modifier = modifier.padding(horizontal = if (row.parentFolderId != null) 16.dp else 0.dp),
                appName = app.name,
                isFavourite = app.isFavourite,
                isHidden = app.isHidden,
                isShortcut = app.isShortcut,
                // Inside the expanded private space every app is private, so the badge adds nothing.
                badgeRes = if (row.parentFolderId == PRIVATE_SPACE_ROW_ID) {
                    null
                } else {
                    app.profileType.badgeRes
                },
                // Home and folders stay visible while private space is locked.
                canAddToFavourites = !app.isPrivateSpace,
                appsArrangement = arrangement,
                textSize = textSize,
                showNotificationDot = app.showNotificationDot,
                compactTouchArea = style.compactTouchArea,
                showAppIcon = showIcon,
                showLabel = style.showAppLabel,
                appIcon = icon,
                appIconSizeScale = iconScale,
                appIconAlignment = iconAlignment,
                verticalPadding = verticalPadding,
                textColor = textColor,
                shadow = textShadow,
                bottomSheetStatusBarVisible = statusBarVisible,
                bottomSheetNavigationBarVisible = navigationBarVisible,
                useDarkBottomSheetStatusBarIcons = useDarkStatusBarIcons,
                useDarkBottomSheetNavigationBarIcons = useDarkNavigationBarIcons,
                onClick = { onBeforeInteraction(); viewModel.onAppLaunchRequest(app) },
                onLongClick = onBeforeInteraction,
                onToggleFavouriteClick = { viewModel.onToggleFavouriteAppClick(app) },
                onRenameClick = { viewModel.onRenameAppClick(app) },
                onChangeIconClick = if (style.canChangeIcon) {
                    { onChangeIcon(IconTarget.App(app.preferenceTarget)) }
                } else {
                    null
                },
                onToggleHideClick = { viewModel.onToggleHideClick(app) },
                onAppInfoClick = { context.launchAppInfo(app) },
                onLaunchDelayClick = { viewModel.onLaunchDelayClick(app) },
                canUninstall = { context.canUninstallApp(app) },
                onUninstallClick = { context.uninstallApp(app) },
                onDeleteShortcutClick = { onDeleteShortcut(app) },
                folderId = app.folderId,
                onFolderClick = if (app.isPrivateSpace) {
                    null
                } else {
                    { viewModel.showFolderPicker(app, fromHome = home) }
                },
                onRemoveFromFolderClick = { viewModel.removeFromFolder(app) }
            )
        }
    }
}
