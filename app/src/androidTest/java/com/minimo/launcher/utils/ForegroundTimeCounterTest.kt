package com.minimo.launcher.utils

import android.app.usage.UsageEvents.Event.ACTIVITY_PAUSED
import android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED
import android.app.usage.UsageEvents.Event.ACTIVITY_STOPPED
import android.app.usage.UsageEvents.Event.DEVICE_SHUTDOWN
import android.app.usage.UsageEvents.Event.DEVICE_STARTUP
import android.app.usage.UsageEvents.Event.KEYGUARD_HIDDEN
import android.app.usage.UsageEvents.Event.SCREEN_INTERACTIVE
import android.app.usage.UsageEvents.Event.SCREEN_NON_INTERACTIVE
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = Build.VERSION_CODES.Q)
class ForegroundTimeCounterTest {

    private val dayStart = 1_000_000L
    private val counter = ForegroundTimeCounter(dayStart, setOf(SELF, BUILT_IN_LAUNCHER))

    // Times are relative to dayStart.
    private fun event(type: Int, at: Long, pkg: String = APP, cls: String? = "$pkg.Main") =
        counter.onEvent(type, pkg, cls, dayStart + at)

    private fun screen(type: Int, at: Long) = event(type, at, pkg = "android", cls = null)

    private fun total(now: Long = 10_000) = counter.finish(dayStart + now)

    @Test
    fun openThenClose_countsTheTimeBetween() {
        event(ACTIVITY_RESUMED, 100)
        event(ACTIVITY_PAUSED, 400)
        event(ACTIVITY_STOPPED, 450)
        assertEquals(300, total())
    }

    @Test
    fun repeatedOpenOrClose_changesNothing() {
        event(ACTIVITY_RESUMED, 100)
        event(ACTIVITY_RESUMED, 200)
        event(ACTIVITY_PAUSED, 400)
        event(ACTIVITY_PAUSED, 500)
        assertEquals(300, total())
    }

    @Test
    fun appsOnScreenTogether_countOnce() {
        event(ACTIVITY_RESUMED, 100, pkg = APP)
        event(ACTIVITY_RESUMED, 200, pkg = OTHER)
        event(ACTIVITY_PAUSED, 300, pkg = APP)
        event(ACTIVITY_PAUSED, 500, pkg = OTHER)
        assertEquals(400, total())
    }

    @Test
    fun anotherActivityOfTheSameApp_keepsCounting() {
        event(ACTIVITY_RESUMED, 100, cls = "$APP.Main")
        event(ACTIVITY_PAUSED, 200, cls = "$APP.Main")
        event(ACTIVITY_RESUMED, 200, cls = "$APP.Detail")
        event(ACTIVITY_STOPPED, 250, cls = "$APP.Main")
        event(ACTIVITY_PAUSED, 400, cls = "$APP.Detail")
        assertEquals(300, total())
    }

    @Test
    fun anotherInstanceOfTheSameActivity_keepsCounting_whenTheFirstStops() {
        // Like a page of Settings opening the next one, then going back.
        event(ACTIVITY_RESUMED, 100)
        event(ACTIVITY_PAUSED, 200)
        event(ACTIVITY_RESUMED, 200)
        event(ACTIVITY_STOPPED, 250)
        event(ACTIVITY_PAUSED, 400)
        event(ACTIVITY_RESUMED, 400)
        event(ACTIVITY_STOPPED, 450)
        event(ACTIVITY_PAUSED, 600)
        event(ACTIVITY_STOPPED, 650)
        assertEquals(500, total())
    }

    @Test
    fun stopWithoutPause_closesTheActivity() {
        event(ACTIVITY_RESUMED, 100)
        event(ACTIVITY_STOPPED, 300)
        assertEquals(200, total())
    }

    @Test
    fun screenOff_stopsTheCount_andAnAppStillOpenCountsAgainWhenItIsOn() {
        event(ACTIVITY_RESUMED, 100)
        screen(SCREEN_NON_INTERACTIVE, 200)
        screen(SCREEN_INTERACTIVE, 500)
        event(ACTIVITY_PAUSED, 700)
        assertEquals(300, total())
    }

