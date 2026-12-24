package com.angel.savedrop.ui.motion

import org.junit.Assert.*
import org.junit.Test

class FrameClockTest {
    private val spec = MotionSpec(300, kind = MotionKind.SPRING,
        dampingRatio = 0.74f, stiffness = 620f)

    @Test fun newTargetDoesNotInheritTimeSpentBuildingScreen() {
        val engine = MotionEngineController()
        val value = MotionValue(0f, engine)
        value.retargetTo(1f, spec)
        engine.advanceToFrame(1_000_000_000L)
        engine.advanceToFrame(1_040_000_000L)
        val position = value.value
        val velocity = value.velocity
        value.retargetTo(0f, spec)
        engine.advanceToFrame(1_250_000_000L) // Screen creation delayed the first new frame.
        assertEquals(position, value.value, 0.00001f)
        assertEquals(velocity, value.velocity, 0.00001f)
        engine.advanceToFrame(1_258_333_333L)
        assertTrue(kotlin.math.abs(value.value - position) < 0.1f)
        engine.cancelAll()
    }

    @Test fun irregularFrameCadenceDoesNotAlterTrajectory() {
        val engine = MotionEngineController()
        val steady = MotionValue(0f, engine)
        steady.retargetTo(2f, spec)
        engine.advanceToFrame(0L)
        for (ms in 10..100 step 10) engine.advanceToFrame(ms * 1_000_000L)
        val position = steady.value
        val velocity = steady.velocity
        val irregularEngine = MotionEngineController()
        val irregular = MotionValue(0f, irregularEngine)
        irregular.retargetTo(2f, spec)
        for (ms in listOf(0, 8, 21, 49, 58, 83, 100)) irregularEngine.advanceToFrame(ms * 1_000_000L)
        assertEquals(position, irregular.value, 0.00001f)
        assertEquals(velocity, irregular.velocity, 0.00001f)
        engine.cancelAll()
        irregularEngine.cancelAll()
    }

    @Test fun rapidReversalsAreContinuousAt60And90And120Hz() {
        for (hz in listOf(60, 90, 120)) {
            val engine = MotionEngineController()
            val value = MotionValue(0f, engine)
            var time = 0L
            val step = 1_000_000_000L / hz
            for (target in listOf(1f, 0f, 1f, 0f, 2f, 0f)) {
                val before = value.value
                value.retargetTo(target, spec)
                engine.advanceToFrame(time)
                assertEquals(before, value.value, 0.00001f)
                repeat(3) {
                    time += step
                    engine.advanceToFrame(time)
                    assertTrue(value.value.isFinite())
                }
            }
            repeat(hz * 2) { time += step; engine.advanceToFrame(time) }
            assertEquals(0f, value.value, 0.001f)
            assertEquals(0f, value.velocity, 0f)
            engine.cancelAll()
        }
    }
}
