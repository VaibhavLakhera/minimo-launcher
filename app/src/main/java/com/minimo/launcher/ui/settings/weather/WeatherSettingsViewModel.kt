package com.minimo.launcher.ui.settings.weather

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.minimo.launcher.R
import com.minimo.launcher.data.Pref
import com.minimo.launcher.data.PreferenceHelper
import com.minimo.launcher.data.Prefs
import com.minimo.launcher.data.weather.WeatherCoordinates
import com.minimo.launcher.data.weather.WeatherLocationProvider
import com.minimo.launcher.data.weather.WeatherUnit
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

data class WeatherSettingsState(
    val loaded: Boolean = false,
    /** The saved coordinates as text; empty when not set. */
    val latitude: String = "",
    val longitude: String = "",
    val useDeviceLocation: Boolean = false,
    val unit: WeatherUnit = WeatherUnit.Celsius,
    val refreshIntervalMinutes: Int = 0,
    /** A location fetch has been running for a moment: shown as progress. */
    val fetchingLocation: Boolean = false,
    val locationPermissionRequested: Boolean = false
)

/** Whether a typed coordinate pair can be saved, and if not, why. */
enum class CoordinateInputStatus { Unchanged, Savable, Invalid, Incomplete }

fun coordinateInputStatus(
    latitudeInput: String,
    longitudeInput: String,
    savedLatitude: String,
    savedLongitude: String
): CoordinateInputStatus {
    if (latitudeInput == savedLatitude && longitudeInput == savedLongitude) {
        return CoordinateInputStatus.Unchanged
    }
    val latitudeBlank = latitudeInput.isBlank()
    val longitudeBlank = longitudeInput.isBlank()
    return when {
        // Both blank clears the location.
        latitudeBlank && longitudeBlank -> CoordinateInputStatus.Savable
        !latitudeBlank && WeatherCoordinates.parseLatitude(latitudeInput) == null ||
                !longitudeBlank && WeatherCoordinates.parseLongitude(longitudeInput) == null ->
            CoordinateInputStatus.Invalid

        latitudeBlank || longitudeBlank -> CoordinateInputStatus.Incomplete
        else -> CoordinateInputStatus.Savable
    }
}

/**
 * The coordinate fields are saved only with Save, both together. A location fix is saved straight
 * away, and the fields always show what is saved once it changes: the saved coordinates are the
 * ones the weather is for. Other settings are saved as they change. The weather repository
 * watches the settings and refetches, so this screen never fetches weather itself.
 */
