package com.angel.savedrop.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SocialVideoApiTest {
    private val api = SocialVideoApi()

    @Test
    fun normalizesXAndTwitterLinks() {
        assertEquals(
            "https://x.com/usuario/status/1234567890123456789",
            api.normalizeUrl("https://x.com/usuario/status/1234567890123456789?s=20"),
        )
        assertEquals(
            "https://x.com/usuario/status/1234567890123456789",
            api.normalizeUrl("https://twitter.com/usuario/status/1234567890123456789/video/1"),
        )
    }

    @Test
    fun acceptsXSystemAndShortLinks() {
        assertEquals(
            "https://x.com/i/status/1234567890123456789",
            api.normalizeUrl("https://x.com/i/web/status/1234567890123456789"),
        )
        assertEquals("https://t.co/abc123", api.normalizeUrl("https://t.co/abc123"))
    }

    @Test
    fun extractsSupportedLinkFromSharedText() {
        assertEquals(
            "https://x.com/usuario/status/1234567890123456789",
            api.normalizeUrl(
                "Mira esta publicación en X https://x.com/usuario/status/1234567890123456789?s=20",
            ),
        )
        assertEquals(
            "https://vm.tiktok.com/ZM123/",
            api.normalizeUrl("Mira este video de TikTok https://vm.tiktok.com/ZM123/"),
        )
        assertEquals(
            "https://x.com/usuario/status/1234567890123456789",
            api.normalizeUrl(
                "Ayuda https://example.com/compartir y video https://x.com/usuario/status/1234567890123456789.",
            ),
        )
        assertEquals(
            "https://vm.tiktok.com/ZM123/",
            api.normalizeUrl("Mira este video: vm.tiktok.com/ZM123/"),
        )
    }

    @Test
    fun keepsSupportedTikTokLinks() {
        assertEquals(
            "https://www.tiktok.com/@usuario/video/1234567890",
            api.normalizeUrl("https://www.tiktok.com/@usuario/video/1234567890"),
        )
    }

    @Test
    fun rejectsUnsupportedOrNonStatusLinks() {
        assertThrows(IllegalArgumentException::class.java) {
            api.normalizeUrl("https://example.com/video")
        }
        assertThrows(IllegalArgumentException::class.java) {
            api.normalizeUrl("https://x.com/home")
        }
    }
}
