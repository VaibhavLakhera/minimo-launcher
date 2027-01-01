package com.minimo.launcher.ui.settings.customisation

import android.content.ActivityNotFoundException
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.minimo.launcher.R
import com.minimo.launcher.ui.components.ConfirmDialog
import com.minimo.launcher.ui.settings.app_picker.AppPickerDialog
import com.minimo.launcher.ui.settings.customisation.components.AppSizeSlider
import com.minimo.launcher.ui.settings.customisation.components.DateFormatDropdown
import com.minimo.launcher.ui.settings.customisation.components.FolderIconItem
import com.minimo.launcher.ui.settings.customisation.components.FontDropdown
import com.minimo.launcher.ui.settings.customisation.components.HomeTextSizeSlider
import com.minimo.launcher.ui.settings.customisation.components.IconPackDropdown
import com.minimo.launcher.ui.settings.customisation.components.IgnoreSpecialCharacters
import com.minimo.launcher.ui.settings.customisation.components.SampleAppItem
import com.minimo.launcher.ui.settings.customisation.components.SearchBarBorderSlider
import com.minimo.launcher.ui.settings.customisation.components.SettingsDropdownRow
import com.minimo.launcher.ui.settings.customisation.components.SettingsItem
import com.minimo.launcher.ui.settings.customisation.components.SettingsSlider
import com.minimo.launcher.ui.settings.customisation.components.ThemeDropdown
import com.minimo.launcher.ui.settings.customisation.components.TimeFormatDropdown
import com.minimo.launcher.ui.settings.customisation.components.ToggleItem
import com.minimo.launcher.ui.theme.Dimens
import com.minimo.launcher.utils.AndroidUtils
import com.minimo.launcher.utils.AppIconAlignment
import com.minimo.launcher.utils.Constants
import com.minimo.launcher.utils.Constants.KEYBOARD_OPEN_DELAY_RANGE
import com.minimo.launcher.utils.FastScrollerAlignment
import com.minimo.launcher.utils.HomeAppsAlignmentHorizontal
import com.minimo.launcher.utils.HomeAppsAlignmentVertical
import com.minimo.launcher.utils.HomeClockAlignment
import com.minimo.launcher.utils.HomeClockMode
import com.minimo.launcher.utils.MinimoSettingsPosition
import com.minimo.launcher.utils.ScreenOrientation
import com.minimo.launcher.utils.SearchMode
import com.minimo.launcher.utils.StringUtils
import com.minimo.launcher.utils.defaultHomeDateTextSize
import com.minimo.launcher.utils.hasLockScreenPermission
import com.minimo.launcher.utils.isAppUsagePermissionGranted
import com.minimo.launcher.utils.isNotificationPermissionGranted
import com.minimo.launcher.utils.openNotificationSettings
import com.minimo.launcher.utils.openUsageAccessSettings
import com.minimo.launcher.utils.removeLockScreenPermission
import com.minimo.launcher.utils.requestLockScreenPermission
import kotlinx.coroutines.android.awaitFrame