@HiltViewModel
class WeatherSettingsViewModel @Inject constructor(
    private val preferenceHelper: PreferenceHelper,
    private val locationProvider: WeatherLocationProvider,
    @ApplicationContext private val context: Context
) : ViewModel() {
    private val _state = MutableStateFlow(WeatherSettingsState())
    val state: StateFlow<WeatherSettingsState> = _state.asStateFlow()

    private var locationFetch: Job? = null

    // Compose state rather than a flow, so typing updates the fields in the same frame.
    var latitudeInput by mutableStateOf("")
        private set
    var longitudeInput by mutableStateOf("")
        private set

    init {
        viewModelScope.launch {
            preferenceHelper.getWeatherSettingsFlow().collect { settings ->
                val latitude = settings.latitude?.let(WeatherCoordinates::format).orEmpty()
                val longitude = settings.longitude?.let(WeatherCoordinates::format).orEmpty()
                val previous = _state.value
                if (!previous.loaded || latitude != previous.latitude || longitude != previous.longitude) {
                    showInFields(latitude, longitude)
                }
                _state.update {
                    it.copy(
                        loaded = true,
                        latitude = latitude,
                        longitude = longitude,
                        useDeviceLocation = settings.useDeviceLocation,
                        unit = settings.unit,
                        refreshIntervalMinutes = settings.refreshIntervalMinutes
                    )
                }
            }
        }
        viewModelScope.launch {
            preferenceHelper.observe(Prefs.locationPermissionRequested).collect { requested ->
                _state.update { it.copy(locationPermissionRequested = requested) }
            }
        }
    }

    fun onLatitudeInputChanged(text: String) {
        latitudeInput = text
    }

    fun onLongitudeInputChanged(text: String) {
        longitudeInput = text
    }

    /** Saves the typed coordinates together. Typed coordinates stop the device location updates. */
    fun onSaveCoordinates() {
        val saved = _state.value
        val status =
            coordinateInputStatus(latitudeInput, longitudeInput, saved.latitude, saved.longitude)
        if (status != CoordinateInputStatus.Savable) return
        val latitude =
            WeatherCoordinates.parseLatitude(latitudeInput)?.let(WeatherCoordinates::format)
        val longitude =
            WeatherCoordinates.parseLongitude(longitudeInput)?.let(WeatherCoordinates::format)
        // Shows the saved form ("12,50" becomes "12.5") even when the stored value is unchanged.
        showInFields(latitude.orEmpty(), longitude.orEmpty())
        viewModelScope.launch {
            preferenceHelper.setWeatherLocation(latitude, longitude, stopUsingDeviceLocation = true)
        }
    }

    fun onUnitChanged(unit: WeatherUnit) = save(Prefs.weatherUnit, unit)

    fun onRefreshIntervalChanged(minutes: Int) =
        save(Prefs.weatherRefreshIntervalMinutes, minutes)

    /** Call only with location permission granted when [enabled] is true. */
    fun onUseDeviceLocationChanged(enabled: Boolean) {
        save(Prefs.weatherUseDeviceLocation, enabled)
        if (enabled) fetchCurrentLocation()
    }

    fun hasLocationPermission(): Boolean = locationProvider.hasPermission()

    fun isLocationEnabled(): Boolean = locationProvider.isLocationEnabled()

    /** Called just before the system is asked for location permission. */
    fun onLocationPermissionRequested() = save(Prefs.locationPermissionRequested, true)

    /** The permission was revoked while away: the toggle cannot stay on without it. */
    fun onLocationPermissionMissingOnStarted() {
        // Reads the stored value: on first start the screen state may not have loaded yet.
        viewModelScope.launch {
            if (preferenceHelper.getWeatherSettingsFlow().first().useDeviceLocation) {
                preferenceHelper.set(Prefs.weatherUseDeviceLocation, false)
            }
        }
    }

    /** Saves the coordinates of one coarse fix. Call only with location permission. */
    fun fetchCurrentLocation() {
        if (locationFetch?.isActive == true) return
        locationFetch = viewModelScope.launch {
            // A recent fix comes back at once: progress shows only when the fetch takes a while,
            // so the "use current location" button does not flicker.
            val progress = launch {
                delay(LOCATION_PROGRESS_DELAY_MILLIS.milliseconds)
                _state.update { it.copy(fetchingLocation = true) }
            }
            try {
                val fix = locationProvider.getCoarseLocation()
                if (fix == null) {
                    Toast.makeText(context, R.string.location_unavailable, Toast.LENGTH_SHORT)
                        .show()
                } else {
                    val latitude = WeatherCoordinates.format(fix.latitude)
                    val longitude = WeatherCoordinates.format(fix.longitude)
                    // Replaces any unsaved typing, even when the fix matches what is saved.
                    showInFields(latitude, longitude)
                    preferenceHelper.setWeatherLocation(latitude, longitude)
                }
            } finally {
                progress.cancel()
                _state.update { it.copy(fetchingLocation = false) }
            }
        }
    }

    /**
     * The screen is no longer visible, for example the screen turned off: stops the search, so
     * the location radios do not keep running for nobody. It is not restarted on return.
     */
    fun cancelLocationFetch() {
        locationFetch?.cancel()
    }

    private fun showInFields(latitude: String, longitude: String) {
        latitudeInput = latitude
        longitudeInput = longitude
    }

    private fun <T> save(pref: Pref<T, *>, value: T) {
        viewModelScope.launch { preferenceHelper.set(pref, value) }
    }

    private companion object {
        const val LOCATION_PROGRESS_DELAY_MILLIS = 400L
    }
}
