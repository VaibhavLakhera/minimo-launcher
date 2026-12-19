package com.minimo.launcher.ui.main

import android.animation.ValueAnimator
import android.os.PowerManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun AuroraBackground(animate: Boolean) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val context = LocalContext.current
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(animate, lifecycle) {
        if (!animate) return@LaunchedEffect
        val power = context.getSystemService(PowerManager::class.java)
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                if (power?.isPowerSaveMode == true || !ValueAnimator.areAnimatorsEnabled()) {
                    delay(2000)
                } else {
                    // Only invalidate the drawing layer, at most 15 times per second.
                    repeat(15) {
                        delay(67)
                        phase = (phase + 0.009f) % 6.2831855f
                    }
                }
            }
        }
    }

    Box(Modifier.fillMaxSize().drawWithCache {
        val w = size.width
        val h = size.height
        val radius = maxOf(w, h) * .72f
        fun glow(tint: Color) = Brush.radialGradient(
            listOf(tint, tint.copy(alpha = 0f)), center = Offset.Zero, radius = radius
        )
        val sea = glow(Color(0xFF177969))
        val violet = glow(Color(0xFF534687))
        val blue = glow(Color(0xC2276397))
        onDrawBehind {
            val t = phase
            drawRect(Color(0xFF060D1B))
            fun light(brush: Brush, x: Float, y: Float) {
                translate(x * w, y * h) { drawCircle(brush, radius, Offset.Zero) }
            }
            light(sea, .24f + .5f * sin(t), .02f + .18f * cos(t))
            light(violet, .65f + .44f * cos(t), 1f - .17f * sin(t))
            light(blue, .97f - .33f * sin(t), .35f + .22f * cos(t))
        }
    })
}
