package com.angel.savedrop.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke

/**
 * Shared specular finish drawn above the captured backdrop and below surface content.
 * It keeps Liquid readable over black video bars and in separate platform windows where Android
 * provides the real background blur but does not expose the other app's pixels to an AGSL shader.
 */
@Composable
internal fun Modifier.liquidGlassFinish(shape: Shape): Modifier = composed {
    val settings = LocalVisualSettings.current ?: VisualSettings()
    val reduction = if (settings.reduceEffects) 0.58f else 1f
    val budget = glassBudget(LocalGlassQuality.current)
    val edgeAlpha = (0.06f + 0.14f * budget.light) * settings.reflections * settings.illumination * reduction

    drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val outlinePath = when (outline) {
            is Outline.Rectangle -> Path().apply { addRect(outline.rect) }
            is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
            is Outline.Generic -> outline.path
        }
        // Neutral, diagonal edge lighting; no colored full-surface gradient.
        val illuminatedRim = Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = edgeAlpha),
                Color.White.copy(alpha = edgeAlpha * 0.12f),
                Color.White.copy(alpha = edgeAlpha * 0.55f),
            ),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
        )
        onDrawBehind {
            drawPath(
                path = outlinePath,
                brush = illuminatedRim,
                style = Stroke(width = 0.8f * density),
            )
        }
    }
}
