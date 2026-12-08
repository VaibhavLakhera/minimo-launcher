package com.minimo.launcher.utils

import android.Manifest
import android.app.Activity
import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.os.UserManager
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import com.minimo.launcher.R
import com.minimo.launcher.ui.entities.AppInfo
import timber.log.Timber

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Starts the app in its own profile and returns false when it could not be started. A failed work
 * or private space app is never retried in the main profile, which would open the personal copy.
 */
fun Context.launchApp(packageName: String, className: String, userHandleHashCode: Int): Boolean {
    return !(packageName.isBlank() || className.isBlank()) && try {
        val userManager = getSystemService(Context.USER_SERVICE) as UserManager
        val userHandle = userManager.userProfiles.find { it.hashCode() == userHandleHashCode }
            ?: return false
        val launcher = getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        launcher.startMainActivity(ComponentName(packageName, className), userHandle, null, null)
        true
    } catch (exception: Exception) {
        Timber.e(exception)
        false
    }
}

fun Context.startShortcut(
    packageName: String,
    shortcutId: String,
    userHandleHashCode: Int
): Boolean {
    if (packageName.isBlank() || shortcutId.isBlank()) return false

    val userManager = getSystemService(Context.USER_SERVICE) as UserManager
    val userHandle = userManager.userProfiles.find { it.hashCode() == userHandleHashCode }
        ?: return false

    try {
        val launcher = getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        launcher.startShortcut(packageName, shortcutId, null, null, userHandle)
        return true
    } catch (exception: Exception) {
        Timber.e(exception)
    }
    return false
}

/** System apps cannot be removed, so Android only answers an uninstall request with a toast. */
fun Context.canUninstallApp(appInfo: AppInfo): Boolean {
    return !appInfo.isShortcut && try {
        val userManager = getSystemService(Context.USER_SERVICE) as UserManager
        val userHandle = userManager.userProfiles.find { it.hashCode() == appInfo.userHandle }
            ?: return false
        val launcherApps = getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        val info: ApplicationInfo? =
            launcherApps.getApplicationInfo(appInfo.packageName, 0, userHandle)
        info == null || info.flags and ApplicationInfo.FLAG_SYSTEM == 0
    } catch (exception: Exception) {
        Timber.e(exception)
        true
    }
}

fun Context.uninstallApp(appInfo: AppInfo) {
    if (appInfo.isShortcut) return
    try {
        val userManager = getSystemService(Context.USER_SERVICE) as UserManager
        val targetUserHandle =
            userManager.userProfiles.find { it.hashCode() == appInfo.userHandle } ?: return

        val intent = Intent(Intent.ACTION_DELETE)
        intent.data = Uri.fromParts("package", appInfo.packageName, appInfo.targetId)
        intent.putExtra(Intent.EXTRA_USER, targetUserHandle)
        startActivity(intent)
    } catch (exception: Exception) {
        Timber.e(exception)
    }
}

fun Context.launchAppInfo(appInfo: AppInfo) {
    if (appInfo.isShortcut) return
    try {
        val launcherApps = getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        val userManager = getSystemService(Context.USER_SERVICE) as UserManager

        val targetUserHandle =
            userManager.userProfiles.find { it.hashCode() == appInfo.userHandle } ?: return

        // The saved launcher activity belongs to the app's own profile, unlike a launch intent
        // looked up in this one.
        val component = ComponentName(appInfo.packageName, appInfo.targetId)
        launcherApps.startAppDetailsActivity(component, targetUserHandle, null, null)
    } catch (exception: Exception) {
        Timber.e(exception)
    }
}

fun Context.openHomeSettings() {
    try {
        startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
    } catch (exception: Exception) {
        Timber.e(exception)
    }
}

fun Context.openPlayStorePage(id: String = packageName) {
    openUrl("https://play.google.com/store/apps/details?id=${id}")
}

fun Context.isInstalledFromPlayStore(): Boolean {
    val playStorePackageName = "com.android.vending"
    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val info = packageManager.getInstallSourceInfo(packageName)
            info.installingPackageName == playStorePackageName ||
                    info.initiatingPackageName == playStorePackageName
        } else {
            @Suppress("DEPRECATION")
            packageManager.getInstallerPackageName(packageName) == playStorePackageName
        }
    } catch (exception: Exception) {
        Timber.e(exception)
        false
    }
}

