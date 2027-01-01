package com.minimo.launcher.ui.change_icon

import android.content.ComponentName
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.minimo.launcher.data.AppInfoDao
import com.minimo.launcher.data.CustomIconRepository
import com.minimo.launcher.data.FolderDao
import com.minimo.launcher.data.IconTarget
import com.minimo.launcher.data.PreferenceHelper
import com.minimo.launcher.data.Prefs
import com.minimo.launcher.data.SearchPreferences
import com.minimo.launcher.data.entities.FolderEntity
import com.minimo.launcher.ui.entities.AppInfo
import com.minimo.launcher.ui.navigation.Routes
import com.minimo.launcher.utils.AppIconRepository
import com.minimo.launcher.utils.AppUtils
import com.minimo.launcher.utils.IconPackOption
import com.minimo.launcher.utils.IconPackRepository
import com.minimo.launcher.utils.LoadedAppIcon
import com.minimo.launcher.utils.PrivateSpaceManager
import com.minimo.launcher.utils.SearchMode
import com.minimo.launcher.utils.StringUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject

/** Whose icon is changed, as it is now. */
sealed interface IconOwner {
    /** The icon that can be removed: a CustomIcon value, or empty when none is set. */
    val customIcon: String

    data class App(val app: AppInfo) : IconOwner {
        override val customIcon get() = app.customIcon
    }

    /** Without an icon of its own it shows [folderIcon], the one set for all folders. */
    data class Folder(val folder: FolderEntity, val folderIcon: String) : IconOwner {
        override val customIcon get() = folder.customIcon
    }

    data class AllFolders(override val customIcon: String) : IconOwner
}

data class ChangeIconState(
    /** Null once the app or folder is gone, or the app is locked away with the private space. */
    val owner: IconOwner?,
    /** The icon pack selected for all apps. */
    val iconPack: String,
    /** Null until the icon packs are listed. */
    val packs: List<IconPackOption>?,
    /** The pack whose icons are shown, or null on the first page. */
    val openPack: OpenIconPack?,
    val searchPreferences: SearchPreferences
)

data class OpenIconPack(
    val pack: IconPackOption,
    val searchText: String,
    /** The names of the icons matching [searchText], or null until the pack is read. */
    val icons: List<String>?
)

