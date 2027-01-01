package com.minimo.launcher.ui.change_icon

import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.minimo.launcher.R
import com.minimo.launcher.ui.components.EmptyScreenView
import com.minimo.launcher.ui.home.components.AppIcon
import com.minimo.launcher.ui.home.components.SearchItem
import com.minimo.launcher.ui.home.components.badgeRes
import com.minimo.launcher.ui.settings.customisation.components.SettingsItem
import com.minimo.launcher.ui.theme.Dimens
import com.minimo.launcher.utils.IconPackOption
import com.minimo.launcher.utils.LoadedAppIcon

private val CURRENT_ICON_SIZE = 56.dp
private val PACK_ICON_SIZE = 48.dp

/** Changes the icon of an app or of folders, to one from an icon pack or an image of the user. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChangeIconScreen(
    viewModel: ChangeIconViewModel,
    onBackClick: () -> Unit,
    onDone: () -> Unit
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val saveState by viewModel.saveState.collectAsStateWithLifecycle()

    // Picks up packs installed or removed while the user was away from this screen.
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.refreshPacks() }

    val done = saveState.saved || state?.let { it.owner == null } == true
    LaunchedEffect(done) {
        if (done) onDone()
    }

    LaunchedEffect(saveState.failed) {
        if (saveState.failed) {
            Toast.makeText(context, R.string.icon_image_failed, Toast.LENGTH_LONG).show()
            viewModel.onFailureShown()
        }
    }

    val imagePicker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) viewModel.onImagePicked(uri)
    }

    val openPack = state?.openPack
    BackHandler(enabled = openPack != null, onBack = viewModel::onPackClose)

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = openPack?.pack?.name ?: stringResource(R.string.change_icon),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                }
            )
        },
        containerColor = MaterialTheme.colorScheme.surface
    ) { paddingValues ->
        // Loaded so quickly that a loader would only flicker.
        val screen = state ?: return@Scaffold
        val owner = screen.owner ?: return@Scaffold

        if (openPack != null) {
            IconPackPage(
                modifier = Modifier.padding(paddingValues),
                viewModel = viewModel,
                openPack = openPack,
                state = screen
            )
        } else {
            IconSourcesPage(
                modifier = Modifier.padding(paddingValues),
                viewModel = viewModel,
                owner = owner,
                state = screen,
                saving = saveState.saving,
                onChooseImageClick = {
                    try {
                        imagePicker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                    } catch (_: ActivityNotFoundException) {
                        Toast.makeText(
                            context, R.string.font_picker_unavailable, Toast.LENGTH_LONG
                        ).show()
                    }
                }
            )
        }
    }
}

@Composable
private fun IconSourcesPage(
    modifier: Modifier,
    viewModel: ChangeIconViewModel,
    owner: IconOwner,
    state: ChangeIconState,
    saving: Boolean,
    onChooseImageClick: () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 16.dp)
    ) {
        CurrentIcon(
            viewModel = viewModel,
            owner = owner,
            iconPack = state.iconPack,
            saving = saving
        )

        if (owner.customIcon.isNotEmpty()) {
            SettingsItem(
                name = stringResource(R.string.remove_custom_icon),
                onClick = viewModel::onRemoveClick
            )
        }
        SettingsItem(name = stringResource(R.string.choose_image), onClick = onChooseImageClick)

        // Listed so quickly that a loader would only flicker.
        val packs = state.packs ?: return@Column

        HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))
        Text(
            text = stringResource(R.string.icon_packs),
            modifier = Modifier
                .padding(horizontal = Dimens.APP_HORIZONTAL_SPACING, vertical = 8.dp)
                .semantics { heading() },
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (packs.isEmpty()) {
            Text(
                text = stringResource(R.string.no_icon_packs_description),
                modifier = Modifier
                    .padding(horizontal = Dimens.APP_HORIZONTAL_SPACING, vertical = 8.dp),
                style = MaterialTheme.typography.bodyMedium
            )
        }
        packs.forEach { pack ->
            IconPackItem(pack = pack, onClick = { viewModel.onPackClick(pack) })
        }
    }
}

@Composable
private fun CurrentIcon(
    viewModel: ChangeIconViewModel,
    owner: IconOwner,
    iconPack: String,
    saving: Boolean
) {
    val sizePx = with(LocalDensity.current) { CURRENT_ICON_SIZE.roundToPx() }
    val cacheRevision by viewModel.iconCacheRevision.collectAsStateWithLifecycle()
    var icon by remember { mutableStateOf<LoadedAppIcon?>(null) }
    LaunchedEffect(owner, iconPack, sizePx, cacheRevision) {
        icon = viewModel.loadCurrentIcon(owner, iconPack, sizePx)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.APP_HORIZONTAL_SPACING, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppIcon(
            image = icon,
            size = CURRENT_ICON_SIZE,
            badgeRes = (owner as? IconOwner.App)?.app?.profileType?.badgeRes,
            showNotificationDot = false
        )
        Text(
            text = when (owner) {
                is IconOwner.App -> owner.app.name
                is IconOwner.Folder -> owner.folder.name
                is IconOwner.AllFolders -> stringResource(R.string.default_folder_icon)
            },
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = Dimens.APP_ICON_LABEL_SPACING),
            fontSize = 20.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        // An image can take a while when it first has to be downloaded.
        if (saving) CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
    }
}

@Composable
private fun IconPackItem(pack: IconPackOption, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = Dimens.APP_HORIZONTAL_SPACING, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            bitmap = pack.icon,
            contentDescription = null,
            modifier = Modifier.size(IconPackOption.ICON_SIZE_DP.dp)
        )
        Text(
            text = pack.name,
            modifier = Modifier.padding(start = Dimens.APP_ICON_LABEL_SPACING),
            fontSize = 20.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun IconPackPage(
    modifier: Modifier,
    viewModel: ChangeIconViewModel,
    openPack: OpenIconPack,
    state: ChangeIconState
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
    ) {
        SearchItem(
            modifier = Modifier.fillMaxWidth(),
            searchState = viewModel.searchState,
            searchBarBorderPercent = state.searchPreferences.searchBarBorderPercent,
            searchBarBackground = state.searchPreferences.searchBarBackground,
            placeholderText = stringResource(R.string.search_icons)
        )

        val icons = openPack.icons
        if (icons.isNullOrEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                if (icons == null) {
                    CircularProgressIndicator()
                } else {
                    EmptyScreenView(title = stringResource(R.string.no_icons_found))
                }
            }
            return@Column
        }

        // A new search starts at the top, instead of following an icon to its new place.
        val gridState = rememberSaveable(openPack.searchText, saver = LazyGridState.Saver) {
            LazyGridState()
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = PACK_ICON_SIZE + 24.dp),
            modifier = Modifier.weight(1f),
            state = gridState,
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp)
        ) {
            items(items = icons, key = { it }) { name ->
                PackIcon(viewModel = viewModel, pack = openPack.pack, name = name)
            }
        }
    }
}

@Composable
private fun PackIcon(viewModel: ChangeIconViewModel, pack: IconPackOption, name: String) {
    val sizePx = with(LocalDensity.current) { PACK_ICON_SIZE.roundToPx() }
    var icon by remember(pack, name, sizePx) {
        mutableStateOf(viewModel.cachedPackIcon(pack, name, sizePx))
    }
    LaunchedEffect(pack, name, sizePx) {
        if (icon == null) icon = viewModel.loadPackIcon(pack, name, sizePx)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = icon != null) { viewModel.onPackIconClick(pack, name) }
            .semantics { contentDescription = name.replace('_', ' ').trim() }
            .padding(12.dp),
        contentAlignment = Alignment.Center
    ) {
        // Keeps its place while loading, so the grid does not move.
        Box(modifier = Modifier.size(PACK_ICON_SIZE)) {
            icon?.let {
                Image(
                    bitmap = it,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}
