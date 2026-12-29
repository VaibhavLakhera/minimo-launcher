package com.minimo.launcher.ui.favourite_apps.reorder_apps

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.minimo.launcher.R
import kotlinx.coroutines.flow.first

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReorderAppsScreen(
    viewModel: ReorderAppsViewModel,
    onBackClick: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current

    // The order on screen. It is changed here first, so a dragged app moves in the same frame.
    var apps by remember { mutableStateOf(state.apps) }

    fun move(from: Int, to: Int) {
        apps = apps.toMutableList().apply { add(to, removeAt(from)) }
    }

    fun save() = viewModel.onAppsReordered(apps.map { it.id })

    val reorderState = rememberDragReorderState(
        onMove = { from, to ->
            haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            move(from, to)
        },
        onDrop = ::save
    )

    // A change from elsewhere, like an app being uninstalled, waits until the drag is over.
    LaunchedEffect(state.apps) {
        snapshotFlow { reorderState.isDragging }.first { !it }
        apps = state.apps
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        stringResource(R.string.reorder_favourites)
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = null
                        )
                    }
                },
            )
        },
        containerColor = MaterialTheme.colorScheme.surface
    ) { paddingValues ->
        LazyColumn(
            state = reorderState.listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            itemsIndexed(items = apps, key = { _, app -> app.id }) { index, app ->
                val lifted = reorderState.liftedKey == app.id
                if (lifted) KeepComposed()

                Column(
                    // The lifted app follows the finger instead, over the others.
                    modifier = if (lifted) Modifier.zIndex(1f) else Modifier.animateItem()
                ) {
                    ReorderAppItem(
                        modifier = Modifier
                            // Also over its own divider, which would otherwise be drawn after it.
                            .zIndex(if (lifted) 1f else 0f)
                            .graphicsLayer {
                                translationY = if (lifted) reorderState.liftedOffset else 0f
                            },
                        handleModifier = Modifier.dragReorderHandle(reorderState, app.id),
                        appInfo = app,
                        dragged = lifted && reorderState.isDragging,
                        onMoveUp = if (index > 0) {
                            { move(index, index - 1); save() }
                        } else {
                            null
                        },
                        onMoveDown = if (index < apps.lastIndex) {
                            { move(index, index + 1); save() }
                        } else {
                            null
                        }
                    )
                    if (index < apps.lastIndex) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    }
                }
            }
        }
    }
}

/** Keeps a list item, and so the drag on it, alive if the list scrolls its place out of view. */
@Composable
private fun KeepComposed() {
    val container = LocalPinnableContainer.current
    DisposableEffect(container) {
        val handle = container?.pin()
        onDispose { handle?.release() }
    }
}
