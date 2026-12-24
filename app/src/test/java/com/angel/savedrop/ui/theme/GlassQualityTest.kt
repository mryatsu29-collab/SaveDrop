package com.angel.savedrop.ui.theme

import com.angel.savedrop.performance.DeviceTier
import org.junit.Assert.*
import org.junit.Test

class GlassQualityTest {
    @Test fun explicitUltraSurvivesPowerSaveAndSevereHeat() {
        assertEquals(LiquidGlassQuality.ULTRA, resolveGlassQuality(
            LiquidGlassQuality.ULTRA, LiquidGlassQuality.POWER_SAVER,
            36, false, DeviceTier.HIGH, saving = true, thermal = 3, reduceEffects = false))
    }
    @Test fun automaticAndCriticalHeatStillHaveLimits() {
        assertEquals(LiquidGlassQuality.BALANCED, resolveGlassQuality(
            LiquidGlassQuality.AUTO, LiquidGlassQuality.ULTRA,
            36, false, DeviceTier.HIGH, saving = false, thermal = 3, reduceEffects = false))
        assertEquals(LiquidGlassQuality.BALANCED, resolveGlassQuality(
            LiquidGlassQuality.ULTRA, LiquidGlassQuality.ULTRA,
            36, false, DeviceTier.HIGH, saving = false, thermal = 4, reduceEffects = false))
        assertEquals(LiquidGlassQuality.BALANCED, resolveGlassQuality(
            LiquidGlassQuality.ULTRA, LiquidGlassQuality.ULTRA,
            32, false, DeviceTier.HIGH, saving = false, thermal = 0, reduceEffects = false))
    }
    @Test fun defaultIsAutomatic() { assertEquals(LiquidGlassQuality.AUTO, VisualSettings().quality) }
    @Test fun compatibilityCaps() {
        assertEquals(LiquidGlassQuality.POWER_SAVER, qualityCeiling(29, false, DeviceTier.HIGH))
        assertEquals(LiquidGlassQuality.POWER_SAVER, qualityCeiling(36, true, DeviceTier.HIGH))
        assertEquals(LiquidGlassQuality.BALANCED, qualityCeiling(32, false, DeviceTier.HIGH))
        assertEquals(LiquidGlassQuality.ULTRA, qualityCeiling(33, false, DeviceTier.HIGH))
    }
    @Test fun profilesHaveRealDifferentCosts() {
        val medium = glassBudget(LiquidGlassQuality.BALANCED)
        val high = glassBudget(LiquidGlassQuality.HIGH)
        val ultra = glassBudget(LiquidGlassQuality.ULTRA)
        assertEquals(0f, medium.dispersion)
        assertTrue(high.detail < ultra.detail)
        assertTrue(high.blurCap < ultra.blurCap)
        assertTrue(high.lens < ultra.lens)
        assertTrue(high.glowRings < ultra.glowRings)
    }
    @Test fun downshiftNeedsSustainedJank() {
        val g = GlassQualityGovernor(LiquidGlassQuality.ULTRA)
        repeat(120) { g.sample(30_000_000, 16_666_667) }
        assertEquals(LiquidGlassQuality.HIGH, g.quality)
        repeat(120) { g.sample(30_000_000, 16_666_667) }
        assertEquals(LiquidGlassQuality.BALANCED, g.quality)
    }
    @Test fun recoveryIsConservativeAndCapped() {
        val g = GlassQualityGovernor(LiquidGlassQuality.HIGH)
        repeat(240) { g.sample(30_000_000, 16_666_667) }
        repeat(840) { g.sample(6_000_000, 16_666_667) }
        assertEquals(LiquidGlassQuality.BALANCED, g.quality)
        repeat(120) { g.sample(6_000_000, 16_666_667) }
        assertEquals(LiquidGlassQuality.HIGH, g.quality)
        repeat(1200) { g.sample(6_000_000, 16_666_667) }
        assertEquals(LiquidGlassQuality.HIGH, g.quality)
    }
    @Test fun honors120HzBudgetAndIgnoresInvalidMetrics() {
        val g = GlassQualityGovernor(LiquidGlassQuality.HIGH)
        repeat(240) { g.sample(11_000_000, 8_333_333) }
        assertEquals(LiquidGlassQuality.BALANCED, g.quality)
        repeat(500) { g.sample(-1, 0) }
        assertEquals(LiquidGlassQuality.BALANCED, g.quality)
    }
    @Test fun newInputsAreFiniteAndClamped() {
        val s = VisualSettings(illumination = Float.NaN, reflections = 20f, shadows = -2f).normalized()
        assertEquals(0.8f, s.illumination)
        assertEquals(1f, s.reflections)
        assertEquals(0f, s.shadows)
    }
}
