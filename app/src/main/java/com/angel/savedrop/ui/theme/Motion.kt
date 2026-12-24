package com.angel.savedrop.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import com.angel.savedrop.performance.DevicePerformance
import kotlin.math.max

internal const val MotionFast = 140
internal const val MotionMedium = 240
internal const val MotionSlow = 380

/** Short changes settle quickly while keeping a soft final deceleration. */
internal val MotionEasingStandard = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** Entrances move most of their distance early and land without an abrupt stop. */
internal val MotionEasingEmphasized = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

@Composable
internal fun motionDuration(baseMs: Int): Int {
    val context = LocalContext.current
    val profile = remember(context) { DevicePerformance.current(context) }
    return (baseMs * profile.motionDurationScale).toInt().coerceAtLeast(90)
}

/**
 * A highly damped spring avoids repeated layout measurements and visible oscillation on
 * mid-range big.LITTLE devices while still giving cards a soft, physical landing.
 */
@Composable
internal fun <T> smoothSpring(
    dampingRatio: Float = 0.9f,
    stiffness: Float = 380f,
): SpringSpec<T> {
    val context = LocalContext.current
    val profile = remember(context) { DevicePerformance.current(context) }
    val adaptedDamping = if (profile.isMediaTek || profile.isLowRam) {
        max(dampingRatio, 0.94f)
    } else {
        dampingRatio
    }
    val adaptedStiffness = if (profile.isLowRam) stiffness * 1.08f else stiffness
    return remember(adaptedDamping, adaptedStiffness) {
        spring<T>(dampingRatio = adaptedDamping, stiffness = adaptedStiffness)
    }
}

@Composable
internal fun Modifier.smoothPress(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.985f,
): Modifier {
    val context = LocalContext.current
    val profile = remember(context) { DevicePerformance.current(context) }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = profile.pressSpringDamping,
            stiffness = profile.pressSpringStiffness,
        ),
        label = "pressScale",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
