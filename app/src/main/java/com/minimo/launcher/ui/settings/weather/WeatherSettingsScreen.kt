package com.minimo.launcher.ui.settings.weather

import android.Manifest
import android.app.Activity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.minimo.launcher.R
import com.minimo.launcher.data.weather.WeatherCoordinates
import com.minimo.launcher.data.weather.WeatherSettings
import com.minimo.launcher.data.weather.WeatherUnit
import com.minimo.launcher.ui.components.WeatherAttribution
import com.minimo.launcher.ui.settings.customisation.components.SettingsDropdownRow
import com.minimo.launcher.ui.settings.customisation.components.ToggleItem
import com.minimo.launcher.ui.theme.Dimens
import com.minimo.launcher.utils.openAppDetailsSettings
import com.minimo.launcher.utils.openLocationSettings
import kotlinx.coroutines.awaitCancellation

private const val LOCATION_PERMISSION = Manifest.permission.ACCESS_COARSE_LOCATION

private val SAVE_BUTTON_WIDTH = 56.dp

/** The start padding of [ButtonDefaults.TextButtonWithIconContentPadding]. */
private val LOCATION_BUTTON_START_PADDING = 12.dp

/** What to do once location permission is granted. */
private enum class LocationAction { FillCoordinates, UpdateOnRefresh }

