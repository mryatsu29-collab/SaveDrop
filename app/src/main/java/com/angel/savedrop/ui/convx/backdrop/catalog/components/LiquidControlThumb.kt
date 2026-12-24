/*
 * Apple iOS 26 Liquid Glass slider thumb.
 * Transforms from a crisp elevated opaque white capsule pill at rest into an
 * expanded magnifying lens with live AGSL refraction and chromatic dispersion
 * while pressed or dragged.
 */
package com.angel.savedrop.ui.convx.backdrop.catalog.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.angel.savedrop.ui.convx.backdrop.Backdrop
import com.angel.savedrop.ui.convx.backdrop.catalog.utils.DampedDragAnimation
import com.angel.savedrop.ui.convx.backdrop.drawBackdrop
import com.angel.savedrop.ui.convx.backdrop.effects.blur
import com.angel.savedrop.ui.convx.backdrop.effects.lens
import com.angel.savedrop.ui.convx.backdrop.highlight.Highlight
import com.angel.savedrop.ui.convx.backdrop.highlight.HighlightStyle
import com.angel.savedrop.ui.convx.backdrop.shadow.InnerShadow
import com.angel.savedrop.ui.convx.backdrop.shadow.Shadow
import com.angel.savedrop.ui.convx.currentGlassEffectConfig
import com.angel.savedrop.ui.theme.LiquidGlassQuality
import com.angel.savedrop.ui.theme.LocalGlassQuality
import kotlin.math.abs
import kotlin.math.pow

@Composable
internal fun LiquidControlThumb(
    backdrop: Backdrop,
    motion: DampedDragAnimation,
    modifier: Modifier = Modifier,
) {
    val config = currentGlassEffectConfig()
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.surface.luminance() < 0.5f
    val shape = RoundedCornerShape(50)
    val quality = LocalGlassQuality.current
    val live = quality != LiquidGlassQuality.POWER_SAVER && android.os.Build.VERSION.SDK_INT >= 31
    val restingPillColor = if (isDark) Color(0xFFF5F6FA) else Color.White
    val rimStrokeColor = if (isDark) {
        Color.White.copy(alpha = 0.24f)
    } else {
        Color.Black.copy(alpha = 0.08f)
    }

    val material = if (live) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                val pressure = motion.pressProgress.coerceIn(0f, 1f)
                // iOS 26 thumb clears out into a magnifying refractive lens when held.
                val restBlur = (config.blurRadius * 0.45f).coerceAtMost(8f)
                val pressBlur = (restBlur * (1f - pressure * 0.85f)).coerceAtLeast(0.5f)
                blur(pressBlur.dp.toPx())

                val strength = config.refraction.coerceAtLeast(0.4f)
                lens(
                    refractionHeight = (3f + 8.5f * pressure).dp.toPx() * strength,
                    refractionAmount = (4f + 13f * pressure).dp.toPx() * strength,
                    depthEffect = config.depthEffect || pressure > 0.2f,
                    chromaticAberration = config.chromaticAberration && pressure > 0.02f,
                )
            },
            highlight = {
                val pressure = motion.pressProgress.coerceIn(0f, 1f)
                Highlight(
                    width = (0.8f + 0.5f * pressure).dp,
                    blurRadius = 1.dp,
                    alpha = ((0.42f + 0.58f * pressure) * config.reflections).coerceIn(0f, 1f),
                    style = if (pressure > 0.15f) HighlightStyle.Default() else HighlightStyle.Plain(),
                )
            },
            shadow = {
                val pressure = motion.pressProgress.coerceIn(0f, 1f)
                Shadow(
                    radius = (3.5f + pressure * 6.5f).dp,
                    alpha = (config.shadows * (0.65f + 0.35f * pressure)).coerceIn(0.12f, 0.48f),
                )
            },
            innerShadow = {
                val pressure = motion.pressProgress.coerceIn(0f, 1f)
                if (pressure > 0.05f) {
                    InnerShadow(
                        radius = (3f + 3f * pressure).dp,
                        alpha = (0.14f * pressure * config.shadows).coerceIn(0f, 0.24f),
                    )
                } else {
                    null
                }
            },
            onDrawSurface = {
                val pressure = motion.pressProgress.coerceIn(0f, 1f)
                // Cross-fade smoothly from solid crisp white pill to transparent glass droplet.
                val restOpacity = ((1f - pressure).pow(1.45f) * 0.92f + 0.06f * config.puckOpacity)
                    .coerceIn(0.05f, 0.98f)
                drawRect(restingPillColor.copy(alpha = restOpacity))
                if (pressure > 0.01f) {
                    drawRect(
                        Color.White.copy(
                            alpha = (0.14f * config.illumination * pressure).coerceIn(0f, 0.25f),
                        ),
                    )
                }
            },
        )
    } else {
        Modifier
            .background(restingPillColor, shape)
            .border(1.dp, rimStrokeColor, shape)
    }

    Box(
        modifier
            .graphicsLayer {
                val velocity = if (config.reducedMotion) 0f else (motion.velocity / 48f).coerceIn(-0.14f, 0.14f)
                val stretch = abs(velocity)
                scaleX = motion.scaleX * (1f + stretch)
                scaleY = motion.scaleY / (1f + stretch * 0.45f)
            }
            .then(material)
            .size(38.dp, 24.dp),
    )
}
