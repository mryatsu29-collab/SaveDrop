/*
 * Vendored from Kyant0/AndroidLiquidGlass (kmp branch)
 * https://github.com/Kyant0/AndroidLiquidGlass — Copyright 2025 Kyant0, Apache License 2.0
 * app/src/commonMain/kotlin/com/kyant/backdrop/catalog/components/LiquidSlider.kt
 *
 * Not published as a library — ported straight from the catalog demo app that
 * showcases Kyant0/backdrop, source-only. Package renamed, imports repointed at
 * this app's vendored com.angel.savedrop.ui.convx.backdrop, and
 * com.kyant.shapes.Capsule swapped for RoundedCornerShape(percent = 50) (the
 * lens effect only supports CornerBasedShape here — see GlassEffect.kt).
 */
package com.angel.savedrop.ui.convx.backdrop.catalog.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.angel.savedrop.ui.convx.currentGlassEffectConfig
import com.angel.savedrop.ui.convx.backdrop.Backdrop
import com.angel.savedrop.ui.convx.backdrop.backdrops.*
import com.angel.savedrop.ui.convx.backdrop.catalog.utils.DampedDragAnimation
import com.angel.savedrop.ui.theme.LocalBackdropBlurState

/**
 * Convx/Kyant glass thumb and springs with Material's native gesture arbitration,
 * keyboard/TalkBack progress semantics and finish/cancel lifecycle retained.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiquidSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    interactionSource: MutableInteractionSource? = null,
    colors: SliderColors = SliderDefaults.colors(),
    backdrop: Backdrop = LocalBackdropBlurState.current ?: emptyBackdrop(),
) {
    val interaction = interactionSource ?: remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val dragged by interaction.collectIsDraggedAsState()
    val config = rememberUpdatedState(currentGlassEffectConfig())
    val scope = rememberCoroutineScope()
    val motion = remember(scope) {
        DampedDragAnimation(scope, 0f, 0f..1f, 0.001f, 1f, 1.35f,
            onDragStarted = {}, onDragStopped = {}, onDrag = { _, _ -> },
            velocityDampingRatio = 1f,
            reducedMotion = { config.value.reducedMotion }, disableMotion = { config.value.disableMotion })
    }
    val active = enabled && (pressed || dragged)
    LaunchedEffect(active) { if (active) motion.press() else motion.release() }
    LaunchedEffect(value, active) {
        if (active) motion.dragTo(((value - valueRange.start) /
            (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)).coerceIn(0f, 1f))
    }
    val track = rememberLayerBackdrop()
    Slider(
        value = value, onValueChange = onValueChange, modifier = modifier,
        enabled = enabled, onValueChangeFinished = onValueChangeFinished,
        valueRange = valueRange, interactionSource = interaction, colors = colors,
        thumb = { LiquidControlThumb(rememberCombinedBackdrop(backdrop, track), motion) },
        track = { state ->
            SliderDefaults.Track(state, Modifier.layerBackdrop(track), enabled = enabled,
                colors = colors, thumbTrackGapSize = 0.dp, drawStopIndicator = null)
        },
    )
}