data class ChangeIconSaveState(
    val saving: Boolean = false,
    val saved: Boolean = false,
    val failed: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ChangeIconViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val appInfoDao: AppInfoDao,
    private val folderDao: FolderDao,
    private val appUtils: AppUtils,
    private val privateSpaceManager: PrivateSpaceManager,
    private val customIconRepository: CustomIconRepository,
    private val iconPackRepository: IconPackRepository,
    private val appIconRepository: AppIconRepository,
    private val preferenceHelper: PreferenceHelper
) : ViewModel() {
    private val target =
        savedStateHandle.get<String>(Routes.CHANGE_ICON_TARGET)?.let(IconTarget::parse)

    val searchState = TextFieldState()

    private val packs = MutableStateFlow(iconPackRepository.lastInstalledPacks)
    private var packsJob: Job? = null

    private val openPack: Flow<OpenIconPack?> = combine(
        packs,
        savedStateHandle.getStateFlow<String?>(KEY_OPEN_PACK, null)
    ) { packs, packageName -> packs?.firstOrNull { it.packageName == packageName } }
        // An updated pack is a different option, so its icons are listed again.
        .distinctUntilChanged()
        .flatMapLatest { pack -> if (pack == null) flowOf(null) else openPackFlow(pack) }

    /** Null until the owner is loaded. */
    val state: StateFlow<ChangeIconState?> = combine(
        ownerFlow(),
        preferenceHelper.observe(Prefs.iconPack),
        packs,
        openPack,
        preferenceHelper.getSearchPreferencesFlow(),
        ::ChangeIconState
    ).flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _saveState = MutableStateFlow(ChangeIconSaveState())
    val saveState = _saveState.asStateFlow()

    /** Changes when the current icon must load again. */
    val iconCacheRevision = appIconRepository.cacheRevision

    // The pack's icons have a cache of their own. A pack can have thousands, and scrolling through
    // them would push the icons of Home and the drawer out of the shared one.
    private val packIconCache = object : LruCache<PackIconKey, ImageBitmap>(PACK_ICON_CACHE_KB) {
        override fun sizeOf(key: PackIconKey, value: ImageBitmap): Int =
            (value.asAndroidBitmap().allocationByteCount / 1024).coerceAtLeast(1)
    }

    // Fast scrolling asks for many icons at once, which must not take over the shared IO threads.
    private val packIconDispatcher = Dispatchers.IO.limitedParallelism(4)

    private fun ownerFlow(): Flow<IconOwner?> = when (target) {
        null -> flowOf(null)

        is IconTarget.App -> combine(
            with(target.app) {
                appInfoDao.getAppFlow(itemType, targetId, packageName, userHandle)
            },
            privateSpaceManager.loadedState
        ) { entity, privateSpace ->
            appUtils.mapToAppInfo(listOfNotNull(entity), privateSpaceState = privateSpace)
                .firstOrNull { !it.isPrivateSpace || privateSpace.isUnlocked }
                ?.let(IconOwner::App)
        }

        is IconTarget.Folder -> combine(
            folderDao.getFolderFlow(target.id),
            preferenceHelper.observe(Prefs.folderIcon)
        ) { folder, folderIcon -> folder?.let { IconOwner.Folder(it, folderIcon) } }

        IconTarget.AllFolders ->
            preferenceHelper.observe(Prefs.folderIcon).map(IconOwner::AllFolders)
    }

    private fun openPackFlow(pack: IconPackOption): Flow<OpenIconPack> = combine(
        flow {
            emit(null)
            emit(loadIconNames(pack))
        },
        snapshotFlow { searchState.text.toString() }
    ) { names, searchText ->
        OpenIconPack(pack, searchText, names?.let { searchIcons(it, searchText) })
    }

    private suspend fun loadIconNames(pack: IconPackOption): List<String> {
        val app = (target as? IconTarget.App)?.app
        return try {
            iconPackRepository.iconNames(
                pack.packageName, app?.let { ComponentName(it.packageName, it.targetId) }
            )
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Timber.w(error, "Unable to list the icons of %s", pack.packageName)
            emptyList()
        }
    }

    fun refreshPacks() {
        if (packsJob?.isActive == true) return
        packsJob = viewModelScope.launch {
            packs.value = try {
                iconPackRepository.installedPacks()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Timber.w(error, "Unable to list icon packs")
                packs.value.orEmpty()
            }
        }
    }

    fun onPackClick(pack: IconPackOption) {
        searchState.clearText()
        savedStateHandle[KEY_OPEN_PACK] = pack.packageName
    }

    fun onPackClose() {
        savedStateHandle[KEY_OPEN_PACK] = null
    }

    fun onPackIconClick(pack: IconPackOption, name: String) =
        save { customIconRepository.setPackIcon(it, pack.packageName, name) }

    fun onImagePicked(uri: Uri) = save { customIconRepository.setImage(it, uri) }

    fun onRemoveClick() = save { customIconRepository.remove(it) }

    fun onFailureShown() = _saveState.update { it.copy(failed = false) }

    private fun save(action: suspend (IconTarget) -> Unit) {
        val target = target ?: return
        // A second tap while the first icon is being saved would only replace it.
        if (_saveState.value.saving || _saveState.value.saved) return
        _saveState.value = ChangeIconSaveState(saving = true)
        viewModelScope.launch {
            _saveState.value = try {
                action(target)
                ChangeIconSaveState(saved = true)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                // The image comes from another app, which can fail in any way.
                Timber.w(error, "Unable to change the icon of %s", target)
                ChangeIconSaveState(failed = true)
            }
        }
    }

    suspend fun loadCurrentIcon(owner: IconOwner, iconPack: String, sizePx: Int): LoadedAppIcon? =
        when (owner) {
            is IconOwner.App -> appIconRepository.loadIcon(
                packageName = owner.app.packageName,
                itemType = owner.app.itemType,
                targetId = owner.app.targetId,
                userHandle = owner.app.userHandle,
                iconPack = iconPack,
                customIcon = owner.customIcon,
                sizePx = sizePx
            )

            is IconOwner.Folder ->
                appIconRepository.loadFolderIcon(owner.customIcon, owner.folderIcon, sizePx)

            is IconOwner.AllFolders ->
                appIconRepository.loadFolderIcon(customIcon = "", owner.customIcon, sizePx)
        }

    fun cachedPackIcon(pack: IconPackOption, name: String, sizePx: Int): ImageBitmap? =
        packIconCache.get(PackIconKey(pack.packageName, pack.updatedAt, name, sizePx))

    suspend fun loadPackIcon(pack: IconPackOption, name: String, sizePx: Int): ImageBitmap? =
        withContext(packIconDispatcher) {
            appIconRepository.loadPackIcon(pack.packageName, name, sizePx)?.also {
                packIconCache.put(
                    PackIconKey(pack.packageName, pack.updatedAt, name, sizePx), it
                )
            }
        }

    private data class PackIconKey(
        val packageName: String,
        val updatedAt: Long,
        val name: String,
        val sizePx: Int
    )

    private companion object {
        const val KEY_OPEN_PACK = "openPack"

        // A few screens of icons, so scrolling back a little shows them at once.
        const val PACK_ICON_CACHE_KB = 12 * 1024
    }
}

/**
 * The icons whose name contains [searchText]. Names are written like "play_store", and only
 * letters and digits are compared, so both "play store" and "playstore" find it.
 */
internal fun searchIcons(names: List<String>, searchText: String): List<String> {
    val query = searchText.lettersAndDigits()
    if (query.isEmpty()) return names
    val matches = StringUtils.appSearchMatcher(query, SearchMode.Contains)
    return names.filter { matches(it.lettersAndDigits()) }
}

private fun String.lettersAndDigits(): String = filter(Char::isLetterOrDigit)
