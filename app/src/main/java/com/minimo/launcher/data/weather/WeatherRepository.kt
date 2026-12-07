package com.minimo.launcher.data.weather

import android.os.SystemClock
import com.minimo.launcher.data.PreferenceHelper
import com.minimo.launcher.data.Prefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

data class WeatherState(
    val data: WeatherData? = null,
    val isRefreshing: Boolean = false,
    val lastRefreshFailed: Boolean = false
)

/**
 * Holds the weather shown on Home and decides when to fetch it. There is no background work:
 * each time Home is shown it calls [refreshWhileHomeShown], which fetches only when the forecast
 * is due, so a launcher in the background never touches the network. The last result is cached in preferences and shown at once on start.
 *
 * The saved coordinates are the only source of the location: without them there is no weather
 * at all, and the cache is dropped.
 *
 * Looking for the device location happens only while Home is resumed: it stops as soon as Home
 * is not, for example when the screen turns off. A weather request already sent always finishes.
 */
@Singleton
class WeatherRepository @Inject constructor(
    private val preferenceHelper: PreferenceHelper,
    private val client: OpenMeteoClient,
    private val locationProvider: WeatherLocationProvider
) {
    // Refreshes run here, not in the caller, so leaving Home mid-request still keeps the result.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val settings = preferenceHelper.getWeatherSettingsFlow()
    private val mutex = Mutex()
    private val cacheLoaded = CompletableDeferred<Unit>()

    private val _state = MutableStateFlow(WeatherState())
    val state: StateFlow<WeatherState> = _state.asStateFlow()

    // elapsedRealtime of the last failed fetch; automatic retries wait RETRY_BACKOFF after it.
    // Only touched while holding [mutex].
    private var lastFailureElapsed: Long? = null

    // Only touched on the main thread, by the detail sheet's Refresh.
    private var manualRefresh: Job? = null

    // Above zero while Home is shown, that is while [refreshWhileHomeShown] runs.
    private val homeShown = MutableStateFlow(0)

    init {
        scope.launch {
            val cached = if (settings.first().hasLocation) {
                WeatherData.fromJson(preferenceHelper.observe(Prefs.weatherCache).first())
            } else {
                null
            }
            _state.update { it.copy(data = cached) }
            cacheLoaded.complete(Unit)

            // A new location or unit replaces the forecast at once, wherever it was changed. No
            // fetch for the first value: the process can start in the background (the notification
            // listener starts it), and Home fetches anything missing once it is shown.
            var isFirst = true
            settings
                .distinctUntilChangedBy { listOf(it.enabled, it.latitude, it.longitude, it.unit) }
                .collect { current ->
                    when {
                        !current.hasLocation -> clearForecast()
                        !isFirst -> refresh(RefreshMode.SettingsChanged)
                    }
                    isFirst = false
                }
        }
    }

    /**
     * Fetches if the forecast is due, then suspends until cancelled. Call it each time Home is
     * resumed and cancel it when Home is not: that also stops a location search still running.
     */
    suspend fun refreshWhileHomeShown() {
        homeShown.update { it + 1 }
        try {
            scope.launch { refresh(RefreshMode.Auto) }
            awaitCancellation()
        } finally {
            homeShown.update { it - 1 }
        }
    }

    /**
     * The detail sheet's Refresh: fetches now, ignoring the interval and the retry backoff. A tap
     * while one is already queued or running is ignored. Call on the main thread.
     */
    fun refreshNow() {
        if (manualRefresh?.isActive == true) return
        manualRefresh = scope.launch { refresh(RefreshMode.Manual) }
    }

    /** No saved location: nothing to show, and a forecast for an old place must not linger. */
    private suspend fun clearForecast() {
        mutex.withLock {
            if (_state.value.data == null) return
            _state.update { it.copy(data = null, lastRefreshFailed = false) }
            preferenceHelper.set(Prefs.weatherCache, null)
        }
    }

    private suspend fun refresh(mode: RefreshMode) {
        cacheLoaded.await()
        mutex.withLock {
            var current = settings.first()
            if (!current.enabled) return
            val data = _state.value.data
            val proceed = when (mode) {
                RefreshMode.Auto -> isDue(current, data)
                RefreshMode.SettingsChanged -> current.hasLocation && data?.matches(current) != true
                RefreshMode.Manual -> true
            }
            if (!proceed) return

            _state.update { it.copy(isRefreshing = true) }
            try {
                // A settings change is fetched for the coordinates just saved, never replaced by a
                // device fix: the saved coordinates are what the Weather settings screen shows.
                if (current.useDeviceLocation && mode != RefreshMode.SettingsChanged) {
                    // Home is no longer shown: stop quietly, and refresh the next time it is.
                    current = withDeviceLocationWhileHomeResumed(current) ?: return
                }
                val latitude = current.latitude ?: return
                val longitude = current.longitude ?: return

                val fetched = client.fetch(
                    latitude = WeatherCoordinates.forRequest(latitude),
                    longitude = WeatherCoordinates.forRequest(longitude),
                    unit = current.unit,
                    nowMillis = System.currentTimeMillis()
                )
                lastFailureElapsed = null
                _state.update { it.copy(data = fetched, lastRefreshFailed = false) }
                preferenceHelper.set(Prefs.weatherCache, fetched.toJson())
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Timber.w(exception, "Weather refresh failed")
                lastFailureElapsed = SystemClock.elapsedRealtime()
                _state.update { it.copy(lastRefreshFailed = true) }
            } finally {
                _state.update { it.copy(isRefreshing = false) }
            }
        }
    }

    /**
     * [withDeviceLocation], stopped as soon as Home is not resumed; null when it was stopped, so
     * the refresh ends without a fetch, a failure or a retry wait.
     */
    private suspend fun withDeviceLocationWhileHomeResumed(
        settings: WeatherSettings
    ): WeatherSettings? = coroutineScope {
        if (homeShown.value == 0) return@coroutineScope null
        val search = async { withDeviceLocation(settings) }
        val stopper = launch {
            homeShown.first { it == 0 }
            search.cancel()
        }
        try {
            search.await()
        } catch (exception: CancellationException) {
            // The refresh itself was cancelled, not just the search: pass that on.
            ensureActive()
            null
        } finally {
            stopper.cancel()
        }
    }

    /** [settings] with a fresh coarse fix, which is also saved; unchanged when none is available. */
    private suspend fun withDeviceLocation(settings: WeatherSettings): WeatherSettings {
        val fix = locationProvider.getCoarseLocation() ?: return settings
        val latitude = WeatherCoordinates.format(fix.latitude)
        val longitude = WeatherCoordinates.format(fix.longitude)
        if (latitude != settings.latitude?.let(WeatherCoordinates::format) ||
            longitude != settings.longitude?.let(WeatherCoordinates::format)
        ) {
            preferenceHelper.setWeatherLocation(latitude, longitude)
        }
        return settings.copy(latitude = latitude.toDouble(), longitude = longitude.toDouble())
    }

    private fun isDue(settings: WeatherSettings, data: WeatherData?): Boolean {
        if (!settings.hasLocation && !settings.useDeviceLocation) return false
        if (inBackoff()) return false
        if (data == null || !data.matches(settings)) return true
        val age = System.currentTimeMillis() - data.fetchedAtMillis
        // A negative age means the clock moved back; refetch rather than trust the cache.
        return age < 0 || age >= settings.refreshIntervalMinutes * MINUTE_MILLIS
    }

    private fun inBackoff(): Boolean {
        val failedAt = lastFailureElapsed ?: return false
        return SystemClock.elapsedRealtime() - failedAt < RETRY_BACKOFF_MILLIS
    }

    private enum class RefreshMode { Auto, SettingsChanged, Manual }

    private companion object {
        const val MINUTE_MILLIS = 60_000L
        const val RETRY_BACKOFF_MILLIS = 15 * MINUTE_MILLIS
    }
}
