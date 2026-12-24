package com.angel.savedrop.ui.util

import org.junit.Assert.assertEquals
import org.junit.Test

class UiFormattersTest {
    @Test
    fun formatsLongDurations() {
        assertEquals("1:01:01", formatDuration(3_661))
    }

    @Test
    fun formatsCompactNumbers() {
        assertEquals("1.5K", compactNumber(1_500))
        assertEquals("2M", compactNumber(2_000_000))
    }

    @Test
    fun buildsInitials() {
        assertEquals("ÁB", initials("Árbol Blanco"))
    }
}
