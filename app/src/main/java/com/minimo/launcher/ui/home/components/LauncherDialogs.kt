package com.minimo.launcher.ui.home.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.minimo.launcher.R
import com.minimo.launcher.ui.components.ConfirmDialog
import com.minimo.launcher.ui.components.RenameDialog
import com.minimo.launcher.ui.entities.AppInfo
import com.minimo.launcher.ui.home.HomeScreenState
import com.minimo.launcher.ui.home.HomeViewModel

/** The dialogs opened from an app or folder row. Only the screen in front shows them. */
@Composable
internal fun LauncherDialogs(
    state: HomeScreenState,
    viewModel: HomeViewModel,
    shortcutToDelete: AppInfo?,
    onDismissDeleteShortcut: () -> Unit,
    statusBarVisible: Boolean,
    navigationBarVisible: Boolean,
    useDarkStatusBarIcons: Boolean,
    useDarkNavigationBarIcons: Boolean
) {
    FolderDialogs(
        state, viewModel, statusBarVisible, navigationBarVisible,
        useDarkStatusBarIcons, useDarkNavigationBarIcons
    )

    state.renameAppDialog?.let { app ->
        RenameDialog(
            title = stringResource(
                if (app.isShortcut) R.string.rename_shortcut else R.string.rename_app
            ),
            label = stringResource(
                if (app.isShortcut) R.string.shortcut_name else R.string.app_name_label
            ),
            originalName = app.appName,
            currentName = app.name,
            onRenameClick = viewModel::onRenameApp,
            onCancelClick = viewModel::onDismissRenameAppDialog
        )
    }

    state.launchDelayDialog?.let { app ->
        LaunchDelayDialog(
            app = app,
            onSave = viewModel::onUpdateLaunchDelay,
            onDismiss = viewModel::onDismissLaunchDelayDialog
        )
    }

    state.launchConfirmDialog?.let { pendingLaunch ->
        AppLaunchConfirmationDialog(
            app = pendingLaunch.app,
            deadlineElapsedRealtimeMillis = pendingLaunch.deadlineElapsedRealtimeMillis,
            onLaunch = viewModel::onConfirmAppLaunch,
            onDismiss = viewModel::onDismissAppLaunch
        )
    }

    shortcutToDelete?.let { shortcut ->
        ConfirmDialog(
            text = stringResource(R.string.delete_shortcut_confirmation),
            confirmText = stringResource(R.string.delete),
            onConfirm = {
                onDismissDeleteShortcut()
                viewModel.onConfirmDeleteShortcut(shortcut)
            },
            onDismiss = onDismissDeleteShortcut
        )
    }
}
