package com.minimo.launcher.ui.settings.widgets

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.minimo.launcher.R
import com.minimo.launcher.ui.components.EmptyScreenView
import com.minimo.launcher.ui.home.components.SearchItem
import com.minimo.launcher.ui.theme.Dimens
import com.minimo.launcher.widgets.WidgetApp
import com.minimo.launcher.widgets.WidgetProvider
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch

private const val EXPAND_MILLIS = 300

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

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // One app at a time, so the list stays short.
    var expandedAppKey by rememberSaveable { mutableStateOf<String?>(null) }

    // A search that leaves a single app shows its widgets right away.
    val onlyMatch = state?.takeIf { it.searching }?.apps?.singleOrNull()?.key
    LaunchedEffect(onlyMatch) {
        if (onlyMatch != null) expandedAppKey = onlyMatch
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
        // Listed so quickly that a loader would only flicker.
        val picker = state ?: return@Scaffold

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
                    state = listState,
                    contentPadding = PaddingValues(vertical = 20.dp)
                ) {
                    items(
                        items = picker.apps,
                        key = { it.key }
                    ) { app ->
                        val expanded = app.key == expandedAppKey
                        // One item, so that opening and closing it always animates its height.
                        Column {
                            WidgetAppItem(
                                app = app,
                                expanded = expanded,
                                onClick = {
                                    expandedAppKey = app.key.takeIf { !expanded }
                                    if (!expanded) {
                                        scope.launch { listState.followExpanding(app.key) }
                                    }
                                }
                            )
                            AnimatedVisibility(
                                visible = expanded,
                                enter = expandVertically(tween(EXPAND_MILLIS), Alignment.Top) +
                                        fadeIn(tween(EXPAND_MILLIS)),
                                exit = shrinkVertically(tween(EXPAND_MILLIS), Alignment.Top) +
                                        fadeOut(tween(EXPAND_MILLIS))
                            ) {
                                Column {
                                    app.providers.forEach { provider ->
                                        key(provider.key) {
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
            }
        }
    }
}

/**
 * Scrolls along while the app with this [key] opens, so that its widgets are in view even when it
 * is at the bottom of the list. Its name stays in view, and a touch stops the scrolling.
 */
private suspend fun LazyListState.followExpanding(key: String) = scroll {
    // Animations can be slowed down or turned off in Android's settings.
    val speed = currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f
    // A little longer than the animation, for its last frames.
    val duration = EXPAND_MILLIS * speed + 100
    val start = withFrameMillis { it }
    do {
        val frame = withFrameMillis { it }
        val item = layoutInfo.visibleItemsInfo.firstOrNull { it.key == key } ?: break
        val hidden = item.offset + item.size - layoutInfo.viewportEndOffset
        val scroll = minOf(hidden, item.offset)
        if (scroll > 0) scrollBy(scroll.toFloat())
    } while (frame - start < duration)
}

/** An app's name, which shows or hides its widgets. */
@Composable
private fun WidgetAppItem(
    app: WidgetApp,
    expanded: Boolean,
    onClick: () -> Unit
) {
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(EXPAND_MILLIS),
        label = "arrow"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            // TalkBack says "expanded" or "collapsed" for these.
            .semantics {
                if (expanded) {
                    collapse { onClick(); true }
                } else {
                    expand { onClick(); true }
                }
            }
            // As tall as the rows with a switch on the other app lists.
            .padding(horizontal = Dimens.APP_HORIZONTAL_SPACING, vertical = 4.dp)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (app.isWorkProfile) WorkProfileBadge()
        Text(
            modifier = Modifier
                .weight(1f)
                .padding(end = 16.dp),
            text = app.name,
            fontSize = 20.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Icon(
            modifier = Modifier.graphicsLayer { rotationZ = arrowRotation },
            painter = painterResource(R.drawable.ic_keyboard_arrow_down),
            contentDescription = null
        )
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
