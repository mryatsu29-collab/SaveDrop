package com.angel.savedrop.ui.motion

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class NavigationLensPoseTest {
    @Test fun preservesOriginalDragExactly() {
        for (position in listOf(-0.1f, 0f, 0.7f, 1f, 2f, 2.1f)) {
            for (velocity in listOf(-12f, 0f, 7f, 12f)) {
                val p = navigationLensPose(position, velocity, 1f, true)
                val flow = velocity / 12f
                val edge = (abs(position - position.coerceIn(0f, 2f)) / 0.10f).coerceIn(0f, 1f)
                assertEquals(1f + 0.24f + abs(flow) * 0.16f - edge * 0.08f, p.scaleX, 0.00001f)
                assertEquals(1f + 0.34f - abs(flow) * 0.08f + edge * 0.08f, p.scaleY, 0.00001f)
                assertEquals(-flow * 2.5f, p.rotation, 0f)
            }
        }
    }
    @Test fun restingLensRemainsAtSelectedTab() {
        for (i in 0..2) {
            val p = navigationLensPose(i.toFloat(), 0f, 0f, true)
            assertEquals(i.toFloat(), p.position, 0f)
            assertEquals(1f, p.scaleX, 0f)
            assertEquals(1f, p.scaleY, 0f)
        }
    }
    @Test fun reducedMotionKeepsUnstretchedGeometry() {
        val p = navigationLensPose(1f, 12f, 1f, false)
        assertEquals(1f, p.scaleX, 0f)
        assertEquals(1f, p.scaleY, 0f)
        assertEquals(0f, p.rotation, 0f)
    }
}
