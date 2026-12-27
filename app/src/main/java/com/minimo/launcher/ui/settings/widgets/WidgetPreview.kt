package com.minimo.launcher.ui.settings.widgets

import android.appwidget.AppWidgetProviderInfo
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp

/** The widget's preview picture, loaded when it comes into view. */
@Composable
fun WidgetPreview(
    viewModel: WidgetsViewModel,
    info: AppWidgetProviderInfo?,
    size: Dp,
    modifier: Modifier = Modifier
) {
    val sizePx = with(LocalDensity.current) { size.roundToPx() }
    val preview by produceState<ImageBitmap?>(null, info?.provider, info?.profile, sizePx) {
        value = info?.let { viewModel.loadPreview(it, sizePx)?.asImageBitmap() }
    }
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        preview?.let {
            Image(
                bitmap = it,
                contentDescription = null,
                contentScale = ContentScale.Inside,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
