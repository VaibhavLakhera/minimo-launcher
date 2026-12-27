package com.minimo.launcher.ui.settings.widgets

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.minimo.launcher.R
import com.minimo.launcher.ui.components.EmptyScreenView
import com.minimo.launcher.ui.home.components.SearchItem
import com.minimo.launcher.ui.theme.Dimens
import com.minimo.launcher.widgets.WidgetProvider

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetPickerScreen(
    viewModel: WidgetPickerViewModel,
    widgetsViewModel: WidgetsViewModel,
    onBackClick: () -> Unit,
    onAdded: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val widgetsState by widgetsViewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(widgetsState.addCompleted) {
        if (widgetsState.addCompleted) onAdded()
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(stringResource(R.string.add_widget)) },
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
        val picker = state
        if (picker == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .imePadding()
        ) {
            SearchItem(
                modifier = Modifier.fillMaxWidth(),
                searchState = viewModel.searchState,
                searchBarBorderPercent = picker.searchPreferences.searchBarBorderPercent,
                searchBarBackground = picker.searchPreferences.searchBarBackground,
                placeholderText = stringResource(R.string.search_widgets)
            )
            if (picker.apps.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyScreenView(title = stringResource(R.string.no_widgets_found))
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 16.dp)
                ) {
                    picker.apps.forEach { app ->
                        item(key = app.key, contentType = "app") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = Dimens.APP_HORIZONTAL_SPACING,
                                        end = Dimens.APP_HORIZONTAL_SPACING,
                                        top = 16.dp,
                                        bottom = 4.dp
                                    )
                                    .semantics(mergeDescendants = true) { heading() },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (app.isWorkProfile) WorkProfileBadge()
                                Text(
                                    text = app.name,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        items(
                            items = app.providers,
                            key = { it.key },
                            contentType = { "widget" }
                        ) { provider ->
                            WidgetProviderItem(
                                viewModel = widgetsViewModel,
                                provider = provider,
                                onClick = { widgetsViewModel.onAdd(provider.info) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WidgetProviderItem(
    viewModel: WidgetsViewModel,
    provider: WidgetProvider,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = Dimens.APP_HORIZONTAL_SPACING, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        WidgetPreview(viewModel = viewModel, info = provider.info, size = 96.dp)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 16.dp)
        ) {
            Text(
                text = provider.label,
                fontSize = 18.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(
                    R.string.widget_size, provider.columnSpan, provider.rowSpan
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            provider.description?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
