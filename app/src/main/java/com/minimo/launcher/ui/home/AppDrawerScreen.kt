package com.minimo.launcher.ui.home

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.minimo.launcher.data.IconTarget
import com.minimo.launcher.ui.entities.AppInfo
import com.minimo.launcher.ui.home.components.AppDrawerFastScroller
import com.minimo.launcher.ui.home.components.AppDrawerSearch
import com.minimo.launcher.ui.home.components.ApplySystemBarIconColor
import com.minimo.launcher.ui.home.components.LauncherDialogs
import com.minimo.launcher.ui.home.components.LauncherListItem
import com.minimo.launcher.ui.home.components.MinimoSettingsItem
import com.minimo.launcher.ui.home.components.iconCacheRevision
import com.minimo.launcher.ui.home.components.launcherTextColor
import com.minimo.launcher.ui.home.components.launcherTextShadow
import com.minimo.launcher.ui.home.components.rememberLauncherItemStyle
import com.minimo.launcher.ui.home.components.useDarkIconsOnSurface
import com.minimo.launcher.ui.home.components.useDarkLauncherIcons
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
    onSettingsClick: () -> Unit,
    onChangeIconClick: (IconTarget) -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val iconCacheRevision =
        iconCacheRevision(viewModel, showIcons = state.prefs.showAppIconInDrawer)
    val allAppsLazyListState = rememberLazyListState()
    var shortcutToDelete by remember { mutableStateOf<AppInfo?>(null) }
    val searchVisible = state.searchPreferencesLoaded && !state.prefs.hideAppDrawerSearch
    val bottomSearchVisible = searchVisible && state.prefs.drawerSearchBarAtBottom

    val keyboard = rememberDrawerKeyboard(drawerState)
    AutoOpenDrawerKeyboard(
        keyboard = keyboard,
        drawerState = drawerState,
        searchVisible = searchVisible,
        autoOpen = state.prefs.autoOpenKeyboardAllApps,
        delayMillis = state.prefs.keyboardOpenDelay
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

    val enableWallpaper = state.prefs.enableWallpaperOnDrawer
    val surfaceColor = MaterialTheme.colorScheme.surface
    val useDarkIconsOnSurface = useDarkIconsOnSurface()

    if (active) {
        ApplySystemBarIconColor(
            useDarkIcons = useDarkLauncherIcons(enableWallpaper, state.prefs.lightTextOnWallpaper),
            navigationBarOnly = false
        )
    }

    val textColor = launcherTextColor(enableWallpaper, state.prefs.lightTextOnWallpaper)
    val textShadow = launcherTextShadow(enableWallpaper, state.prefs.lightTextOnWallpaper)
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
        state.prefs.enableFastScroller &&
                state.searchText.isBlank() &&
                state.filteredAllApps.isNotEmpty()
    val fastScrollerContentPadding = if (state.prefs.enableFastScroller) 40.dp else 0.dp
    val fastScrollerAtStart = state.prefs.fastScrollerAlignment == FastScrollerAlignment.Left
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
    val showSettingsIcon = !state.prefs.hideSettingsIcon
    val onKeyboardDone: (() -> Unit)? = if (state.prefs.keyboardDoneOpensFirstApp) {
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

            if (searchVisible && !state.prefs.drawerSearchBarAtBottom) {
                AppDrawerSearch(
                    focusRequester = keyboard.focusRequester,
                    searchState = viewModel.searchState,
                    searchBarBorderPercent = state.prefs.searchBarBorderPercent,
                    searchBarBackground = state.prefs.searchBarBackground,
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
                                onDeleteShortcut = { shortcutToDelete = it },
                                onChangeIcon = onChangeIconClick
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
                        indicatorColor = textColor,
                        indicatorTextColor = if (enableWallpaper) {
                            if (state.prefs.lightTextOnWallpaper) Color.Black else Color.White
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
                    searchBarBorderPercent = state.prefs.searchBarBorderPercent,
                    searchBarBackground = state.prefs.searchBarBackground,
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

    LauncherDialogs(
        state = state,
        viewModel = viewModel,
        shortcutToDelete = shortcutToDelete,
        onDismissDeleteShortcut = { shortcutToDelete = null },
        statusBarVisible = statusBarVisible,
        navigationBarVisible = navigationBarVisible,
        useDarkStatusBarIcons = useDarkIconsOnSurface,
        useDarkNavigationBarIcons = useDarkIconsOnSurface
    )
}
