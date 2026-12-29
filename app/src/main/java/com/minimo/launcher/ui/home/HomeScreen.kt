package com.minimo.launcher.ui.home

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.minimo.launcher.R
import com.minimo.launcher.ui.components.RenameDialog
import com.minimo.launcher.ui.components.rememberCurrentDateTime
import com.minimo.launcher.ui.entities.AppInfo
import com.minimo.launcher.ui.home.components.AppLaunchConfirmationDialog
import com.minimo.launcher.ui.home.components.FolderDialogs
import com.minimo.launcher.ui.home.components.HomeBody
import com.minimo.launcher.ui.home.components.LaunchDelayDialog
import com.minimo.launcher.ui.home.components.WeatherDetailSheet
import com.minimo.launcher.ui.home.components.WhatsNewDialog
import com.minimo.launcher.ui.home.components.WidgetEditBar
import com.minimo.launcher.ui.settings.widgets.RemoveWidgetDialog
import com.minimo.launcher.ui.settings.widgets.WidgetsViewModel
import com.minimo.launcher.utils.lockScreen
import com.minimo.launcher.utils.showNotificationDrawer

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    drawerState: LauncherDrawerState,
    // False while the App Drawer is in front; shared dialogs and system bar colours then belong to it.
    active: Boolean,
    enableWallpaper: Boolean,
    statusBarVisible: Boolean,
    navigationBarVisible: Boolean,
    onSettingsClick: () -> Unit,
    onSupporterClick: () -> Unit,
    onWeatherSettingsClick: () -> Unit,
    onScreenTimeDetailsClick: () -> Unit,
    widgetsViewModel: WidgetsViewModel,
    onAddWidgetClick: () -> Unit
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val widgetsState by widgetsViewModel.state.collectAsStateWithLifecycle()
    val editingWidgets = widgetsState.editing
    val homeLazyListState = rememberLazyListState()
    var shortcutToDelete by remember { mutableStateOf<AppInfo?>(null) }
    var showWeatherSheet by rememberSaveable { mutableStateOf(false) }
    var widgetIdToRemove by rememberSaveable { mutableStateOf<Int?>(null) }

    // The weather is checked each time Home is resumed, and fetched if due: no background work.
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(state.showWeatherWidget, lifecycleOwner) {
        if (state.showWeatherWidget) {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                viewModel.refreshWeatherWhileShown()
            }
        }
    }

    // Screen time is counted each time Home is resumed, and again when the day changes while it
    // stays shown, so it starts from 0 at midnight.
    val today = rememberCurrentDateTime(
        enabled = state.showScreenTimeWidget,
        updateEveryMinute = false
    )
    LaunchedEffect(state.showScreenTimeWidget, lifecycleOwner, today) {
        if (state.showScreenTimeWidget) {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                viewModel.refreshScreenTime()
            }
        }
    }

    val nestedScrollConnection = rememberHomeSwipeConnection(
        drawerState = drawerState,
        listState = homeLazyListState,
        // Home's folders are closed by the time the drawer is left again.
        onDrawerOpen = viewModel::collapseAllFolders,
        onShadeSwipe = context::showNotificationDrawer
    )

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { widgetsViewModel.onHomeResumed() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        widgetsViewModel.onHomeStopped(
            changingConfigurations = (context as? Activity)?.isChangingConfigurations == true
        )
    }
    BackHandler(enabled = editingWidgets) { widgetsViewModel.stopEditing() }

    val systemNavigationHeight =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val safeDrawingTop =
        WindowInsets.statusBars.union(WindowInsets.displayCutout)
    val surfaceColor = MaterialTheme.colorScheme.surface

    val useDarkIconsOnSurface = useDarkIconsOnColor(surfaceColor)
    val useDarkNavigationIcons = shouldUseDarkNavigationIcons(
        enableWallpaper = enableWallpaper,
        lightTextOnWallpaper = state.lightTextOnWallpaper,
        useDarkIconsOnSurface = useDarkIconsOnSurface
    )

    if (active) {
        ApplyNavigationBarIconColor(useDarkNavigationIcons)
    }

    val useDarkBottomSheetStatusBarIcons =
        shouldUseDarkStatusBarIcons(
            enableWallpaper = enableWallpaper,
            lightTextOnWallpaper = state.lightTextOnWallpaper,
            useDarkIconsOnSurface = useDarkIconsOnSurface
        )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(safeDrawingTop)
            .then(
                // Home's own gestures would get in the way of dragging widgets.
                if (editingWidgets) {
                    Modifier
                } else {
                    Modifier
                        .pointerInput(state.doubleTapToLock, onSettingsClick) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (state.doubleTapToLock) {
                                        context.lockScreen()
                                    }
                                },
                                onLongPress = {
                                    viewModel.collapseAllFolders()
                                    onSettingsClick()
                                }
                            )
                        }
                        .horizontalSwipes(
                            windowWidthPx = LocalWindowInfo.current.containerSize.width,
                            onSwipe = viewModel::onHorizontalSwipe
                        )
                }
            )
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            // Ripples take the content colour, which would stay black over a transparent container.
            contentColor = when {
                !state.enableWallpaper -> MaterialTheme.colorScheme.onSurface
                state.lightTextOnWallpaper -> Color.White
                else -> Color.Black
            },
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { paddingValues ->
            if (state.initialLoaded) {
                HomeBody(
                    paddingValues = paddingValues,
                    state = state,
                    viewModel = viewModel,
                    homeLazyListState = homeLazyListState,
                    nestedScrollConnection = nestedScrollConnection,
                    systemNavigationHeight = systemNavigationHeight,
                    statusBarVisible = statusBarVisible,
                    navigationBarVisible = navigationBarVisible,
                    useDarkBottomSheetStatusBarIcons = useDarkBottomSheetStatusBarIcons,
                    useDarkBottomSheetNavigationBarIcons = useDarkIconsOnSurface,
                    onDeleteShortcutClick = { shortcutToDelete = it },
                    onWeatherClick = { showWeatherSheet = true },
                    onScreenTimeDetailsClick = onScreenTimeDetailsClick,
                    widgetsViewModel = widgetsViewModel,
                    widgetsState = widgetsState,
                    onRemoveWidgetRequest = { widgetIdToRemove = it },
                    active = active
                )
            }
        }

        if (editingWidgets) {
            WidgetEditBar(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = systemNavigationHeight),
                selected = widgetsState.selected,
                onAddClick = onAddWidgetClick,
                onConfigureClick = { widgetsViewModel.onReconfigure(it.id) },
                onRemoveClick = { widgetIdToRemove = it.id },
                onDoneClick = widgetsViewModel::stopEditing
            )
        }
    }

    if (!active) return

    widgetsState.widgets.firstOrNull { it.id == widgetIdToRemove }?.let { widget ->
        RemoveWidgetDialog(
            widget = widget,
            onConfirm = {
                widgetIdToRemove = null
                widgetsViewModel.onRemove(widget.id)
            },
            onDismiss = { widgetIdToRemove = null }
        )
    }

    FolderDialogs(
        state, viewModel, statusBarVisible, navigationBarVisible,
        useDarkBottomSheetStatusBarIcons, useDarkIconsOnSurface
    )

    if (state.renameAppDialog != null) {
        val app = state.renameAppDialog!!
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

    if (showWeatherSheet && state.showWeatherWidget) {
        WeatherDetailSheet(
            weatherState = viewModel.weatherState,
            statusBarVisible = statusBarVisible,
            navigationBarVisible = navigationBarVisible,
            useDarkStatusBarIcons = useDarkBottomSheetStatusBarIcons,
            useDarkNavigationBarIcons = useDarkIconsOnSurface,
            onRefresh = viewModel::onRefreshWeather,
            onSettingsClick = {
                showWeatherSheet = false
                onWeatherSettingsClick()
            },
            onDismiss = { showWeatherSheet = false }
        )
    }

    shortcutToDelete?.let { shortcut ->
        DeleteShortcutConfirmationDialog(
            onConfirm = {
                shortcutToDelete = null
                viewModel.onConfirmDeleteShortcut(shortcut)
            },
            onDismiss = { shortcutToDelete = null }
        )
    }

    state.whatsNewDescription?.let { description ->
        WhatsNewDialog(
            description = description,
            onSupporterClick = {
                viewModel.onDismissWhatsNew()
                onSupporterClick()
            },
            onDismiss = viewModel::onDismissWhatsNew
        )
    }
}

@Composable
fun DeleteShortcutConfirmationDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(stringResource(R.string.delete_shortcut_confirmation)) },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text(stringResource(R.string.delete))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
private fun ApplyNavigationBarIconColor(useDarkNavigationIcons: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, useDarkNavigationIcons) {
        if (!view.isInEditMode) {
            val window = (view.context as Activity).window
            // In Android's API, "light navigation bars" means dark nav icons.
            WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars =
                useDarkNavigationIcons
        }
        onDispose { }
    }
}

private fun shouldUseDarkNavigationIcons(
    enableWallpaper: Boolean,
    lightTextOnWallpaper: Boolean,
    useDarkIconsOnSurface: Boolean
): Boolean {
    return if (enableWallpaper) !lightTextOnWallpaper else useDarkIconsOnSurface
}

private fun shouldUseDarkStatusBarIcons(
    enableWallpaper: Boolean,
    lightTextOnWallpaper: Boolean,
    useDarkIconsOnSurface: Boolean
): Boolean {
    return if (enableWallpaper) !lightTextOnWallpaper else useDarkIconsOnSurface
}

private fun useDarkIconsOnColor(color: Color): Boolean = color.luminance() > 0.5f
