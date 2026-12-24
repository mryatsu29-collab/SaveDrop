package com.angel.savedrop.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TikWmApiTest {
    private val api = TikWmApi()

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
