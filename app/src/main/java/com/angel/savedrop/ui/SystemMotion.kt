package com.angel.savedrop.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.angel.savedrop.ui.motion.MotionPreference
import com.angel.savedrop.ui.motion.MotionRuntime

/** Opt-in UI motion only: never attach to Convx controls or their ancestors. */
internal object SystemMotion {
    fun duration(milliseconds: Int): Int =
        if (MotionRuntime.preference == MotionPreference.FULL) milliseconds else 0
}

@Composable
internal fun Modifier.systemPress(source: MutableInteractionSource): Modifier {
    val pressed = source.collectIsPressedAsState()
    val scale = animateFloatAsState(
        if (pressed.value) 0.97f else 1f,
        tween(SystemMotion.duration(120)), label = "systemPress",
    )
    return graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

@Composable
internal fun <T> SystemStateTransition(state: T, content: @Composable (T) -> Unit) {
    Crossfade(state, animationSpec = tween(SystemMotion.duration(180)), label = "systemState", content = content)
}