    @Test
    fun minimoInFront_closesAnAppThatNeverClosed() {
        event(ACTIVITY_RESUMED, 100)
        event(ACTIVITY_RESUMED, 400, pkg = SELF)
        assertEquals(300, total())
    }

    @Test
    fun minimoAlone_isNotCounted() {
        event(ACTIVITY_RESUMED, 100, pkg = SELF)
        event(ACTIVITY_PAUSED, 500, pkg = SELF)
        assertEquals(0, total())
    }

    @Test
    fun builtInLauncher_isNotCounted_andClosesWhatWasOpen() {
        event(ACTIVITY_RESUMED, 100)
        event(ACTIVITY_RESUMED, 400, pkg = BUILT_IN_LAUNCHER, cls = "$BUILT_IN_LAUNCHER.Recents")
        event(ACTIVITY_PAUSED, 900, pkg = BUILT_IN_LAUNCHER, cls = "$BUILT_IN_LAUNCHER.Recents")
        assertEquals(300, total())
    }

    @Test
    fun sessionAcrossMidnight_countsFromMidnight() {
        event(ACTIVITY_RESUMED, -500)
        event(ACTIVITY_PAUSED, 300)
        assertEquals(300, total())
    }

    @Test
    fun closeAsTheFirstEvent_countsFromMidnight() {
        // Opened before the events read begin, as in a long video across midnight.
        event(ACTIVITY_PAUSED, 300)
        event(ACTIVITY_STOPPED, 350)
        assertEquals(300, total())
    }

    @Test
    fun closeAsTheFirstEvent_beforeMidnight_isNotCounted() {
        event(ACTIVITY_PAUSED, -100)
        assertEquals(0, total())
    }

    @Test
    fun closeAfterAnotherEvent_isNotCountedFromMidnight() {
        screen(SCREEN_INTERACTIVE, 100)
        event(ACTIVITY_PAUSED, 300)
        assertEquals(0, total())
    }

    @Test
    fun sessionBeforeMidnight_isNotCounted() {
        event(ACTIVITY_RESUMED, -500)
        event(ACTIVITY_PAUSED, -100)
        assertEquals(0, total())
    }

    @Test
    fun appStillOpen_countsUpToNow() {
        event(ACTIVITY_RESUMED, 100)
        assertEquals(500, total(now = 600))
    }

    @Test
    fun shutdown_closesEverything_andTheTimeOffIsNotCounted() {
        event(ACTIVITY_RESUMED, 100)
        event(DEVICE_SHUTDOWN, 200, pkg = "android", cls = null)
        event(DEVICE_STARTUP, 5_000, pkg = "android", cls = null)
        assertEquals(100, total())
    }

    @Test
    fun startupWithoutShutdown_dropsWhatWasOpen() {
        event(ACTIVITY_RESUMED, 100)
        event(DEVICE_STARTUP, 5_000, pkg = "android", cls = null)
        event(ACTIVITY_RESUMED, 6_000)
        event(ACTIVITY_PAUSED, 6_200)
        assertEquals(200, total())
    }

    @Test
    fun timeByApp_addsUpToTheTotal_andSharedTimeIsSplit() {
        event(ACTIVITY_RESUMED, 100, pkg = APP)
        event(ACTIVITY_RESUMED, 200, pkg = OTHER)
        event(ACTIVITY_PAUSED, 300, pkg = APP)
        event(ACTIVITY_PAUSED, 500, pkg = OTHER)
        assertEquals(400, total())
        assertEquals(mapOf(APP to 150L, OTHER to 250L), counter.perPackage)
    }

    @Test
    fun timeByApp_leavesOutLaunchers() {
        event(ACTIVITY_RESUMED, 100)
        event(ACTIVITY_RESUMED, 400, pkg = SELF)
        event(ACTIVITY_PAUSED, 900, pkg = SELF)
        total()
        assertEquals(mapOf(APP to 300L), counter.perPackage)
    }

