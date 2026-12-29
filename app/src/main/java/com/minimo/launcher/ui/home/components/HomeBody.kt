package com.minimo.launcher.ui.home.components

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.zIndex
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

/**
 * Keeps the widgets, which are the list's first item, at the top. The [apps] are aligned in the
 * space left below them, as they are on the whole list without widgets.
 */
private class BelowWidgetsArrangement(private val apps: Arrangement.Vertical) :
    Arrangement.Vertical {
    override val spacing: Dp get() = apps.spacing

    override fun Density.arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
        if (sizes.isEmpty()) return
        outPositions[0] = 0
        val appSizes = sizes.copyOfRange(1, sizes.size)
        val appPositions = IntArray(appSizes.size)
        with(apps) { arrange(totalSize - sizes[0], appSizes, appPositions) }
        appPositions.forEachIndexed { index, position ->
            outPositions[index + 1] = sizes[0] + position
        }
    }
}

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
    onRemoveWidgetRequest: (widgetId: Int) -> Unit,
    active: Boolean
) {
    val context = LocalContext.current
    val editing = widgetsState.editing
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
                    .inactiveWhile(editing)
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

        val hasWidgets = widgetsState.widgets.isNotEmpty()

        // Widgets that show up while the list is at its top must not end up above it: a list
        // otherwise stays at the item that was first.
        val hadWidgets = remember { booleanArrayOf(hasWidgets) }
        SideEffect {
            if (hasWidgets && !hadWidgets[0] &&
                homeLazyListState.firstVisibleItemIndex == 0 &&
                homeLazyListState.firstVisibleItemScrollOffset == 0
            ) {
                homeLazyListState.requestScrollToItem(0)
            }
            hadWidgets[0] = hasWidgets
        }
        LaunchedEffect(editing) {
            if (editing && homeLazyListState.firstVisibleItemIndex > 0) {
                homeLazyListState.animateScrollToItem(0)
            }
        }

        // Room to scroll the widgets out from behind the edit bar, only once they reach it: any
        // space taken from the list would move the apps when editing starts and ends.
        val editBarInset = systemNavigationHeight + WIDGET_EDIT_BAR_SPACE
        val editBarInsetPx = with(LocalDensity.current) { editBarInset.roundToPx() }
        var widgetGridHeight by remember { mutableIntStateOf(0) }
        val widgetsReachEditBar by remember(homeLazyListState, editBarInsetPx) {
            derivedStateOf {
                widgetGridHeight >
                        homeLazyListState.layoutInfo.viewportSize.height - editBarInsetPx
            }
        }

        val appsArrangement = state.appsArrangementVertical
        LazyColumn(
            state = homeLazyListState,
            modifier = Modifier
                .fillMaxSize()
                // While editing, swipes only scroll: no drawer or notification shade.
                .then(if (editing) Modifier else Modifier.nestedScroll(nestedScrollConnection)),
            contentPadding = if (editing && widgetsReachEditBar) {
                PaddingValues(
                    bottom = lazyColumnPadding.calculateBottomPadding() + WIDGET_EDIT_BAR_SPACE
                )
            } else {
                lazyColumnPadding
            },
            verticalArrangement = remember(hasWidgets, appsArrangement) {
                if (hasWidgets) BelowWidgetsArrangement(appsArrangement) else appsArrangement
            }
        ) {
            if (hasWidgets) {
                item(key = WIDGET_GRID_KEY, contentType = WIDGET_GRID_KEY) {
                    HomeWidgetGrid(
                        // Over the apps, for a widget that is dragged below the others.
                        modifier = Modifier
                            .zIndex(1f)
                            .onSizeChanged { widgetGridHeight = it.height },
                        viewModel = widgetsViewModel,
                        state = widgetsState,
                        active = active,
                        listState = homeLazyListState,
                        bottomInset = if (editing) editBarInset else 0.dp,
                        contentColor = textColor,
                        onRemoveRequest = onRemoveWidgetRequest
                    )
                }
            }
            items(
                items = homeRows,
                key = { it.key },
                contentType = { it.contentType }
            ) { row ->
                LauncherListItem(
                    modifier = Modifier
                        .animateItem()
                        .inactiveWhile(editing),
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

/**
 * Dims the rest of Home while its widgets are edited, and keeps taps and TalkBack out. Swipes
 * still scroll the list.
 */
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
                        // Taps and long presses only start from a touch nothing else has taken.
                        awaitPointerEvent(PointerEventPass.Initial).changes
                            .forEach { if (it.changedToDown()) it.consume() }
                    }
                }
            }
    }
