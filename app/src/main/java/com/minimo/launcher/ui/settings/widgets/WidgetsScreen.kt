package com.minimo.launcher.ui.settings.widgets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.minimo.launcher.R
import com.minimo.launcher.ui.components.AppButton
import com.minimo.launcher.ui.components.AppOutlinedButton
import com.minimo.launcher.ui.components.EmptyScreenView
import com.minimo.launcher.ui.theme.Dimens
import com.minimo.launcher.widgets.HomeWidget

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetsScreen(
    viewModel: WidgetsViewModel,
    onBackClick: () -> Unit,
    onAddClick: () -> Unit,
    onArrangeClick: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var widgetIdToRemove by rememberSaveable { mutableStateOf<Int?>(null) }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(stringResource(R.string.widgets)) },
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
        if (!state.loaded) return@Scaffold

        if (state.widgets.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                EmptyScreenView(
                    title = stringResource(R.string.no_widgets),
                    subTitle = stringResource(R.string.no_widgets_description),
                    button = {
                        AppButton(
                            onClick = onAddClick,
                            text = stringResource(R.string.add_widget)
                        )
                    }
                )
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                items(items = state.widgets, key = { it.id }) { widget ->
                    AddedWidgetItem(
                        modifier = Modifier.animateItem(),
                        viewModel = viewModel,
                        widget = widget,
                        onRemoveClick = { widgetIdToRemove = widget.id }
                    )
                }
            }
            Column(
                modifier = Modifier.padding(
                    horizontal = Dimens.APP_HORIZONTAL_SPACING,
                    vertical = 16.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AppOutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onArrangeClick,
                    text = stringResource(R.string.arrange_widgets_on_home)
                )
                AppButton(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onAddClick,
                    text = stringResource(R.string.add_widget)
                )
            }
        }
    }

    state.widgets.firstOrNull { it.id == widgetIdToRemove }?.let { widget ->
        RemoveWidgetDialog(
            widget = widget,
            onConfirm = {
                widgetIdToRemove = null
                viewModel.onRemove(widget.id)
            },
            onDismiss = { widgetIdToRemove = null }
        )
    }
}

@Composable
private fun AddedWidgetItem(
    modifier: Modifier,
    viewModel: WidgetsViewModel,
    widget: HomeWidget,
    onRemoveClick: () -> Unit
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = Dimens.APP_HORIZONTAL_SPACING, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        WidgetPreview(viewModel = viewModel, info = widget.info, size = 56.dp)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 16.dp)
        ) {
            Text(
                text = widget.label,
                fontSize = 18.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (widget.isWorkProfile) WorkProfileBadge()
                Text(
                    text = if (widget.info == null) {
                        stringResource(R.string.widget_unavailable)
                    } else {
                        stringResource(
                            R.string.widget_app_and_size,
                            widget.appName,
                            stringResource(
                                R.string.widget_size, widget.cells.columnSpan, widget.cells.rowSpan
                            )
                        )
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (widget.canReconfigure) {
            IconButton(onClick = { viewModel.onReconfigure(widget.id) }) {
                Icon(
                    painter = painterResource(R.drawable.ic_settings),
                    contentDescription = stringResource(R.string.configure_widget, widget.label)
                )
            }
        }
        IconButton(onClick = onRemoveClick) {
            Icon(
                painter = painterResource(R.drawable.ic_delete),
                contentDescription = stringResource(R.string.remove_widget_named, widget.label)
            )
        }
    }
}

@Composable
fun WorkProfileBadge() {
    Icon(
        painter = painterResource(R.drawable.ic_work_profile),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .padding(end = 6.dp)
            .size(14.dp)
    )
}

@Composable
fun RemoveWidgetDialog(
    widget: HomeWidget,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(stringResource(R.string.remove_widget_confirmation, widget.label)) },
        confirmButton = {
            Button(onClick = onConfirm) { Text(stringResource(R.string.remove)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}