    @Test
    fun timeByHour_splitsAtTheHour() {
        event(ACTIVITY_RESUMED, HOUR - 100)
        event(ACTIVITY_PAUSED, HOUR + 300)
        total(now = 2 * HOUR)
        assertEquals(100, counter.perHour[0])
        assertEquals(300, counter.perHour[1])
        assertEquals(400, counter.perHour.sum())
    }

    @Test
    fun timeByHour_putsTheTimeAfter24HoursInTheLastHour() {
        event(ACTIVITY_RESUMED, 24 * HOUR - 100)
        event(ACTIVITY_PAUSED, 24 * HOUR + 200)
        total(now = 25 * HOUR)
        assertEquals(300, counter.perHour[23])
    }

    @Test
    fun timeByHour_followsTheClock_whenItGoesBack() {
        // At 2 AM the clock goes back to 1 AM: 1 AM lasts two hours.
        val hourStarts = LongArray(24) { dayStart + (if (it <= 1) it else it + 1) * HOUR }
        val counter = ForegroundTimeCounter(dayStart, emptySet(), hourStarts)
        counter.onEvent(ACTIVITY_RESUMED, APP, "$APP.Main", dayStart + HOUR)
        counter.onEvent(ACTIVITY_PAUSED, APP, "$APP.Main", dayStart + 4 * HOUR)
        counter.finish(dayStart + 5 * HOUR)
        assertEquals(2 * HOUR, counter.perHour[1])
        assertEquals(HOUR, counter.perHour[2])
    }

    @Test
    fun timeByHour_followsTheClock_whenItGoesForward() {
        // At 2 AM the clock goes forward to 3 AM: there is no 2 AM.
        val hourStarts = LongArray(24) { dayStart + (if (it <= 2) it else it - 1) * HOUR }
        val counter = ForegroundTimeCounter(dayStart, emptySet(), hourStarts)
        counter.onEvent(ACTIVITY_RESUMED, APP, "$APP.Main", dayStart + HOUR)
        counter.onEvent(ACTIVITY_PAUSED, APP, "$APP.Main", dayStart + 3 * HOUR)
        counter.finish(dayStart + 4 * HOUR)
        assertEquals(HOUR, counter.perHour[1])
        assertEquals(0L, counter.perHour[2])
        assertEquals(HOUR, counter.perHour[3])
    }

    @Test
    fun unlocks_countFromMidnight() {
        screen(KEYGUARD_HIDDEN, -100)
        screen(KEYGUARD_HIDDEN, 100)
        screen(KEYGUARD_HIDDEN, 500)
        total()
        assertEquals(2, counter.unlocks)
    }

    @Test
    fun opens_countEachAppBroughtToTheFront_notItsOtherPages() {
        event(ACTIVITY_RESUMED, 100, cls = "$APP.Main")
        event(ACTIVITY_PAUSED, 200, cls = "$APP.Main")
        event(ACTIVITY_RESUMED, 200, cls = "$APP.Detail")
        event(ACTIVITY_RESUMED, 300, pkg = OTHER)
        event(ACTIVITY_RESUMED, 400, pkg = SELF)
        event(ACTIVITY_RESUMED, 500, pkg = OTHER)
        total()
        assertEquals(3, counter.opens)
        assertEquals(mapOf(APP to 1, OTHER to 2), counter.opensPerPackage)
    }

    @Test
    fun opens_countFromMidnight() {
        event(ACTIVITY_RESUMED, -100)
        event(ACTIVITY_RESUMED, 100, pkg = OTHER)
        total()
        assertEquals(1, counter.opens)
    }

    @Test
    fun opens_countTheSameAppAgain_afterAShutdown() {
        event(ACTIVITY_RESUMED, 100)
        event(DEVICE_SHUTDOWN, 200, pkg = "android", cls = null)
        event(DEVICE_STARTUP, 5_000, pkg = "android", cls = null)
        event(ACTIVITY_RESUMED, 6_000)
        total()
        assertEquals(2, counter.opens)
    }

    private companion object {
        const val HOUR = 3_600_000L
        const val SELF = "com.minimo.launcher"
        const val APP = "com.example.app"
        const val OTHER = "com.example.other"
        const val BUILT_IN_LAUNCHER = "com.example.launcher"
    }
}
