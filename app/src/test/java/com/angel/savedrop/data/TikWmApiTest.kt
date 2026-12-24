package com.angel.savedrop.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TikWmApiTest {
    private val api = TikWmApi()

    @Test
    fun metadataEndpoint_requestsHdAndEncodesSourceParameters() {
        val endpoint = api.metadataEndpoint("https://www.tiktok.com/@creator/video/123?lang=es&x=1")
        assertEquals(
            "url=https%3A%2F%2Fwww.tiktok.com%2F%40creator%2Fvideo%2F123%3Flang%3Des%26x%3D1&hd=1",
            endpoint.query,
        )
    }

    @Test
    fun mediaSelection_keepsRelativeHdAheadOfAbsoluteSd() {
        assertEquals("https://www.tikwm.com/video/media/hdplay/123.mp4",
            api.firstSecureUrl("/video/media/hdplay/123.mp4", "https://cdn.example.com/sd.mp4"))
    }

    @Test
    fun mediaSelection_fallsBackWhenHdMissingOrUnsafe() {
        assertEquals("https://cdn.example.com/sd.mp4",
            api.firstSecureUrl("", "http://cdn.example.com/hd.mp4", "//cdn.example.com/sd.mp4"))
        assertEquals("", api.firstSecureUrl("https://user:secret@example.com/video.mp4", "null"))
    }

    @Test
    fun normalizeUrl_extractsHttpsLinkFromSharedText() {
        val normalized = api.normalizeUrl(
            "Mira este video: https://www.tiktok.com/@creator/video/12345?lang=es",
        )

        assertEquals(
            "https://www.tiktok.com/@creator/video/12345?lang=es",
            normalized,
        )
    }

    @Test
    fun normalizeUrl_acceptsShortTikTokHost() {
        assertEquals(
            "https://vm.tiktok.com/ZM123/",
            api.normalizeUrl("vm.tiktok.com/ZM123/"),
        )
    }

    @Test
    fun normalizeUrl_rejectsLookalikeAndInsecureHosts() {
        assertThrows(IllegalArgumentException::class.java) {
            api.normalizeUrl("https://tiktok.com.example.org/video/1")
        }
        assertThrows(IllegalArgumentException::class.java) {
            api.normalizeUrl("http://www.tiktok.com/@creator/video/1")
        }
    }

    @Test
    fun normalizeUrl_rejectsEmbeddedCredentials() {
        assertThrows(IllegalArgumentException::class.java) {
            api.normalizeUrl("https://name:secret@www.tiktok.com/video/1")
        }
    }
}
