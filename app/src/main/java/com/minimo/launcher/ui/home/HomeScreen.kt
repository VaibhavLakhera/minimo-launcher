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
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.minimo.launcher.data.IconTarget
import com.minimo.launcher.ui.components.rememberCurrentDateTime
import com.minimo.launcher.ui.entities.AppInfo
import com.minimo.launcher.ui.home.components.ApplySystemBarIconColor
import com.minimo.launcher.ui.home.components.HomeBody
import com.minimo.launcher.ui.home.components.LauncherDialogs
import com.minimo.launcher.ui.home.components.WeatherDetailSheet
import com.minimo.launcher.ui.home.components.WhatsNewDialog
import com.minimo.launcher.ui.home.components.WidgetEditBar
import com.minimo.launcher.ui.home.components.launcherTextColor
import com.minimo.launcher.ui.home.components.useDarkIconsOnSurface
import com.minimo.launcher.ui.home.components.useDarkLauncherIcons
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
    onAddWidgetClick: () -> Unit,
    onChangeIconClick: (IconTarget) -> Unit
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
    LaunchedEffect(state.prefs.showWeatherWidget, lifecycleOwner) {
        if (state.prefs.showWeatherWidget) {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                viewModel.refreshWeatherWhileShown()
            }
        }
    }

    // Screen time is counted each time Home is resumed, and again when the day changes while it
    // stays shown, so it starts from 0 at midnight.
    val today = rememberCurrentDateTime(
        enabled = state.prefs.showScreenTimeWidget,
        updateEveryMinute = false
    )
    LaunchedEffect(state.prefs.showScreenTimeWidget, lifecycleOwner, today) {
        if (state.prefs.showScreenTimeWidget) {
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

    val useDarkIconsOnSurface = useDarkIconsOnSurface()
    val useDarkLauncherIcons =
        useDarkLauncherIcons(enableWallpaper, state.prefs.lightTextOnWallpaper)

    if (active) {
        ApplySystemBarIconColor(useDarkLauncherIcons, navigationBarOnly = true)
    }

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
                        .pointerInput(state.prefs.doubleTapToLock, onSettingsClick) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (state.prefs.doubleTapToLock) {
                                        context.lockScreen()
                                    }
                                },
                                onLongPress = {
                                    viewModel.collapseAllFolders()
                                    onSettingsClick()
                                }
                            )
                        }
                        .horizontalSwipes(onSwipe = viewModel::onHorizontalSwipe)
                }
            )
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            // Ripples take the content colour, which would stay black over a transparent container.
            contentColor = launcherTextColor(
                state.prefs.enableWallpaper,
                state.prefs.lightTextOnWallpaper
            ),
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
                    useDarkBottomSheetStatusBarIcons = useDarkLauncherIcons,
                    useDarkBottomSheetNavigationBarIcons = useDarkIconsOnSurface,
                    onDeleteShortcutClick = { shortcutToDelete = it },
                    onChangeIconClick = onChangeIconClick,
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

    LauncherDialogs(
        state = state,
        viewModel = viewModel,
        shortcutToDelete = shortcutToDelete,
        onDismissDeleteShortcut = { shortcutToDelete = null },
        statusBarVisible = statusBarVisible,
        navigationBarVisible = navigationBarVisible,
        useDarkStatusBarIcons = useDarkLauncherIcons,
        useDarkNavigationBarIcons = useDarkIconsOnSurface
    )

    if (showWeatherSheet && state.prefs.showWeatherWidget) {
        WeatherDetailSheet(
            weatherState = viewModel.weatherState,
            statusBarVisible = statusBarVisible,
            navigationBarVisible = navigationBarVisible,
            useDarkStatusBarIcons = useDarkLauncherIcons,
            useDarkNavigationBarIcons = useDarkIconsOnSurface,
            onRefresh = viewModel::onRefreshWeather,
            onSettingsClick = {
                showWeatherSheet = false
                onWeatherSettingsClick()
            },
            onDismiss = { showWeatherSheet = false }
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
