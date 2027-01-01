package com.minimo.launcher.ui.navigation

import android.net.Uri
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.minimo.launcher.data.IconTarget
import com.minimo.launcher.ui.change_icon.ChangeIconScreen
import com.minimo.launcher.ui.favourite_apps.FavouriteAppsScreen
import com.minimo.launcher.ui.favourite_apps.reorder_apps.ReorderAppsScreen
import com.minimo.launcher.ui.hidden_apps.HiddenAppsScreen
import com.minimo.launcher.ui.home.HomeViewModel
import com.minimo.launcher.ui.home.LauncherDrawerState
import com.minimo.launcher.ui.home.LauncherScreen
import com.minimo.launcher.ui.intro.IntroScreen
import com.minimo.launcher.ui.launch.LaunchScreen
import com.minimo.launcher.ui.screen_time.ScreenTimeScreen
import com.minimo.launcher.ui.settings.SettingsScreen
import com.minimo.launcher.ui.settings.SupporterScreen
import com.minimo.launcher.ui.settings.about.AboutAppScreen
import com.minimo.launcher.ui.settings.customisation.CustomisationScreen
import com.minimo.launcher.ui.settings.weather.WeatherSettingsScreen
import com.minimo.launcher.ui.settings.widgets.WidgetPickerScreen
import com.minimo.launcher.ui.settings.widgets.WidgetsScreen
import com.minimo.launcher.ui.settings.widgets.WidgetsViewModel

object Routes {
    const val LAUNCH = "LAUNCH"
    const val INTRO = "INTRO"
    const val HOME = "HOME"
    const val SETTINGS = "SETTINGS"
    const val SETTINGS_CUSTOMISATION = "SETTINGS_CUSTOMISATION"
    const val SETTINGS_WEATHER = "SETTINGS_WEATHER"
    const val SETTINGS_WIDGETS = "SETTINGS_WIDGETS"
    const val SETTINGS_WIDGET_PICKER = "SETTINGS_WIDGET_PICKER"
    const val HIDDEN_APPS = "HIDDEN_APPS"
    const val FAVOURITE_APPS = "FAVOURITE_APPS"
    const val SETTINGS_REORDER_APPS = "SETTINGS_REORDER_APPS"
    const val SUPPORTER = "SUPPORTER"
    const val ABOUT_APP = "ABOUT_APP"
    const val SCREEN_TIME = "SCREEN_TIME"
    const val CHANGE_ICON_TARGET = "target"
    const val CHANGE_ICON = "CHANGE_ICON/{$CHANGE_ICON_TARGET}"

    fun changeIcon(target: IconTarget) = "CHANGE_ICON/${Uri.encode(target.value)}"
}

