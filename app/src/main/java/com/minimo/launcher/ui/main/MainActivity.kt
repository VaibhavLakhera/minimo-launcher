package com.minimo.launcher.ui.main

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.minimo.launcher.ui.home.HomeViewModel
import com.minimo.launcher.ui.home.LauncherDrawerState
import com.minimo.launcher.ui.home.rememberLauncherDrawerState
import com.minimo.launcher.ui.navigation.AppNavGraph
import com.minimo.launcher.ui.navigation.Routes
import com.minimo.launcher.ui.theme.AppTheme
import com.minimo.launcher.utils.AppsManager
import com.minimo.launcher.utils.BillingManager
import com.minimo.launcher.utils.HomePressedNotifier
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    lateinit var appsManager: AppsManager

    @Inject
    lateinit var billingManager: BillingManager

    private val viewModel: MainViewModel by viewModels()
    private val homeViewModel: HomeViewModel by viewModels()

    // True while the launcher is off screen, e.g. behind an app launched from it.
    private var isStopped = false

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setupOrientationChangeListener()
        appsManager.registerCallback()

        setContent {
            val state by viewModel.state.collectAsState()
            // Keep the transparent window background until the saved appearance is available.
            if (!state.initialLoaded) return@setContent

            val navController = rememberNavController()

            // Closing resets the search first, so the rebuilt drawer never starts from old results.
            val drawerState = rememberLauncherDrawerState(
                onClosed = homeViewModel::onAppDrawerClosed
            )

            val navBackStackEntry by navController.currentBackStackEntryAsState()
            val visibleEntries by navController.visibleEntries.collectAsState()
            val currentRoute = navBackStackEntry?.destination?.route
            val isLauncherRoute = currentRoute == Routes.HOME
            // Flips once, halfway through the Home to drawer swipe.
            val drawerInFront = isLauncherRoute && drawerState.showsDrawer
            val isHomeScreen = isLauncherRoute && !drawerInFront
            val enableWallpaperOnCurrentScreen = when (currentRoute) {
                null, Routes.LAUNCH -> state.enableWallpaper
                Routes.HOME -> if (drawerInFront) {
                    state.enableWallpaperOnDrawer
                } else {
                    state.enableWallpaper
                }

                else -> false
            }

            ObserveNavigationEvents(
                navController = navController,
                drawerState = drawerState,
                homePressedNotifier = viewModel.getHomePressedNotifier()
            )

            AppTheme(
                themeMode = state.themeMode,
                statusBarVisible = state.statusBarVisible,
                navigationBarVisible = state.navigationBarVisible,
                useDynamicTheme = state.useDynamicTheme,
                blackTheme = state.blackTheme,
                setWallpaperToThemeColor = state.setWallpaperToThemeColor,
                enableWallpaper = enableWallpaperOnCurrentScreen,
                isHomeScreen = isHomeScreen,
                lightTextOnWallpaper = state.lightTextOnWallpaper,
                fontPreference = state.fontPreference
            ) {
                val surfaceColor = MaterialTheme.colorScheme.surface
                fun screenBackground(wallpaper: Boolean) = when {
                    !wallpaper -> surfaceColor
                    state.dimWallpaper -> Color.Black.copy(
                        alpha = state.dimWallpaperPercentage / 100f
                    )

                    else -> Color.Transparent
                }
                // The launcher screen cross-fades between the Home and drawer backgrounds itself.
                // Follow what is on screen rather than the back stack: navigate() moves the
                // current route a few frames before the NavHost swaps content, which would
                // otherwise show Home over the next screen's background.
                val launcherOnScreen = visibleEntries.any { it.destination.route == Routes.HOME }
                val backgroundColor = if (launcherOnScreen) {
                    Color.Transparent
                } else {
                    screenBackground(enableWallpaperOnCurrentScreen)
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(backgroundColor)
                ) {
                    if (state.useAurora && launcherOnScreen &&
                        (state.enableWallpaper || state.enableWallpaperOnDrawer)
                    ) {
                        AuroraBackground(animate = enableWallpaperOnCurrentScreen)
                    }
                    AppNavGraph(
                        navController = navController,
                        homeViewModel = homeViewModel,
                        drawerState = drawerState,
                        enableWallpaper = state.enableWallpaper,
                        homeBackground = screenBackground(state.enableWallpaper),
                        drawerBackground = screenBackground(state.enableWallpaperOnDrawer),
                        statusBarVisible = state.statusBarVisible,
                        navigationBarVisible = state.navigationBarVisible,
                        onBackPressed = {
                            onBackPressedDispatcher.onBackPressed()
                        }
                    )
                }
            }
        }
    }

    private fun setupOrientationChangeListener() {
        lifecycleScope.launch {
            viewModel.state
                .filter { it.initialLoaded }
                .map { it.screenOrientation.orientation }
                .distinctUntilChanged()
                .collect { orientation ->
                    requestedOrientation = orientation
                }
        }
    }

    override fun onStart() {
        super.onStart()
        billingManager.checkUnconsumedPurchases()
    }

    override fun onStop() {
        super.onStop()
        isStopped = true
    }

    override fun onResume() {
        super.onResume()
        isStopped = false
        // Private space access depends on Minimo being the default launcher, which can change
        // while it is in the background.
        appsManager.refreshPrivateSpace()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            // Called before onResume, so isStopped still tells where Home was pressed from.
            viewModel.onHomeButtonPressed(fromAnotherApp = isStopped)
        }
    }

    override fun onDestroy() {
        appsManager.unregisterCallback()
        super.onDestroy()
    }
}

@Composable
private fun ObserveNavigationEvents(
    navController: NavHostController,
    drawerState: LauncherDrawerState,
    homePressedNotifier: HomePressedNotifier
) {
    LaunchedEffect(navController, drawerState, homePressedNotifier) {
        homePressedNotifier.homePressedEvent.collect { fromAnotherApp ->
            // Also stops a swipe still in progress: mid-drag the drawer is not open yet, and the
            // touch that Home cancels would otherwise be released past its threshold and open it.
            val drawerShown = drawerState.isOpen || drawerState.isDragging
            val onHome = navController.currentDestination?.route == Routes.HOME
            if (!onHome) navController.popBackStack(Routes.HOME, inclusive = false)
            if (drawerShown) {
                // Animate only a close the user is watching. From another screen or app, land on
                // Home directly, with the drawer already reset for its next open.
                if (onHome && !fromAnotherApp) drawerState.close() else drawerState.snapClosed()
            }
        }
    }
}
