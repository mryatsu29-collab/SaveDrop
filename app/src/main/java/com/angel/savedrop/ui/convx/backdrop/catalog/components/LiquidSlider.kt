/*
 * Apple iOS 26 Liquid Glass slider component.
 * Replaces Material 3 Slider/SliderDefaults.Track with a continuous 6dp capsule track,
 * rubber-band elastic endpoint yield, endpoint haptic feedback, and a live refractive
 * glass lens thumb that also supports a 0-recomposition draw-phase valueProvider.
 */
package com.angel.savedrop.ui.convx.backdrop.catalog.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.angel.savedrop.ui.convx.backdrop.Backdrop
import com.angel.savedrop.ui.convx.backdrop.backdrops.emptyBackdrop
import com.angel.savedrop.ui.convx.backdrop.backdrops.layerBackdrop
import com.angel.savedrop.ui.convx.backdrop.backdrops.rememberCombinedBackdrop
import com.angel.savedrop.ui.convx.backdrop.backdrops.rememberLayerBackdrop
import com.angel.savedrop.ui.convx.backdrop.catalog.utils.DampedDragAnimation
import com.angel.savedrop.ui.convx.currentGlassEffectConfig
import com.angel.savedrop.ui.theme.LocalBackdropBlurState
import kotlinx.coroutines.launch
import kotlin.math.abs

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
    val currentValue by rememberUpdatedState(value)
    LiquidSliderImpl(
        valueProvider = { currentValue },
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        onValueChangeFinished = onValueChangeFinished,
        valueRange = valueRange,
        interactionSource = interactionSource,
        colors = colors,
        backdrop = backdrop,
    )
}

/**
 * High-frequency timeline overload: [valueProvider] is evaluated during draw/layer phase
 * so continuous media playback never forces slider recompositions.
 */
@Composable
fun LiquidSlider(
    valueProvider: () -> Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    interactionSource: MutableInteractionSource? = null,
    colors: SliderColors = SliderDefaults.colors(),
    backdrop: Backdrop = LocalBackdropBlurState.current ?: emptyBackdrop(),
) {
    LiquidSliderImpl(
        valueProvider = valueProvider,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        onValueChangeFinished = onValueChangeFinished,
        valueRange = valueRange,
        interactionSource = interactionSource,
        colors = colors,
        backdrop = backdrop,
    )
}

