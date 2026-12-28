package com.minimo.launcher.widgets

import android.app.Activity
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Bundle
import android.os.UserHandle
import android.os.UserManager
import android.util.SizeF
import androidx.core.graphics.drawable.toBitmap
import com.minimo.launcher.data.WidgetDao
import com.minimo.launcher.data.entities.WidgetEntity
import com.minimo.launcher.utils.PrivateSpaceManager
import com.minimo.launcher.utils.ProfileType
import com.minimo.launcher.utils.backgroundStartOptions
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/** Minimo's app widgets: the ones on Home, and the ones that can be added. */
@Singleton
class WidgetRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val widgetDao: WidgetDao,
    private val privateSpaceManager: PrivateSpaceManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val appWidgetManager = AppWidgetManager.getInstance(context)
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)
    private val density get() = context.resources.displayMetrics.density

    // The id and its row are written one after the other; the cleanup must not run in between.
    private val mutex = Mutex()

    private val _providersRevision = MutableStateFlow(0)

    /** Moves on when an app's widgets were installed, updated or removed. */
    val providersRevision: StateFlow<Int> = _providersRevision.asStateFlow()

    private val host = MinimoAppWidgetHost(
        context = context,
        onWidgetRemoved = { id -> scope.launch { remove(id) } },
        onProvidersUpdated = ::refreshProviders
    )

    val widgets: Flow<List<HomeWidget>> =
        combine(widgetDao.observeWidgets(), providersRevision) { entities, _ ->
            entities.map { it.toHomeWidget() }
        }.flowOn(Dispatchers.IO)

    private fun refreshProviders() = _providersRevision.update { it + 1 }

    fun startListening() {
        // Some systems throw when the widgets' content is too large to send at once. It then
        // arrives with each widget's next update.
        runCatching { host.startListening() }
            .onFailure { Timber.e(it, "Unable to start listening to widgets") }
        // Changes made while not listening are not reported afterwards. The language may also have
        // changed, and the widgets' names with it.
        scope.launch {
            syncIds()
            refreshProviders()
        }
    }

    fun stopListening() {
        runCatching { host.stopListening() }
            .onFailure { Timber.e(it, "Unable to stop listening to widgets") }
    }

    fun createView(
        context: Context,
        appWidgetId: Int,
        info: AppWidgetProviderInfo
    ): MinimoAppWidgetHostView? =
        runCatching { host.createView(context, appWidgetId, info) as MinimoAppWidgetHostView }
            .onFailure { Timber.e(it, "Unable to create widget view") }
            .getOrNull()

    /** Tells the widget how large it is shown, so it can pick a fitting layout. */
    @Suppress("DEPRECATION")
    fun reportSize(view: AppWidgetHostView, widthDp: Float, heightDp: Float) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                view.updateAppWidgetSize(Bundle(), listOf(SizeF(widthDp, heightDp)))
            } else {
                val width = widthDp.roundToInt()
                val height = heightDp.roundToInt()
                view.updateAppWidgetSize(null, width, height, width, height)
            }
        }.onFailure { Timber.e(it, "Unable to update widget size") }
    }

    // Adding: beginAdd, then bind, then the provider's settings if it has any, then completeAdd.

    /** Reserves an id for a new widget. Only one is added at a time, so older attempts are dropped. */
    suspend fun beginAdd(info: AppWidgetProviderInfo): Int = withContext(Dispatchers.IO) {
        mutex.withLock {
            widgetDao.getPending().forEach { deleteWidget(it.appWidgetId) }
            val id = host.allocateAppWidgetId()
            widgetDao.upsert(
                WidgetEntity(
                    appWidgetId = id,
                    provider = info.provider.flattenToString(),
                    userHandle = info.profile.hashCode(),
                    column = 0,
                    row = 0,
                    columnSpan = 1,
                    rowSpan = 1,
                    isPending = true
                )
            )
            id
        }
    }

    /** False when Android has to ask the user first, with [bindIntent]. */
    suspend fun bind(appWidgetId: Int, info: AppWidgetProviderInfo): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                appWidgetManager.bindAppWidgetIdIfAllowed(
                    appWidgetId, info.profile, info.provider, null
                )
            }.onFailure { Timber.e(it, "Unable to bind widget") }.getOrDefault(false)
        }

    fun bindIntent(appWidgetId: Int, info: AppWidgetProviderInfo): Intent =
        Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)

    suspend fun pendingWidgetId(): Int? = withContext(Dispatchers.IO) {
        widgetDao.getPending().firstOrNull()?.appWidgetId
    }

    /** The bound widget's provider, or null when it is not bound or not available. */
    suspend fun boundInfo(appWidgetId: Int): AppWidgetProviderInfo? =
        withContext(Dispatchers.IO) { infoOf(appWidgetId) }

    /** Opens the provider's settings; the result arrives in the activity's onActivityResult. */
    fun openConfiguration(activity: Activity, appWidgetId: Int, requestCode: Int): Boolean =
        runCatching {
            host.startAppWidgetConfigureActivityForResult(
                activity, appWidgetId, 0, requestCode, backgroundStartOptions()
            )
        }.onFailure { Timber.e(it, "Unable to open widget settings") }.isSuccess

    /** Puts the pending widget on Home. False when its app has gone in the meantime. */
    suspend fun completeAdd(appWidgetId: Int): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            val all = widgetDao.getAll()
            val pending = all.firstOrNull { it.appWidgetId == appWidgetId && it.isPending }
                ?: return@withLock false
            val info = infoOf(appWidgetId)
            if (info == null) {
                deleteWidget(appWidgetId)
                return@withLock false
            }
            val (columnSpan, rowSpan) = info.defaultSpans(portraitColumnDp(context), density, info.hostPadding(context))
            val cells = WidgetGrid.placeInFreeSpot(
                widgets = all.filterNot { it.isPending }.map {
                    GridWidget(it.appWidgetId, it.column, it.row, it.columnSpan, it.rowSpan)
                },
                widget = GridWidget(appWidgetId, 0, 0, columnSpan, rowSpan)
            )
            widgetDao.upsert(
                pending.copy(
                    column = cells.column,
                    row = cells.row,
                    columnSpan = cells.columnSpan,
                    rowSpan = cells.rowSpan,
                    isPending = false
                )
            )
            true
        }
    }

    suspend fun remove(appWidgetId: Int) = withContext(Dispatchers.IO) {
        mutex.withLock { deleteWidget(appWidgetId) }
    }

    suspend fun saveLayout(widgets: List<GridWidget>) = withContext(Dispatchers.IO) {
        widgetDao.updateLayout(widgets)
    }

    /** Every widget that can be added, by app. Private space apps stay out of sight. */
    suspend fun loadWidgetApps(): List<WidgetApp> = withContext(Dispatchers.IO) {
        val privateSpace = privateSpaceManager.currentState()
        val columnDp = portraitColumnDp(context)
        userManager.userProfiles.flatMap { profile ->
            val profileType = privateSpaceManager.profileTypeOf(profile.hashCode(), privateSpace)
            if (profileType == ProfileType.PRIVATE) return@flatMap emptyList()
            runCatching { appWidgetManager.getInstalledProvidersForProfile(profile) }
                .onFailure { Timber.e(it, "Unable to list widgets") }
                .getOrDefault(emptyList())
                .filter { it.isListedInPickers }
                .groupBy { it.provider.packageName }
                .map { (packageName, infos) ->
                    WidgetApp(
                        packageName = packageName,
                        userHandle = profile.hashCode(),
                        name = appName(packageName, profile),
                        isWorkProfile = profileType == ProfileType.WORK,
                        providers = infos.map { it.toWidgetProvider(columnDp) }
                            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
                    )
                }
        }.sortedWith(
            compareBy<WidgetApp, String>(String.CASE_INSENSITIVE_ORDER) { it.name }
                .thenBy { it.isWorkProfile }
        )
    }

    /** The provider's preview picture, or its app icon when it has none. */
    suspend fun loadPreview(info: AppWidgetProviderInfo, maxSizePx: Int): Bitmap? =
        withContext(Dispatchers.IO) {
            runCatching {
                val drawable = info.loadPreviewImage(context, 0)
                    ?: info.loadIcon(context, context.resources.displayMetrics.densityDpi)
                drawable?.toBitmapWithin(maxSizePx)
            }.onFailure { Timber.e(it, "Unable to load widget preview") }.getOrNull()
        }

    private fun Drawable.toBitmapWithin(maxSizePx: Int): Bitmap {
        val width = intrinsicWidth.takeIf { it > 0 } ?: maxSizePx
        val height = intrinsicHeight.takeIf { it > 0 } ?: maxSizePx
        val scale = minOf(1f, maxSizePx.toFloat() / maxOf(width, height))
        return toBitmap(
            (width * scale).roundToInt().coerceAtLeast(1),
            (height * scale).roundToInt().coerceAtLeast(1)
        )
    }

    private fun AppWidgetProviderInfo.toWidgetProvider(columnDp: Float): WidgetProvider {
        val (columnSpan, rowSpan) = defaultSpans(columnDp, density, hostPadding(context))
        return WidgetProvider(
            info = this,
            label = loadLabel(context.packageManager).orEmpty().trim(),
            description = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                loadDescription(context)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            } else {
                null
            },
            columnSpan = columnSpan,
            rowSpan = rowSpan
        )
    }

    private fun WidgetEntity.toHomeWidget(): HomeWidget {
        val info = infoOf(appWidgetId)
        val packageName = ComponentName.unflattenFromString(provider)?.packageName.orEmpty()
        val profile = userManager.userProfiles.firstOrNull { it.hashCode() == userHandle }
        val appName = if (profile != null) appName(packageName, profile) else packageName
        return HomeWidget(
            entity = this,
            info = info,
            label = info?.loadLabel(context.packageManager)?.trim() ?: appName,
            appName = appName,
            isWorkProfile = privateSpaceManager.profileTypeOf(userHandle) == ProfileType.WORK
        )
    }

    private fun appName(packageName: String, profile: UserHandle): String =
        runCatching {
            launcherApps.getApplicationInfo(packageName, 0, profile)
                .loadLabel(context.packageManager).toString()
        }.getOrDefault(packageName)

    private fun infoOf(appWidgetId: Int): AppWidgetProviderInfo? =
        runCatching { appWidgetManager.getAppWidgetInfo(appWidgetId) }.getOrNull()

    private suspend fun deleteWidget(appWidgetId: Int) {
        runCatching { host.deleteAppWidgetId(appWidgetId) }
            .onFailure { Timber.e(it, "Unable to delete widget id") }
        widgetDao.delete(appWidgetId)
    }

    /**
     * Brings the rows and the system's ids back in line. An id without a row is left behind when
     * the process ended between the two; a row without an id when the widget's app was uninstalled
     * while Minimo was not listening. A widget that is only unavailable for now keeps its id.
     */
    private suspend fun syncIds() = mutex.withLock {
        runCatching {
            val rows = widgetDao.getAll().map { it.appWidgetId }.toSet()
            val ids = host.appWidgetIds.toSet()
            (ids - rows).forEach(host::deleteAppWidgetId)
            (rows - ids).forEach { widgetDao.delete(it) }
        }.onFailure { Timber.e(it, "Unable to clean up widget ids") }
    }
}
