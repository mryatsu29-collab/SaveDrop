package com.angel.savedrop.ui.theme

import com.angel.savedrop.ui.motion.MotionPreference
import org.junit.Assert.assertEquals
import org.junit.Test

class VisualSettingsTest {
    @Test fun nonFiniteInputsNeverReachTheShader() {
        val settings = VisualSettings(quality = LiquidGlassQuality.HIGH,
            blur = Float.NaN, refraction = Float.POSITIVE_INFINITY,
            transparency = Float.NEGATIVE_INFINITY).normalized()
        assertEquals(0.32f, settings.blur)
        assertEquals(0.82f, settings.refraction)
        assertEquals(0.82f, settings.transparency)
    }
    @Test
    fun normalizedClampsShaderInputsToSafeRanges() {
        val result = VisualSettings(
            quality = LiquidGlassQuality.HIGH,
            blur = -2f,
            refraction = 3f,
            transparency = 0.2f,
            reduceEffects = true,
            motionPreference = MotionPreference.REDUCED,
        ).normalized()

        assertEquals(0f, result.blur)
        assertEquals(1f, result.refraction)
        assertEquals(0.50f, result.transparency)
        assertEquals(LiquidGlassQuality.HIGH, result.quality)
        assertEquals(MotionPreference.REDUCED, result.motionPreference)
    }
}
