package com.minimo.launcher.ui.screen_time

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import androidx.annotation.RequiresApi
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.minimo.launcher.data.AppInfoDao
import com.minimo.launcher.data.entities.AppItemType
import com.minimo.launcher.utils.ScreenTimeDetails
import com.minimo.launcher.utils.ScreenTimeHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject

data class ScreenTimeState(
    // 0 for today, 1 for yesterday…
    val daysAgo: Int = 0,
    // Null until counted, and when Android gives no data for the day.
    val day: ScreenTimeDay? = null,
    val loaded: Boolean = false,
    // Whether the day before has apps to list: past the oldest that has, there is nothing to show.
    val canGoBack: Boolean = false
) {
    val canGoForward: Boolean get() = daysAgo > 0
}

data class ScreenTimeDay(
    val daysAgo: Int,
    val details: ScreenTimeDetails,
    // Names of the packages in the details, as Minimo shows them: renamed ones included.
    val labels: Map<String, String>
)

// Android deletes its daily usage files 10 days after each one starts, and a day's events begin in
// the file started the day before, at any time of it. 8 days back is the oldest day whose events
// are surely all still there; 9 could be cut short without telling.
internal const val MAX_DAYS_AGO = 8

// The least time an app is listed with; any less goes into "Other apps", listed from this much too.
// So a day with at least this much in all has an app or "Other apps" to list.
internal val MIN_LISTED_MILLIS = TimeUnit.MINUTES.toMillis(1)

private val myUserHandle = Process.myUserHandle().hashCode()

@HiltViewModel
class ScreenTimeViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val screenTimeHelper: ScreenTimeHelper,
    private val appInfoDao: AppInfoDao
) : ViewModel() {
    private val _state = MutableStateFlow(ScreenTimeState())
    val state: StateFlow<ScreenTimeState> = _state

    private var loadJob: Job? = null

    // Past days counted so far: they no longer change. Read and written off the main thread, by a
    // load that may still be finishing as the next one starts.
    private val pastDays = ConcurrentHashMap<LocalDate, ScreenTimeDetails>()

    /** Counts the day when the screen shows, and today again on each return to it. */
    fun onResume() {
        val state = _state.value
        if (!state.loaded || state.daysAgo == 0) load(state.daysAgo)
    }

    fun onPreviousDay() {
        if (_state.value.canGoBack) load(_state.value.daysAgo + 1)
    }

    fun onNextDay() {
        if (_state.value.canGoForward) load(_state.value.daysAgo - 1)
    }

    private fun load(daysAgo: Int) {
        val date = LocalDate.now().minusDays(daysAgo.toLong())
        // What is shown stays until the new day is counted, a few milliseconds later. Going back
        // further waits until it is known there is a day to go to.
        _state.update {
            it.copy(
                daysAgo = daysAgo,
                canGoBack = daysAgo < MAX_DAYS_AGO && pastDays[date.minusDays(1)].hasScreenTime()
            )
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            _state.update { it.copy(loaded = true) }
            return
        }

        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val (day, canGoBack) = withContext(Dispatchers.IO) {
                // The day before is counted too, to know whether to offer it, and kept for when
                // it is opened.
                val canGoBack = daysAgo < MAX_DAYS_AGO && pastDay(date.minusDays(1)).hasScreenTime()
                val details = (if (daysAgo == 0) screenTimeHelper.details(date) else pastDay(date))
                    ?: return@withContext null to canGoBack
                // Usage stats are this profile's only.
                val names = appInfoDao.getItemsByType(AppItemType.APP)
                    .filter { it.userHandle == myUserHandle }
                    .associate { it.packageName to it.alternateAppName.ifEmpty { it.appName } }
                ScreenTimeDay(
                    daysAgo = daysAgo,
                    details = details,
                    labels = details.apps.associate {
                        it.packageName to (names[it.packageName] ?: label(it.packageName))
                    }
                ) to canGoBack
            }
            _state.update { it.copy(day = day, loaded = true, canGoBack = canGoBack) }
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun pastDay(date: LocalDate): ScreenTimeDetails? =
        pastDays[date] ?: screenTimeHelper.details(date)?.also { pastDays[date] = it }

    // A day with apps to list. Below a minute in all there are none, and the day shows as 0m:
    // a day before the phone was set up, or one Android has kept only a few events of.
    private fun ScreenTimeDetails?.hasScreenTime(): Boolean =
        this != null && screenTime.millis >= MIN_LISTED_MILLIS

    // An app Minimo does not list, such as one without a launcher icon: its system name.
    private fun label(packageName: String): String = try {
        val packageManager = context.packageManager
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0))
            .toString()
    } catch (_: PackageManager.NameNotFoundException) {
        packageName
    }
}
