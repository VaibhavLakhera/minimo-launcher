package com.minimo.launcher.ui.favourite_apps.reorder_apps

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minimo.launcher.R
import com.minimo.launcher.ui.entities.AppInfo
import com.minimo.launcher.ui.home.components.AppNameItem
import com.minimo.launcher.ui.home.components.badgeRes
import com.minimo.launcher.utils.Constants

/**
 * [onMoveUp] and [onMoveDown] move the app without dragging, for TalkBack and Switch Access; null
 * where it cannot go further.
 */
@Composable
fun ReorderAppItem(
    modifier: Modifier,
    handleModifier: Modifier,
    appInfo: AppInfo,
    dragged: Boolean,
    onMoveUp: (() -> Unit)?,
    onMoveDown: (() -> Unit)?
) {
    val color by animateColorAsState(
        if (dragged) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surface
        }
    )
    val elevation by animateDpAsState(if (dragged) 6.dp else 0.dp)
    val moveUpLabel = stringResource(R.string.move_up)
    val moveDownLabel = stringResource(R.string.move_down)

    Surface(
        modifier = modifier.clearAndSetSemantics {
            text = AnnotatedString(appInfo.name)
            customActions = listOfNotNull(
                onMoveUp?.let { CustomAccessibilityAction(moveUpLabel) { it(); true } },
                onMoveDown?.let { CustomAccessibilityAction(moveDownLabel) { it(); true } }
            )
        },
        color = color,
        shadowElevation = elevation
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppNameItem(
                modifier = Modifier.weight(1f),
                appName = appInfo.name,
                isFavourite = appInfo.isFavourite,
                isHidden = appInfo.isHidden,
                isShortcut = appInfo.isShortcut,
                badgeRes = appInfo.profileType.badgeRes,
                onClick = { },
                onToggleFavouriteClick = { },
                onRenameClick = { },
                onToggleHideClick = { },
                onAppInfoClick = { },
                onLaunchDelayClick = { },
                appsArrangement = Arrangement.Start,
                textSize = Constants.DEFAULT_HOME_TEXT_SIZE.sp,
                onUninstallClick = { },
                onDeleteShortcutClick = { },
                showNotificationDot = false,
                clickEnabled = false
            )

            Box(
                // With the icon centred in its touch area, it lines up with the names' margin.
                modifier = Modifier
                    .padding(end = 20.dp)
                    .then(handleModifier)
                    .size(48.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_drag_handle),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
