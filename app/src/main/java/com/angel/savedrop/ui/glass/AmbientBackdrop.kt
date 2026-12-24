package com.angel.savedrop.ui.glass

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.angel.savedrop.performance.VisualCapabilities
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun AppleInspiredBackdrop(capabilities: VisualCapabilities) {
    val phase = ambientPhase(capabilities.ambientMotionEnabled)
    val background = MaterialTheme.colorScheme.background
    val isDark = background.luminance() < 0.25f
    val colorSpec = tween<Color>(
        durationMillis = if (capabilities.motionEnabled) 620 else 0,
        easing = FastOutSlowInEasing,
    )
    val baseTop by animateColorAsState(
        if (isDark) Color(0xFF081827) else Color(0xFFF8FBFF),
        colorSpec,
        label = "backdropTop",
    )
    val baseMiddle by animateColorAsState(
        if (isDark) Color(0xFF10283D) else Color(0xFFF0F6FC),
        colorSpec,
        label = "backdropMiddle",
    )
    val baseBottom by animateColorAsState(
        if (isDark) Color(0xFF090F18) else Color(0xFFF7F7FB),
        colorSpec,
        label = "backdropBottom",
    )
    val blueGlow by animateColorAsState(
        if (isDark) Color(0xFF2697FF).copy(alpha = 0.48f) else Color(0xFF8DCDFF).copy(alpha = 0.55f),
        colorSpec,
        label = "blueGlow",
    )
    val cyanGlow by animateColorAsState(
        if (isDark) Color(0xFF52E8EE).copy(alpha = 0.27f) else Color(0xFFB7F4F1).copy(alpha = 0.64f),
        colorSpec,
        label = "cyanGlow",
    )
    val violetGlow by animateColorAsState(
        if (isDark) Color(0xFF817AFF).copy(alpha = 0.22f) else Color(0xFFD9D2FF).copy(alpha = 0.52f),
        colorSpec,
        label = "violetGlow",
    )

    Canvas(Modifier.fillMaxSize()) {
        drawRect(brush = Brush.verticalGradient(listOf(baseTop, baseMiddle, baseBottom)))

        val angle = phase * 6.28318f
        val radius = size.minDimension
        val blueCenter = Offset(
            x = size.width * (0.12f + sin(angle) * 0.055f),
            y = size.height * (0.08f + cos(angle * 0.72f) * 0.025f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(blueGlow, Color.Transparent),
                center = blueCenter,
                radius = radius * 0.73f,
            ),
            center = blueCenter,
            radius = radius * 0.73f,
        )

        val cyanCenter = Offset(
            x = size.width * (0.92f + cos(angle * 0.83f) * 0.045f),
            y = size.height * (0.27f + sin(angle * 0.61f) * 0.04f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(cyanGlow, Color.Transparent),
                center = cyanCenter,
                radius = radius * 0.62f,
            ),
            center = cyanCenter,
            radius = radius * 0.62f,
        )

        val violetCenter = Offset(
            x = size.width * (0.24f + cos(angle * 0.46f) * 0.055f),
            y = size.height * 0.78f,
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(violetGlow, Color.Transparent),
                center = violetCenter,
                radius = radius * 0.72f,
            ),
            center = violetCenter,
            radius = radius * 0.72f,
        )
    }
}

@Composable
private fun ambientPhase(enabled: Boolean): Float {
    if (!enabled) return 0.34f
    val transition = rememberInfiniteTransition(label = "ambientBackdrop")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(24_000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "ambientPhase",
    )
    return phase
}
