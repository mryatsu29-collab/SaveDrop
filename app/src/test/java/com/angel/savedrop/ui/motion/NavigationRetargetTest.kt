package com.angel.savedrop.ui.motion

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Test

class NavigationRetargetTest {
    private val spec = MotionSpec(300, kind = MotionKind.SPRING,
        dampingRatio = 0.74f, stiffness = 620f)

    @Test fun homeHistoryHomeHistoryHomeKeepsVisualContinuity() {
        val engine = MotionEngineController()
        val indicator = MotionValue(0f, engine)
        for (target in listOf(1f, 0f, 1f, 0f)) {
            val position = indicator.value
            val velocity = indicator.velocity
            indicator.retargetTo(target, spec)
            assertEquals(position, indicator.value, 0f)
            assertEquals(velocity, indicator.velocity, 0f)
            repeat(3) {
                val before = indicator.value
                engine.advanceFrame(1f / 120f)
                assertTrue(indicator.value.isFinite())
                assertTrue(kotlin.math.abs(indicator.value - before) < 0.15f)
            }
        }
        repeat(180) { engine.advanceFrame(1f / 120f) }
        assertEquals(0f, indicator.value, 0.001f)
        assertEquals(0f, indicator.velocity, 0f)
        repeat(120) { engine.advanceFrame(1f / 60f) }
        assertEquals(0f, indicator.value, 0.001f) // No obsolete destination runs later.
        engine.cancelAll()
    }

    @Test fun repeatedTapsDoNotRestartSpring() {
        val engine = MotionEngineController()
        val tapped = MotionValue(0f, engine)
        val control = MotionValue(0f, engine)
        tapped.retargetTo(2f, spec)
        control.retargetTo(2f, spec)
        repeat(100) {
            tapped.retargetTo(2f, spec)
            engine.advanceFrame(0.016f)
            assertEquals(control.value, tapped.value, 0.00001f)
            assertEquals(control.velocity, tapped.velocity, 0.00001f)
        }
        engine.cancelAll()
    }

    @Test fun cancelledOldAwaiterCannotCancelNewDirectTarget() = runBlocking {
        val engine = MotionEngineController()
        val indicator = MotionValue(0f, engine)
        val old = launch(start = CoroutineStart.UNDISPATCHED) { indicator.animateTo(2f, spec) }
        engine.advanceFrame(0.04f)
        indicator.retargetTo(0f, spec)
        old.cancel()
        yield()
        assertTrue(old.isCancelled)
        repeat(90) { engine.advanceFrame(0.016f) }
        assertEquals(0f, indicator.value, 0.001f)
        engine.cancelAll()
    }

    @Test fun dragAndRapidTargetsShareOneContinuousPosition() {
        val engine = MotionEngineController()
        val indicator = MotionValue(0f, engine)
        indicator.dragTo(0.7f, 0.016f)
        indicator.releaseDrag(0.016f)
        for (target in listOf(1f, 2f, 0f, 2f, 1f)) {
            val before = indicator.value
            indicator.retargetTo(target, spec)
            assertEquals(before, indicator.value, 0f)
            engine.advanceFrame(0.008f)
        }
        repeat(180) { engine.advanceFrame(0.008f) }
        assertEquals(1f, indicator.value, 0.001f)
        engine.cancelAll()
    }

    @Test fun disabledMotionAppliesLatestTargetImmediately() {
        val engine = MotionEngineController(0f)
        val indicator = MotionValue(0f, engine)
        for (target in listOf(1f, 0f, 2f, 0f)) {
            indicator.retargetTo(target, spec)
            assertEquals(target, indicator.value, 0f)
        }
        engine.cancelAll()
    }
}
