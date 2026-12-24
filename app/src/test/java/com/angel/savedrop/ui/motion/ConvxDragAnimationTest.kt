package com.angel.savedrop.ui.motion

import androidx.compose.runtime.BroadcastFrameClock
import com.angel.savedrop.ui.convx.backdrop.catalog.utils.DampedDragAnimation
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

/** Real AndroidX springs from the imported controller, driven by a deterministic frame clock. */
class ConvxDragAnimationTest {
    private class Harness {
        val clock = BroadcastFrameClock()
        val job = SupervisorJob()
        val scope = CoroutineScope(job + Dispatchers.Unconfined + clock)
        var time = 0L
        fun frame() {
            time += 16_666_667L
            clock.sendFrame(time)
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        }
        fun frames(count: Int) { repeat(count) { frame() } }
        fun drag(disabled: Boolean = false) = DampedDragAnimation(
            animationScope = scope, initialValue = 0f, valueRange = 0f..2f,
            visibilityThreshold = 0.001f, initialScale = 1f, pressedScale = 78f / 56f,
            onDragStarted = {}, onDragStopped = {}, onDrag = { _, _ -> },
            velocityDampingRatio = 1f, disableMotion = { disabled },
        )
    }

    @Test fun rapidReversalKeepsCurrentPositionAndLatestDestination() {
        val h = Harness()
        try {
            val drag = h.drag()
            drag.animateToValue(1f)
            h.frames(5)
            val before = drag.value
            assertTrue(before > 0f && before < 1f)
            drag.animateToValue(0f)
            assertEquals(before, drag.value, 0.0001f)
            h.frames(3)
            drag.animateToValue(2f)
            h.frames(2)
            drag.animateToValue(0f)
            h.frames(160)
            assertEquals(0f, drag.value, 0.001f)
            assertEquals(0f, drag.targetValue, 0f)
            assertEquals(1f, drag.scaleX, 0.001f)
            assertEquals(1f, drag.scaleY, 0.001f)
        } finally { h.job.cancel() }
    }

    @Test fun previousReleaseCannotShrinkNewGesture() {
        val h = Harness()
        try {
            val drag = h.drag()
            drag.animateToValue(2f)
            h.frames(2)
            drag.press()
            h.frames(90)
            assertEquals(1f, drag.pressProgress, 0.001f)
            assertEquals(78f / 56f, drag.scaleX, 0.001f)
            drag.release()
            h.frames(90)
            assertEquals(0f, drag.pressProgress, 0.001f)
        } finally { h.job.cancel() }
    }

    @Test fun disabledMotionSettlesWithoutScaleAnimation() {
        val h = Harness()
        try {
            val drag = h.drag(disabled = true)
            drag.animateToValue(2f)
            assertEquals(2f, drag.value, 0f)
            assertEquals(1f, drag.scaleX, 0f)
        } finally { h.job.cancel() }
    }

    @Test fun fingerSamplesAreVisibleImmediatelyWithoutAFrameOrCoroutine() {
        val h = Harness()
        try {
            val drag = h.drag()
            drag.animateToValue(2f)
            h.frames(4)
            drag.dragTo(0.75f, 1_000_000_000L)
            assertEquals(0.75f, drag.value, 0f)
            drag.dragTo(0.25f, 1_008_333_333L)
            assertEquals(0.25f, drag.value, 0f)
            assertEquals(0.25f, drag.targetValue, 0f)
            h.frames(10)
            assertEquals(0.25f, drag.value, 0f)
            drag.updateValue(0f)
            assertEquals(0.25f, drag.value, 0f)
            h.frames(90)
            assertEquals(0f, drag.value, 0.001f)
        } finally { h.job.cancel() }
    }
}
