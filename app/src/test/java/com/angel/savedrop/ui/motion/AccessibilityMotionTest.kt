package com.angel.savedrop.ui.motion

import org.junit.Assert.*
import org.junit.Test

class AccessibilityMotionTest {
    @Test fun disablingSystemAnimationsSettlesActiveSpringImmediately() {
        val engine = MotionEngineController()
        val v = MotionValue(0f, engine)
        val spec = MotionSpec(300, kind = MotionKind.SPRING, dampingRatio = 0.86f, stiffness = 780f)
        v.retargetTo(2f, spec)
        engine.advanceFrame(0.06f)
        engine.updateSystemScale(0f)
        assertEquals(2f, v.value, 0f)
        assertEquals(0f, v.velocity, 0f)
        v.retargetTo(0f, spec)
        assertEquals(0f, v.value, 0f)
        engine.cancelAll()
    }
    @Test fun reenablingMotionAllowsNewContinuousTransitions() {
        val engine = MotionEngineController(0f)
        val v = MotionValue(0f, engine)
        val spec = MotionSpec(300, kind = MotionKind.SPRING, dampingRatio = 0.86f, stiffness = 780f)
        v.retargetTo(1f, spec)
        engine.updateSystemScale(1f)
        v.retargetTo(0f, spec)
        assertEquals(1f, v.value, 0f)
        engine.advanceFrame(0.02f)
        assertTrue(v.value > 0f && v.value < 1f)
        engine.cancelAll()
    }
}
