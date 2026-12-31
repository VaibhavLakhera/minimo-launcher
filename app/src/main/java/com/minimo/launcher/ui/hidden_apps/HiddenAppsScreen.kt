package com.minimo.launcher.ui.hidden_apps

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.minimo.launcher.R
import com.minimo.launcher.ui.app_list.ToggleAppsScreen
import com.minimo.launcher.ui.entities.AppInfo
import com.minimo.launcher.utils.launchApp
import com.minimo.launcher.utils.startShortcut

@Composable
fun HiddenAppsScreen(
    viewModel: HiddenAppsViewModel,
    onBackClick: () -> Unit
) {
    val state by viewModel.apps.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showInfoDialog by remember { mutableStateOf(false) }

    ToggleAppsScreen(
        title = stringResource(R.string.hidden_apps),
        selectedOnlyLabel = stringResource(R.string.hidden_only),
        apps = viewModel.apps,
        state = state,
        isSelected = AppInfo::isHidden,
        onToggleClick = viewModel::onToggleHiddenAppClick,
        onBackClick = onBackClick,
        onLongClick = { appInfo ->
            if (appInfo.isShortcut) {
                context.startShortcut(
                    appInfo.packageName,
                    appInfo.targetId,
                    appInfo.userHandle
                )
            } else {
                val launched = context.launchApp(
                    appInfo.packageName,
                    appInfo.targetId,
                    appInfo.userHandle
                )
                if (!launched) viewModel.onAppLaunchFailed(appInfo)
            }
        },
        actions = {
            IconButton(onClick = { showInfoDialog = true }) {
                Icon(
                    painter = painterResource(R.drawable.ic_info_outline),
                    contentDescription = null
                )
            }
        }
    )

    if (showInfoDialog) {
        AlertDialog(
            onDismissRequest = { showInfoDialog = false },
            text = {
                Text(
                    text = stringResource(R.string.hidden_apps_long_press_hint),
                    fontSize = 18.sp
                )
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showInfoDialog = false }) {
                    Text(
                        text = stringResource(R.string.cancel),
                        fontSize = 18.sp
                    )
                }
            }
        )
    }
}
