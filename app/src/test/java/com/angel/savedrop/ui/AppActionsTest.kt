package com.angel.savedrop.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class AppActionsTest {
    @Test
    fun compactNumber_formatsCommonRanges() {
        assertEquals("999", compactNumber(999))
        assertEquals("1K", compactNumber(1_000))
        assertEquals("1.5M", compactNumber(1_500_000))
    }

    @Test
    fun formatDuration_handlesKnownAndUnknownDurations() {
        assertEquals("Duración variable", formatDuration(0))
        assertEquals("2:05", formatDuration(125))
        assertEquals("1:01:01", formatDuration(3_661))
    }

    @Test
    fun initials_limitsOutputToTwoWords() {
        assertEquals("AM", initials("Ana María López"))
        assertEquals("SD", initials("  "))
    }
}
