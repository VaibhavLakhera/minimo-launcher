package com.minimo.launcher.ui.home.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.minimo.launcher.R
import com.minimo.launcher.widgets.HomeWidget

/** The height the bar takes up, so that Home's list can be scrolled clear of it. */
val WIDGET_EDIT_BAR_SPACE = 88.dp

/** The actions of Home's widget edit mode, at the bottom of the screen. */
@Composable
fun WidgetEditBar(
    selected: HomeWidget?,
    onAddClick: () -> Unit,
    onConfigureClick: (HomeWidget) -> Unit,
    onRemoveClick: (HomeWidget) -> Unit,
    onDoneClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 4.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onAddClick) {
                Icon(
                    painter = painterResource(R.drawable.ic_add),
                    contentDescription = stringResource(R.string.add_widget)
                )
            }
            Text(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
                text = selected?.label ?: stringResource(R.string.widget_edit_hint),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (selected != null) {
                if (selected.canReconfigure) {
                    IconButton(onClick = { onConfigureClick(selected) }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_settings),
                            contentDescription = stringResource(
                                R.string.configure_widget, selected.label
                            )
                        )
                    }
                }
                IconButton(onClick = { onRemoveClick(selected) }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_delete),
                        contentDescription = stringResource(
                            R.string.remove_widget_named, selected.label
                        )
                    )
                }
                Spacer(Modifier.width(4.dp))
            }
            Button(onClick = onDoneClick) { Text(stringResource(R.string.done)) }
        }
    }
}
