package com.minimo.launcher.utils

import android.app.usage.UsageEvents
import android.app.usage.UsageEventsQuery
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.annotation.RequiresApi
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import timber.log.Timber
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.min

/**
 * How long apps other than launchers were in front with the screen on, since [dayStart]: midnight
 * in the time zone it was counted in, so a count made in another time zone is for another day.
 */
data class ScreenTime(val dayStart: ZonedDateTime, val millis: Long) {
    /** Whether it is for today's date. */
    fun isToday(): Boolean = dayStart.toLocalDate() == LocalDate.now()
}

/** An app's share of a day's screen time. */
data class AppScreenTime(val packageName: String, val millis: Long, val opens: Int)

/** A day's screen time with what it was made of, for the details screen. */
data class ScreenTimeDetails(
    val screenTime: ScreenTime,
    // Apps by time in front, most first; together they add up to the screen time.
    val apps: List<AppScreenTime>,
    // Time in each hour from midnight.
    val hours: List<Long>,
    val unlocks: Int,
    val opens: Int
)

@Singleton
class ScreenTimeHelper @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val _todayCounts = MutableSharedFlow<ScreenTime>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    /** Each count of today, wherever it is made, so Home can show the details screen's. */
    val todayCounts: SharedFlow<ScreenTime> = _todayCounts

    /**
     * Today's screen time, or null when Android gives no usage data: it has none until the user
     * unlocks after a restart, and none when the query fails. Never a made-up 0.
     */
    @RequiresApi(Build.VERSION_CODES.Q)
    fun today(): ScreenTime? = count(null)?.screenTime

    /** [date]'s screen time in detail, up to now for today. Null as for [today]. */
    @RequiresApi(Build.VERSION_CODES.Q)
    fun details(date: LocalDate): ScreenTimeDetails? = count(date)

    /** For today when [date] is null, taking the day from now itself. */
    @RequiresApi(Build.VERSION_CODES.Q)
    private fun count(date: LocalDate?): ScreenTimeDetails? {
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        // The day of now itself, so the two agree even if midnight passes meanwhile.
        val day = date ?: Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val dayStart = day.atStartOfDay(zone)
        val dayStartMillis = dayStart.toInstant().toEpochMilli()
        val dayEndMillis = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = min(now, dayEndMillis)
        if (end <= dayStartMillis) return null

        // Read from before midnight, so a session already running then is matched with its own
        // start and counted from midnight, instead of being dropped.
        val queryStart = dayStartMillis - QUERY_LOOKBACK_MILLIS

        return try {
            val usageStatsManager =
                context.getSystemService(UsageStatsManager::class.java) ?: return null
            val startedAt = SystemClock.elapsedRealtime()
            val events = queryEvents(usageStatsManager, queryStart, end)
            if (events == null) {
                Timber.w("No usage events for %s: user locked, or no events", day)
                return null
            }

            // By the clock, so each hour's time matches its label on a day the clocks change.
            val hourStarts = LongArray(24) {
                day.atTime(it, 0).atZone(zone).toInstant().toEpochMilli()
            }
            val counter = ForegroundTimeCounter(dayStartMillis, uncountedPackages(), hourStarts)
            val event = UsageEvents.Event()
            var eventCount = 0
            while (events.getNextEvent(event)) {
                counter.onEvent(
                    event.eventType,
                    event.packageName.orEmpty(),
                    event.className,
                    event.timeStamp
                )
                eventCount++
            }
            val millis = counter.finish(end)
            Timber.d(
                "Screen time for %s: %d ms from %d events in %d ms",
                day, millis, eventCount, SystemClock.elapsedRealtime() - startedAt
            )
            val screenTime = ScreenTime(dayStart, millis)
            if (day == LocalDate.now(zone)) _todayCounts.tryEmit(screenTime)
            ScreenTimeDetails(
                screenTime = screenTime,
                apps = counter.perPackage
                    .map { (packageName, millis) ->
                        AppScreenTime(
                            packageName,
                            millis,
                            counter.opensPerPackage[packageName] ?: 0
                        )
                    }
                    .sortedByDescending { it.millis },
                hours = counter.perHour.toList(),
                unlocks = counter.unlocks,
                opens = counter.opens
            )
        } catch (exception: Exception) {
            Timber.e(exception)
            null
        }
    }

    /**
     * Minimo and the launcher the device came with (Pixel Launcher, One UI Home…): time on a
     * home screen is not screen time, and Digital Wellbeing leaves the built-in one out too.
     * The built-in one also owns Recents on some devices, even while Minimo is the default.
     * Preinstalled home screens with a negative priority are not launchers: Settings has one,
     * shown only while the device starts.
     */
    private fun uncountedPackages(): Set<String> {
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val builtInLaunchers = context.packageManager
            .queryIntentActivities(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
            .filter { info ->
                val appFlags = info.activityInfo.applicationInfo.flags
                info.priority >= 0 && appFlags and ApplicationInfo.FLAG_SYSTEM != 0
            }
            .map { it.activityInfo.packageName }
        return builtInLaunchers.toSet() + context.packageName
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun queryEvents(manager: UsageStatsManager, begin: Long, end: Long): UsageEvents? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            // Only the events the count reads, so the system filters and sends far fewer.
            val query = UsageEventsQuery.Builder(begin, end)
                .setEventTypes(*ForegroundTimeCounter.EVENT_TYPES)
                .build()
            manager.queryEvents(query)
        } else {
            manager.queryEvents(begin, end)
        }

    private companion object {
        val QUERY_LOOKBACK_MILLIS = TimeUnit.HOURS.toMillis(2)
    }
}