@Composable
fun WeatherSettingsScreen(
    viewModel: WeatherSettingsViewModel,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val state by viewModel.state.collectAsStateWithLifecycle()

    var pendingAction by rememberSaveable { mutableStateOf<LocationAction?>(null) }
    var rationaleBeforeRequest by rememberSaveable { mutableStateOf(false) }
    var requestedBefore by rememberSaveable { mutableStateOf(false) }
    var showPermissionDialog by remember { mutableStateOf(false) }

    // Location turned off on the device: the action waits while the user turns it on in the
    // system settings, and runs once they come back with it on.
    var showLocationOffDialog by rememberSaveable { mutableStateOf(false) }
    var actionAfterLocationOn by rememberSaveable { mutableStateOf<LocationAction?>(null) }

    fun runAction(action: LocationAction) {
        if (!viewModel.isLocationEnabled()) {
            actionAfterLocationOn = action
            showLocationOffDialog = true
            return
        }
        when (action) {
            LocationAction.FillCoordinates -> viewModel.fetchCurrentLocation()
            LocationAction.UpdateOnRefresh -> viewModel.onUseDeviceLocationChanged(true)
        }
    }

    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val action = pendingAction
            pendingAction = null
            when {
                granted -> action?.let(::runAction)
                // No rationale before or after: Android didn't ask, as the permission was already
                // denied for good, and only the app's system settings can allow it now. Denying
                // for good right now (rationale before, none after) is the user's answer. On the
                // first request there is no rationale either way: a prompt dismissed without an
                // answer is not a denial, so the dialog waits for a later request.
                activity != null && requestedBefore && !rationaleBeforeRequest &&
                        !activity.shouldShowLocationRationale() -> showPermissionDialog = true
            }
        }

    fun withLocationPermission(action: LocationAction) {
        if (viewModel.hasLocationPermission()) {
            runAction(action)
        } else {
            pendingAction = action
            rationaleBeforeRequest = activity?.shouldShowLocationRationale() == true
            requestedBefore = state.locationPermissionRequested
            viewModel.onLocationPermissionRequested()
            permissionLauncher.launch(LOCATION_PERMISSION)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(Unit) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            if (!viewModel.hasLocationPermission()) viewModel.onLocationPermissionMissingOnStarted()

            // Back from the system's location setting: carry on if it was turned on, and drop the
            // action if not, so it never runs long after.
            val action = actionAfterLocationOn
            if (action != null && !showLocationOffDialog) {
                actionAfterLocationOn = null
                if (viewModel.isLocationEnabled() && viewModel.hasLocationPermission()) {
                    runAction(action)
                }
            }

            // Stopped (screen off, another app): no location search while nobody is looking.
            try {
                awaitCancellation()
            } finally {
                viewModel.cancelLocationFetch()
            }
        }
    }

    Scaffold(
        topBar = { WeatherTopBar(onBackClick) },
        containerColor = MaterialTheme.colorScheme.surface
    ) { paddingValues ->
        if (!state.loaded) return@Scaffold

        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .fillMaxSize()
                .padding(paddingValues)
                .navigationBarsPadding()
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            CoordinateFields(
                latitude = viewModel.latitudeInput,
                longitude = viewModel.longitudeInput,
                status = coordinateInputStatus(
                    latitudeInput = viewModel.latitudeInput,
                    longitudeInput = viewModel.longitudeInput,
                    savedLatitude = state.latitude,
                    savedLongitude = state.longitude
                ),
                fetchingLocation = state.fetchingLocation,
                onLatitudeChange = viewModel::onLatitudeInputChanged,
                onLongitudeChange = viewModel::onLongitudeInputChanged,
                onSaveClick = viewModel::onSaveCoordinates,
                onUseCurrentLocationClick = {
                    withLocationPermission(LocationAction.FillCoordinates)
                }
            )

            // The location button above already has space inside its touch area.
            HorizontalDivider(modifier = Modifier.padding(top = 8.dp, bottom = 16.dp))

            ToggleItem(
                title = stringResource(R.string.update_location_on_refresh),
                subtitle = stringResource(R.string.update_location_on_refresh_description),
                isChecked = state.useDeviceLocation,
                onToggleClick = {
                    if (state.useDeviceLocation) {
                        viewModel.onUseDeviceLocationChanged(false)
                    } else {
                        withLocationPermission(LocationAction.UpdateOnRefresh)
                    }
                }
            )

            Spacer(modifier = Modifier.height(12.dp))

            val unitLabels = WeatherUnit.entries.associateWith { unit ->
                stringResource(
                    when (unit) {
                        WeatherUnit.Celsius -> R.string.celsius
                        WeatherUnit.Fahrenheit -> R.string.fahrenheit
                    }
                )
            }
            SettingsDropdownRow(
                title = stringResource(R.string.temperature_unit),
                selectedOption = state.unit,
                options = WeatherUnit.entries,
                onOptionSelected = viewModel::onUnitChanged,
                optionLabel = { unitLabels.getValue(it) }
            )

            val intervalLabels = WeatherSettings.REFRESH_INTERVAL_OPTIONS_MINUTES
                .associateWith { refreshIntervalLabel(it) }
            SettingsDropdownRow(
                title = stringResource(R.string.refresh_interval),
                // Always one of the options: any other stored value reads as the default.
                selectedOption = state.refreshIntervalMinutes,
                options = WeatherSettings.REFRESH_INTERVAL_OPTIONS_MINUTES,
                onOptionSelected = viewModel::onRefreshIntervalChanged,
                optionLabel = { intervalLabels.getValue(it) }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

            WeatherAttribution(
                modifier = Modifier.padding(horizontal = Dimens.APP_HORIZONTAL_SPACING)
            )

            Spacer(modifier = Modifier.height(24.dp))
        }

        if (showLocationOffDialog) {
            AlertDialog(
                onDismissRequest = {
                    showLocationOffDialog = false
                    actionAfterLocationOn = null
                },
                title = { Text(stringResource(R.string.location_off)) },
                text = { Text(stringResource(R.string.location_off_description)) },
                confirmButton = {
                    Button(
                        onClick = {
                            showLocationOffDialog = false
                            context.openLocationSettings()
                        }
                    ) {
                        Text(stringResource(R.string.turn_on))
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            showLocationOffDialog = false
                            actionAfterLocationOn = null
                        }
                    ) {
                        Text(stringResource(R.string.dismiss))
                    }
                }
            )
        }

        if (showPermissionDialog) {
            AlertDialog(
                onDismissRequest = { showPermissionDialog = false },
                title = { Text(stringResource(R.string.location_access)) },
                text = { Text(stringResource(R.string.location_access_description)) },
                confirmButton = {
                    Button(
                        onClick = {
                            showPermissionDialog = false
                            context.openAppDetailsSettings()
                        }
                    ) {
                        Text(stringResource(R.string.open_settings))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showPermissionDialog = false }) {
                        Text(stringResource(R.string.dismiss))
                    }
                }
            )
        }
    }
}

/**
 * Latitude and longitude fields with Save at the end of the row, enabled once the fields differ
 * from the saved coordinates, and "use current location" below them.
 */
