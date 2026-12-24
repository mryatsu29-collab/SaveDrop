package com.angel.savedrop.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.foundation.Canvas
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Static ambient backdrop used behind translucent surfaces.
 *
 * The colored light fields are rendered once as a single layer. On Android 12+ that layer is
 * blurred by RenderEffect; older versions keep the same composition with softer low-opacity
 * gradients, so the interface remains readable and inexpensive.
 */
@Composable
internal fun FrostedBackdrop(
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val blurRadius = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 78.dp else 0.dp

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .blur(blurRadius),
        ) {
            drawAmbientLights(
                primary = colors.primary.copy(alpha = if (dark) 0.22f else 0.18f),
                secondary = colors.secondary.copy(alpha = if (dark) 0.17f else 0.14f),
                tertiary = colors.tertiary.copy(alpha = if (dark) 0.15f else 0.11f),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            colors.background.copy(alpha = if (dark) 0.42f else 0.28f),
                            colors.background.copy(alpha = if (dark) 0.62f else 0.50f),
                            colors.background.copy(alpha = if (dark) 0.90f else 0.82f),
                        ),
                    ),
                ),
        )
    }
}

private fun DrawScope.drawAmbientLights(
    primary: Color,
    secondary: Color,
    tertiary: Color,
) {
    val shortSide = size.minDimension
    drawCircle(
        color = primary,
        radius = shortSide * 0.48f,
        center = Offset(size.width * 0.06f, size.height * 0.12f),
    )
    drawCircle(
        color = secondary,
        radius = shortSide * 0.39f,
        center = Offset(size.width * 0.94f, size.height * 0.42f),
    )
    drawCircle(
        color = tertiary,
        radius = shortSide * 0.34f,
        center = Offset(size.width * 0.26f, size.height * 0.88f),
    )
}

/**
 * Lightweight frosted-glass surface. It does not blur its own content; instead it reveals the
 * already blurred ambient backdrop through a translucent, tinted layer. This keeps scrolling and
 * video playback smooth while preserving a convincing glass effect.
 */
@Composable
internal fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    contentPadding: PaddingValues = PaddingValues(20.dp),
    tint: Color? = null,
    emphasized: Boolean = false,
    elevation: Dp = 8.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val base = tint ?: colors.surface

    val baseAlpha = when {
        emphasized && dark -> 0.78f
        emphasized -> 0.74f
        dark -> 0.64f
        else -> 0.68f
    }

    val glassBrush = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = if (dark) 0.10f else 0.58f),
            base.copy(alpha = baseAlpha),
            colors.primary.copy(alpha = if (dark) 0.075f else 0.045f),
        ),
    )

    val borderBrush = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = if (dark) 0.30f else 0.92f),
            colors.outline.copy(alpha = if (dark) 0.34f else 0.26f),
            colors.primary.copy(alpha = if (dark) 0.22f else 0.14f),
        ),
    )

    Box(
        modifier = modifier
            .shadow(
                elevation = elevation,
                shape = shape,
                clip = false,
            )
            .clip(shape),
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(glassBrush)
                .border(
                    width = 1.dp,
                    brush = borderBrush,
                    shape = shape,
                ),
        )
        Box(
            modifier = Modifier.padding(contentPadding),
            content = content,
        )
    }
}
