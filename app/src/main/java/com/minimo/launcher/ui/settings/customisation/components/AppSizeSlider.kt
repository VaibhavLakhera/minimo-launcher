package com.minimo.launcher.ui.settings.customisation.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.minimo.launcher.utils.Constants

@Composable
fun AppSizeSlider(
    @StringRes sizeTitleRes: Int,
    textSize: Int,
    onTextSizeChanged: (Int) -> Unit,
    @StringRes spacingTitleRes: Int,
    verticalPadding: Int,
    onVerticalPaddingChanged: (Int) -> Unit,
    showAppIcon: Boolean,
    @StringRes iconSizeTitleRes: Int,
    iconSizePercent: Int,
    onIconSizePercentChanged: (Int) -> Unit
) {
    SettingsSlider(
        title = stringResource(sizeTitleRes),
        value = textSize,
        onValueChange = onTextSizeChanged,
        valueRange = Constants.HOME_TEXT_SIZE_RANGE,
        steps = 16
    )

    Spacer(modifier = Modifier.height(12.dp))

    SettingsSlider(
        title = stringResource(spacingTitleRes),
        value = verticalPadding,
        onValueChange = onVerticalPaddingChanged,
        valueRange = Constants.HOME_VERTICAL_PADDING_RANGE,
        steps = 7
    )

    if (showAppIcon) {
        Spacer(modifier = Modifier.height(12.dp))

        SettingsSlider(
            title = stringResource(iconSizeTitleRes),
            value = iconSizePercent,
            onValueChange = onIconSizePercentChanged,
            valueRange = Constants.APP_ICON_SIZE_PERCENT_RANGE,
            steps = 5,
            valueLabel = "$iconSizePercent%"
        )
    }
}
