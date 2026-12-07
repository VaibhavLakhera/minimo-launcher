package com.minimo.launcher.ui.settings.customisation.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minimo.launcher.ui.theme.Dimens

/** A full-width settings row that opens something: another screen, a link or a system page. */
@Composable
fun SettingsItem(name: String, onClick: () -> Unit, fontSize: TextUnit = 20.sp) {
    Text(
        text = name,
        color = MaterialTheme.colorScheme.onSurface,
        fontSize = fontSize,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = Dimens.APP_HORIZONTAL_SPACING, vertical = 16.dp)
    )
}
