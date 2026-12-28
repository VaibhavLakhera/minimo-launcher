package com.minimo.launcher.ui.home.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.minimo.launcher.ui.components.TimeAndDateView
import com.minimo.launcher.ui.entities.AppInfo
import com.minimo.launcher.ui.home.HomeScreenState
import com.minimo.launcher.ui.home.HomeViewModel
import com.minimo.launcher.ui.settings.widgets.WidgetsState
import com.minimo.launcher.ui.settings.widgets.WidgetsViewModel
import com.minimo.launcher.ui.theme.Dimens
import com.minimo.launcher.utils.Constants
import com.minimo.launcher.utils.openDefaultCalendarApp
import com.minimo.launcher.utils.openDefaultClockApp
import com.minimo.launcher.utils.openDigitalWellbeing
import com.minimo.launcher.utils.openPowerUsageSummary

// Kept for the apps when the widgets would take up all of Home.
private val MIN_APPS_HEIGHT = 120.dp

@Composable
fun HomeBody(
    paddingValues: PaddingValues,
    state: HomeScreenState,
    viewModel: HomeViewModel,
    homeLazyListState: LazyListState,
    nestedScrollConnection: NestedScrollConnection,
    systemNavigationHeight: Dp,
    statusBarVisible: Boolean,
    navigationBarVisible: Boolean,
    useDarkBottomSheetStatusBarIcons: Boolean,
    useDarkBottomSheetNavigationBarIcons: Boolean,
    onDeleteShortcutClick: (AppInfo) -> Unit,
    onWeatherClick: () -> Unit,
    onScreenTimeDetailsClick: () -> Unit,
    widgetsViewModel: WidgetsViewModel,
    widgetsState: WidgetsState,
    widgetScrollState: ScrollState,
    widgetSwipeConnection: NestedScrollConnection,
    active: Boolean
) {
    val context = LocalContext.current
    val iconCacheRevision by viewModel.iconCacheRevision.collectAsStateWithLifecycle()
    val hasWeatherData by viewModel.hasWeatherData.collectAsStateWithLifecycle()

    fun launchPreferredApp(preference: String, fallback: () -> Unit) {
        if (!viewModel.onPreferenceAppLaunchRequest(preference)) {
            fallback()
        }
    }

    val onSurfaceColor = MaterialTheme.colorScheme.onSurface

    val textColor =
        remember(state.enableWallpaper, state.lightTextOnWallpaper, onSurfaceColor) {
            if (state.enableWallpaper) {
                if (state.lightTextOnWallpaper) Color.White else Color.Black
            } else {
                onSurfaceColor
            }
        }

    val textShadow = remember(state.enableWallpaper, state.lightTextOnWallpaper) {
        if (state.enableWallpaper && state.lightTextOnWallpaper) {
            Shadow(
                color = Color.Black.copy(alpha = 0.5f),
                offset = Offset(2f, 2f),
                blurRadius = 4f
            )
        } else {
            null
        }
    }

    val itemStyle = rememberLauncherItemStyle(
        state = state,
        home = true,
        textColor = textColor,
        textShadow = textShadow,
        statusBarVisible = statusBarVisible,
        navigationBarVisible = navigationBarVisible,
        useDarkStatusBarIcons = useDarkBottomSheetStatusBarIcons,
        useDarkNavigationBarIcons = useDarkBottomSheetNavigationBarIcons
    )

    val lazyColumnPadding = remember(systemNavigationHeight, paddingValues) {
        PaddingValues(
            bottom = max(systemNavigationHeight, paddingValues.calculateBottomPadding()) + 16.dp
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .consumeWindowInsets(paddingValues)
    ) {
        val showScreenTime = state.showScreenTimeWidget && state.screenTimeMinutes != null
        val showWeather = state.showWeatherWidget && hasWeatherData
        if (
            state.showHomeClock ||
            state.showBatteryLevel ||
            state.showScreenTimeWidget ||
            // No empty header while the weather has not loaded yet.
            showWeather
        ) {
            Column(
                modifier = Modifier
                    .inactiveWhile(widgetsState.editing)
                    .padding(
                        horizontal = Dimens.APP_HORIZONTAL_SPACING,
                        vertical = 16.dp
                    )
            ) {
                if (state.showHomeClock || state.showBatteryLevel) {
                    TimeAndDateView(
                        horizontalAlignment = state.homeClockAlignment,
                        showHomeClock = state.showHomeClock,
                        clockMode = state.homeClockMode,
                        timeTextSize = state.homeTimeTextSize,
                        dateTextSize = state.homeDateTextSize,
                        timeFont = state.homeTimeFont,
                        dateFormat = state.homeDateFormat,
                        timeFormat = state.timeFormat,
                        showBatteryLevel = state.showBatteryLevel,
                        textColor = textColor,
                        textShadow = textShadow,
                        onClockClick = {
                            launchPreferredApp(state.clockAppPreference) {
                                context.openDefaultClockApp()
                            }
                        },
                        onDateClick = {
                            launchPreferredApp(state.calendarAppPreference) {
                                context.openDefaultCalendarApp()
                            }
                        },
                        onBatteryClick = {
                            launchPreferredApp(state.batteryAppPreference) {
                                context.openPowerUsageSummary()
                            }
                        }
                    )
                }

                if (showScreenTime || showWeather) {
                    if (state.showHomeClock || state.showBatteryLevel) {
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    HomeInfoLine(
                        horizontalAlignment = state.homeClockAlignment,
                        screenTimeMinutes = state.screenTimeMinutes.takeIf { showScreenTime },
                        onScreenTimeClick = {
                            if (state.screenTimeAppPreference ==
                                Constants.SCREEN_TIME_DETAILS_TARGET
                            ) {
                                onScreenTimeDetailsClick()
                            } else {
                                // Without the chosen app or a Digital Wellbeing, Minimo's own.
                                launchPreferredApp(state.screenTimeAppPreference) {
                                    if (!context.openDigitalWellbeing()) onScreenTimeDetailsClick()
                                }
                            }
                        },
                        weatherData = viewModel.weatherData.takeIf { showWeather },
                        onWeatherClick = onWeatherClick,
                        textColor = textColor,
                        textShadow = textShadow
                    )
                }
            }
        }

        val homeRows = remember(state.folders, state.favouriteApps) { state.homeRows }

        if (widgetsState.widgets.isNotEmpty() || widgetsState.editing) {
            val reservedHeight = lazyColumnPadding.calculateBottomPadding() +
                    if (homeRows.isNotEmpty() || widgetsState.editing) MIN_APPS_HEIGHT else 0.dp
            // The header is measured first, so this is the height left below it.
            BoxWithConstraints {
                HomeWidgetArea(
                    viewModel = widgetsViewModel,
                    state = widgetsState,
                    active = active,
                    // On a short screen, such as in landscape, share the height evenly instead.
                    maxHeight = max(maxHeight - reservedHeight, maxHeight / 2),
                    scrollState = widgetScrollState,
                    nestedScrollConnection = widgetSwipeConnection,
                    contentColor = textColor
                )
            }
        }

        LazyColumn(
            state = homeLazyListState,
            modifier = Modifier
                .inactiveWhile(widgetsState.editing)
                .fillMaxSize()
                .nestedScroll(nestedScrollConnection),
            contentPadding = lazyColumnPadding,
            verticalArrangement = state.appsArrangementVertical
        ) {
            items(
                items = homeRows,
                key = { it.key },
                contentType = { it.contentType }
            ) { row ->
                LauncherListItem(
                    modifier = Modifier.animateItem(),
                    row = row,
                    style = itemStyle,
                    viewModel = viewModel,
                    context = context,
                    home = true,
                    iconCacheRevision = iconCacheRevision,
                    onDeleteShortcut = onDeleteShortcutClick
                )
            }

        }
    }
}

/** Dims the rest of Home while its widgets are edited, and keeps touches and TalkBack out. */
private fun Modifier.inactiveWhile(editing: Boolean): Modifier =
    if (!editing) {
        this
    } else {
        this
            .alpha(0.3f)
            .clearAndSetSemantics {}
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                    }
                }
            }
    }