fun Context.openDeveloperPlayStorePage() {
    openUrl("https://play.google.com/store/apps/developer?id=Vaibhav+Lakhera")
}

fun Context.openDiscordLink() {
    openUrl("https://discord.gg/f4wpPppCDk")
}

fun Context.openRedditLink() {
    openUrl("https://www.reddit.com/r/MinimoLauncher")
}

fun Context.openGithubLink() {
    openUrl("https://github.com/VaibhavLakhera/minimo-launcher")
}

fun Context.openKoFiPage() {
    openUrl("https://ko-fi.com/vaibhavlakhera")
}

private fun Context.openUrl(url: String) {
    try {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            data = url.toUri()
        }
        startActivity(intent)
    } catch (exception: Exception) {
        Timber.e(exception)
    }
}

fun Context.sendFeedback() {
    try {
        val recipient = "vaibhav.lakhera.dev@gmail.com"
        val subject = "Minimo Launcher Feedback"
        val emailIntent = Intent(Intent.ACTION_SENDTO).apply {
            data = "mailto:".toUri()
            putExtra(Intent.EXTRA_EMAIL, arrayOf(recipient))
            putExtra(Intent.EXTRA_SUBJECT, subject)
        }

        if (emailIntent.resolveActivity(packageManager) != null) {
            startActivity(emailIntent)
        } else {
            Timber.e("No email app found to handle the intent.")
        }
    } catch (e: Exception) {
        Timber.e("Error sending email: ${e.message}")
    }
}

fun Context.lockScreen() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        MinimoAccessibilityService.lockScreen()
    } else {
        lockScreenWithReceiver()
    }
}

private fun Context.lockScreenWithReceiver() {
    val devicePolicyManager = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
    val componentName = ComponentName(this, ScreenOffAdminReceiver::class.java)

    if (devicePolicyManager.isAdminActive(componentName)) {
        devicePolicyManager.lockNow()
    }
}

fun Context.hasLockScreenPermission(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        isAccessibilityEnabled()
    } else {
        isAdminActive()
    }
}

private fun Context.isAccessibilityEnabled(): Boolean {
    val service = ComponentName(applicationContext, MinimoAccessibilityService::class.java)
    // ACCESSIBILITY_ENABLED reflects the system's active/bound state and may briefly become 0
    // while a service is being rebound. The enabled-services list preserves the user's grant.
    val enabledServices = try {
        Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        )
    } catch (exception: Exception) {
        Timber.e(exception)
        null
    }

    return enabledServices
        ?.split(':')
        ?.mapNotNull(ComponentName::unflattenFromString)
        ?.any { it == service }
        ?: false
}

private fun Context.isAdminActive(): Boolean {
    val devicePolicyManager = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
    val componentName = ComponentName(this, ScreenOffAdminReceiver::class.java)
    return devicePolicyManager.isAdminActive(componentName)
}

fun Context.requestLockScreenPermission() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        launchAccessibilitySettings(getString(R.string.enable_accessibility_permission_for_minimo))
    } else {
        requestEnableAdmin()
    }
}

private fun Context.launchAccessibilitySettings(toastMessage: String) {
    Toast.makeText(this, toastMessage, Toast.LENGTH_LONG).show()
    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
    })
}

fun Context.requestEnableAdmin() {
    val componentName = ComponentName(this, ScreenOffAdminReceiver::class.java)

    Toast.makeText(this, getString(R.string.enable_device_admin_first), Toast.LENGTH_SHORT).show()
    val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
    intent.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, componentName)
    intent.putExtra(
        DevicePolicyManager.EXTRA_ADD_EXPLANATION,
        getString(R.string.you_need_to_enable_admin_access_to_lock_the_screen)
    )
    startActivity(intent)
}

fun Context.removeLockScreenPermission() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        // Ignore
    } else {
        removeDeviceAdmin()
    }
}

private fun Context.removeDeviceAdmin() {
    try {
        val devicePolicyManager =
            getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val componentName = ComponentName(this, ScreenOffAdminReceiver::class.java)
        if (devicePolicyManager.isAdminActive(componentName)) {
            devicePolicyManager.removeActiveAdmin(componentName)
        }
    } catch (exception: Exception) {
        Timber.e(exception)
    }
}

fun Context.showNotificationDrawer() {
    try {
        Class.forName("android.app.StatusBarManager")
            .getMethod("expandNotificationsPanel")
            .apply { isAccessible = true }
            .invoke(getSystemService("statusbar"))
    } catch (exception: Exception) {
        Timber.e(exception)
    }
}

