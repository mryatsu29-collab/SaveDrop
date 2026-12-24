package com.angel.savedrop.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FileNameSanitizerTest {
    @Test
    fun removesUnsafeCharacters() {
        assertEquals("video_123-testmp4", FileNameSanitizer.sanitize(" video_123-test?.mp4 "))
    }

    @Test
    fun usesFallbackWhenNothingSafeRemains() {
        assertEquals("media", FileNameSanitizer.sanitize("🔥🔥"))
    }

    @Test
    fun limitsLength() {
        assertTrue(FileNameSanitizer.sanitize("a".repeat(100)).length <= 64)
    }
}
