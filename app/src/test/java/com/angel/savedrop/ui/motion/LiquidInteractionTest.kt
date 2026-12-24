package com.angel.savedrop.ui.motion

import org.junit.Assert.*
import org.junit.Test

class LiquidInteractionTest {
    @Test fun menuReturnsExactlyToItsMeasuredButton() {
        val b = menuMorphBounds(220f, 12f, 268f, 60f, 280f, 450f, 0f, 6f)
        assertEquals(MorphBounds(220f, 12f, 268f, 60f), b)
        assertEquals(b, menuMorphBounds(220f, 12f, 268f, 60f, 280f, 450f, -0.08f, 6f))
        assertEquals(24f, menuMorphRadius(48f, 20f, 0f), 0f)
    }
    @Test fun menuFinishesAtExactPanelBounds() {
        assertEquals(MorphBounds(0f, 0f, 280f, 450f), menuMorphBounds(220f, 12f, 268f, 60f, 280f, 450f, 1f, 6f))
        assertEquals(20f, menuMorphRadius(48f, 20f, 1f), 0f)
    }
    @Test fun menuOvershootStaysInsideReservedInset() {
        val b = menuMorphBounds(220f, 12f, 268f, 60f, 280f, 450f, 1.8f, 6f)
        assertTrue(b.left >= -6f && b.top >= -6f)
        assertTrue(b.right <= 286f && b.bottom <= 456f)
    }
    @Test fun menuGeometryIsReversibleWithoutChangingOrigin() {
        val opening = (0..100).map { menuMorphBounds(10f, 380f, 58f, 428f, 280f, 450f, it / 100f, 6f) }
        val closing = (100 downTo 0).map { menuMorphBounds(10f, 380f, 58f, 428f, 280f, 450f, it / 100f, 6f) }
        assertEquals(opening, closing.reversed())
        assertTrue(opening.all { it.right > it.left && it.bottom > it.top })
    }
    @Test fun innerRangeTracksFingerExactly() {
        listOf(0f, 0.2f, 1f, 1.8f, 2f).forEach {
            assertEquals(it, resistedTabPosition(it), 0f)
        }
    }
    @Test fun edgesAreSoftBoundedAndSymmetric() {
        assertTrue(resistedTabPosition(-0.1f) < 0f)
        assertTrue(resistedTabPosition(2.1f) > 2f)
        assertTrue(resistedTabPosition(-1000f) > -0.101f)
        assertTrue(resistedTabPosition(1000f) < 2.101f)
        assertEquals(-resistedTabPosition(-0.5f), resistedTabPosition(2.5f) - 2f, 0.0001f)
    }
    @Test fun reversingRawDragUnwindsContinuously() {
        val samples = (0..100).map { resistedTabPosition(-1f + it / 100f) }
        assertTrue(samples.zipWithNext().all { it.first <= it.second })
        assertEquals(0f, samples.last(), 0f)
    }
    @Test fun iconInfluenceIsLocalContinuousAndSymmetric() {
        assertEquals(1f, liquidInfluence(0f), 0f)
        assertEquals(0f, liquidInfluence(1f), 0f)
        assertEquals(liquidInfluence(-0.3f), liquidInfluence(0.3f), 0f)
        assertTrue(liquidInfluence(0.1f) > liquidInfluence(0.5f))
    }
}
