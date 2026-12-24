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

internal const val MotionFast = 150
internal const val MotionMedium = 260
internal const val MotionSlow = 430
internal const val MotionTheme = 520

/** Material-like easing for small state changes and fades. */
internal val MotionEasingStandard = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** Faster start and very soft landing for sheets and incoming content. */
internal val MotionEasingEmphasized = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

/** Long, continuous curve used by the full light/dark palette interpolation. */
internal val MotionEasingTheme = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

@Composable
internal fun Modifier.smoothPress(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.975f,
): Modifier {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = 0.78f,
            stiffness = 520f,
        ),
        label = "pressScale",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
