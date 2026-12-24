package com.angel.savedrop.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

internal const val MotionFast = 140
internal const val MotionMedium = 240
internal const val MotionSlow = 380

/** Curva limpia para cambios pequeños, sin frenadas bruscas. */
internal val MotionEasingStandard = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** Entrada rápida con aterrizaje largo y suave. */
internal val MotionEasingEmphasized = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

@Composable
internal fun Modifier.smoothPress(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.982f,
): Modifier {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = 0.9f,
            stiffness = 500f,
        ),
        label = "pressScale",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