@Composable
private fun LiquidSliderImpl(
    valueProvider: () -> Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    onValueChangeFinished: (() -> Unit)?,
    valueRange: ClosedFloatingPointRange<Float>,
    interactionSource: MutableInteractionSource?,
    colors: SliderColors,
    backdrop: Backdrop,
) {
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnFinished by rememberUpdatedState(onValueChangeFinished)
    val currentValueProvider by rememberUpdatedState(valueProvider)
    val currentEnabled by rememberUpdatedState(enabled)
    val interaction = interactionSource ?: remember { MutableInteractionSource() }
    val config = rememberUpdatedState(currentGlassEffectConfig())
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    fun toNormalized(raw: Float): Float = ((raw - valueRange.start) / span).coerceIn(0f, 1f)
    fun fromNormalized(norm: Float): Float = valueRange.start + (norm.coerceIn(0f, 1f) * span)

    val initialFraction = remember { toNormalized(valueProvider()) }
    var isGestureActive by remember { mutableStateOf(false) }

    val motion = remember(scope) {
        DampedDragAnimation(
            animationScope = scope,
            initialValue = initialFraction,
            valueRange = 0f..1f,
            visibilityThreshold = 0.001f,
            initialScale = 1f,
            pressedScale = 1.35f,
            onDragStarted = {},
            onDragStopped = {},
            onDrag = { _, _ -> },
            velocityDampingRatio = 1f,
            reducedMotion = { config.value.reducedMotion },
            disableMotion = { config.value.disableMotion },
        )
    }

    LaunchedEffect(isGestureActive, enabled) {
        if (!enabled && isGestureActive) {
            isGestureActive = false
            motion.release()
        }
    }

    val thumbWidthDp = 38.dp
    val thumbWidthPx = with(density) { thumbWidthDp.toPx() }
    val trackHeightDp = 6.dp
    val trackLayer = rememberLayerBackdrop()
    val scheme = MaterialTheme.colorScheme

    val activeTrackColor = when {
        !enabled -> if (colors.disabledActiveTrackColor.isSpecified) colors.disabledActiveTrackColor else scheme.onSurface.copy(alpha = 0.34f)
        colors.activeTrackColor.isSpecified -> colors.activeTrackColor
        else -> scheme.primary
    }
    val inactiveTrackColor = when {
        !enabled -> if (colors.disabledInactiveTrackColor.isSpecified) colors.disabledInactiveTrackColor else scheme.onSurface.copy(alpha = 0.12f)
        colors.inactiveTrackColor.isSpecified -> colors.inactiveTrackColor
        else -> scheme.onSurfaceVariant.copy(alpha = 0.22f)
    }

    fun activeNormalized(): Float {
        return if (isGestureActive || motion.pressProgress > 0.01f) {
            motion.value.coerceIn(0f, 1f)
        } else {
            toNormalized(currentValueProvider())
        }
    }

    val a11yModifier = Modifier.semantics(mergeDescendants = true) {
        if (!enabled) disabled()
        val now = currentValueProvider().coerceIn(valueRange.start, valueRange.endInclusive)
        progressBarRangeInfo = ProgressBarRangeInfo(now, valueRange)
        setProgress { target ->
            val clamped = target.coerceIn(valueRange.start, valueRange.endInclusive)
            val norm = toNormalized(clamped)
            motion.animateToValue(norm)
            currentOnValueChange(clamped)
            currentOnFinished?.invoke()
            true
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .then(a11yModifier)
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.55f },
        contentAlignment = Alignment.CenterStart,
    ) {
        val totalWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(thumbWidthPx + 1f)
        val travelPx = (totalWidthPx - thumbWidthPx).coerceAtLeast(1f)
        val overscrollShiftMaxPx = with(density) { 6.dp.toPx() }

        val gestureModifier = Modifier.pointerInput(totalWidthPx, isRtl) {
            awaitEachGesture {
                if (!currentEnabled) return@awaitEachGesture
                val down = awaitFirstDown(requireUnconsumed = false)
                val touchSlop = viewConfiguration.touchSlop
                val startRaw = ((down.position.x - thumbWidthPx * 0.5f) / travelPx).let {
                    if (isRtl) 1f - it else it
                }
                val startNorm = startRaw.coerceIn(0f, 1f)
                var rawCumulative = startRaw
                var lastEdgeHaptic = -1

                var dragStarted = false
                var isTapUp = false
                var tapPositionX = down.position.x
                var pointerId = down.id

                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == pointerId }
                        ?: event.changes.firstOrNull()
                        ?: break
                    pointerId = change.id
                    if (change.isConsumed) break

                    val dx = change.position.x - down.position.x
                    val dy = change.position.y - down.position.y

                    if (!change.pressed) {
                        if (abs(dy) < touchSlop) {
                            tapPositionX = change.position.x
                            isTapUp = true
                            change.consume()
                        }
                        break
                    }
                    if (abs(dy) > touchSlop && abs(dy) > abs(dx)) {
                        // Yield cleanly to parent vertical scrolling.
                        break
                    }
                    if (abs(dx) > touchSlop) {
                        val overSlop = dx - kotlin.math.sign(dx) * touchSlop
                        change.consume()
                        dragStarted = true
                        isGestureActive = true
                        motion.press()
                        motion.dragTo(startNorm)
                        val deltaNorm = (overSlop / travelPx) * if (isRtl) -1f else 1f
                        rawCumulative += deltaNorm
                        motion.dragTo(rawCumulative)
                        currentOnValueChange(fromNormalized(rawCumulative))
                        break
                    }
                }

                var dragInteraction: DragInteraction.Start? = null
                val press = PressInteraction.Press(down.position)
                var pressEmitted = false
                var completed = false

                if (dragStarted) {
                    pressEmitted = true
                    scope.launch { interaction.emit(press) }
                    val drag = DragInteraction.Start()
                    dragInteraction = drag
                    scope.launch { interaction.emit(drag) }

                    completed = horizontalDrag(pointerId) { change ->
                        val deltaPx = change.positionChange().x
                        change.consume()
                        val deltaNorm = (deltaPx / travelPx) * if (isRtl) -1f else 1f
                        rawCumulative += deltaNorm
                        val clamped = rawCumulative.coerceIn(0f, 1f)
                        if (rawCumulative <= 0f && lastEdgeHaptic != 0) {
                            lastEdgeHaptic = 0
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        } else if (rawCumulative >= 1f && lastEdgeHaptic != 1) {
                            lastEdgeHaptic = 1
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        } else if (rawCumulative in 0.02f..0.98f) {
                            lastEdgeHaptic = -1
                        }
                        motion.dragTo(rawCumulative)
                        currentOnValueChange(fromNormalized(clamped))
                    }
                } else if (isTapUp) {
                    val tapRaw = ((tapPositionX - thumbWidthPx * 0.5f) / travelPx).let {
                        if (isRtl) 1f - it else it
                    }.coerceIn(0f, 1f)
                    pressEmitted = true
                    scope.launch { interaction.emit(press) }
                    motion.animateToValue(tapRaw)
                    currentOnValueChange(fromNormalized(tapRaw))
                    completed = true
                }

                dragInteraction?.let { drag ->
                    scope.launch {
                        interaction.emit(
                            if (completed) DragInteraction.Stop(drag) else DragInteraction.Cancel(drag),
                        )
                    }
                }
                if (pressEmitted) {
                    scope.launch {
                        interaction.emit(
                            if (completed) PressInteraction.Release(press) else PressInteraction.Cancel(press),
                        )
                    }
                }
                if (isGestureActive) {
                    isGestureActive = false
                    motion.release()
                }
                if (completed) currentOnFinished?.invoke()
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .then(gestureModifier),
            contentAlignment = Alignment.CenterStart,
        ) {
            // Track layer captured so the refractive glass thumb magnifies both the colored
            // progress fill and the ambient background underneath.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(trackHeightDp)
                    .graphicsLayer {
                        val stretch = abs(motion.overscroll)
                        translationX = motion.overscroll * overscrollShiftMaxPx * if (isRtl) -1f else 1f
                        scaleX = 1f + (stretch * 0.35f)
                        scaleY = 1f - (stretch * 0.25f)
                    }
                    .layerBackdrop(trackLayer)
                    .clip(RoundedCornerShape(50))
                    .drawBehind {
                        val frac = activeNormalized()
                        val corner = CornerRadius(size.height / 2f, size.height / 2f)
                        drawRoundRect(
                            color = inactiveTrackColor,
                            cornerRadius = corner,
                        )
                        val activeW = (size.width * frac).coerceIn(0f, size.width)
                        if (activeW > 0.5f) {
                            val startX = if (isRtl) size.width - activeW else 0f
                            drawRoundRect(
                                color = activeTrackColor,
                                topLeft = Offset(startX, 0f),
                                size = Size(activeW, size.height),
                                cornerRadius = corner,
                            )
                        }
                    },
            )

            LiquidControlThumb(
                backdrop = rememberCombinedBackdrop(backdrop, trackLayer),
                motion = motion,
                modifier = Modifier.graphicsLayer {
                    val frac = activeNormalized()
                    val directedFrac = if (isRtl) 1f - frac else frac
                    val elasticShift = motion.overscroll * overscrollShiftMaxPx * if (isRtl) -1f else 1f
                    translationX = (directedFrac * travelPx) + elasticShift
                },
            )
        }
    }
}
