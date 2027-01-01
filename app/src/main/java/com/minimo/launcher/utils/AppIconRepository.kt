package com.minimo.launcher.utils

import android.content.ComponentCallbacks2
import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.UserHandle
import android.os.UserManager
import android.util.DisplayMetrics
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import com.minimo.launcher.data.CustomIcon
import com.minimo.launcher.data.CustomIconRepository
import com.minimo.launcher.data.entities.AppItemType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

@Singleton
class AppIconRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val shortcutsUtils: ShortcutsUtils,
    private val iconPackRepository: IconPackRepository,
    private val customIconRepository: CustomIconRepository
) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)

    // Prevents an in-flight load from restoring a stale icon after the cache was cleared or an
    // app's cached icons were removed. Loads only cache results from the generation they started in.
    private val cacheGeneration = AtomicInteger()

    // Makes the generation check and cache write atomic with respect to clearing.
    private val cacheLock = Any()

    // Notifies active Compose icon loaders after invalidated entries have been removed.
    private val _cacheRevision = MutableStateFlow(0)
    val cacheRevision = _cacheRevision.asStateFlow()
    private val loadSemaphore = Semaphore(permits = 2)

    // Reuses icons by item identity, user profile, icon pack, custom icon, and rendered size.
    // Entries are measured in KB so the cache stays within the memory-based limit returned by
    // maxCacheSizeKb().
    private val iconCache = object : LruCache<AppIconKey, LoadedAppIcon>(maxCacheSizeKb()) {
        override fun sizeOf(key: AppIconKey, value: LoadedAppIcon): Int {
            val bitmap = value.bitmap
            return (bitmap.width * bitmap.height * BYTES_PER_PIXEL / 1024).coerceAtLeast(1)
        }
    }

    init {
        context.registerComponentCallbacks(object : ComponentCallbacks2 {
            private var nightMode = context.resources.configuration.nightMode()

            // App and pack icons can have night variants. Size and density changes already
            // produce new cache keys, so other configuration changes keep the cache.
            override fun onConfigurationChanged(newConfig: Configuration) {
                val newNightMode = newConfig.nightMode()
                if (newNightMode == nightMode) return
                nightMode = newNightMode
                clear()
            }

            override fun onTrimMemory(level: Int) {
                if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) release()
            }

            @Deprecated("Never called on API 34+; onTrimMemory handles memory pressure.")
            override fun onLowMemory() = Unit
        })
    }

    /** Safe on the main thread: returns the icon only if it has already been loaded. */
    fun cachedIcon(
        packageName: String,
        itemType: AppItemType,
        targetId: String,
        userHandle: Int,
        iconPack: String,
        customIcon: String,
        sizePx: Int
    ): LoadedAppIcon? {
        if (sizePx <= 0) return null
        val key =
            AppIconKey(packageName, itemType, targetId, userHandle, iconPack, customIcon, sizePx)
        return iconCache.get(key)
    }

    suspend fun loadIcon(
        packageName: String,
        itemType: AppItemType,
        targetId: String,
        userHandle: Int,
        iconPack: String,
        customIcon: String,
        sizePx: Int
    ): LoadedAppIcon? {
        if (sizePx <= 0) return null

        val key =
            AppIconKey(packageName, itemType, targetId, userHandle, iconPack, customIcon, sizePx)
        iconCache.get(key)?.let { return it }

        return loadSemaphore.withPermit {
            iconCache.get(key)?.let { return@withPermit it }
            val generation = cacheGeneration.get()

            withContext(Dispatchers.IO) {
                val icon = CustomIcon.parse(customIcon)?.let { loadCustomIcon(it, sizePx) }
                    ?: loadStandardIcon(
                        packageName, itemType, targetId, userHandle, iconPack, sizePx
                    )

                ensureActive()
                synchronized(cacheLock) {
                    if (generation == cacheGeneration.get()) iconCache.put(key, icon)
                }
                icon
            }
        }
    }

    fun clear() = synchronized(cacheLock) {
        val revision = cacheGeneration.incrementAndGet()
        iconCache.evictAll()
        _cacheRevision.value = revision
    }

    /** Also frees the parsed icon pack, which [clear] keeps because reading it again is slow. */
    fun release() {
        iconPackRepository.clear()
        clear()
    }

    fun removeIcon(packageName: String, userHandle: Int) = removeIcons {
        it.packageName == packageName && it.userHandle == userHandle
    }

    /** Any installed, updated or removed package may be an icon pack; drop its artwork. */
    fun onPackagesChanged(packageNames: Set<String>) {
        val packInvalidated = iconPackRepository.invalidate(packageNames)
        // Most package events are not about an icon pack in use. Those leave the cache alone, so
        // icons being loaded are not thrown away and the visible ones are not loaded again.
        removeIcons(onlyIfMatched = !packInvalidated) {
            it.iconPack in packageNames || it.customIconPack in packageNames
        }
    }

    /** Frees what was loaded for any other icon pack once [iconPack] is the selected one. */
    fun onIconPackSelected(iconPack: String) {
        iconPackRepository.retainOnly(iconPack)
        removeIcons(onlyIfMatched = true) { it.iconPack != iconPack }
    }

    private fun removeIcons(
        onlyIfMatched: Boolean = false,
        predicate: (AppIconKey) -> Boolean
    ) = synchronized(cacheLock) {
        val keys = iconCache.snapshot().keys.filter(predicate)
        if (onlyIfMatched && keys.isEmpty()) return@synchronized
        val revision = cacheGeneration.incrementAndGet()
        keys.forEach(iconCache::remove)
        _cacheRevision.value = revision
    }

    /** Returns null when the icon's pack or file is gone, so the app's usual icon shows. */
    private fun loadCustomIcon(icon: CustomIcon, sizePx: Int): LoadedAppIcon? = when (icon) {
        is CustomIcon.FromPack -> loadPackIcon(icon.packageName, icon.drawable, sizePx)
            ?.let { LoadedAppIcon(it, keepsOwnShape = true) }

        is CustomIcon.Image -> customIconRepository.loadImage(icon, sizePx)
            ?.let { LoadedAppIcon(it.bitmap.asImageBitmap(), keepsOwnShape = !it.isSolid) }
    }

    /** The icon called [name] in [iconPack]. Called on Dispatchers.IO; the result is not cached. */
    fun loadPackIcon(iconPack: String, name: String, sizePx: Int): ImageBitmap? {
        val drawable = iconPackRepository.drawable(iconPack, name, requestedDensity(sizePx))
            ?: return null
        return runCatching { drawable.renderPackIcon(sizePx) }
            .onFailure { Timber.w(it, "Unable to render icon pack drawable %s", name) }
            .getOrNull()
    }

    private suspend fun loadStandardIcon(
        packageName: String,
        itemType: AppItemType,
        targetId: String,
        userHandle: Int,
        iconPack: String,
        sizePx: Int
    ): LoadedAppIcon {
        val packIcon = if (itemType == AppItemType.APP) {
            loadPackIcon(iconPack, ComponentName(packageName, targetId), userHandle, sizePx)
        } else {
            null
        }
        return packIcon?.let { LoadedAppIcon(it, keepsOwnShape = true) }
            ?: LoadedAppIcon(loadDefaultIcon(packageName, itemType, targetId, userHandle, sizePx))
    }

    private suspend fun loadPackIcon(
        iconPack: String,
        component: ComponentName,
        userHandle: Int,
        sizePx: Int
    ): ImageBitmap? {
        val drawable = iconPackRepository.drawable(
            iconPack = iconPack,
            component = component,
            density = requestedDensity(sizePx),
            // Packs keep entries for an app's old activity names. Reusing one after the activity is
            // renamed is only safe when there is no other launcher activity that could share it.
            canUseAppEntry = { hasSingleLauncherActivity(component.packageName, userHandle) }
        ) ?: return null
        // A broken pack drawable falls back to the app icon instead of a blank tile.
        return runCatching { drawable.renderPackIcon(sizePx) }
            .onFailure { Timber.w(it, "Unable to render icon pack drawable for %s", component) }
            .getOrNull()
    }

    private fun loadDefaultIcon(
        packageName: String,
        itemType: AppItemType,
        targetId: String,
        userHandle: Int,
        sizePx: Int
    ): ImageBitmap {
        val loadedImage = runCatching {
            val profile = profileFor(userHandle) ?: return@runCatching null

            val requestedDensity = requestedDensity(sizePx)
            when (itemType) {
                AppItemType.APP -> launcherApps.getActivityList(packageName, profile)
                    .firstOrNull { it.componentName.className == targetId }
                    ?.getIcon(requestedDensity)

                AppItemType.SHORTCUT -> shortcutsUtils.getShortcut(
                    packageName = packageName,
                    shortcutId = targetId,
                    userHandle = userHandle
                )?.let { shortcut ->
                    launcherApps.getShortcutIconDrawable(shortcut, requestedDensity)
                }
            }?.renderToImageBitmap(sizePx)
        }.onFailure {
            Timber.w(it, "Unable to load icon for %s/%s", packageName, targetId)
        }.getOrNull()

        return loadedImage ?: if (itemType == AppItemType.SHORTCUT) {
            createGenericShortcutIcon(sizePx)
        } else {
            createWhiteIcon(sizePx)
        }
    }

    private fun hasSingleLauncherActivity(packageName: String, userHandle: Int): Boolean {
        return runCatching {
            val profile = profileFor(userHandle) ?: return false
            launcherApps.getActivityList(packageName, profile).size == 1
        }.getOrDefault(false)
    }

    private fun profileFor(userHandle: Int): UserHandle? {
        return userManager.userProfiles.findByHash(userHandle)
    }

    private fun requestedDensity(sizePx: Int): Int {
        return (sizePx * DisplayMetrics.DENSITY_DEFAULT / DEFAULT_ICON_SIZE_DP.toFloat())
            .toInt()
            .coerceAtLeast(DisplayMetrics.DENSITY_LOW)
    }

    private fun Drawable.renderPackIcon(sizePx: Int): ImageBitmap {
        // Preserve the pack's transparency, padding and shape (including adaptive icon masks).
        val bitmap = createBitmap(sizePx, sizePx)
        val width = intrinsicWidth.takeIf { it > 0 } ?: sizePx
        val height = intrinsicHeight.takeIf { it > 0 } ?: sizePx
        val scale = sizePx.toFloat() / maxOf(width, height)
        val iconWidth = (width * scale).roundToInt().coerceAtLeast(1)
        val iconHeight = (height * scale).roundToInt().coerceAtLeast(1)
        val left = (sizePx - iconWidth) / 2
        val top = (sizePx - iconHeight) / 2
        setBounds(left, top, left + iconWidth, top + iconHeight)
        draw(Canvas(bitmap))
        return bitmap.asImageBitmap()
    }

    private fun Drawable.renderToImageBitmap(sizePx: Int): ImageBitmap {
        val bitmap = createBitmap(sizePx, sizePx)
        val canvas = Canvas(bitmap)

        if (this is AdaptiveIconDrawable) {
            // Android extends both 108dp layers beyond the visible viewport so their inner
            // safe zone fills the mask. Keep masking in Compose to support configurable shapes.
            val extraInset = (sizePx * AdaptiveIconDrawable.getExtraInsetFraction()).roundToInt()
            if (background == null) canvas.drawColor(Color.WHITE)
            background?.setBounds(
                -extraInset,
                -extraInset,
                sizePx + extraInset,
                sizePx + extraInset
            )
            background?.draw(canvas)
            foreground?.setBounds(
                -extraInset,
                -extraInset,
                sizePx + extraInset,
                sizePx + extraInset
            )
            foreground?.draw(canvas)
        } else {
            renderLegacyIcon(canvas, sizePx)
        }

        return bitmap.asImageBitmap()
    }

    private fun Drawable.renderLegacyIcon(canvas: Canvas, sizePx: Int) {
        canvas.drawColor(Color.WHITE)
        val oldBounds = copyBounds()
        val intrinsicWidth = intrinsicWidth
        val intrinsicHeight = intrinsicHeight
        val maxIconSize = (sizePx * LEGACY_ICON_SCALE).roundToInt()
        val iconWidth: Int
        val iconHeight: Int

        if (intrinsicWidth > 0 && intrinsicHeight > 0) {
            val scale = minOf(
                maxIconSize / intrinsicWidth.toFloat(),
                maxIconSize / intrinsicHeight.toFloat()
            )
            iconWidth = (intrinsicWidth * scale).roundToInt().coerceAtLeast(1)
            iconHeight = (intrinsicHeight * scale).roundToInt().coerceAtLeast(1)
        } else {
            iconWidth = maxIconSize
            iconHeight = maxIconSize
        }

        val left = (sizePx - iconWidth) / 2
        val top = (sizePx - iconHeight) / 2
        setBounds(left, top, left + iconWidth, top + iconHeight)
        draw(canvas)
        bounds = oldBounds
    }

    private fun createWhiteIcon(sizePx: Int): ImageBitmap {
        return createBitmap(sizePx, sizePx).apply {
            eraseColor(Color.WHITE)
        }.asImageBitmap()
    }

    private fun createGenericShortcutIcon(sizePx: Int): ImageBitmap {
        return createBitmap(sizePx, sizePx).apply {
            val canvas = Canvas(this)
            canvas.drawColor(Color.WHITE)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.DKGRAY
                style = Paint.Style.STROKE
                strokeWidth = (sizePx * 0.055f).coerceAtLeast(1f)
            }
            val inset = sizePx * 0.22f
            val bounds = RectF(inset, inset, sizePx - inset, sizePx - inset)
            canvas.drawOval(bounds, paint)
            canvas.drawOval(
                RectF(sizePx * 0.38f, inset, sizePx * 0.62f, sizePx - inset),
                paint
            )
            canvas.drawLine(inset, sizePx * 0.42f, sizePx - inset, sizePx * 0.42f, paint)
            canvas.drawLine(inset, sizePx * 0.58f, sizePx - inset, sizePx * 0.58f, paint)
        }.asImageBitmap()
    }

    private data class AppIconKey(
        val packageName: String,
        val itemType: AppItemType,
        val targetId: String,
        val userHandle: Int,
        val iconPack: String,
        val customIcon: String,
        val sizePx: Int
    ) {
        val customIconPack: String?
            get() = (CustomIcon.parse(customIcon) as? CustomIcon.FromPack)?.packageName
    }

    private companion object {
        const val MAX_CACHE_SIZE_KB = 16 * 1024
        const val MIN_CACHE_SIZE_KB = 2 * 1024
        const val BYTES_PER_PIXEL = 4
        const val DEFAULT_ICON_SIZE_DP = 48
        const val LEGACY_ICON_SCALE = 0.7f

        fun maxCacheSizeKb(): Int {
            val memoryFractionKb = Runtime.getRuntime().maxMemory() / 16 / 1024
            return memoryFractionKb.toInt().coerceIn(MIN_CACHE_SIZE_KB, MAX_CACHE_SIZE_KB)
        }

        fun Configuration.nightMode() = uiMode and Configuration.UI_MODE_NIGHT_MASK
    }
}

/**
 * Pack artwork and images with transparent parts keep their own shape; other icons get Minimo’s
 * mask and shadow.
 */
data class LoadedAppIcon(val bitmap: ImageBitmap, val keepsOwnShape: Boolean = false)
