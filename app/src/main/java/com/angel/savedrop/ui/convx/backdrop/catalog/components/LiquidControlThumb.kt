/* Adapted from Kyant0 AndroidLiquidGlass catalog (Apache-2.0, Copyright 2025 Kyant0).
 * Shared SaveDrop rendering for LiquidSlider and LiquidToggle; see bundled NOTICE. */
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
import androidx.compose.ui.unit.dp
import com.angel.savedrop.ui.convx.currentGlassEffectConfig
import com.angel.savedrop.ui.convx.backdrop.Backdrop
import com.angel.savedrop.ui.convx.backdrop.catalog.utils.DampedDragAnimation
import com.angel.savedrop.ui.convx.backdrop.drawBackdrop
import com.angel.savedrop.ui.convx.backdrop.effects.blur
import com.angel.savedrop.ui.convx.backdrop.effects.lens
import com.angel.savedrop.ui.convx.backdrop.highlight.Highlight
import com.angel.savedrop.ui.convx.backdrop.shadow.InnerShadow
import com.angel.savedrop.ui.convx.backdrop.shadow.Shadow
import com.angel.savedrop.ui.theme.LocalGlassQuality
import com.angel.savedrop.ui.theme.LiquidGlassQuality

@Composable
internal fun LiquidControlThumb(backdrop: Backdrop, motion: DampedDragAnimation, modifier: Modifier = Modifier) {
    val config = currentGlassEffectConfig()
    val surface = MaterialTheme.colorScheme.surface
    val shape = RoundedCornerShape(50)
    val live = LocalGlassQuality.current != LiquidGlassQuality.POWER_SAVER && android.os.Build.VERSION.SDK_INT >= 31
    val material = if (live) Modifier.drawBackdrop(
        backdrop = backdrop, shape = { shape },
        effects = {
            val pressure = motion.pressProgress.coerceIn(0f, 1f)
            blur(config.blurRadius.dp.toPx() * (1f - pressure * 0.65f))
            lens((3f + 7f * pressure).dp.toPx() * config.refraction,
                (5f + 9f * pressure).dp.toPx() * config.refraction,
                depthEffect = config.depthEffect,
                chromaticAberration = config.chromaticAberration && pressure > 0.01f)
        },
        highlight = { Highlight.Default.copy(alpha =
            (0.55f + 0.45f * motion.pressProgress.coerceIn(0f, 1f)) * config.reflections) },
        shadow = { Shadow(radius = (4f + motion.pressProgress * 4f).dp, alpha = config.shadows) },
        innerShadow = { InnerShadow(radius = 4.dp, alpha = config.shadows * 0.35f) },
        onDrawSurface = {
            drawRect(surface.copy(alpha = config.puckOpacity))
            drawRect(Color.White.copy(alpha = 0.10f * config.illumination * motion.pressProgress.coerceIn(0f, 1f)))
        },
    ) else Modifier.background(surface, shape).border(1.dp, MaterialTheme.colorScheme.outline, shape)
    Box(modifier.graphicsLayer {
        val velocity = if (config.reducedMotion) 0f else (motion.velocity / 50f).coerceIn(-0.12f, 0.12f)
        scaleX = motion.scaleX * (1f + kotlin.math.abs(velocity))
        scaleY = motion.scaleY / (1f + kotlin.math.abs(velocity) * 0.5f)
    }.then(material).size(40.dp, 24.dp))
}
