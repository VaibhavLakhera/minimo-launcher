package com.minimo.launcher.ui.home.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.minimo.launcher.R
import com.minimo.launcher.ui.components.AppBottomSheetDialog
import com.minimo.launcher.ui.components.AppBottomSheetText
import com.minimo.launcher.ui.components.ShadowedIcon
import com.minimo.launcher.ui.home.FolderInfo
import com.minimo.launcher.ui.theme.Dimens
import com.minimo.launcher.utils.AppIconAlignment
import com.minimo.launcher.utils.LoadedAppIcon

@Composable
fun FolderNameItem(
    modifier: Modifier,
    info: FolderInfo,
    appsArrangement: Arrangement.Horizontal,
    textSize: TextUnit,
    verticalPadding: Dp,
    compactTouchArea: Boolean,
    showIcon: Boolean,
    icon: LoadedAppIcon?,
    iconAlignment: AppIconAlignment,
    iconSizeScale: Float,
    textColor: Color,
    textShadow: Shadow?,
    statusBarVisible: Boolean,
    navigationBarVisible: Boolean,
    useDarkStatusBarIcons: Boolean,
    useDarkNavigationBarIcons: Boolean,
    onToggleExpanded: () -> Unit,
    onLongClick: () -> Unit,
    onToggleFavourite: () -> Unit,
    onRename: () -> Unit,
    // Null leaves it out of the menu.
    onChangeIcon: (() -> Unit)?,
    onDelete: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    val rotation by animateFloatAsState(if (info.isExpanded) 180f else 0f, label = "folder_chevron")
    val expandedDescription =
        stringResource(if (info.isExpanded) R.string.folder_expanded else R.string.folder_collapsed)

    FolderStyleRow(
        modifier = modifier,
        label = info.folder.name,
        stateDescriptionText = expandedDescription,
        icon = { size ->
            AppIcon(
                image = icon,
                size = size,
                badgeRes = null,
                showNotificationDot = info.showNotificationDot
            )
        },
        showNotificationDot = info.showNotificationDot,
        appsArrangement = appsArrangement,
        textSize = textSize,
        verticalPadding = verticalPadding,
        compactTouchArea = compactTouchArea,
        showIcon = showIcon,
        iconAlignment = iconAlignment,
        iconSizeScale = iconSizeScale,
        textColor = textColor,
        textShadow = textShadow,
        onClick = onToggleExpanded,
        onLongClick = { onLongClick(); showMenu = true }
    ) {
        FolderChevron({ rotation }, textColor, textShadow)
    }

    if (showMenu) {
        AppBottomSheetDialog(
            appName = info.folder.name,
            onDismiss = { showMenu = false },
            statusBarVisible = statusBarVisible,
            navigationBarVisible = navigationBarVisible,
            useDarkStatusBarIcons = useDarkStatusBarIcons,
            useDarkNavigationBarIcons = useDarkNavigationBarIcons
        ) {
            AppBottomSheetText(stringResource(if (info.folder.isFavourite) R.string.remove_favourite else R.string.add_favourite)) {
                showMenu = false
                onToggleFavourite()
            }
            AppBottomSheetText(stringResource(R.string.rename_folder)) {
                showMenu = false; onRename()
            }
            if (onChangeIcon != null) {
                AppBottomSheetText(stringResource(R.string.change_icon)) {
                    showMenu = false; onChangeIcon()
                }
            }
            AppBottomSheetText(stringResource(R.string.delete_folder)) {
                showMenu = false; onDelete()
            }
        }
    }
}

/**
 * The row layout shared by folders and the private space, so text size, padding, alignment, icons,
 * compact touch area and wallpaper text colours always match. [icon] also draws the notification
 * dot; the row draws it only without icons. [trailing] fills the 24dp end slot.
 */
@Composable
internal fun FolderStyleRow(
    modifier: Modifier,
    label: String,
    stateDescriptionText: String,
    icon: @Composable (size: Dp) -> Unit,
    showNotificationDot: Boolean,
    appsArrangement: Arrangement.Horizontal,
    textSize: TextUnit,
    verticalPadding: Dp,
    compactTouchArea: Boolean,
    showIcon: Boolean,
    iconAlignment: AppIconAlignment,
    iconSizeScale: Float,
    textColor: Color,
    textShadow: Shadow?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    trailing: @Composable () -> Unit
) {
    val alignment = when (appsArrangement) {
        Arrangement.Center -> Alignment.Center
        Arrangement.End -> Alignment.CenterEnd
        else -> Alignment.CenterStart
    }
    val iconSize = appIconSizeFor(textSize, iconSizeScale)

    Box(modifier.fillMaxWidth(), contentAlignment = alignment) {
        Row(
            modifier = (if (compactTouchArea) Modifier else Modifier.fillMaxWidth())
                .semantics { stateDescription = stateDescriptionText }
                .combinedClickable(
                    role = Role.Button,
                    onClick = onClick,
                    onLongClick = onLongClick
                )
                .padding(horizontal = Dimens.APP_HORIZONTAL_SPACING, vertical = verticalPadding),
            horizontalArrangement = if (compactTouchArea) Arrangement.Start else appsArrangement,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f, fill = !compactTouchArea),
                horizontalArrangement = appsArrangement,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showIcon && iconAlignment == AppIconAlignment.Left) {
                    icon(iconSize)
                    Spacer(Modifier.width(Dimens.APP_ICON_LABEL_SPACING))
                }
                Text(
                    text = label,
                    modifier = Modifier.weight(1f, fill = false),
                    color = textColor,
                    fontSize = textSize,
                    lineHeight = textSize * 1.2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = LocalTextStyle.current.copy(shadow = textShadow)
                )
                if (showIcon && iconAlignment == AppIconAlignment.Right) {
                    Spacer(Modifier.width(Dimens.APP_ICON_LABEL_SPACING))
                    icon(iconSize)
                }
                if (!showIcon && showNotificationDot) {
                    Spacer(Modifier.width(11.dp))
                    Box(Modifier
                        .size(10.dp)
                        .background(textColor, CircleShape))
                }
            }
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
internal fun FolderChevron(
    // Read only while drawing, so the row does not recompose on every frame of the turn.
    rotation: () -> Float,
    textColor: Color,
    textShadow: Shadow?
) {
    ShadowedIcon(
        iconRes = R.drawable.ic_keyboard_arrow_down,
        size = 24.dp,
        tint = textColor,
        shadow = textShadow,
        modifier = Modifier.graphicsLayer { rotationZ = rotation() }
    )
}
