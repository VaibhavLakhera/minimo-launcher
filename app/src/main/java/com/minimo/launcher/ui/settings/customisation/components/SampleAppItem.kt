package com.minimo.launcher.ui.settings.customisation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minimo.launcher.R
import com.minimo.launcher.ui.home.toArrangement
import com.minimo.launcher.ui.theme.Dimens
import com.minimo.launcher.utils.AppIconAlignment
import com.minimo.launcher.utils.HomeAppsAlignmentHorizontal

/** Shows how an app looks on Home or in the drawer with the current settings. */
@Composable
fun SampleAppItem(
    textSize: Int,
    verticalPadding: Int,
    alignment: HomeAppsAlignmentHorizontal,
    showAppIcon: Boolean,
    showLabel: Boolean = true,
    iconSizePercent: Int,
    appIconAlignment: AppIconAlignment
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))
            .padding(
                horizontal = Dimens.APP_HORIZONTAL_SPACING,
                vertical = verticalPadding.dp
            ),
        horizontalArrangement = alignment.toArrangement(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val iconSize = with(LocalDensity.current) {
            (textSize.sp * (iconSizePercent / 100f)).toDp()
        }

        if (showAppIcon && (appIconAlignment == AppIconAlignment.Left || !showLabel)) {
            SampleAppIcon(size = iconSize)
            if (showLabel) Spacer(modifier = Modifier.width(Dimens.APP_ICON_LABEL_SPACING))
        }

        if (showLabel) {
            Text(
                text = stringResource(R.string.sample_app),
                modifier = if (showAppIcon && appIconAlignment == AppIconAlignment.Right) {
                    Modifier.weight(1f, fill = false)
                } else {
                    Modifier
                },
                fontSize = textSize.sp,
                lineHeight = textSize.sp
            )
        }

        if (showAppIcon && showLabel && appIconAlignment == AppIconAlignment.Right) {
            Spacer(modifier = Modifier.width(Dimens.APP_ICON_LABEL_SPACING))
            SampleAppIcon(size = iconSize)
        }
    }
}

@Composable
private fun SampleAppIcon(size: Dp) {
    Box(
        modifier = Modifier
            .size(size)
            .shadow(
                elevation = Dimens.APP_ICON_SHADOW_ELEVATION,
                shape = CircleShape,
                clip = false
            )
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer
        )
    }
}
