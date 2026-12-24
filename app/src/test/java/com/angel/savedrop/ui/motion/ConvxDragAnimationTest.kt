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

    @Test fun releaseAndSnapValueResetVelocityAndDecayReducesVelocity() {
        val h = Harness()
        try {
            val drag = h.drag()
            drag.press()
            drag.dragTo(0.2f, 1_000_000_000L)
            drag.dragTo(1.4f, 1_032_000_000L)
            assertTrue("Expected positive drag velocity", drag.velocity > 0f)

            val peaked = drag.velocity
            h.frames(30)
            assertTrue(
                "Expected frame-clock exponential decay (peaked=$peaked, now=${drag.velocity})",
                kotlin.math.abs(drag.velocity) < kotlin.math.abs(peaked),
            )

            drag.dragTo(1.8f, 2_000_000_000L)
            assertTrue(drag.velocity != 0f)
            drag.release()
            assertEquals(0f, drag.velocity, 0f)

            drag.press()
            drag.dragTo(0.5f, 3_000_000_000L)
            drag.dragTo(1.5f, 3_020_000_000L)
            assertTrue(drag.velocity != 0f)
            h.scope.launch { drag.snapValue(1.0f) }
            assertEquals(1.0f, drag.value, 0f)
            assertEquals(0f, drag.velocity, 0f)
        } finally { h.job.cancel() }
    }

    @Test fun overdragProducesBoundedOverscrollAndSpringsBackOnRelease() {
        val h = Harness()
        try {
            val drag = h.drag()
            drag.press()
            drag.dragTo(3.5f, 1_000_000_000L)
            assertTrue("Expected positive overscroll, got ${drag.overscroll}", drag.overscroll > 0f && drag.overscroll <= 0.08f)
            assertEquals(2f, drag.value, 0f)

            drag.dragTo(-1.0f, 1_016_666_667L)
            assertTrue("Expected negative overscroll, got ${drag.overscroll}", drag.overscroll < 0f && drag.overscroll >= -0.08f)
            assertEquals(0f, drag.value, 0f)

            drag.release()
            h.frames(90)
            assertEquals(0f, drag.overscroll, 0.001f)
        } finally { h.job.cancel() }
    }
}
