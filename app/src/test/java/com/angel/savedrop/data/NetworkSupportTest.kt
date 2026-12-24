package com.angel.savedrop.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkSupportTest {
    @Test
    fun upgradesHttpAndRemovesFragment() {
        assertEquals(
            "https://cdn.example.com/media/video.mp4?x=1",
            NetworkSupport.normalizeHttpsUrl("http://cdn.example.com/media/video.mp4?x=1#share"),
        )
    }

    @Test
    fun rejectsCredentialsAndNonHttpSchemes() {
        assertTrue(NetworkSupport.normalizeHttpsUrl("https://user@cdn.example.com/file").isBlank())
        assertTrue(NetworkSupport.normalizeHttpsUrl("file:///sdcard/file.mp4").isBlank())
    }
}
