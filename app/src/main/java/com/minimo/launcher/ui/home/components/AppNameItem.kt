package com.minimo.launcher.ui.home.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.minimo.launcher.ui.components.ShadowedIcon
import com.minimo.launcher.ui.theme.Dimens
import com.minimo.launcher.utils.AppIconAlignment
import com.minimo.launcher.utils.Constants
import com.minimo.launcher.utils.LoadedAppIcon

@Composable
fun AppNameItem(
    modifier: Modifier,
    appName: String,
    isFavourite: Boolean,
    isHidden: Boolean,
    isShortcut: Boolean,
    // The work or private space badge to show, or null for none.
    @DrawableRes badgeRes: Int?,
    canAddToFavourites: Boolean = true,
    appsArrangement: Arrangement.Horizontal,
    textSize: TextUnit,
    showNotificationDot: Boolean,
    compactTouchArea: Boolean = false,
    showAppIcon: Boolean = false,
    // False shows only the icon, so it needs showAppIcon.
    showLabel: Boolean = true,
    appIcon: LoadedAppIcon? = null,
    appIconSizeScale: Float = Constants.DEFAULT_APP_ICON_SIZE_PERCENT / 100f,
    appIconAlignment: AppIconAlignment = AppIconAlignment.Left,
    onClick: () -> Unit,
    onToggleFavouriteClick: () -> Unit,
    onRenameClick: () -> Unit,
    // Null leaves it out of the menu.
    onChangeIconClick: (() -> Unit)? = null,
    onToggleHideClick: () -> Unit,
    onAppInfoClick: () -> Unit,
    onLaunchDelayClick: () -> Unit,
    onLongClick: () -> Unit = { },
    // Checked only when the menu opens, so list rows never query the package manager.
    canUninstall: () -> Boolean = { true },
    onUninstallClick: () -> Unit,
    onDeleteShortcutClick: () -> Unit,
    verticalPadding: Dp = 16.dp,
    clickEnabled: Boolean = true,
    bottomSheetStatusBarVisible: Boolean = true,
    bottomSheetNavigationBarVisible: Boolean = true,
    useDarkBottomSheetStatusBarIcons: Boolean? = null,
    useDarkBottomSheetNavigationBarIcons: Boolean? = null,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    shadow: Shadow? = null,
    folderId: String? = null,
    onFolderClick: (() -> Unit)? = null,
    onRemoveFromFolderClick: (() -> Unit)? = null
) {
    var appBottomSheetVisible by remember { mutableStateOf(false) }
    val lineHeight = textSize * 1.2
    val hasBadge = badgeRes != null

    val paddingValues = remember(
        hasBadge,
        showNotificationDot,
        showAppIcon,
        verticalPadding
    ) {
        if (!showAppIcon && (hasBadge || showNotificationDot)) {
            PaddingValues(
                start = if (hasBadge) 0.dp else Dimens.APP_HORIZONTAL_SPACING,
                end = if (showNotificationDot) 0.dp else Dimens.APP_HORIZONTAL_SPACING,
                top = verticalPadding,
                bottom = verticalPadding
            )
        } else {
            PaddingValues(horizontal = Dimens.APP_HORIZONTAL_SPACING, vertical = verticalPadding)
        }
    }

    val contentAlignment = when (appsArrangement) {
        Arrangement.Center -> Alignment.Center
        Arrangement.End -> Alignment.CenterEnd
        else -> Alignment.CenterStart
    }

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = contentAlignment
    ) {
        Row(
            modifier = (if (compactTouchArea) Modifier else Modifier.fillMaxWidth())
                // TalkBack still reads the name when it is not shown.
                .then(
                    if (showLabel) Modifier
                    else Modifier.semantics { contentDescription = appName }
                )
                .combinedClickable(
                    enabled = clickEnabled,
                    onClick = onClick,
                    onLongClick = {
                        onLongClick()
                        appBottomSheetVisible = true
                    }
                )
                .padding(paddingValues),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (compactTouchArea) Arrangement.Start else appsArrangement
        ) {
            if (showAppIcon && (appIconAlignment == AppIconAlignment.Left || !showLabel)) {
                AppIcon(
                    image = appIcon,
                    size = appIconSizeFor(textSize, appIconSizeScale),
                    badgeRes = badgeRes,
                    showNotificationDot = showNotificationDot
                )
                if (showLabel) Spacer(modifier = Modifier.width(Dimens.APP_ICON_LABEL_SPACING))
            } else if (!showAppIcon && badgeRes != null) {
                ShadowedIcon(
                    iconRes = badgeRes,
                    size = 16.dp,
                    tint = textColor,
                    shadow = shadow,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }

            if (showLabel) {
                Text(
                    text = appName,
                    modifier = if (showAppIcon && appIconAlignment == AppIconAlignment.Right) {
                        Modifier.weight(1f, fill = false)
                    } else {
                        Modifier
                    },
                    color = textColor,
                    fontSize = textSize,
                    lineHeight = lineHeight,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = LocalTextStyle.current.copy(shadow = shadow)
                )
            }

            if (showAppIcon && showLabel && appIconAlignment == AppIconAlignment.Right) {
                Spacer(modifier = Modifier.width(Dimens.APP_ICON_LABEL_SPACING))
                AppIcon(
                    image = appIcon,
                    size = appIconSizeFor(textSize, appIconSizeScale),
                    badgeRes = badgeRes,
                    showNotificationDot = showNotificationDot
                )
            }

            if (!showAppIcon && showNotificationDot) {
                Box(modifier = Modifier.padding(horizontal = 11.dp)) {
                    if (shadow != null) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .offset(
                                    x = with(LocalDensity.current) { shadow.offset.x.toDp() },
                                    y = with(LocalDensity.current) { shadow.offset.y.toDp() }
                                )
                                .blur(with(LocalDensity.current) { shadow.blurRadius.toDp() })
                                .background(
                                    color = shadow.color,
                                    shape = CircleShape
                                )
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(
                                color = textColor,
                                shape = CircleShape
                            )
                    )
                }
            }
        }
    }

    if (appBottomSheetVisible) {
        AppListBottomSheetDialog(
            appName = appName,
            folderId = folderId,
            onFolderClick = onFolderClick?.let { action ->
                {
                    appBottomSheetVisible = false; action()
                }
            },
            onRemoveFromFolderClick = onRemoveFromFolderClick?.let { action ->
                {
                    appBottomSheetVisible = false; action()
                }
            },
            isFavourite = isFavourite,
            isHidden = isHidden,
            isShortcut = isShortcut,
            canUninstall = remember { canUninstall() },
            canAddToFavourites = canAddToFavourites,
            statusBarVisible = bottomSheetStatusBarVisible,
            navigationBarVisible = bottomSheetNavigationBarVisible,
            useDarkStatusBarIcons = useDarkBottomSheetStatusBarIcons,
            useDarkNavigationBarIcons = useDarkBottomSheetNavigationBarIcons,
            onDismiss = { appBottomSheetVisible = false },
            onToggleFavouriteClick = {
                appBottomSheetVisible = false
                onToggleFavouriteClick()
            },
            onRenameClick = {
                appBottomSheetVisible = false
                onRenameClick()
            },
            onChangeIconClick = onChangeIconClick?.let { action ->
                {
                    appBottomSheetVisible = false; action()
                }
            },
            onToggleHideClick = {
                appBottomSheetVisible = false
                onToggleHideClick()
            },
            onAppInfoClick = {
                appBottomSheetVisible = false
                onAppInfoClick()
            },
            onUninstallClick = {
                appBottomSheetVisible = false
                onUninstallClick()
            },
            onDeleteShortcutClick = {
                appBottomSheetVisible = false
                onDeleteShortcutClick()
            },
            onLaunchDelayClick = {
                appBottomSheetVisible = false
                onLaunchDelayClick()
            }
        )
    }
}
