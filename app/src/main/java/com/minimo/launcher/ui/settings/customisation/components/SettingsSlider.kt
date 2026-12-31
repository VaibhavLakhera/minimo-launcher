package com.minimo.launcher.ui.settings.customisation.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minimo.launcher.ui.theme.Dimens
import kotlin.math.roundToInt

/** A title with the current value next to it, above a slider for whole numbers. */
@Composable
fun SettingsSlider(
    title: String,
    value: Int,
    onValueChange: (Int) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    valueLabel: String = value.toString()
) {
    Row(
        modifier = Modifier.padding(horizontal = Dimens.APP_HORIZONTAL_SPACING),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f, fill = false),
            fontSize = 20.sp
        )

        Spacer(modifier = Modifier.width(8.dp))

        Text(text = valueLabel, fontSize = 20.sp)
    }

    Spacer(modifier = Modifier.height(8.dp))

    Slider(
        modifier = Modifier.padding(horizontal = Dimens.APP_HORIZONTAL_SPACING),
        value = value.toFloat(),
        onValueChange = { onValueChange(it.roundToInt()) },
        valueRange = valueRange,
        steps = steps
    )
}
