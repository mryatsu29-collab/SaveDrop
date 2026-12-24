/*
 * Vendored from Kyant0/AndroidLiquidGlass (kmp branch)
 * https://github.com/Kyant0/AndroidLiquidGlass — Copyright 2025 Kyant0, Apache License 2.0
 * app/src/commonMain/kotlin/com/kyant/backdrop/catalog/utils/DampedDragAnimation.kt
 *
 * Not published as a library — ported straight from the catalog demo app that
 * showcases Kyant0/backdrop, source-only. Package renamed accordingly.
 */
package com.angel.savedrop.ui.convx.backdrop.catalog.utils

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp

class DampedDragAnimation(
    private val animationScope: CoroutineScope,
    val initialValue: Float,
    val valueRange: ClosedRange<Float>,
    val visibilityThreshold: Float,
    val initialScale: Float,
    val pressedScale: Float,
    val onDragStarted: DampedDragAnimation.(position: Offset) -> Unit,
    val onDragStopped: DampedDragAnimation.() -> Unit,
    val onDrag: DampedDragAnimation.(size: IntSize, dragAmount: Offset) -> Unit,
    /**
     * Damping of the tracked drag velocity, which callers turn into stretch.
     *
     * The library's 0.5f is underdamped, so the velocity rings after every change
     * of speed and anything driven by it wobbles rather than following the finger.
     * Pass 1f for a stretch that tracks the drag and stops when it stops.
     */
    val velocityDampingRatio: Float = 0.5f,
    val reducedMotion: () -> Boolean = { false },
    val disableMotion: () -> Boolean = { false },
) {

    private val valueAnimationSpec =
        spring(1f, 1000f, visibilityThreshold)
    private val velocityAnimationSpec =
        spring(velocityDampingRatio, 300f, visibilityThreshold * 10f)
    private val pressProgressAnimationSpec =
        spring(1f, 1000f, 0.001f)
    private val scaleXAnimationSpec =
        spring(0.6f, 250f, 0.001f)
    private val scaleYAnimationSpec =
        spring(0.7f, 250f, 0.001f)

    private val valueAnimation =
        Animatable(initialValue, visibilityThreshold)
    // Finger position is authoritative during a gesture. Springs own only settling.
    private var displayedValue by mutableFloatStateOf(initialValue)
    private var trackedVelocity by mutableFloatStateOf(0f)
    private var lastSampleTime = 0L
    private var lastSampleValue = initialValue
    private val pressProgressAnimation =
        Animatable(0f, 0.001f)
    private val scaleXAnimation =
        Animatable(initialScale, 0.001f)
    private val scaleYAnimation =
        Animatable(initialScale, 0.001f)

    // SaveDrop integration: one owner per channel. A new gesture cancels the old
    // release waiter so it cannot shrink the puck during the next gesture.
    private var positionJob: Job? = null
    private var shapeJob: Job? = null
    private var releaseJob: Job? = null
    private var requestedValue = initialValue

    val value: Float get() = displayedValue
    val progress: Float get() = (value - valueRange.start) / (valueRange.endInclusive - valueRange.start)
    val targetValue: Float get() = requestedValue
    val pressProgress: Float get() = pressProgressAnimation.value
    val scaleX: Float get() = scaleXAnimation.value
    val scaleY: Float get() = scaleYAnimation.value
    val velocity: Float get() = trackedVelocity

    val modifier: Modifier = Modifier.pointerInput(Unit) {
        inspectDragGestures(
            onDragStart = { down ->
                onDragStarted(down.position)
                press()
            },
            onDragEnd = {
                onDragStopped()
                release()
            },
            onDragCancel = {
                onDragStopped()
                release()
            }
        ) { change, dragAmount ->
            onDrag(size, dragAmount)
        }
    }

    fun press() {
        releaseJob?.cancel()
        shapeJob?.cancel()
        lastSampleTime = 0L
        lastSampleValue = value
        if (disableMotion()) return
        val scale = if (reducedMotion()) initialScale else pressedScale
        shapeJob = animationScope.launch {
            launch { pressProgressAnimation.animateTo(1f, pressProgressAnimationSpec) }
            launch { scaleXAnimation.animateTo(scale, scaleXAnimationSpec) }
            launch { scaleYAnimation.animateTo(scale, scaleYAnimationSpec) }
        }
    }

    fun release() {
        releaseJob?.cancel()
        releaseJob = animationScope.launch {
            awaitFrame()
            if (value != targetValue) {
                val threshold = (valueRange.endInclusive - valueRange.start) * 0.025f
                snapshotFlow { valueAnimation.value }
                    .filter { abs(it - valueAnimation.targetValue) < threshold }
                    .first()
            }
            shapeJob?.cancel()
            launch { pressProgressAnimation.animateTo(0f, pressProgressAnimationSpec) }
            launch { scaleXAnimation.animateTo(initialScale, scaleXAnimationSpec) }
            launch { scaleYAnimation.animateTo(initialScale, scaleYAnimationSpec) }
        }
    }

    /**
     * Set the value immediately, with no animation of its own.
     *
     * For following an external driver frame by frame — the tab pager's own scroll
     * position, say. [updateValue] would spring toward each sample and so trail the
     * driver by a frame or more, and [animateToValue] would additionally press-grow
     * the puck on every single sample.
     *
     * Suspend rather than launching internally so the caller keeps ONE collector
     * coroutine for the whole gesture instead of starting a fresh one per frame.
     */
    suspend fun snapValue(value: Float) {
        positionJob?.cancel()
        requestedValue = value.coerceIn(valueRange)
        displayedValue = requestedValue
        valueAnimation.snapTo(value.coerceIn(valueRange))
    }

    /** No coroutine, no queued spring and no interpolation between finger samples. */
    fun dragTo(value: Float, timeNanos: Long = System.nanoTime()) {
        if (!value.isFinite()) return
        positionJob?.cancel()
        positionJob = null
        requestedValue = value.coerceIn(valueRange)
        displayedValue = requestedValue
        updateVelocity(timeNanos)
    }

    fun updateValue(value: Float) {
        val targetValue = value.coerceIn(valueRange)
        requestedValue = targetValue
        val start = displayedValue
        val inheritedVelocity = if (positionJob?.isActive == true) valueAnimation.velocity else 0f
        positionJob?.cancel()
        positionJob = animationScope.launch {
            valueAnimation.snapTo(start)
            if (disableMotion()) valueAnimation.snapTo(targetValue)
            else valueAnimation.animateTo(targetValue, valueAnimationSpec,
                initialVelocity = inheritedVelocity) {
                displayedValue = this.value
                updateVelocity()
            }
            displayedValue = targetValue
            trackedVelocity = 0f
        }
    }

    fun animateToValue(value: Float) {
        press()
        updateValue(value)
        release()
    }

    private fun updateVelocity(timeNanos: Long = System.nanoTime()) {
        if (lastSampleTime != 0L && timeNanos > lastSampleTime) {
            val dt = ((timeNanos - lastSampleTime) / 1_000_000_000f).coerceIn(1f / 240f, 0.1f)
            val range = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.001f)
            val sample = ((value - lastSampleValue) / dt / range).coerceIn(-12f, 12f)
            trackedVelocity += (sample - trackedVelocity) * (1f - exp(-dt / 0.035f))
        }
        lastSampleTime = timeNanos
        lastSampleValue = value
    }
}

private suspend fun awaitFrame() {
    androidx.compose.runtime.withFrameNanos { }
}
