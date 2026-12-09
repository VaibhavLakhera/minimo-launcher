package com.minimo.launcher.ui.home

import android.app.Activity
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.minimo.launcher.R
import com.minimo.launcher.ui.components.RenameDialog
import com.minimo.launcher.ui.entities.AppInfo
import com.minimo.launcher.ui.home.components.AppDrawerFastScroller
import com.minimo.launcher.ui.home.components.AppDrawerSearch
import com.minimo.launcher.ui.home.components.AppLaunchConfirmationDialog
import com.minimo.launcher.ui.home.components.FolderDialogs
import com.minimo.launcher.ui.home.components.LaunchDelayDialog
import com.minimo.launcher.ui.home.components.LauncherListItem
import com.minimo.launcher.ui.home.components.MinimoSettingsItem
import com.minimo.launcher.ui.home.components.rememberLauncherItemStyle
import com.minimo.launcher.utils.Constants
import com.minimo.launcher.utils.FastScrollerAlignment
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun AppDrawerScreen(
    viewModel: HomeViewModel,
    drawerState: LauncherDrawerState,
    // False while Home is in front; shared dialogs and system bar colours then belong to it.
    active: Boolean,
    statusBarVisible: Boolean,
    navigationBarVisible: Boolean,
    onSettingsClick: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val iconCacheRevision by viewModel.iconCacheRevision.collectAsStateWithLifecycle()
    val allAppsLazyListState = rememberLazyListState()
    var shortcutToDelete by remember { mutableStateOf<AppInfo?>(null) }
    val searchVisible = state.searchPreferencesLoaded && !state.hideAppDrawerSearch
    val bottomSearchVisible = searchVisible && state.drawerSearchBarAtBottom

    val keyboard = rememberDrawerKeyboard(drawerState)
    AutoOpenDrawerKeyboard(
        keyboard = keyboard,
        drawerState = drawerState,
        searchVisible = searchVisible,
        autoOpen = state.autoOpenKeyboardAllApps,
        delayMillis = state.keyboardOpenDelay
    )

    DisposableEffect(Unit) {
        onDispose {
            keyboard.hideAndClearFocus()
            viewModel.onAppDrawerClosed()
        }
    }

    LaunchedEffect(viewModel) {
        // Launching an app also hides the keyboard before dropping focus, so it does not swap to
        // its plain layout mid-launch (and come back taller the next time search is tapped).
        viewModel.appLaunchEvent.collect { keyboard.hideThenClearFocus(always = true) }
    }

    LaunchedEffect(state.launchConfirmDialog?.deadlineElapsedRealtimeMillis) {
        if (state.launchConfirmDialog != null) {
            keyboard.hideThenClearFocus()
        }
    }

    LaunchedEffect(allAppsLazyListState) {
        snapshotFlow { allAppsLazyListState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { isScrolling ->
                if (isScrolling && allAppsLazyListState.canScrollBackward) {
                    keyboard.hideThenClearFocus()
                }
            }
    }

    val enableWallpaper = state.enableWallpaperOnDrawer
    val surfaceColor = MaterialTheme.colorScheme.surface
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val useDarkIconsOnSurface = useDarkIconsOnColor(surfaceColor)
    val useDarkSystemBarIcons = if (enableWallpaper) {
        !state.lightTextOnWallpaper
    } else {
        useDarkIconsOnSurface
    }

    if (active) {
        ApplySystemBarIconColor(useDarkSystemBarIcons)
    }

    val textColor = remember(
        enableWallpaper,
        state.lightTextOnWallpaper,
        onSurfaceColor
    ) {
        if (enableWallpaper) {
            if (state.lightTextOnWallpaper) Color.White else Color.Black
        } else {
            onSurfaceColor
        }
    }
    val textShadow = remember(enableWallpaper, state.lightTextOnWallpaper) {
        if (enableWallpaper && state.lightTextOnWallpaper) {
            Shadow(
                color = Color.Black.copy(alpha = 0.5f),
                offset = Offset(2f, 2f),
                blurRadius = 4f
            )
        } else {
            null
        }
    }
    val wallpaperContentColor = if (enableWallpaper) textColor else null

    val onSettingsClickState = rememberUpdatedState {
        keyboard.hideAndClearFocus()
        onSettingsClick()
    }
    // Only hide here: the drag may still be reversed, and closing drops focus itself.
    val nestedScrollConnection = rememberDrawerSwipeConnection(
        drawerState = drawerState,
        listState = allAppsLazyListState,
        onCloseDragStart = keyboard::hide
    )

    val drawerRows = remember(
        state.folders,
        state.filteredAllApps,
        state.searchText.isBlank(),
        state.privateSpaceSection
    ) {
        state.drawerRows
    }
    // Settings may return to a drawer scrolled away from the private space, so bring its row up.
    LaunchedEffect(state.privateSpaceScrollPending, drawerRows) {
        if (!state.privateSpaceScrollPending) return@LaunchedEffect
        val index = drawerRows.indexOfFirst { it is LauncherRow.PrivateSpace }
        if (index < 0) return@LaunchedEffect
        allAppsLazyListState.scrollToItem(index)
        viewModel.onPrivateSpaceScrolled()
    }
    // The letter scroller must skip folder headers, the private space and expanded members.
    val folderRowCount = drawerRows.size - state.filteredAllApps.size
    val showFastScroller =
        state.enableFastScroller && state.searchText.isBlank() && state.filteredAllApps.isNotEmpty()
    val fastScrollerContentPadding = if (state.enableFastScroller) 40.dp else 0.dp
    val fastScrollerAtStart = state.fastScrollerAlignment == FastScrollerAlignment.Left
    val startContentPadding = if (
        !fastScrollerAtStart && state.drawerAppsArrangementHorizontal == Arrangement.Start
    ) {
        0.dp
    } else {
        fastScrollerContentPadding
    }
    val endContentPadding = if (
        fastScrollerAtStart && state.drawerAppsArrangementHorizontal == Arrangement.End
    ) {
        0.dp
    } else {
        fastScrollerContentPadding
    }
    val showSettingsIcon = !state.hideSettingsIcon
    val onKeyboardDone: (() -> Unit)? = if (state.keyboardDoneOpensFirstApp) {
        {
            // With nothing to launch, the drawer stays with the keyboard hidden.
            keyboard.hideThenClearFocus()
            viewModel.onKeyboardDone()
        }
    } else {
        null
    }
    val onDrawerSettingsClick = onSettingsClickState.value
    val itemStyle = rememberLauncherItemStyle(
        state = state,
        home = false,
        textColor = textColor,
        textShadow = textShadow,
        statusBarVisible = statusBarVisible,
        navigationBarVisible = navigationBarVisible,
        useDarkStatusBarIcons = useDarkIconsOnSurface,
        useDarkNavigationBarIcons = useDarkIconsOnSurface
    )
    val context = LocalContext.current
    // One instance for every row, so rows can skip when only other state changed.
    val hideKeyboardBeforeInteraction: () -> Unit = remember(keyboard) {
        { keyboard.hideThenClearFocus() }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(
                    onLongPress = { onSettingsClickState.value() }
                )
            },
        containerColor = Color.Transparent,
        // Ripples take the content colour, which would stay black over a transparent container.
        contentColor = textColor,
        contentWindowInsets = if (bottomSearchVisible) {
            ScaffoldDefaults
                .contentWindowInsets
                .exclude(WindowInsets.navigationBars)
        } else {
            ScaffoldDefaults.contentWindowInsets
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .consumeWindowInsets(paddingValues)
                .windowInsetsPadding(keyboard.insets)
        ) {
            // For blank space at the top of the drawer screen.
            Spacer(modifier = Modifier.height(16.dp))

            if (searchVisible && !state.drawerSearchBarAtBottom) {
                AppDrawerSearch(
                    focusRequester = keyboard.focusRequester,
                    searchState = viewModel.searchState,
                    searchBarBorderPercent = state.searchBarBorderPercent,
                    searchBarBackground = state.searchBarBackground,
                    onKeyboardDone = onKeyboardDone,
                    showSettingsIcon = showSettingsIcon,
                    onSettingsClick = onDrawerSettingsClick,
                    wallpaperContentColor = wallpaperContentColor,
                    wallpaperTextShadow = textShadow
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f)
            ) {
                LazyColumn(
                    state = allAppsLazyListState,
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(nestedScrollConnection),
                    contentPadding = PaddingValues(
                        top = 16.dp,
                        bottom = 16.dp,
                        start = startContentPadding,
                        end = endContentPadding
                    ),
                    verticalArrangement = state.drawerAppsArrangementVertical
                ) {
                    items(
                        items = drawerRows,
                        key = { it.key },
                        contentType = { it.contentType }
                    ) { row ->
                        if (row is LauncherRow.App && row.app.packageName == Constants.MINIMO_SETTINGS_PACKAGE) {
                            MinimoSettingsItem(
                                modifier = Modifier.animateItem(),
                                horizontalArrangement = itemStyle.arrangement,
                                textSize = itemStyle.textSize,
                                onClick = onDrawerSettingsClick,
                                compactTouchArea = itemStyle.compactTouchArea,
                                verticalPadding = itemStyle.verticalPadding,
                                showAppIcon = itemStyle.showIcon,
                                appIconSizeScale = itemStyle.iconScale,
                                appIconAlignment = itemStyle.iconAlignment,
                                textColor = itemStyle.textColor,
                                textShadow = itemStyle.textShadow
                            )
                        } else {
                            LauncherListItem(
                                modifier = Modifier.animateItem(),
                                row = row,
                                style = itemStyle,
                                viewModel = viewModel,
                                context = context,
                                home = false,
                                iconCacheRevision = iconCacheRevision,
                                onBeforeInteraction = hideKeyboardBeforeInteraction,
                                onDeleteShortcut = { shortcutToDelete = it }
                            )
                        }
                    }
                }

                if (showFastScroller) {
                    AppDrawerFastScroller(
                        apps = state.filteredAllApps,
                        itemIndexOffset = folderRowCount,
                        listState = allAppsLazyListState,
                        modifier = Modifier.align(
                            if (fastScrollerAtStart) {
                                Alignment.CenterStart
                            } else {
                                Alignment.CenterEnd
                            }
                        ),
                        isAtStart = fastScrollerAtStart,
                        onInteractionStart = keyboard::hideThenClearFocus,
                        textColor = textColor,
                        textShadow = textShadow,
                        indicatorColor = if (enableWallpaper) {
                            textColor
                        } else {
                            onSurfaceColor
                        },
                        indicatorTextColor = if (enableWallpaper) {
                            if (state.lightTextOnWallpaper) Color.Black else Color.White
                        } else {
                            surfaceColor
                        }
                    )
                }
            }

            if (bottomSearchVisible) {
                AppDrawerSearch(
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(bottom = 8.dp),
                    focusRequester = keyboard.focusRequester,
                    searchState = viewModel.searchState,
                    searchBarBorderPercent = state.searchBarBorderPercent,
                    searchBarBackground = state.searchBarBackground,
                    onKeyboardDone = onKeyboardDone,
                    showSettingsIcon = showSettingsIcon,
                    onSettingsClick = onDrawerSettingsClick,
                    wallpaperContentColor = wallpaperContentColor,
                    wallpaperTextShadow = textShadow
                )
            }
        }
    }

    if (!active) return

    FolderDialogs(
        state, viewModel, statusBarVisible, navigationBarVisible,
        useDarkIconsOnSurface, useDarkIconsOnSurface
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

    shortcutToDelete?.let { shortcut ->
        DeleteShortcutConfirmationDialog(
            onConfirm = {
                shortcutToDelete = null
                viewModel.onConfirmDeleteShortcut(shortcut)
            },
            onDismiss = { shortcutToDelete = null }
        )
    }
}

@Composable
private fun ApplySystemBarIconColor(useDarkSystemBarIcons: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, useDarkSystemBarIcons) {
        if (!view.isInEditMode) {
            val window = (view.context as Activity).window
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = useDarkSystemBarIcons
            insetsController.isAppearanceLightNavigationBars = useDarkSystemBarIcons
        }
        onDispose { }
    }
}

private fun useDarkIconsOnColor(color: Color): Boolean = color.luminance() > 0.5f
