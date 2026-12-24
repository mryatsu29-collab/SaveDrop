package com.angel.savedrop.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TikTokUrlNormalizerTest {
    @Test
    fun normalizesShortTikTokLinkAndRemovesFragment() {
        assertEquals(
            "https://vm.tiktok.com/ZM123/?foo=bar",
            TikTokUrlNormalizer.normalize("Mira esto: http://vm.tiktok.com/ZM123/?foo=bar#share"),
        )
    }

    @Test
    fun acceptsCanonicalTikTokVideoUrl() {
        assertEquals(
            "https://www.tiktok.com/@creator/video/1234567890",
            TikTokUrlNormalizer.normalize("www.tiktok.com/@creator/video/1234567890"),
        )
    }

    @Test
    fun extractsBareTikTokLinkFromMessage() {
        assertEquals(
            "https://www.tiktok.com/@creator/video/42",
            TikTokUrlNormalizer.normalize("Checa esto www.tiktok.com/@creator/video/42 cuando puedas"),
        )
    }

    @Test
    fun rejectsDomainContainingTikTokAsOnlySubstring() {
        assertThrows(IllegalArgumentException::class.java) {
            TikTokUrlNormalizer.normalize("https://evil-tiktok.com/video/123")
        }
    }

    @Test
    fun rejectsLookalikeDomain() {
        assertThrows(IllegalArgumentException::class.java) {
            TikTokUrlNormalizer.normalize("https://tiktok.com.example.org/video/123")
        }
    }

    @Test
    fun rejectsUserInfoHostSpoofing() {
        assertThrows(IllegalArgumentException::class.java) {
            TikTokUrlNormalizer.normalize("https://tiktok.com@evil.example/video/123")
        }
    }
}
