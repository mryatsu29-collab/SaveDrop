package com.angel.savedrop.ui.motion

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import ui.feice.mochi.anim.MochiSprings
import ui.feice.mochi.anim.mochiReduceMotion
import kotlin.math.roundToInt

/** User-selectable motion profile. Kept compatible with persisted VisualSettings preferences. */
enum class MotionPreference { FULL, REDUCED, OFF }

object MotionRuntime {
    @Volatile
    var preference: MotionPreference = MotionPreference.FULL
}

object MotionTokens {
    const val Quick = 120
    const val Standard = 220
    const val Emphasized = 340
    const val Exit = 150
    val EmphasizedEasing: Easing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
    val StandardEasing: Easing = CubicBezierEasing(0.20f, 0.0f, 0.0f, 1.0f)
    val DecelerateEasing: Easing = CubicBezierEasing(0.0f, 0.0f, 0.2f, 1.0f)
}

object MotionCurve {
    val LINEAR: Easing = LinearEasing
    val EMPHASIZED: Easing = MotionTokens.EmphasizedEasing
    val STANDARD: Easing = MotionTokens.StandardEasing
}

@Composable
fun MotionEngineHost(content: @Composable () -> Unit) {
    content()
}

fun <T> motionSpring(
    snappy: Boolean = false,
    visibilityThreshold: T? = null,
): AnimationSpec<T> {
    return when (MotionRuntime.preference) {
        MotionPreference.FULL -> if (snappy) {
            MochiSprings.snappy(visibilityThreshold = visibilityThreshold)
        } else {
            MochiSprings.smooth(visibilityThreshold = visibilityThreshold)
        }
        MotionPreference.REDUCED -> MochiSprings.crisp(visibilityThreshold = visibilityThreshold)
        MotionPreference.OFF -> snap()
    }
}

fun <T> motionTween(
    durationMillis: Int = MotionTokens.Standard,
    delayMillis: Int = 0,
    easing: Easing = MotionTokens.EmphasizedEasing,
): FiniteAnimationSpec<T> {
    val resolvedDuration = when (MotionRuntime.preference) {
        MotionPreference.FULL -> durationMillis.coerceAtLeast(0)
        MotionPreference.REDUCED -> (durationMillis * 0.45f).roundToInt().coerceAtLeast(0)
        MotionPreference.OFF -> 0
    }
    return tween(
        durationMillis = resolvedDuration,
        delayMillis = if (MotionRuntime.preference == MotionPreference.OFF) 0 else delayMillis.coerceAtLeast(0),
        easing = easing,
    )
}

@Composable
fun rememberMotionFloatAsState(
    targetValue: Float,
    animationSpec: AnimationSpec<Float> = motionSpring(),
    initialValue: Float = targetValue,
    restartKey: Any? = null,
    label: String = "motionFloat",
): State<Float> {
    if (MotionRuntime.preference == MotionPreference.OFF || mochiReduceMotion()) {
        val state = remember(restartKey) { mutableStateOf(targetValue) }
        state.value = targetValue
        return state
    }
    if (initialValue == targetValue && restartKey == null) {
        return animateFloatAsState(
            targetValue = targetValue,
            animationSpec = animationSpec,
            label = label,
        )
    }
    val anim = remember(restartKey) { Animatable(initialValue) }
    LaunchedEffect(targetValue, restartKey, animationSpec) {
        anim.animateTo(targetValue, animationSpec)
    }
    return anim.asState()
}

