package com.minimo.launcher.data.weather

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.milliseconds

/**
 * One-off coarse location fixes from the platform [LocationManager], without Play Services, so
 * it works the same in both flavors. Never tracks the location: each call asks for one fix.
 */
@Singleton
class WeatherLocationProvider @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun hasPermission(): Boolean = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_COARSE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED

    /** Whether the device's location setting is on; off, no app can get a fix. */
    fun isLocationEnabled(): Boolean {
        val manager = context.getSystemService(LocationManager::class.java) ?: return false
        return LocationManagerCompat.isLocationEnabled(manager)
    }

    /**
     * A coarse location, or null when there is no permission, location is off, or no fix arrives
     * in time. A recent fix another app already obtained is reused, so the radios stay idle.
     * Otherwise every usable provider is asked at once and the first fix wins: the network or
     * fused provider alone often has nothing (no Wi-Fi or cell data, or Google's location accuracy
     * off), while the GPS still finds one.
     */
    @SuppressLint("MissingPermission")
    suspend fun getCoarseLocation(): Location? {
        if (!hasPermission()) return null
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        if (!LocationManagerCompat.isLocationEnabled(manager)) return null

        val providers = candidateProviders(manager)
        val lastKnown = providers.mapNotNull { provider ->
            try {
                manager.getLastKnownLocation(provider)
            } catch (exception: SecurityException) {
                Timber.w(exception)
                null
            }
        }.maxByOrNull { it.elapsedRealtimeNanos }

        if (lastKnown != null && lastKnown.ageMillis() <= RECENT_FIX_MAX_AGE_MILLIS) return lastKnown

        val active = providers.filter { it != LocationManager.PASSIVE_PROVIDER }
        if (active.isEmpty()) return lastKnown
        val fresh = withTimeoutOrNull(FIX_TIMEOUT_MILLIS.milliseconds) { firstFix(manager, active) }
        return fresh ?: lastKnown
    }

    /** Asks [providers] together; the first fix wins and the other requests are cancelled. */
    private suspend fun firstFix(manager: LocationManager, providers: List<String>): Location? =
        coroutineScope {
            val fixes = Channel<Location?>(providers.size)
            providers.forEach { provider ->
                launch { fixes.send(currentLocation(manager, provider)) }
            }
            try {
                // A provider without a fix answers null; wait for the others before giving up.
                repeat(providers.size) {
                    fixes.receive()?.let { return@coroutineScope it }
                }
                null
            } finally {
                coroutineContext.cancelChildren()
            }
        }

    @SuppressLint("MissingPermission")
    private suspend fun currentLocation(manager: LocationManager, provider: String): Location? =
        suspendCancellableCoroutine { continuation ->
            val cancellationSignal = CancellationSignal()
            continuation.invokeOnCancellation { cancellationSignal.cancel() }
            try {
                LocationManagerCompat.getCurrentLocation(
                    manager,
                    provider,
                    cancellationSignal,
                    ContextCompat.getMainExecutor(context)
                ) { location -> if (continuation.isActive) continuation.resume(location) }
            } catch (exception: Exception) {
                // A provider may refuse coarse-only access or vanish between the check and the call.
                Timber.w(exception)
                if (continuation.isActive) continuation.resume(null)
            }
        }

    /** Enabled providers that work with coarse access; passive only reads others' fixes. */
    private fun candidateProviders(manager: LocationManager): List<String> {
        val preferred = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
                // From Android 12 coarse access may use the GPS too, its fix made approximate.
                add(LocationManager.GPS_PROVIDER)
            }
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
        }
        val available = manager.allProviders.toSet()
        return preferred.filter { provider ->
            provider in available && (provider == LocationManager.PASSIVE_PROVIDER ||
                    runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false))
        }
    }

    private fun Location.ageMillis(): Long =
        (SystemClock.elapsedRealtimeNanos() - elapsedRealtimeNanos) / 1_000_000

    private companion object {
        const val RECENT_FIX_MAX_AGE_MILLIS = 10 * 60 * 1000L

        // Long enough for a GPS fix from a cold start under open sky.
        const val FIX_TIMEOUT_MILLIS = 30_000L
    }
}
