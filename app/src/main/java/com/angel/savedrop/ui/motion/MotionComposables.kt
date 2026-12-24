package com.angel.savedrop.ui.motion

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import android.provider.Settings
import kotlinx.coroutines.delay
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

@Stable
internal class MotionTransitionState(initialState: Boolean) {
    var currentState by mutableStateOf(initialState)
        internal set
    var targetState by mutableStateOf(initialState)
    var isIdle by mutableStateOf(true)
        internal set
}

internal data class MotionVisibilityStyle(
    val enterSpec: MotionSpec = MotionSpec(320, kind = MotionKind.SPRING, stiffness = MotionTokens.AppearStiffness),
    val exitSpec: MotionSpec = motionTween(MotionTokens.Exit),
    val enterScale: Float = 0.985f,
    val exitScale: Float = 0.985f,
    val enterOffsetYFraction: Float = 0f,
    val exitOffsetYFraction: Float = 0f,
    val enterOffsetYPx: Float = 0f,
    val exitOffsetYPx: Float = 0f,
)

@Composable
internal fun MotionVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    style: MotionVisibilityStyle = MotionVisibilityStyle(),
    content: @Composable () -> Unit,
) {
    val state = remember { MotionTransitionState(visible) }
    state.targetState = visible
    MotionVisibility(
        visibleState = state,
        modifier = modifier,
        style = style,
        content = content,
    )
}

@Composable
internal fun MotionVisibility(
    visibleState: MotionTransitionState,
    modifier: Modifier = Modifier,
    style: MotionVisibilityStyle = MotionVisibilityStyle(),
    content: @Composable () -> Unit,
) {
    val progress = rememberMotionValue(if (visibleState.currentState) 1f else 0f)
    var keepComposed by remember { mutableStateOf(visibleState.currentState || visibleState.targetState) }
    var appearing by remember { mutableStateOf(visibleState.targetState) }

    LaunchedEffect(visibleState.targetState, style) {
        val targetVisible = visibleState.targetState
        appearing = targetVisible
        if (targetVisible) keepComposed = true
        visibleState.isIdle = false
        progress.animateTo(
            target = if (targetVisible) 1f else 0f,
            spec = if (targetVisible) style.enterSpec else style.exitSpec,
        )
        visibleState.currentState = targetVisible
        visibleState.isIdle = true
        if (!targetVisible) keepComposed = false
    }

    if (keepComposed) {
        Box(
            modifier = modifier.graphicsLayer {
                val fraction = progress.value
                val baseScale = if (appearing) style.enterScale else style.exitScale
                val offsetFraction = if (appearing) {
                    style.enterOffsetYFraction
                } else {
                    style.exitOffsetYFraction
                }
                val offsetPx = if (appearing) style.enterOffsetYPx else style.exitOffsetYPx
                alpha = fraction.coerceIn(0f, 1f)
                scaleX = baseScale + ((1f - baseScale) * fraction)
                scaleY = baseScale + ((1f - baseScale) * fraction)
                translationY = (1f - fraction) * ((size.height * offsetFraction) + offsetPx)
            },
        ) {
            content()
        }
    }
}

internal data class MotionContentStyle(
    val spec: MotionSpec = motionTween(MotionTokens.Standard),
    val enterScale: Float = 0.985f,
    val exitScale: Float = 1.005f,
    val enterOffsetYPx: Float = 0f,
    val exitOffsetYPx: Float = 0f,
)

private data class MotionContentSlot<T>(val value: T, val key: Any?)

/** Retains a closing platform dialog only for its exit; reopening cancels the removal. */
@Composable
internal fun <T> rememberClosingContent(target: T?): T? {
    var retained by remember { mutableStateOf(target) }
    val context = LocalContext.current
    LaunchedEffect(target) {
        if (target != null) retained = target
        else {
            val systemScale = Settings.Global.getFloat(
                context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f,
            ).coerceIn(0f, 10f)
            delay((MotionTokens.Exit * MotionRuntime.durationScale * systemScale).toLong())
            retained = null
        }
    }
    return target ?: retained
}

/**
 * AndroidX-backed content entry. Only one interactive tree is kept to avoid duplicate players.
 */
@Composable
internal fun <T> MotionAnimatedContent(
    targetState: T,
    modifier: Modifier = Modifier,
    contentKey: (T) -> Any? = { it },
    style: MotionContentStyle = MotionContentStyle(),
    content: @Composable (T) -> Unit,
) {
    val progress = rememberMotionValue(1f)
    val requestedKey = contentKey(targetState)
    var previousKey by remember { mutableStateOf(requestedKey) }

    // Payload updates (progress/messages) must not cancel an in-flight transition.
    // Compose just one active tree: outgoing players and buttons must not remain interactive.
    LaunchedEffect(requestedKey) {
        if (requestedKey == previousKey) return@LaunchedEffect
        previousKey = requestedKey
        progress.snapTo(0f)
        progress.animateTo(1f, style.spec)
    }

    Box(modifier = modifier) {
        key(requestedKey) {
            Box(
                modifier = Modifier.graphicsLayer {
                    val fraction = progress.value.coerceIn(-0.1f, 1.1f)
                    alpha = fraction.coerceIn(0f, 1f)
                    scaleX = style.enterScale + ((1f - style.enterScale) * fraction)
                    scaleY = style.enterScale + ((1f - style.enterScale) * fraction)
                    translationY = style.enterOffsetYPx * (1f - fraction)
                },
            ) {
                content(targetState)
            }
        }
    }
}
