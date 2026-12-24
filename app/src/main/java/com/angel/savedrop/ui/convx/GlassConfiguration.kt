package com.angel.savedrop.ui.convx

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color

/** SaveDrop adapter for the Apache-licensed Convx components; no second preference store. */
@Immutable
internal data class GlassEffectConfig(
    val blurRadius: Float = 8f,
    val puckOpacity: Float = 0.18f,
    val puckColor: Color = Color.Unspecified,
    val refraction: Float = 0.82f,
    val reflections: Float = 0.75f,
    val illumination: Float = 0.8f,
    val shadows: Float = 0.65f,
    val chromaticAberration: Boolean = true,
    val depthEffect: Boolean = false,
    val reducedMotion: Boolean = false,
    val disableMotion: Boolean = false,
)

internal val LocalGlassEffectConfig = compositionLocalOf { GlassEffectConfig() }

// Keep the reference capture at full resolution: the nav icons are readable text,
// not artwork where a low-resolution sample can be hidden behind heavy blur.
internal fun glassResolutionScale(@Suppress("UNUSED_PARAMETER") radius: Float): Float = 1f

@Composable
internal fun currentGlassEffectConfig(): GlassEffectConfig {
    val settings = com.angel.savedrop.ui.theme.LocalVisualSettings.current
        ?: com.angel.savedrop.ui.theme.VisualSettings()
    val quality = com.angel.savedrop.ui.theme.LocalGlassQuality.current
    val budget = com.angel.savedrop.ui.theme.glassBudget(quality)
    return GlassEffectConfig(
        blurRadius = (14f * (0.18f + settings.blur * 0.82f)).coerceAtMost(budget.blurCap),
        puckOpacity = (1f - settings.transparency).coerceIn(0.04f, 0.5f),
        refraction = settings.refraction * if (settings.reduceEffects) 0.55f else 1f,
        reflections = settings.reflections, illumination = settings.illumination,
        shadows = settings.shadows,
        chromaticAberration = budget.dispersion > 0f && !settings.reduceEffects,
        depthEffect = quality == com.angel.savedrop.ui.theme.LiquidGlassQuality.ULTRA,
        reducedMotion = settings.motionPreference != com.angel.savedrop.ui.motion.MotionPreference.FULL,
        disableMotion = settings.motionPreference == com.angel.savedrop.ui.motion.MotionPreference.OFF,
    )
}
