package com.angel.savedrop.ui.theme

import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import com.angel.savedrop.performance.DevicePerformance
import com.angel.savedrop.performance.DevicePerformanceProfile
import kotlin.math.max

internal const val MotionFast = 140
internal const val MotionMedium = 240
internal const val MotionSlow = 380

/** Short changes settle quickly while keeping a soft final deceleration. */
internal val MotionEasingStandard = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** Entrances move most of their distance early and land without an abrupt stop. */
internal val MotionEasingEmphasized = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

/**
 * One immutable motion snapshot is shared by the whole composition. This avoids reading
 * Settings.Global and resolving the hardware profile separately in every animated control.
 */
@Immutable
internal data class MotionRuntime(
    val profile: DevicePerformanceProfile,
    val animatorScale: Float,
) {
    val reduceMotion: Boolean
        get() = animatorScale <= 0f

    fun duration(baseMs: Int): Int {
        if (reduceMotion) return 1
        return (baseMs * profile.motionDurationScale * animatorScale)
            .toInt()
            .coerceIn(1, baseMs * 3)
    }
}

internal val LocalMotionRuntime = staticCompositionLocalOf {
    MotionRuntime(
        profile = DevicePerformance.current,
        animatorScale = 1f,
    )
}

@Composable
internal fun rememberMotionRuntime(): MotionRuntime {
    val context = LocalContext.current
    return remember(context) {
        MotionRuntime(
            profile = DevicePerformance.current(context),
            animatorScale = runCatching {
                Settings.Global.getFloat(
                    context.contentResolver,
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f,
                )
            }.getOrDefault(1f),
        )
    }
}

@Composable
internal fun reducedMotionEnabled(): Boolean {
    return LocalMotionRuntime.current.reduceMotion
}

@Composable
internal fun motionDuration(baseMs: Int): Int {
    return LocalMotionRuntime.current.duration(baseMs)
}

/**
 * A highly damped spring avoids repeated layout measurements and visible oscillation on
 * mid-range big.LITTLE devices while still giving cards a soft, physical landing.
 */
@Composable
internal fun <T> smoothSpring(
    dampingRatio: Float = 0.9f,
    stiffness: Float = 380f,
): FiniteAnimationSpec<T> {
    val runtime = LocalMotionRuntime.current
    val profile = runtime.profile
    val adaptedDamping = if (profile.isMediaTek || profile.isLowRam) {
        max(dampingRatio, 0.94f)
    } else {
        dampingRatio
    }
    val adaptedStiffness = if (profile.isLowRam) stiffness * 1.08f else stiffness
    return remember(runtime.reduceMotion, adaptedDamping, adaptedStiffness) {
        if (runtime.reduceMotion) {
            snap()
        } else {
            spring<T>(dampingRatio = adaptedDamping, stiffness = adaptedStiffness)
        }
    }
}

@Composable
internal fun Modifier.smoothPress(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.985f,
): Modifier {
    val runtime = LocalMotionRuntime.current
    val profile = runtime.profile
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = if (runtime.reduceMotion) {
            snap()
        } else {
            spring(
                dampingRatio = profile.pressSpringDamping,
                stiffness = profile.pressSpringStiffness,
            )
        },
        label = "pressScale",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
