package com.minimo.launcher.ui.main

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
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
import com.minimo.launcher.R
import com.minimo.launcher.ui.home.HomeViewModel
import com.minimo.launcher.ui.home.LauncherDrawerState
import com.minimo.launcher.ui.home.rememberLauncherDrawerState
import com.minimo.launcher.ui.navigation.AppNavGraph
import com.minimo.launcher.ui.navigation.Routes
import com.minimo.launcher.ui.settings.widgets.WidgetRequest
import com.minimo.launcher.ui.settings.widgets.WidgetsViewModel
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
    private val widgetsViewModel: WidgetsViewModel by viewModels()

    private val bindWidget =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            widgetsViewModel.onBindResult(allowed = it.resultCode == RESULT_OK)
        }

    // True while the launcher is off screen, e.g. behind an app launched from it.
    private var isStopped = false

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setupOrientationChangeListener()
        appsManager.registerCallback()
        handleWidgetRequests()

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
                homePressedNotifier = viewModel.getHomePressedNotifier(),
                onHomePressed = widgetsViewModel::stopEditing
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
                    AppNavGraph(
                        navController = navController,
                        homeViewModel = homeViewModel,
                        widgetsViewModel = widgetsViewModel,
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

    private fun handleWidgetRequests() {
        lifecycleScope.launch {
            widgetsViewModel.requests.collect { request ->
                when (request) {
                    is WidgetRequest.Bind ->
                        runCatching { bindWidget.launch(request.intent) }.onFailure {
                            widgetsViewModel.onBindResult(allowed = false)
                            showWidgetFailure()
                        }

                    is WidgetRequest.Configure -> widgetsViewModel.openConfiguration(
                        activity = this@MainActivity,
                        request = request,
                        requestCode = if (request.adding) {
                            REQUEST_CONFIGURE_NEW_WIDGET
                        } else {
                            REQUEST_RECONFIGURE_WIDGET
                        }
                    )

                    WidgetRequest.ShowFailure -> showWidgetFailure()
                }
            }
        }
    }

    private fun showWidgetFailure() =
        Toast.makeText(this, R.string.widget_failed, Toast.LENGTH_SHORT).show()

    // AppWidgetHost starts the widget's settings itself, so the result can only arrive here.
    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        // Leaving the settings of a widget already on Home never removes it.
        if (requestCode == REQUEST_CONFIGURE_NEW_WIDGET) {
            widgetsViewModel.onConfigureResult(
                accepted = resultCode == RESULT_OK,
                resultId = data
                    ?.getIntExtra(
                        AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID
                    )
                    ?.takeIf { it != AppWidgetManager.INVALID_APPWIDGET_ID }
            )
        }
    }

    override fun onStart() {
        super.onStart()
        widgetsViewModel.onStart()
        billingManager.checkUnconsumedPurchases()
    }

    override fun onStop() {
        super.onStop()
        widgetsViewModel.onStop()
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
        widgetsViewModel.clearViews()
        appsManager.unregisterCallback()
        super.onDestroy()
    }

    private companion object {
        const val REQUEST_CONFIGURE_NEW_WIDGET = 1
        const val REQUEST_RECONFIGURE_WIDGET = 2
    }
}

@Composable
private fun ObserveNavigationEvents(
    navController: NavHostController,
    drawerState: LauncherDrawerState,
    homePressedNotifier: HomePressedNotifier,
    onHomePressed: () -> Unit
) {
    LaunchedEffect(navController, drawerState, homePressedNotifier) {
        homePressedNotifier.homePressedEvent.collect { fromAnotherApp ->
            onHomePressed()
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