fun Context.openDefaultClockApp() {
    try {
        val intent = Intent(AlarmClock.ACTION_SHOW_ALARMS)
        startActivity(intent)
    } catch (exception: Exception) {
        Timber.e(exception)
    }
}

fun Context.openDefaultCalendarApp() {
    if (!openDefaultCalendarAppOption1()) {
        openDefaultCalendarOption2()
    }
}

private fun Context.openDefaultCalendarAppOption1(): Boolean {
    try {
        val builder = CalendarContract.CONTENT_URI.buildUpon()
        builder.appendPath("time")
        val intent = Intent(Intent.ACTION_VIEW)
        intent.data = builder.build()
        startActivity(intent)
        return true
    } catch (exception: Exception) {
        Timber.e(exception)
        return false
    }
}

private fun Context.openDefaultCalendarOption2() {
    try {
        val intent = Intent(
            Intent.makeMainSelectorActivity(
                Intent.ACTION_MAIN,
                Intent.CATEGORY_APP_CALENDAR
            )
        )
        startActivity(intent)
    } catch (exception: Exception) {
        Timber.e(exception)
    }
}

fun Context.openPowerUsageSummary() {
    try {
        val intent = Intent(Intent.ACTION_POWER_USAGE_SUMMARY)
        startActivity(intent)
    } catch (exception: Exception) {
        Timber.e(exception)
    }
}

fun Context.isNotificationPermissionGranted(): Boolean {
    return NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
}

private const val EXTRA_FRAGMENT_HIGHLIGHT_KEY = ":settings:fragment_args_key"
private const val EXTRA_FRAGMENT_ARGS = ":settings:fragment_args"
fun Context.openNotificationSettings() {
    try {
        val componentName = ComponentName(this, LauncherNotificationListenerService::class.java)

        val showFragmentArgs = Bundle()
        showFragmentArgs.putString(
            EXTRA_FRAGMENT_HIGHLIGHT_KEY,
            componentName.flattenToString(),
        )

        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(EXTRA_FRAGMENT_HIGHLIGHT_KEY, componentName.flattenToString())
            .putExtra(EXTRA_FRAGMENT_ARGS, showFragmentArgs)

        startActivity(intent)
    } catch (exception: Exception) {
        Timber.e(exception)
    }
}

@RequiresApi(Build.VERSION_CODES.Q)
fun Context.isAppUsagePermissionGranted(): Boolean {
    val appOps = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
    val mode = appOps.unsafeCheckOpNoThrow(
        AppOpsManager.OPSTR_GET_USAGE_STATS,
        Process.myUid(),
        packageName
    )
    // Default leaves it to the permission, as when granted with adb or by a device admin.
    return if (mode == AppOpsManager.MODE_DEFAULT) {
        checkSelfPermission(Manifest.permission.PACKAGE_USAGE_STATS) ==
                PackageManager.PERMISSION_GRANTED
    } else {
        mode == AppOpsManager.MODE_ALLOWED
    }
}

// Thanks to Olauncher -> https://github.com/tanujnotes/Olauncher
/** Opens Digital Wellbeing, or Samsung's; false when the device has neither. */
fun Context.openDigitalWellbeing(): Boolean {
    val intent = Intent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return try {
        intent.setClassName(
            "com.google.android.apps.wellbeing",
            "com.google.android.apps.wellbeing.settings.TopLevelSettingsActivity"
        )
        startActivity(intent)
        true
    } catch (e: Exception) {
        Timber.e(e)
        try {
            intent.setClassName(
                "com.samsung.android.forest",
                "com.samsung.android.forest.launcher.LauncherActivity"
            )
            startActivity(intent)
            true
        } catch (e: Exception) {
            Timber.e(e)
            false
        }
    }
}

/** This app's page in the system settings, where a permanently denied permission is allowed. */
fun Context.openAppDetailsSettings() {
    try {
        startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri())
        )
    } catch (exception: Exception) {
        Timber.e(exception)
    }
}

/** The system's location setting, to turn location on. */
fun Context.openLocationSettings() {
    try {
        startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
    } catch (exception: Exception) {
        Timber.e(exception)
    }
}

fun Context.openUsageAccessSettings() {
    try {
        startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
    } catch (exception: Exception) {
        Timber.e(exception)
    }
}
