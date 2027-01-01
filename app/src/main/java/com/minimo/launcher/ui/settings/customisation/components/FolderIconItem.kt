package com.minimo.launcher.ui.settings.customisation.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minimo.launcher.R
import com.minimo.launcher.ui.home.components.AppIcon
import com.minimo.launcher.ui.theme.Dimens
import com.minimo.launcher.utils.LoadedAppIcon

private val ICON_SIZE = 36.dp

/** Shows the icon of folders without one of their own. Tapping it opens the icons to choose from. */
@Composable
fun FolderIconItem(
    folderIcon: String,
    // Changes when the icon must load again.
    iconCacheRevision: Int,
    loadIcon: suspend (folderIcon: String, sizePx: Int) -> LoadedAppIcon?,
    onClick: () -> Unit
) {
    val sizePx = with(LocalDensity.current) { ICON_SIZE.roundToPx() }
    var icon by remember { mutableStateOf<LoadedAppIcon?>(null) }
    LaunchedEffect(folderIcon, sizePx, iconCacheRevision) { icon = loadIcon(folderIcon, sizePx) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = Dimens.APP_HORIZONTAL_SPACING, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.default_folder_icon),
            modifier = Modifier.weight(1f),
            fontSize = 20.sp
        )
        Spacer(modifier = Modifier.width(16.dp))
        AppIcon(image = icon, size = ICON_SIZE, badgeRes = null, showNotificationDot = false)
    }
}