/**
 * Adds up the time any app outside [uncountedPackages] was in front with the screen on, from
 * [dayStart], given the usage events in time order.
 *
 * Time several apps share on screen (split screen) counts once, shared out between them. A
 * repeated open or close changes nothing. Turning the screen off stops the count, and it goes on
 * when the screen is back on if an app was still open over the lock screen. An uncounted app (a
 * launcher) coming to the front closes everything else. An app closing before any other event was
 * read had been in front, with the screen on, since before the first event: a session longer than
 * the events reach back.
 */
// The activity event types it reads are from Android 10, like the screen time widget itself.
@RequiresApi(Build.VERSION_CODES.Q)
internal class ForegroundTimeCounter(
    private val dayStart: Long,
    private val uncountedPackages: Set<String>,
    // When each hour of the clock starts, from midnight. When clocks change, these are not an hour
    // apart: an hour skipped when they go forward starts with the next one, and one repeated when
    // they go back lasts two.
    private val hourStarts: LongArray = LongArray(24) { dayStart + it * HOUR_MILLIS }
) {
    // "package/class" of the activities in front.
    private val inFront = HashSet<String>()

    // Activities paused but not stopped yet. The stop can come once another instance of the same
    // activity is in front (a page of Settings opening the next one), and must not close that one.
    private val stopDue = HashSet<String>()

    // Unknown before the first screen event; activities only come to the front with it on.
    private var screenOn = true

    // Whether an event was read yet.
    private var started = false

    // Time since the last event read is added at the next one, to what was in front meanwhile.
    private var lastEventAt = Long.MIN_VALUE
    private var total = 0L

    /** Time in front by package; together it is the total. */
    val perPackage = HashMap<String, Long>()

    /** Time in each hour of the clock, from midnight. */
    val perHour = LongArray(24)

    /** Unlocks of the lock screen since [dayStart]. */
    var unlocks = 0
        private set

    /** Times since [dayStart] that an app came to the front from Home or from another app. */
    var opens = 0
        private set

    /** [opens] by package. */
    val opensPerPackage = HashMap<String, Int>()

    // The app last brought to the front, until Home (an uncounted app) is.
    private var lastOpened: String? = null

    fun onEvent(type: Int, packageName: String, className: String?, timestamp: Long) {
        if (type !in EVENT_TYPES) return
        val counted = packageName !in uncountedPackages
        val activity = "$packageName/$className"

        // Closed before anything else happened: it was open since before the first event, so
        // counted from midnight if it closed after.
        if (!started && type == UsageEvents.Event.ACTIVITY_PAUSED && counted) inFront += activity
        started = true

        // Per the docs, activities still open before a boot have no known end: drop them rather
        // than count the time the device was off.
        if (type != UsageEvents.Event.DEVICE_STARTUP) add(lastEventAt, timestamp)
        lastEventAt = timestamp

        when (type) {
            UsageEvents.Event.ACTIVITY_RESUMED -> if (counted) {
                inFront += activity
                // Another page of the app it was already in is no new open.
                if (packageName != lastOpened && timestamp >= dayStart) {
                    opens++
                    opensPerPackage[packageName] = (opensPerPackage[packageName] ?: 0) + 1
                }
                lastOpened = packageName
            } else {
                inFront.clear()
                lastOpened = null
            }

            UsageEvents.Event.ACTIVITY_PAUSED -> if (counted) {
                inFront -= activity
                stopDue += activity
            }

            // Only a stop with no pause before it (the app died) closes the activity.
            UsageEvents.Event.ACTIVITY_STOPPED -> if (counted) {
                if (!stopDue.remove(activity)) inFront -= activity
            }

            UsageEvents.Event.SCREEN_INTERACTIVE -> screenOn = true
            UsageEvents.Event.SCREEN_NON_INTERACTIVE -> screenOn = false
            UsageEvents.Event.KEYGUARD_HIDDEN -> if (timestamp >= dayStart) unlocks++

            // Per the docs, every activity counts as stopped at shutdown.
            UsageEvents.Event.DEVICE_SHUTDOWN -> {
                inFront.clear()
                stopDue.clear()
                lastOpened = null
            }

            UsageEvents.Event.DEVICE_STARTUP -> {
                inFront.clear()
                stopDue.clear()
                lastOpened = null
                screenOn = true
            }
        }
    }

    /** The total, counting what is still in front up to [now]. */
    fun finish(now: Long): Long {
        add(lastEventAt, now)
        lastEventAt = now
        return total
    }

    // Adds the time from [from] to [to] to what is in front, if the screen is on.
    private fun add(from: Long, to: Long) {
        if (!screenOn || inFront.isEmpty()) return
        val start = max(from, dayStart)
        if (to <= start) return
        total += to - start

        val packages = inFront.mapTo(HashSet()) { it.substringBefore('/') }
        val share = (to - start) / packages.size
        var rest = (to - start) - share * packages.size
        for (packageName in packages) {
            perPackage[packageName] = (perPackage[packageName] ?: 0L) + share + rest
            rest = 0L
        }

        var at = start
        var hour = hourStarts.indexOfLast { it <= start }
        while (at < to) {
            // The last hour runs to the end of the day.
            val until = if (hour == perHour.lastIndex) to else min(to, hourStarts[hour + 1])
            perHour[hour] += until - at
            at = until
            hour++
        }
    }

    companion object {
        private val HOUR_MILLIS = TimeUnit.HOURS.toMillis(1)

        /** The event types [onEvent] reads. */
        val EVENT_TYPES = intArrayOf(
            UsageEvents.Event.ACTIVITY_RESUMED,
            UsageEvents.Event.ACTIVITY_PAUSED,
            UsageEvents.Event.ACTIVITY_STOPPED,
            UsageEvents.Event.SCREEN_INTERACTIVE,
            UsageEvents.Event.SCREEN_NON_INTERACTIVE,
            UsageEvents.Event.KEYGUARD_HIDDEN,
            UsageEvents.Event.DEVICE_SHUTDOWN,
            UsageEvents.Event.DEVICE_STARTUP
        )
    }
}
