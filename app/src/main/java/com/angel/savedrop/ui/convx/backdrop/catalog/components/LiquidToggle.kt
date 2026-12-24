/*
 * Vendored from Kyant0/AndroidLiquidGlass (kmp branch)
 * https://github.com/Kyant0/AndroidLiquidGlass — Copyright 2025 Kyant0, Apache License 2.0
 * app/src/commonMain/kotlin/com/kyant/backdrop/catalog/components/LiquidToggle.kt
 *
 * Not published as a library — ported straight from the catalog demo app that
 * showcases Kyant0/backdrop, source-only. Package renamed, imports repointed at
 * this app's vendored com.angel.savedrop.ui.convx.backdrop, and
 * com.kyant.shapes.Capsule swapped for RoundedCornerShape(percent = 50) (the
 * lens effect only supports CornerBasedShape here — see GlassEffect.kt).
 *
 */
package com.angel.savedrop.ui.convx.backdrop.catalog.components

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.angel.savedrop.ui.convx.currentGlassEffectConfig
import com.angel.savedrop.ui.convx.backdrop.Backdrop
import com.angel.savedrop.ui.convx.backdrop.backdrops.*
import com.angel.savedrop.ui.convx.backdrop.catalog.utils.DampedDragAnimation
import com.angel.savedrop.ui.theme.LocalBackdropBlurState

/** Reference toggle geometry/material, with native touch-slop and accessible toggle semantics. */
@Composable
fun LiquidToggle(
    selected: Boolean,
    onSelect: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    toggleSemantics: Boolean = true,
    backdrop: Backdrop = LocalBackdropBlurState.current ?: emptyBackdrop(),
) {
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentSelected by rememberUpdatedState(selected)
    val config = rememberUpdatedState(currentGlassEffectConfig())
    val density = LocalDensity.current
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val distance = with(density) { 20.dp.toPx() }
    val scope = rememberCoroutineScope()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    var dragging by remember { mutableStateOf(false) }
    val motion = remember(scope) {
        DampedDragAnimation(scope, if (selected) 1f else 0f, 0f..1f, 0.001f, 1f, 1.35f,
            onDragStarted = {}, onDragStopped = {}, onDrag = { _, _ -> },
            velocityDampingRatio = 1f,
            reducedMotion = { config.value.reducedMotion }, disableMotion = { config.value.disableMotion })
    }
    LaunchedEffect(selected, dragging) {
        val target = if (selected) 1f else 0f
        if (!dragging && motion.targetValue != target) motion.animateToValue(target)
    }
    LaunchedEffect(pressed, dragging) {
        if (pressed || dragging) motion.press() else motion.release()
    }
    val track = rememberLayerBackdrop()
    val colors = MaterialTheme.colorScheme
    val baseModifier = if (toggleSemantics) {
        modifier
            .size(64.dp, 48.dp)
            .toggleable(
                selected,
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = { currentOnSelect(it) },
            )
    } else {
        modifier.size(64.dp, 48.dp)
    }
    Box(
        baseModifier
            .draggable(
                state = rememberDraggableState { delta ->
                    motion.dragTo(motion.targetValue + delta / distance * if (isLtr) 1f else -1f)
                },
                orientation = Orientation.Horizontal, enabled = enabled,
                onDragStarted = { dragging = true; motion.dragTo(motion.value) },
                onDragStopped = {
                    val target = motion.targetValue >= 0.5f
                    motion.updateValue(if (target) 1f else 0f)
                    currentOnSelect(target)
                    dragging = false
                },
            ).graphicsLayer { alpha = if (enabled) 1f else 0.45f },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.size(64.dp, 28.dp).layerBackdrop(track)
            .clip(RoundedCornerShape(50)).drawBehind {
                drawRect(lerp(colors.surfaceVariant, colors.primary, motion.value.coerceIn(0f, 1f)))
            })
        LiquidControlThumb(rememberCombinedBackdrop(backdrop, track), motion,
            Modifier.graphicsLayer {
                translationX = (2.dp.toPx() + distance * motion.value) * if (isLtr) 1f else -1f
            })
    }
}