@Composable
fun CustomisationScreen(
    viewModel: CustomisationViewModel,
    onBackClick: () -> Unit,
    onWeatherSettingsClick: () -> Unit,
    onFolderIconClick: () -> Unit
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val iconCacheRevision by viewModel.iconCacheRevision.collectAsStateWithLifecycle()

    var importingTimeFont by rememberSaveable { mutableStateOf(false) }
    val fontPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) viewModel.importFont(uri, importingTimeFont)
        }
    val openFontPicker: (Boolean) -> Unit = { forTime ->
        importingTimeFont = forTime
        try {
            // Providers often report TTF files as generic binary data; validate after selection.
            fontPicker.launch(arrayOf("*/*"))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, R.string.font_picker_unavailable, Toast.LENGTH_LONG).show()
        }
    }
    LaunchedEffect(state.fontError) {
        state.fontError?.let { message ->
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            viewModel.clearFontError()
        }
    }

    var showEnableAccessibilityDialog by remember { mutableStateOf(false) }
    var hasLockScreenPermission by remember {
        mutableStateOf(context.hasLockScreenPermission())
    }
    var showEnableNotificationPermissionDialog by remember { mutableStateOf(false) }
    var showEnableAppUsagePermissionDialog by remember { mutableStateOf(false) }
    var showSetWallpaperToThemeColorDialog by remember { mutableStateOf(false) }

    // Saves the app picked in the open picker, or null while no picker is open.
    var onAppPicked by remember { mutableStateOf<((String) -> Unit)?>(null) }

    var showKeyboardOpenDelayDialog by remember { mutableStateOf(false) }
    var keyboardOpenDelayInput by remember {
        mutableStateOf(state.home.keyboardOpenDelay.toString())
    }

    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(Unit) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            hasLockScreenPermission = context.hasLockScreenPermission()
            // Picks up packs installed or removed while the user was away from this screen.
            viewModel.refreshIconPacks()

            if (!context.isNotificationPermissionGranted()) {
                viewModel.onNotificationPermissionNotGrantedOnStarted()
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !context.isAppUsagePermissionGranted()) {
                viewModel.onAppUsagePermissionNotGrantedOnStarted()
            }
        }
    }

    Scaffold(
        topBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
                    .padding(horizontal = 4.dp)
                    .height(64.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.customisation),
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 64.dp)
                )

                IconButton(
                    onClick = onBackClick,
                    modifier = Modifier.align(Alignment.CenterStart)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_back),
                        contentDescription = "Back",
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.surface
    ) { paddingValues ->
        if (!state.initialLoaded) return@Scaffold

        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .fillMaxSize()
                .padding(paddingValues),
        ) {
            SettingsDropdownRow(
                title = stringResource(R.string.orientation),
                selectedOption = state.main.screenOrientation,
                options = ScreenOrientation.entries,
                onOptionSelected = viewModel::onScreenOrientationChanged,
                optionLabel = { StringUtils.screenOrientationText(context, it) }
            )

            IconPackDropdown(
                selectedPackage = state.home.iconPack,
                packs = state.iconPacks,
                loading = state.loadingIconPacks,
                onPackSelected = viewModel::onIconPackChanged
            )

            FolderIconItem(
                folderIcon = state.home.folderIcon,
                iconCacheRevision = iconCacheRevision,
                loadIcon = viewModel::loadFolderIcon,
                onClick = onFolderIconClick
            )

            FontDropdown(
                selectedFont = state.main.fontPreference,
                onFontSelected = viewModel::onFontPreferenceChanged,
                customFonts = state.customFonts,
                importingFont = state.importingFont,
                onAddFont = { openFontPicker(false) },
                onDeleteFont = viewModel::deleteFont
            )

            ThemeDropdown(
                selectedTheme = state.main.themeMode,
                blackTheme = state.main.blackTheme,
                useDynamicTheme = state.main.dynamicTheme,
                onOptionSelected = viewModel::onThemeModeChanged
            )

            if (!state.main.themeMode.isCustom) {
                Spacer(modifier = Modifier.height(8.dp))

                ToggleItem(
                    title = stringResource(R.string.black_theme),
                    subtitle = stringResource(R.string.applied_only_when_the_app_theme_is_in_dark_mode),
                    isChecked = state.main.blackTheme,
                    onToggleClick = viewModel::onToggleBlackTheme
                )

                if (AndroidUtils.isDynamicThemeSupported()) {
                    Spacer(modifier = Modifier.height(4.dp))

                    ToggleItem(
                        title = stringResource(R.string.dynamic_colours),
                        subtitle = stringResource(R.string.adapt_theme_colours_based_on_system_settings),
                        isChecked = state.main.dynamicTheme,
                        onToggleClick = viewModel::onToggleDynamicTheme
                    )
                }
            }

            ToggleItem(
                title = stringResource(R.string.enable_wallpaper),
                isChecked = state.main.enableWallpaper,
                onToggleClick = viewModel::onToggleEnableWallpaper
            )

            ToggleItem(
                title = stringResource(R.string.enable_wallpaper_on_drawer),
                isChecked = state.main.enableWallpaperOnDrawer,
                onToggleClick = viewModel::onToggleEnableWallpaperOnDrawer
            )

            if (state.main.enableWallpaper || state.main.enableWallpaperOnDrawer) {
                ToggleItem(
                    title = stringResource(R.string.light_text_on_wallpaper),
                    isChecked = state.main.lightTextOnWallpaper,
                    onToggleClick = viewModel::onToggleLightTextOnWallpaper
                )

                ToggleItem(
                    title = stringResource(R.string.dim_wallpaper),
                    isChecked = state.main.dimWallpaper,
                    onToggleClick = viewModel::onToggleDimWallpaper
                )

                if (state.main.dimWallpaper) {
                    Spacer(modifier = Modifier.height(16.dp))

                    SettingsSlider(
                        title = stringResource(R.string.dim_percentage),
                        value = state.main.dimWallpaperPercentage,
                        onValueChange = viewModel::onDimWallpaperPercentageChanged,
                        valueRange = Constants.DIM_WALLPAPER_PERCENTAGE_RANGE,
                        steps = 5,
                        valueLabel = "${state.main.dimWallpaperPercentage}%"
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                }
            }

            ToggleItem(
                title = stringResource(R.string.set_wallpaper_to_theme_color),
                isChecked = state.main.setWallpaperToThemeColor,
                onToggleClick = {
                    if (state.main.setWallpaperToThemeColor) {
                        viewModel.onToggleSetWallpaperToThemeColor()
                    } else {
                        showSetWallpaperToThemeColorDialog = true
                    }
                }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

            ToggleItem(
                title = stringResource(R.string.app_icon_in_home),
                isChecked = state.home.showAppIconInHome,
                onToggleClick = viewModel::onToggleShowAppIconInHome
            )

            if (state.home.showAppIconInHome) {
                ToggleItem(
                    title = stringResource(R.string.hide_app_label_in_home),
                    subtitle = stringResource(R.string.hide_app_label_in_home_description),
                    isChecked = state.home.hideAppLabelInHome,
                    onToggleClick = viewModel::onToggleHideAppLabelInHome
                )

                SettingsDropdownRow(
                    title = stringResource(R.string.home_icon_alignment),
                    selectedOption = state.home.homeAppIconAlignment,
                    options = AppIconAlignment.entries,
                    onOptionSelected = viewModel::onHomeAppIconAlignmentChanged,
                    optionLabel = { StringUtils.appIconAlignmentText(context, it) }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            AppSizeSlider(
                sizeTitleRes = R.string.home_app_size,
                textSize = state.home.homeTextSize,
                onTextSizeChanged = viewModel::onHomeTextSizeChanged,
                spacingTitleRes = R.string.home_app_spacing,
                verticalPadding = state.home.homeAppVerticalPadding,
                onVerticalPaddingChanged = viewModel::onHomeVerticalPaddingChanged,
                showAppIcon = state.home.showAppIconInHome,
                iconSizeTitleRes = R.string.home_app_icon_size,
                iconSizePercent = state.home.homeAppIconSizePercent,
                onIconSizePercentChanged = viewModel::onHomeAppIconSizePercentChanged
            )

            Spacer(modifier = Modifier.height(4.dp))

            SettingsDropdownRow(
                title = stringResource(R.string.home_apps_alignment_horizontal),
                selectedOption = state.home.homeAppsAlignmentHorizontal,
                options = HomeAppsAlignmentHorizontal.entries,
                onOptionSelected = viewModel::onHomeAppsAlignmentHorizontalChanged,
                optionLabel = { StringUtils.homeAppsAlignmentHorizontalText(context, it) }
            )

            SettingsDropdownRow(
                title = stringResource(R.string.home_apps_alignment_vertical),
                selectedOption = state.home.homeAppsAlignmentVertical,
                options = HomeAppsAlignmentVertical.entries,
                onOptionSelected = viewModel::onHomeAppsAlignmentVerticalChanged,
                optionLabel = { StringUtils.homeAppsAlignmentVerticalText(context, it) }
            )

            Spacer(modifier = Modifier.height(8.dp))

            SampleAppItem(
                textSize = state.home.homeTextSize,
                verticalPadding = state.home.homeAppVerticalPadding,
                alignment = state.home.homeAppsAlignmentHorizontal,
                showAppIcon = state.home.showAppIconInHome,
                showLabel = !state.home.showsOnlyIconsInHome,
                iconSizePercent = state.home.homeAppIconSizePercent,
                appIconAlignment = state.home.homeAppIconAlignment
            )

            Spacer(modifier = Modifier.height(12.dp))

            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

            ToggleItem(
                title = stringResource(R.string.app_icon_in_drawer),
                isChecked = state.home.showAppIconInDrawer,
                onToggleClick = viewModel::onToggleShowAppIconInDrawer
            )

            if (state.home.showAppIconInDrawer) {
                SettingsDropdownRow(
                    title = stringResource(R.string.drawer_icon_alignment),
                    selectedOption = state.home.drawerAppIconAlignment,
                    options = AppIconAlignment.entries,
                    onOptionSelected = viewModel::onDrawerAppIconAlignmentChanged,
                    optionLabel = { StringUtils.appIconAlignmentText(context, it) }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            AppSizeSlider(
                sizeTitleRes = R.string.drawer_app_size,
                textSize = state.home.drawerTextSize,
                onTextSizeChanged = viewModel::onDrawerTextSizeChanged,
                spacingTitleRes = R.string.drawer_app_spacing,
                verticalPadding = state.home.drawerAppVerticalPadding,
                onVerticalPaddingChanged = viewModel::onDrawerVerticalPaddingChanged,
                showAppIcon = state.home.showAppIconInDrawer,
                iconSizeTitleRes = R.string.drawer_app_icon_size,
                iconSizePercent = state.home.drawerAppIconSizePercent,
                onIconSizePercentChanged = viewModel::onDrawerAppIconSizePercentChanged
            )

            Spacer(modifier = Modifier.height(4.dp))

            SettingsDropdownRow(
                title = stringResource(R.string.drawer_apps_alignment_horizontal),
                selectedOption = state.home.drawerAppsAlignmentHorizontal,
                options = HomeAppsAlignmentHorizontal.entries,
                onOptionSelected = viewModel::onDrawerAppsAlignmentHorizontalChanged,
                optionLabel = { StringUtils.homeAppsAlignmentHorizontalText(context, it) }
            )

            SettingsDropdownRow(
                title = stringResource(R.string.drawer_apps_alignment_vertical),
                selectedOption = state.home.drawerAppsAlignmentVertical,
                options = HomeAppsAlignmentVertical.entries,
                onOptionSelected = viewModel::onDrawerAppsAlignmentVerticalChanged,
                optionLabel = { StringUtils.homeAppsAlignmentVerticalText(context, it) }
            )

            Spacer(modifier = Modifier.height(8.dp))

            SampleAppItem(
                textSize = state.home.drawerTextSize,
                verticalPadding = state.home.drawerAppVerticalPadding,
                alignment = state.home.drawerAppsAlignmentHorizontal,
                showAppIcon = state.home.showAppIconInDrawer,
                iconSizePercent = state.home.drawerAppIconSizePercent,
                appIconAlignment = state.home.drawerAppIconAlignment
            )

            Spacer(modifier = Modifier.height(8.dp))

            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

            ToggleItem(
                title = stringResource(R.string.show_home_clock),
                isChecked = state.home.showHomeClock,
                onToggleClick = viewModel::onToggleShowHomeClock
            )
            if (state.home.showHomeClock ||
                state.home.showBatteryLevel ||
                state.home.showScreenTimeWidget
            ) {
                Spacer(modifier = Modifier.height(4.dp))

                SettingsDropdownRow(
                    title = stringResource(R.string.clock_alignment),
                    selectedOption = state.home.homeClockAlignment,
                    options = HomeClockAlignment.entries,
                    onOptionSelected = viewModel::onHomeClockAlignmentChanged,
                    optionLabel = { StringUtils.homeClockAlignmentText(context, it) }
                )

                Spacer(modifier = Modifier.height(4.dp))
            }

            if (state.home.showHomeClock) {
                SettingsDropdownRow(
                    title = stringResource(R.string.clock_mode),
                    selectedOption = state.home.homeClockMode,
                    options = HomeClockMode.entries,
                    onOptionSelected = viewModel::onHomeClockModeChanged,
                    optionLabel = { StringUtils.homeClockModeText(context, it) }
                )

                if (state.home.homeClockMode != HomeClockMode.DateOnly) {
                    Spacer(modifier = Modifier.height(12.dp))

                    HomeTextSizeSlider(
                        titleRes = R.string.time_size,
                        value = state.home.homeTimeTextSize,
                        defaultValue = Constants.DEFAULT_HOME_TIME_TEXT_SIZE,
                        valueRange = Constants.HOME_TIME_TEXT_SIZE_RANGE,
                        onValueChanged = viewModel::onHomeTimeTextSizeChanged
                    )

                    FontDropdown(
                        titleRes = R.string.time_font,
                        selectedFont = state.home.homeTimeFont,
                        onFontSelected = viewModel::onHomeTimeFontChanged,
                        customFonts = state.customFonts,
                        importingFont = state.importingFont,
                        onAddFont = { openFontPicker(true) },
                        onDeleteFont = viewModel::deleteFont,
                        onUseAppFont = { viewModel.onHomeTimeFontChanged(null) }
                    )

                    TimeFormatDropdown(
                        selectedFormat = state.home.timeFormat,
                        onFormatSelected = viewModel::onHomeTimeFormatChanged
                    )
                }

                if (state.home.homeClockMode != HomeClockMode.TimeOnly) {
                    DateFormatDropdown(
                        selectedFormat = state.home.homeDateFormat,
                        onFormatSelected = viewModel::onHomeDateFormatChanged
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                AppSelectionItem(
                    title = stringResource(R.string.clock_app),
                    selectedAppName = state.appName(state.home.clockAppPreference),
                    onDefaultClick = { viewModel.onClockAppChanged("") },
                    onChooseClick = { onAppPicked = viewModel::onClockAppChanged }
                )

                Spacer(modifier = Modifier.height(4.dp))

                AppSelectionItem(
                    title = stringResource(R.string.calendar_app),
                    selectedAppName = state.appName(state.home.calendarAppPreference),
                    onDefaultClick = { viewModel.onCalendarAppChanged("") },
                    onChooseClick = { onAppPicked = viewModel::onCalendarAppChanged }
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            ToggleItem(
                title = stringResource(R.string.show_battery_level),
                isChecked = state.home.showBatteryLevel,
                onToggleClick = viewModel::onToggleShowBatteryLevel
            )

            if (state.home.showBatteryLevel) {
                Spacer(modifier = Modifier.height(4.dp))

                AppSelectionItem(
                    title = stringResource(R.string.battery_app),
                    selectedAppName = state.appName(state.home.batteryAppPreference),
                    onDefaultClick = { viewModel.onBatteryAppChanged("") },
                    onChooseClick = { onAppPicked = viewModel::onBatteryAppChanged }
                )
            }

            if (state.home.showBatteryLevel ||
                (state.home.showHomeClock && state.home.homeClockMode != HomeClockMode.TimeOnly)
            ) {
                // The slider title has no top padding of its own.
                Spacer(modifier = Modifier.height(16.dp))

                HomeTextSizeSlider(
                    titleRes = R.string.date_battery_size,
                    value = state.home.homeDateTextSize,
                    defaultValue = defaultHomeDateTextSize(
                        state.home.showHomeClock,
                        state.home.homeClockMode
                    ),
                    valueRange = Constants.HOME_DATE_TEXT_SIZE_RANGE,
                    onValueChanged = viewModel::onHomeDateTextSizeChanged
                )

                Spacer(modifier = Modifier.height(8.dp))
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

            ToggleItem(
                title = stringResource(R.string.show_status_bar),
                isChecked = state.main.showStatusBar,
                onToggleClick = viewModel::onToggleShowStatusBar
            )

            Spacer(modifier = Modifier.height(4.dp))

            ToggleItem(
                title = stringResource(R.string.show_navigation_bar),
                isChecked = state.main.showNavigationBar,
                onToggleClick = viewModel::onToggleShowNavigationBar
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

            ToggleItem(
                title = stringResource(R.string.show_keyboard),
                subtitle = stringResource(R.string.show_keyboard_when_the_drawer_is_opened),
                isChecked = state.home.autoOpenKeyboardAllApps,
                onToggleClick = viewModel::onToggleAutoOpenKeyboardAllApps
            )

            if (state.home.autoOpenKeyboardAllApps) {
                Spacer(modifier = Modifier.height(12.dp))

                KeyboardDelayItem(
                    title = stringResource(R.string.keyboard_open_delay),
                    delayMs = state.home.keyboardOpenDelay,
                    onClick = {
                        keyboardOpenDelayInput = state.home.keyboardOpenDelay.toString()
                        showKeyboardOpenDelayDialog = true
                    }
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(
                    // The delay row already has 16dp of space inside its touch area.
                    top = if (state.home.autoOpenKeyboardAllApps) 8.dp else 16.dp,
                    bottom = 16.dp
                )
            )

            ToggleItem(
                title = stringResource(R.string.double_tap_to_lock),
                subtitle = stringResource(R.string.on_home_screen_double_tap_on_empty_space_to_lock),
                // Show the effective state without erasing the saved user choice when the OS
                // temporarily reports the lock-screen permission as unavailable.
                isChecked = state.home.doubleTapToLock && hasLockScreenPermission,
                onToggleClick = {
                    // Recheck on each tap because the permission may have changed outside the app.
                    val permissionGranted = context.hasLockScreenPermission()
                    hasLockScreenPermission = permissionGranted

                    when {
                        // The feature is active, so this tap explicitly disables the preference.
                        // On Android 8, removeLockScreenPermission also revokes device admin.
                        state.home.doubleTapToLock && permissionGranted -> {
                            viewModel.onDoubleTapToLockChanged(false)
                            context.removeLockScreenPermission()
                        }

                        // Permission already exists; no system settings round trip is required.
                        permissionGranted -> {
                            viewModel.onDoubleTapToLockChanged(true)
                        }

                        // Android 9+ requires the user to enable Minimo's accessibility service.
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> {
                            showEnableAccessibilityDialog = true
                        }

                        // Android 8 uses the legacy device-admin permission flow directly.
                        else -> {
                            viewModel.onDoubleTapToLockChanged(true)
                            context.requestLockScreenPermission()
                        }
                    }
                }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

            ToggleItem(
                title = stringResource(R.string.show_hidden_apps),
                subtitle = stringResource(R.string.show_hidden_apps_in_the_search_result_of_the_app_drawer),
                isChecked = state.home.showHiddenAppsInSearch,
                onToggleClick = viewModel::onToggleShowHiddenAppsInSearch
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

            ToggleItem(
                title = stringResource(R.string.auto_open_app),
                subtitle = stringResource(R.string.automatically_open_the_app_if_it_is_the_only_search_result),
                isChecked = state.home.autoOpenApp,
                onToggleClick = viewModel::onToggleAutoOpenApp
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

            ToggleItem(
                title = stringResource(R.string.notification_dots),
                subtitle = stringResource(R.string.display_a_notification_dot_on_the_home_screen_apps),
                isChecked = state.prefs.notificationDot,
                onToggleClick = {
                    if (state.prefs.notificationDot) {
                        viewModel.onToggleNotificationDot()
                    } else {
                        if (context.isNotificationPermissionGranted()) {
                            viewModel.onToggleNotificationDot()
                        } else {
                            showEnableNotificationPermissionDialog = true
                        }
                    }
                }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

            IgnoreSpecialCharacters(
                currentCharacters = state.home.ignoreSpecialCharacters,
                onUpdateCharacters = viewModel::onUpdateIgnoreSpecialCharacters
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

            SearchBarBorderSlider(
                searchBarBorderPercent = state.home.searchBarBorderPercent,
                searchBarBackground = state.home.searchBarBackground,
                onSearchBarBorderPercentChanged = viewModel::onSearchBarBorderPercentChanged
            )

            Spacer(modifier = Modifier.height(12.dp))

            ToggleItem(
                title = stringResource(R.string.search_bar_background),
                isChecked = state.home.searchBarBackground,
                onToggleClick = viewModel::onToggleSearchBarBackground
            )

            Spacer(modifier = Modifier.height(8.dp))

            SettingsDropdownRow(
                title = stringResource(R.string.search_mode),
                description = stringResource(R.string.search_mode_description),
                selectedOption = state.home.searchMode,
                options = SearchMode.entries,
                onOptionSelected = viewModel::onSearchModeChanged,
                optionLabel = { StringUtils.searchModeText(context, it) }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

            ToggleItem(
                title = stringResource(R.string.hide_app_drawer_search),
                subtitle = stringResource(R.string.hide_app_drawer_search_description),
                isChecked = state.home.hideAppDrawerSearch,
                onToggleClick = viewModel::onToggleHideAppDrawerSearch
            )

            if (state.home.hideAppDrawerSearch) {
                Spacer(modifier = Modifier.height(8.dp))

                SettingsDropdownRow(
                    title = stringResource(R.string.minimo_settings_position),
                    selectedOption = state.home.minimoSettingsPosition,
                    options = MinimoSettingsPosition.entries,
                    onOptionSelected = viewModel::onMinimoSettingsPositionChanged,
                    optionLabel = { StringUtils.minimoSettingsPositionText(context, it) }
                )
            }

            if (!state.home.hideAppDrawerSearch) {
                Spacer(modifier = Modifier.height(4.dp))

                ToggleItem(
                    title = stringResource(R.string.search_bar_at_bottom),
                    subtitle = stringResource(R.string.change_the_position_of_the_app_drawer_search_bar_to_the_bottom),
                    isChecked = state.home.drawerSearchBarAtBottom,
                    onToggleClick = viewModel::onToggleDrawerSearchBarAtBottom
                )
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

                ToggleItem(
                    title = stringResource(R.string.show_screen_time),
                    subtitle = stringResource(R.string.show_screen_time_description),
                    isChecked = state.home.showScreenTimeWidget,
                    onToggleClick = {
                        if (state.home.showScreenTimeWidget) {
                            viewModel.onToggleShowScreenTimeWidget()
                        } else {
                            if (context.isAppUsagePermissionGranted()) {
                                viewModel.onToggleShowScreenTimeWidget()
                            } else {
                                showEnableAppUsagePermissionDialog = true
                            }
                        }
                    }
                )

                if (state.home.showScreenTimeWidget) {
                    Spacer(modifier = Modifier.height(12.dp))

                    val screenTimeDetailsName = stringResource(R.string.screen_time_details_option)
                    AppSelectionItem(
                        title = stringResource(R.string.screen_time_app),
                        selectedAppName = if (state.screenTimeOpensDetails) {
                            screenTimeDetailsName
                        } else {
                            state.appName(state.home.screenTimeAppPreference)
                        },
                        onDefaultClick = { viewModel.onScreenTimeAppChanged("") },
                        onChooseClick = { onAppPicked = viewModel::onScreenTimeAppChanged },
                        extraOption = screenTimeDetailsName,
                        onExtraOptionClick = viewModel::onScreenTimeDetailsSelected
                    )
                }
            }

            // App rows already have 16dp of space inside their touch area, so the divider's own
            // margin is smaller on their side.
            val screenTimeAppShown =
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && state.home.showScreenTimeWidget
            HorizontalDivider(
                modifier = Modifier.padding(
                    top = if (screenTimeAppShown) 8.dp else 16.dp,
                    bottom = 16.dp
                )
            )

            ToggleItem(
                title = stringResource(R.string.show_weather),
                subtitle = stringResource(R.string.show_weather_description),
                isChecked = state.home.showWeatherWidget,
                onToggleClick = {
                    val turningOn = !state.home.showWeatherWidget
                    viewModel.onToggleShowWeatherWidget()
                    // Without a location there is no weather: open Weather settings to set one.
                    if (turningOn && !state.prefs.weatherHasLocation) onWeatherSettingsClick()
                }
            )

            if (state.home.showWeatherWidget) {
                Spacer(modifier = Modifier.height(12.dp))

                SettingsItem(
                    name = stringResource(R.string.weather_settings),
                    onClick = onWeatherSettingsClick
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(
                    top = if (state.home.showWeatherWidget) 8.dp else 16.dp,
                    bottom = 8.dp
                )
            )

            AppSelectionItem(
                title = stringResource(R.string.home_swipe_left_app),
                selectedAppName = state.appName(state.home.swipeLeftAppPreference),
                defaultText = stringResource(R.string.none),
                onDefaultClick = { viewModel.onSwipeLeftAppChanged("") },
                onChooseClick = { onAppPicked = viewModel::onSwipeLeftAppChanged }
            )

            Spacer(modifier = Modifier.height(4.dp))

            AppSelectionItem(
                title = stringResource(R.string.home_swipe_right_app),
                selectedAppName = state.appName(state.home.swipeRightAppPreference),
                defaultText = stringResource(R.string.none),
                onDefaultClick = { viewModel.onSwipeRightAppChanged("") },
                onChooseClick = { onAppPicked = viewModel::onSwipeRightAppChanged }
            )

            HorizontalDivider(modifier = Modifier.padding(top = 8.dp, bottom = 16.dp))

            ToggleItem(
                title = stringResource(R.string.fast_scroller),
                subtitle = stringResource(R.string.fast_scroller_description),
                isChecked = state.home.enableFastScroller,
                onToggleClick = viewModel::onToggleFastScroller
            )

            if (state.home.enableFastScroller) {
                Spacer(modifier = Modifier.height(8.dp))

                SettingsDropdownRow(
                    title = stringResource(R.string.fast_scroller_alignment),
                    selectedOption = state.home.fastScrollerAlignment,
                    options = FastScrollerAlignment.entries,
                    onOptionSelected = viewModel::onFastScrollerAlignmentChanged,
                    optionLabel = { StringUtils.fastScrollerAlignmentText(context, it) }
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

            ToggleItem(
                title = stringResource(R.string.hide_settings_icon),
                subtitle = stringResource(R.string.hide_settings_icon_description),
                isChecked = state.home.hideSettingsIcon,
                onToggleClick = viewModel::onToggleHideSettingsIcon
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

            ToggleItem(
                title = stringResource(R.string.compact_app_touch_area),
                subtitle = stringResource(R.string.compact_app_touch_area_description),
                isChecked = state.home.compactAppTouchArea,
                onToggleClick = viewModel::onToggleCompactAppTouchArea
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

            ToggleItem(
                title = stringResource(R.string.done_opens_first_app),
                subtitle = stringResource(R.string.done_opens_first_app_description),
                isChecked = state.home.keyboardDoneOpensFirstApp,
                onToggleClick = viewModel::onToggleKeyboardDoneOpensFirstApp
            )

            Spacer(modifier = Modifier.height(8.dp))
        }

        if (showEnableAccessibilityDialog) {
            ConfirmDialog(
                title = stringResource(R.string.enable_accessibility_dialog_title),
                text = stringResource(
                    R.string.enable_accessibility_dialog_message,
                    stringResource(R.string.app_name)
                ),
                confirmText = stringResource(R.string.open_settings),
                dismissText = stringResource(R.string.dismiss),
                onConfirm = {
                    // Persist the user's intent before leaving the app. The switch only appears
                    // enabled after the lifecycle permission check observes the granted service.
                    viewModel.onDoubleTapToLockChanged(true)
                    context.requestLockScreenPermission()
                    showEnableAccessibilityDialog = false
                },
                onDismiss = {
                    showEnableAccessibilityDialog = false
                }
            )
        }

        if (showEnableNotificationPermissionDialog) {
            ConfirmDialog(
                title = stringResource(R.string.notification_access_required),
                text = stringResource(R.string.notification_access_required_description),
                confirmText = stringResource(R.string.open_settings),
                dismissText = stringResource(R.string.dismiss),
                onConfirm = {
                    context.openNotificationSettings()
                    showEnableNotificationPermissionDialog = false
                    viewModel.onToggleNotificationDot()
                },
                onDismiss = {
                    showEnableNotificationPermissionDialog = false
                }
            )
        }

        if (showEnableAppUsagePermissionDialog) {
            ConfirmDialog(
                title = stringResource(R.string.app_usage_access),
                text = stringResource(R.string.app_usage_access_description),
                confirmText = stringResource(R.string.open_settings),
                dismissText = stringResource(R.string.dismiss),
                onConfirm = {
                    context.openUsageAccessSettings()
                    showEnableAppUsagePermissionDialog = false
                },
                onDismiss = {
                    showEnableAppUsagePermissionDialog = false
                }
            )
        }

        if (showSetWallpaperToThemeColorDialog) {
            ConfirmDialog(
                title = stringResource(R.string.set_wallpaper_to_theme_color),
                text = stringResource(R.string.set_wallpaper_to_theme_color_dialog_message),
                confirmText = stringResource(R.string.btn_continue),
                onConfirm = {
                    viewModel.onToggleSetWallpaperToThemeColor()
                    showSetWallpaperToThemeColorDialog = false
                },
                onDismiss = {
                    showSetWallpaperToThemeColorDialog = false
                }
            )
        }

        if (showKeyboardOpenDelayDialog) {
            KeyboardDelayDialog(
                title = stringResource(R.string.keyboard_open_delay),
                currentDelay = keyboardOpenDelayInput,
                delayRange = KEYBOARD_OPEN_DELAY_RANGE,
                defaultDelay = Constants.DEFAULT_KEYBOARD_OPEN_DELAY,
                onDelayChange = { keyboardOpenDelayInput = it },
                onUpdate = { delay ->
                    viewModel.onKeyboardOpenDelayChanged(delay)
                    showKeyboardOpenDelayDialog = false
                },
                onDismiss = {
                    showKeyboardOpenDelayDialog = false
                }
            )
        }

        onAppPicked?.let { onPicked ->
            AppPickerDialog(
                onDismissRequest = { onAppPicked = null },
                onAppSelected = { appInfo ->
                    onPicked(appInfo.preferenceValue)
                    onAppPicked = null
                }
            )
        }
    }
}

@Composable
fun AppSelectionItem(
    title: String,
    selectedAppName: String,
    defaultText: String = stringResource(R.string.default_app),
    onDefaultClick: () -> Unit,
    onChooseClick: () -> Unit,
    // A third choice after Choose, such as Minimo's own screen.
    extraOption: String? = null,
    onExtraOptionClick: () -> Unit = {}
) {
    var showMenu by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { showMenu = true }
            .padding(
                horizontal = Dimens.APP_HORIZONTAL_SPACING,
                vertical = 16.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(0.65f),
            fontSize = 20.sp
        )
        Spacer(modifier = Modifier.width(16.dp))
        Box(
            modifier = Modifier.weight(0.35f),
            contentAlignment = Alignment.CenterEnd
        ) {
            Box {
                Text(
                    text = selectedAppName.ifEmpty { defaultText },
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End
                )
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(defaultText) },
                        onClick = {
                            showMenu = false
                            onDefaultClick()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.choose)) },
                        onClick = {
                            showMenu = false
                            onChooseClick()
                        }
                    )
                    if (extraOption != null) {
                        DropdownMenuItem(
                            text = { Text(extraOption) },
                            onClick = {
                                showMenu = false
                                onExtraOptionClick()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun KeyboardDelayItem(
    title: String,
    delayMs: Long,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(
                horizontal = Dimens.APP_HORIZONTAL_SPACING,
                vertical = 16.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(0.65f),
            fontSize = 20.sp
        )
        Spacer(modifier = Modifier.width(16.dp))
        Box(
            modifier = Modifier.weight(0.35f),
            contentAlignment = Alignment.CenterEnd
        ) {
            Text(
                text = "${delayMs}ms",
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End
            )
        }
    }
}

@Composable
fun KeyboardDelayDialog(
    title: String,
    currentDelay: String,
    delayRange: ClosedRange<Long>,
    defaultDelay: Long,
    onDelayChange: (String) -> Unit,
    onUpdate: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }

    var delayValue by remember {
        mutableStateOf(
            TextFieldValue(
                text = currentDelay,
                selection = TextRange(currentDelay.length)
            )
        )
    }

    val isValid = delayValue.text.toLongOrNull()?.let { it in delayRange } == true

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title) },
        text = {
            Column {
                OutlinedTextField(
                    modifier = Modifier.focusRequester(focusRequester),
                    value = delayValue,
                    onValueChange = { newValue ->
                        if (newValue.text.all { it.isDigit() }) {
                            delayValue = newValue
                            onDelayChange(newValue.text)
                        }
                    },
                    singleLine = true,
                    label = { Text(stringResource(R.string.delay_in_milliseconds)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.keyboard_delay_min, delayRange.start),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.keyboard_delay_max, delayRange.endInclusive),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.keyboard_delay_default, defaultDelay),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    delayValue.text.toLongOrNull()?.let { onUpdate(it) }
                },
                enabled = isValid
            ) {
                Text(text = stringResource(R.string.update))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss
            ) {
                Text(text = stringResource(R.string.dismiss))
            }
        }
    )

    LaunchedEffect(focusRequester) {
        awaitFrame()
        focusRequester.requestFocus()
    }
}