@Composable
fun Modifier.motionPress(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.96f,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val target = if (pressed && MotionRuntime.preference != MotionPreference.OFF && !mochiReduceMotion()) {
        pressedScale
    } else {
        1f
    }
    val scale by animateFloatAsState(
        targetValue = target,
        animationSpec = if (MotionRuntime.preference == MotionPreference.OFF) {
            snap()
        } else {
            MochiSprings.crisp(visibilityThreshold = 0.001f)
        },
        label = "mochiPress",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Immutable
data class MotionContentStyle(
    val spec: FiniteAnimationSpec<Float> = MochiSprings.smooth(),
    val enterScale: Float = 0.985f,
    val exitScale: Float = 0.985f,
)

@Composable
fun <T> MotionAnimatedContent(
    targetState: T,
    modifier: Modifier = Modifier,
    style: MotionContentStyle = MotionContentStyle(),
    label: String = "mochiAnimatedContent",
    content: @Composable (T) -> Unit,
) {
    val reduced = MotionRuntime.preference != MotionPreference.FULL || mochiReduceMotion()
    AnimatedContent(
        targetState = targetState,
        modifier = modifier,
        transitionSpec = {
            if (reduced) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                (fadeIn(style.spec) + scaleIn(style.spec, initialScale = style.enterScale))
                    .togetherWith(fadeOut(motionTween(MotionTokens.Exit)) + scaleOut(motionTween(MotionTokens.Exit), targetScale = style.exitScale))
            }
        },
        label = label,
    ) { state ->
        content(state)
    }
}

class MotionTransitionState(initialState: Boolean) {
    internal val backing = MutableTransitionState(initialState)
    var targetState: Boolean
        get() = backing.targetState
        set(value) {
            backing.targetState = value
        }
    val currentState: Boolean get() = backing.currentState
    val isIdle: Boolean get() = backing.isIdle
}

@Immutable
data class MotionVisibilityStyle(
    val enterSpec: AnimationSpec<Float> = MochiSprings.smooth(),
    val exitSpec: FiniteAnimationSpec<Float> = tween(MotionTokens.Exit),
    val enterScale: Float = 0.98f,
    val exitScale: Float = 0.98f,
    val enterOffsetYPx: Float = 0f,
    val exitOffsetYPx: Float = 0f,
)

@Composable
fun MotionVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    style: MotionVisibilityStyle = MotionVisibilityStyle(),
    content: @Composable () -> Unit,
) {
    val state = remember { MotionTransitionState(visible) }.apply { targetState = visible }
    MotionVisibility(visibleState = state, modifier = modifier, style = style, content = content)
}

@Composable
fun MotionVisibility(
    visibleState: MotionTransitionState,
    modifier: Modifier = Modifier,
    style: MotionVisibilityStyle = MotionVisibilityStyle(),
    content: @Composable () -> Unit,
) {
    val reduced = MotionRuntime.preference != MotionPreference.FULL || mochiReduceMotion()
    val enterFadeSpec = if (style.enterSpec is FiniteAnimationSpec<Float>) {
        style.enterSpec
    } else {
        MochiSprings.smooth()
    }
    AnimatedVisibility(
        visibleState = visibleState.backing,
        modifier = modifier,
        enter = if (reduced) {
            fadeIn(snap())
        } else {
            val base = fadeIn(enterFadeSpec) + scaleIn(enterFadeSpec, initialScale = style.enterScale)
            if (style.enterOffsetYPx != 0f) {
                base + slideInVertically(MochiSprings.smooth()) { style.enterOffsetYPx.roundToInt() }
            } else {
                base
            }
        },
        exit = if (reduced) {
            fadeOut(snap())
        } else {
            val base = fadeOut(style.exitSpec) + scaleOut(style.exitSpec, targetScale = style.exitScale)
            if (style.exitOffsetYPx != 0f) {
                base + slideOutVertically(MochiSprings.crisp()) { style.exitOffsetYPx.roundToInt() }
            } else {
                base
            }
        },
    ) {
        content()
    }
}

suspend fun runMotion(
    context: Context,
    from: Float,
    to: Float,
    spec: AnimationSpec<Float> = motionTween(),
    onUpdate: (Float) -> Unit,
) {
    val animatorScale = runCatching {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    }.getOrDefault(1f)
    if (MotionRuntime.preference == MotionPreference.OFF || animatorScale <= 0f) {
        onUpdate(to)
        return
    }
    val anim = Animatable(from)
    anim.animateTo(to, spec) {
        onUpdate(value)
    }
}
