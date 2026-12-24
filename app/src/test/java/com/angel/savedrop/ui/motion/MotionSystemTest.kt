package com.angel.savedrop.ui.motion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionSystemTest {
    @Test
    fun durations_arePositiveAndOrderedByEmphasis() {
        assertTrue(MotionTokens.Quick > 0)
        assertTrue(MotionTokens.Standard > MotionTokens.Quick)
        assertTrue(MotionTokens.Emphasized > MotionTokens.Standard)
    }

    @Test
    fun easingCurves_keepExactEndpoints() {
        MotionCurve.entries.forEach { curve ->
            val spec = motionTween(easing = curve)
            assertEquals(0f, evaluateMotionSpecForTest(spec, 0f), 0.0001f)
            assertEquals(1f, evaluateMotionSpecForTest(spec, 1f), 0.0001f)
        }
    }

    @Test
    fun inertia_isNormalizedAndMonotonic() {
        val spec = motionInertia(friction = 7.5f)
        val samples = (0..20).map { evaluateMotionSpecForTest(spec, it / 20f) }
        assertEquals(0f, samples.first(), 0.0001f)
        assertEquals(1f, samples.last(), 0.0001f)
        assertTrue(samples.zipWithNext().all { (left, right) -> right >= left })
    }

    @Test
    fun physicalSpring_startsAndSettlesAtExactEndpoints() {
        val spec = MotionSpec(
            durationMillis = 360,
            kind = MotionKind.SPRING,
            dampingRatio = 0.88f,
            stiffness = 420f,
        )
        assertEquals(0f, evaluateMotionSpecForTest(spec, 0f), 0.0001f)
        assertTrue(evaluateMotionSpecForTest(spec, 0.5f).isFinite())
        assertEquals(1f, evaluateMotionSpecForTest(spec, 1f), 0.0001f)
    }
}
