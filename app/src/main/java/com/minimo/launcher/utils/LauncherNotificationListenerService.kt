package com.minimo.launcher.utils

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject

@AndroidEntryPoint
class LauncherNotificationListenerService : NotificationListenerService() {
    @Inject
    lateinit var notificationDotsNotifier: NotificationDotsNotifier

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    // Cache to keep track of active notifications without making repeated IPC calls.
    // Maps each app (package + user) -> Notification Key -> whether the system allows its dot
    private val activeNotificationsCache =
        mutableMapOf<NotificationDot, MutableMap<String, Boolean>>()

    // Reused for every lookup; only touched on the main thread.
    private val ranking = Ranking()

    override fun onListenerConnected() {
        super.onListenerConnected()
        Timber.d("onListenerConnected")
        syncNotifications()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        Timber.d("onListenerDisconnected")
        activeNotificationsCache.clear()
        notificationDotsNotifier.updateNotificationDots(emptyList())
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?, rankingMap: RankingMap?) {
        if (sbn == null) return

        val packageName = sbn.packageName ?: return
        val app = NotificationDot(packageName, sbn.user.hashCode())

        if (sbn.isValidForDot()) {
            activeNotificationsCache.getOrPut(app) { mutableMapOf() }[sbn.key] =
                rankingMap.canShowBadge(sbn.key)
            publishNotificationDots()
        } else if (removeNotification(app, sbn.key)) {
            publishNotificationDots()
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?, rankingMap: RankingMap?) {
        if (sbn == null) return

        val packageName = sbn.packageName ?: return
        if (removeNotification(NotificationDot(packageName, sbn.user.hashCode()), sbn.key)) {
            publishNotificationDots()
        }
    }

    // Runs when the user changes "Allow notification dot" for an app or one of its categories.
    override fun onNotificationRankingUpdate(rankingMap: RankingMap?) {
        if (rankingMap == null) return

        for (notifications in activeNotificationsCache.values) {
            for (notification in notifications) {
                notification.setValue(rankingMap.canShowBadge(notification.key))
            }
        }
        publishNotificationDots()
    }

    // Only show dots for dismissible notifications, excluding ongoing services and media.
    private fun StatusBarNotification.isValidForDot(): Boolean = isClearable && !isOngoing

    // A notification the system has no ranking for keeps its dot.
    private fun RankingMap?.canShowBadge(notificationKey: String): Boolean {
        return this == null || !getRanking(notificationKey, ranking) || ranking.canShowBadge()
    }

    private fun removeNotification(app: NotificationDot, notificationKey: String): Boolean {
        val notifications = activeNotificationsCache[app] ?: return false
        if (notifications.remove(notificationKey) == null) return false
        if (notifications.isEmpty()) {
            activeNotificationsCache.remove(app)
        }
        return true
    }

    // The notifier ignores a list equal to the last one, so publishing an unchanged one is cheap.
    private fun publishNotificationDots() {
        notificationDotsNotifier.updateNotificationDots(
            activeNotificationsCache.filterValues { true in it.values }.keys.toList()
        )
    }

    private fun syncNotifications() {
        serviceScope.launch {
            try {
                // activeNotifications makes a synchronous Binder IPC call to the System Server.
                // We fetch this result on the IO thread to prevent main thread blocking / UI jank.
                val notifications = withContext(Dispatchers.IO) {
                    activeNotifications
                } ?: return@launch

                // We switch back to the Main thread to update the cache.
                // This avoids race conditions with onNotificationPosted/Removed, which are invoked by the OS on the Main thread.
                activeNotificationsCache.clear()

                val rankingMap = currentRanking
                for (notification in notifications) {
                    val packageName = notification.packageName ?: continue
                    if (notification.isValidForDot()) {
                        val app = NotificationDot(packageName, notification.user.hashCode())
                        activeNotificationsCache.getOrPut(app) { mutableMapOf() }[notification.key] =
                            rankingMap.canShowBadge(notification.key)
                    }
                }

                publishNotificationDots()
            } catch (exception: Exception) {
                Timber.e(exception)
                activeNotificationsCache.clear()
                notificationDotsNotifier.updateNotificationDots(emptyList())
            }
        }
    }
}