@Composable
private fun CoordinateFields(
    latitude: String,
    longitude: String,
    status: CoordinateInputStatus,
    fetchingLocation: Boolean,
    onLatitudeChange: (String) -> Unit,
    onLongitudeChange: (String) -> Unit,
    onSaveClick: () -> Unit,
    onUseCurrentLocationClick: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    val incomplete = status == CoordinateInputStatus.Incomplete
    val canSave = status == CoordinateInputStatus.Savable

    val latitudeError = when {
        latitude.isNotBlank() && WeatherCoordinates.parseLatitude(latitude) == null ->
            stringResource(R.string.latitude_error)

        incomplete && latitude.isBlank() -> stringResource(R.string.coordinate_required)
        else -> null
    }
    val longitudeError = when {
        longitude.isNotBlank() && WeatherCoordinates.parseLongitude(longitude) == null ->
            stringResource(R.string.longitude_error)

        incomplete && longitude.isBlank() -> stringResource(R.string.coordinate_required)
        else -> null
    }

    // An outlined field's box starts below half its floating label, a gap that grows with the
    // font size. Material sets it to half of bodySmall's line height; the same gap above the save
    // button lines it up with the boxes at any font size.
    val labelLineHeight = MaterialTheme.typography.bodySmall.lineHeight
    val labelHalfHeight = with(LocalDensity.current) {
        (if (labelLineHeight.isSp) labelLineHeight else 16.sp).toDp() / 2
    }

    Column(modifier = Modifier.padding(horizontal = Dimens.APP_HORIZONTAL_SPACING)) {
        Row(
            // As tall as the fields, so the button can fill their box height. The errors sit in
            // their own row below, so they never stretch it.
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            CoordinateField(
                value = latitude,
                onValueChange = onLatitudeChange,
                label = stringResource(R.string.latitude),
                errorText = latitudeError,
                imeAction = ImeAction.Next,
                onImeAction = { focusManager.moveFocus(FocusDirection.Next) },
                modifier = Modifier.weight(1f)
            )
            CoordinateField(
                value = longitude,
                onValueChange = onLongitudeChange,
                label = stringResource(R.string.longitude),
                errorText = longitudeError,
                imeAction = ImeAction.Done,
                onImeAction = {
                    if (canSave) onSaveClick()
                    focusManager.clearFocus()
                },
                modifier = Modifier.weight(1f)
            )
            FilledIconButton(
                onClick = {
                    onSaveClick()
                    focusManager.clearFocus()
                },
                enabled = canSave,
                shape = OutlinedTextFieldDefaults.shape,
                modifier = Modifier
                    .padding(top = labelHalfHeight)
                    .fillMaxHeight()
                    .width(SAVE_BUTTON_WIDTH)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = stringResource(R.string.save),
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        if (latitudeError != null || longitudeError != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FieldError(latitudeError, Modifier.weight(1f))
                FieldError(longitudeError, Modifier.weight(1f))
                Spacer(modifier = Modifier.width(SAVE_BUTTON_WIDTH))
            }
        }

        TextButton(
            onClick = onUseCurrentLocationClick,
            enabled = !fetchingLocation,
            contentPadding = ButtonDefaults.TextButtonWithIconContentPadding,
            // Shifted by the start padding, so the icon starts at the latitude field's edge while
            // the ripple keeps its padding.
            modifier = Modifier
                .align(Alignment.Start)
                .offset(x = -LOCATION_BUTTON_START_PADDING)
        ) {
            Box(modifier = Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                if (fetchingLocation) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(
                        painter = painterResource(R.drawable.ic_my_location),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.use_current_location))
        }
    }
}

@Composable
private fun CoordinateField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    errorText: String?,
    imeAction: ImeAction,
    onImeAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        singleLine = true,
        isError = errorText != null,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Decimal,
            imeAction = imeAction
        ),
        keyboardActions = KeyboardActions(onAny = { onImeAction() }),
        // The error is shown below the row, so screen readers get it from here.
        modifier = modifier.semantics { if (errorText != null) error(errorText) }
    )
}

/** A field's error, below it: styled like the supporting text of a text field. */
@Composable
private fun FieldError(text: String?, modifier: Modifier = Modifier) {
    Text(
        text = text.orEmpty(),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        modifier = modifier
            .padding(horizontal = 16.dp)
            .clearAndSetSemantics { }
    )
}

@Composable
private fun WeatherTopBar(onBackClick: () -> Unit) {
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
            text = stringResource(R.string.weather),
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
}

@Composable
private fun refreshIntervalLabel(minutes: Int): String =
    if (minutes < 60) {
        pluralStringResource(R.plurals.weather_interval_minutes, minutes, minutes)
    } else {
        val hours = minutes / 60
        pluralStringResource(R.plurals.weather_interval_hours, hours, hours)
    }

private fun Activity.shouldShowLocationRationale(): Boolean =
    ActivityCompat.shouldShowRequestPermissionRationale(this, LOCATION_PERMISSION)
