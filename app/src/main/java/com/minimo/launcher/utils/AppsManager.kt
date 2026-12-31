package com.minimo.launcher.utils

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.LauncherApps
import android.content.pm.LauncherUserInfo
import android.content.pm.ShortcutInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import com.minimo.launcher.data.usecase.AddUpdateAppsUseCase
import com.minimo.launcher.data.usecase.RemoveAppsUseCase
import com.minimo.launcher.data.usecase.UpdateAllAppsUseCase
import com.minimo.launcher.data.usecase.UpdateAllShortcutsUseCase
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

class AppsManager @Inject constructor(
    @ApplicationContext
    private val context: Context,
    private val addUpdateAppsUseCase: AddUpdateAppsUseCase,
    private val removeAppsUseCase: RemoveAppsUseCase,
    private val updateAllAppsUseCase: UpdateAllAppsUseCase,
    private val updateAllShortcutsUseCase: UpdateAllShortcutsUseCase,
    private val appIconRepository: AppIconRepository,
    private val privateSpaceManager: PrivateSpaceManager
) : LauncherApps.Callback() {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val coroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // Component changes are debounced independently for each profile so unrelated packages do not
    // cancel one another. The lock only protects the job map from callback/coroutine races.
    private val packageChangeJobs = mutableMapOf<PackageProfile, Job>()
    private val packageChangeJobsLock = Any()

    // Whether a shortcut sync is already waiting to run, and so will see any change made before it.
    private val shortcutSyncPending = AtomicBoolean()

    // Only touched on the main thread, where the profile receiver runs.
    private var profileSyncJob: Job? = null

    private val managedProfileReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_MANAGED_PROFILE_ADDED,
                Intent.ACTION_MANAGED_PROFILE_REMOVED,
                Intent.ACTION_PROFILE_ADDED,
                Intent.ACTION_PROFILE_REMOVED -> {
                    refreshPrivateSpace()
                    scheduleProfileSync()
                }

                Intent.ACTION_PROFILE_AVAILABLE,
                Intent.ACTION_PROFILE_UNAVAILABLE -> refreshPrivateSpace()
            }
        }
    }

    fun registerCallback() {
        launcherApps.registerCallback(this, Handler(Looper.getMainLooper()))
        // A recreated activity cancels a sync that is still waiting, and only a new HomeViewModel
        // syncs on its own, so catch up on what was missed until this callback was registered.
        scheduleShortcutSync()

        val intentFilter = IntentFilter().apply {
            addAction(Intent.ACTION_MANAGED_PROFILE_ADDED)
            addAction(Intent.ACTION_MANAGED_PROFILE_REMOVED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                addAction(Intent.ACTION_PROFILE_ADDED)
                addAction(Intent.ACTION_PROFILE_REMOVED)
            }
            // Sent when the private space is unlocked or locked.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                addAction(Intent.ACTION_PROFILE_AVAILABLE)
                addAction(Intent.ACTION_PROFILE_UNAVAILABLE)
            }
        }
        context.registerReceiver(managedProfileReceiver, intentFilter)

        // Minimo cannot list private space apps while it is locked or inaccessible (for example
        // while another launcher is the default), so sync whenever it becomes listable. Any refresh
        // can notice that first, so watch the state rather than comparing in one place.
        coroutineScope.launch {
            privateSpaceManager.loadedState
                .map { it.isUnlocked }
                .distinctUntilChanged()
                .drop(1) // Opening Minimo already syncs everything.
                .filter { it }
                .collect { syncAllApps() }
        }
    }

    // Called on every resume and from main-thread callbacks, so the system calls run in the
    // background. Sync paths refresh again themselves, so nothing needs this to finish first.
    fun refreshPrivateSpace() {
        coroutineScope.launch { privateSpaceManager.refresh() }
    }

    // Android 14+ announces a work profile change with both the MANAGED_PROFILE and the PROFILE
    // broadcast, back to back on removal. Waiting briefly turns them into one icon reload and sync.
    private fun scheduleProfileSync() {
        profileSyncJob?.cancel()
        profileSyncJob = coroutineScope.launch {
            delay(PROFILE_CHANGE_DEBOUNCE_MILLIS.milliseconds)
            appIconRepository.clear()
            // Launched on its own, so a later broadcast cannot cancel a sync that has started.
            syncAllApps()
        }
    }

    // Apps such as messengers publish shortcuts often and in bursts. The first change starts the
    // wait and the rest join it, so a steady stream of changes cannot put the sync off forever.
    private fun scheduleShortcutSync() {
        if (!shortcutSyncPending.compareAndSet(false, true)) return
        coroutineScope.launch {
            delay(SHORTCUT_CHANGE_DEBOUNCE_MILLIS.milliseconds)
            // Reset before reading the shortcuts, so a change during the sync starts another one.
            shortcutSyncPending.set(false)
            updateAllShortcutsUseCase.invoke()
        }
    }

    private fun syncAllApps() {
        coroutineScope.launch {
            updateAllAppsUseCase.invoke()
            updateAllShortcutsUseCase.invoke()
        }
    }

    override fun onUserConfigChanged(launcherUserInfo: LauncherUserInfo) {
        // Android 16+ reports "Hide private space when locked" changes here.
        refreshPrivateSpace()
    }

    override fun onPackageRemoved(packageName: String?, user: UserHandle?) {
        if (packageName == null || user == null) return
        invalidateIconPacks(user, packageName)
        val userHandle = user.hashCode()
        // A true removal must win over any delayed component sync for this package/profile.
        cancelPendingPackageChange(packageName, userHandle)
        appIconRepository.removeIcon(packageName, userHandle)
        coroutineScope.launch {
            removeAppsUseCase.invoke(packageName, userHandle)
        }
    }

    override fun onPackageAdded(packageName: String?, user: UserHandle?) {
        if (packageName == null || user == null) return
        invalidateIconPacks(user, packageName)
        val userHandle = user.hashCode()
        cancelPendingPackageChange(packageName, userHandle)
        coroutineScope.launch {
            addUpdateAppsUseCase.invoke(
                packageName = packageName,
                userHandle = userHandle,
                removeMissing = false
            )
        }
    }

    override fun onPackageChanged(packageName: String?, user: UserHandle?) {
        if (packageName == null || user == null) return
        invalidateIconPacks(user, packageName)
        val userHandle = user.hashCode()
        // Icon switching can enable and disable launcher aliases in consecutive callbacks. Waiting
        // briefly lets one authoritative sync observe the final component set.
        schedulePackageChange(packageName, userHandle)
    }

    override fun onPackagesAvailable(
        packageNames: Array<out String>?,
        user: UserHandle?,
        replacing: Boolean
    ) {
        if (packageNames == null || user == null) return
        invalidateIconPacks(user, *packageNames)
        val userHandle = user.hashCode()
        packageNames.forEach { packageName ->
            cancelPendingPackageChange(packageName, userHandle)
        }
        coroutineScope.launch {
            packageNames.forEach { packageName ->
                addUpdateAppsUseCase.invoke(
                    packageName = packageName,
                    userHandle = userHandle,
                    removeMissing = replacing
                )
            }
        }
    }

    override fun onPackagesUnavailable(
        packageNames: Array<out String>?,
        user: UserHandle?,
        replacing: Boolean
    ) {
        if (packageNames == null || user == null) return
        invalidateIconPacks(user, *packageNames)
        val userHandle = user.hashCode()
        packageNames.forEach { packageName ->
            cancelPendingPackageChange(packageName, userHandle)
            appIconRepository.removeIcon(packageName, userHandle)
        }
        // Package replacement is temporary; keep saved state until the available callback can sync
        // against the new version. Non-replacement unavailability keeps the existing behavior.
        if (replacing) return

        coroutineScope.launch {
            // Apps in a locked private space are not uninstalled; keep their saved state.
            val privateSpace = privateSpaceManager.stateFor(userHandle)
            if (userHandle in privateSpace.unlistableProfiles) return@launch
            packageNames.forEach { packageName ->
                removeAppsUseCase.invoke(
                    packageName = packageName,
                    userHandle = userHandle
                )
            }
        }
    }

    override fun onPackagesUnsuspended(packageNames: Array<out String>?, user: UserHandle?) {
        if (packageNames == null || user == null) return
        invalidateIconPacks(user, *packageNames)
        coroutineScope.launch {
            packageNames.forEach { packageName ->
                addUpdateAppsUseCase.invoke(
                    packageName = packageName,
                    userHandle = user.hashCode(),
                    removeMissing = false
                )
            }
        }
    }

    override fun onShortcutsChanged(
        packageName: String,
        shortcuts: MutableList<ShortcutInfo>,
        user: UserHandle
    ) {
        appIconRepository.removeIcon(packageName, user.hashCode())
        scheduleShortcutSync()
    }

    fun unregisterCallback() {
        launcherApps.unregisterCallback(this)
        context.unregisterReceiver(managedProfileReceiver)
        coroutineScope.cancel()
    }

    // Icon packs are only discovered in this profile, so other profiles cannot change pack artwork.
    private fun invalidateIconPacks(user: UserHandle, vararg packageNames: String) {
        if (user != Process.myUserHandle()) return
        appIconRepository.onPackagesChanged(packageNames.toSet())
    }

    private fun schedulePackageChange(packageName: String, userHandle: Int) {
        val key = PackageProfile(packageName, userHandle)
        val job = coroutineScope.launch(start = CoroutineStart.LAZY) {
            try {
                delay(PACKAGE_CHANGE_DEBOUNCE_MILLIS.milliseconds)
                // The use case invalidates icons once after saving the final identity, even if
                // only the icon changed. A newer callback cannot cancel that commit halfway.
                addUpdateAppsUseCase.invoke(
                    packageName = packageName,
                    userHandle = userHandle,
                    removeMissing = true
                )
            } finally {
                val currentJob = coroutineContext[Job]
                synchronized(packageChangeJobsLock) {
                    if (packageChangeJobs[key] === currentJob) {
                        packageChangeJobs.remove(key)
                    }
                }
            }
        }

        synchronized(packageChangeJobsLock) {
            packageChangeJobs.put(key, job)?.cancel()
        }
        job.start()
    }

    private fun cancelPendingPackageChange(packageName: String, userHandle: Int) {
        val job = synchronized(packageChangeJobsLock) {
            packageChangeJobs.remove(PackageProfile(packageName, userHandle))
        }
        job?.cancel()
    }

    private data class PackageProfile(
        val packageName: String,
        val userHandle: Int
    )

    companion object {
        private const val PACKAGE_CHANGE_DEBOUNCE_MILLIS = 500L
        private const val PROFILE_CHANGE_DEBOUNCE_MILLIS = 500L
        private const val SHORTCUT_CHANGE_DEBOUNCE_MILLIS = 500L
    }
}