@Composable
fun AppNavGraph(
    navController: NavHostController,
    homeViewModel: HomeViewModel,
    widgetsViewModel: WidgetsViewModel,
    drawerState: LauncherDrawerState,
    enableWallpaper: Boolean,
    homeBackground: Color,
    drawerBackground: Color,
    statusBarVisible: Boolean,
    navigationBarVisible: Boolean,
    onBackPressed: () -> Unit
) {
    // Opened from Home's weather sheet and from Customisation.
    val openWeatherSettings = {
        navController.navigate(Routes.SETTINGS_WEATHER) {
            launchSingleTop = true
        }
    }

    // Opened from the widget settings and from Home's edit mode.
    val openWidgetPicker = {
        widgetsViewModel.onPickerOpen()
        navController.navigate(Routes.SETTINGS_WIDGET_PICKER) {
            launchSingleTop = true
        }
    }

    // One instance, so the app rows it is passed to can skip.
    val openChangeIcon: (IconTarget) -> Unit = remember(navController) {
        { target ->
            navController.navigate(Routes.changeIcon(target)) {
                launchSingleTop = true
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = Routes.LAUNCH,
        enterTransition = { EnterTransition.None },
        exitTransition = { ExitTransition.None },
        // Pop transitions default to the ones above, but Navigation 2.10 defaults predictive
        // Back to scaleOut; match toolbar Back instead.
        predictivePopEnterTransition = { EnterTransition.None },
        predictivePopExitTransition = { ExitTransition.None }
    ) {
        composable(route = Routes.LAUNCH) {
            LaunchScreen(
                viewModel = hiltViewModel(it),
                onNavigateToRoute = { route ->
                    navController.navigate(route) {
                        popUpTo(0) {
                            inclusive = true
                        }
                    }
                },
            )
        }
        composable(route = Routes.INTRO) {
            IntroScreen(
                viewModel = hiltViewModel(it),
                onIntroCompleted = {
                    navController.navigate(Routes.HOME) {
                        popUpTo(0) {
                            inclusive = true
                        }
                    }
                }
            )
        }
        composable(route = Routes.HOME) {
            LauncherScreen(
                drawerState = drawerState,
                viewModel = homeViewModel,
                enableWallpaper = enableWallpaper,
                statusBarVisible = statusBarVisible,
                navigationBarVisible = navigationBarVisible,
                homeBackground = homeBackground,
                drawerBackground = drawerBackground,
                onSettingsClick = {
                    navController.navigate(Routes.SETTINGS) {
                        launchSingleTop = true
                    }
                },
                onSupporterClick = {
                    navController.navigate(Routes.SUPPORTER) {
                        launchSingleTop = true
                    }
                },
                onWeatherSettingsClick = openWeatherSettings,
                onScreenTimeDetailsClick = {
                    navController.navigate(Routes.SCREEN_TIME) {
                        launchSingleTop = true
                    }
                },
                widgetsViewModel = widgetsViewModel,
                onAddWidgetClick = openWidgetPicker,
                onChangeIconClick = openChangeIcon
            )
        }
        composable(route = Routes.CHANGE_ICON) {
            ChangeIconScreen(
                viewModel = hiltViewModel(it),
                onBackClick = onBackPressed,
                onDone = {
                    navController.popBackStack(Routes.CHANGE_ICON, inclusive = true)
                }
            )
        }
        composable(route = Routes.SCREEN_TIME) {
            ScreenTimeScreen(
                viewModel = hiltViewModel(it),
                onBackClick = onBackPressed
            )
        }
        composable(route = Routes.SETTINGS) {
            val homeState by homeViewModel.state.collectAsStateWithLifecycle()
            SettingsScreen(
                onBackClick = onBackPressed,
                onHiddenAppsClick = {
                    navController.navigate(Routes.HIDDEN_APPS)
                },
                // Only needed while "Hide private space when locked" keeps the drawer row out of
                // sight, which is only while it is locked. Unlocked, the drawer row shows anyway.
                showPrivateSpace = homeState.privateSpace.isAvailable &&
                        homeState.privateSpace.isEntryHidden &&
                        homeState.privateSpace.isLocked,
                onPrivateSpaceClick = {
                    homeViewModel.openPrivateSpace()
                    // Return to the drawer Settings was opened from, as Back would, so it does not
                    // play its opening animation again. From Home, open the drawer.
                    val openedFromDrawer = drawerState.isOpen
                    navController.popBackStack(Routes.HOME, inclusive = false)
                    if (openedFromDrawer) drawerState.snapOpen() else drawerState.open()
                },
                onCustomisationClick = {
                    navController.navigate(Routes.SETTINGS_CUSTOMISATION)
                },
                onWidgetsClick = {
                    navController.navigate(Routes.SETTINGS_WIDGETS)
                },
                onFavouriteAppsClick = {
                    navController.navigate(Routes.FAVOURITE_APPS)
                },
                onSupporterClick = {
                    navController.navigate(Routes.SUPPORTER)
                },
                onAboutAppClick = {
                    navController.navigate(Routes.ABOUT_APP)
                }
            )
        }
        composable(route = Routes.ABOUT_APP) {
            AboutAppScreen(
                onBackClick = onBackPressed
            )
        }
        composable(route = Routes.SUPPORTER) {
            SupporterScreen(
                viewModel = hiltViewModel(it),
                onBackClick = onBackPressed
            )
        }
        composable(route = Routes.HIDDEN_APPS) {
            HiddenAppsScreen(
                viewModel = hiltViewModel(it),
                onBackClick = onBackPressed
            )
        }
        composable(route = Routes.SETTINGS_CUSTOMISATION) {
            CustomisationScreen(
                viewModel = hiltViewModel(it),
                onBackClick = onBackPressed,
                onWeatherSettingsClick = openWeatherSettings,
                onFolderIconClick = { openChangeIcon(IconTarget.AllFolders) }
            )
        }
        composable(route = Routes.SETTINGS_WEATHER) {
            WeatherSettingsScreen(
                viewModel = hiltViewModel(it),
                onBackClick = onBackPressed
            )
        }
        composable(route = Routes.SETTINGS_WIDGETS) {
            WidgetsScreen(
                viewModel = widgetsViewModel,
                onBackClick = onBackPressed,
                onAddClick = openWidgetPicker,
                onArrangeClick = {
                    widgetsViewModel.startEditing()
                    drawerState.snapClosed()
                    navController.popBackStack(Routes.HOME, inclusive = false)
                }
            )
        }
        composable(route = Routes.SETTINGS_WIDGET_PICKER) {
            WidgetPickerScreen(
                viewModel = hiltViewModel(it),
                widgetsViewModel = widgetsViewModel,
                onBackClick = onBackPressed,
                onAdded = {
                    navController.popBackStack(Routes.SETTINGS_WIDGET_PICKER, inclusive = true)
                }
            )
        }
        composable(route = Routes.FAVOURITE_APPS) {
            FavouriteAppsScreen(
                viewModel = hiltViewModel(it),
                onBackClick = onBackPressed,
                onReorderClick = {
                    navController.navigate(Routes.SETTINGS_REORDER_APPS)
                }
            )
        }
        composable(route = Routes.SETTINGS_REORDER_APPS) {
            ReorderAppsScreen(
                viewModel = hiltViewModel(it),
                onBackClick = onBackPressed,
            )
        }
    }
}
