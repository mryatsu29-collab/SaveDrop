package com.angel.savedrop.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TikWmApiTest {
    private val api = TikWmApi()

    @Test
    fun normalizeTikTokUrl_extractsHttpsLinkFromSharedText() {
        val normalized = api.normalizeTikTokUrl(
            "Mira este video: https://www.tiktok.com/@creator/video/12345?lang=es",
        )

        assertEquals(
            "https://www.tiktok.com/@creator/video/12345?lang=es",
            normalized,
        )
    }

    @Test
    fun normalizeTikTokUrl_acceptsShortTikTokHost() {
        assertEquals(
            "https://vm.tiktok.com/ZM123/",
            api.normalizeTikTokUrl("vm.tiktok.com/ZM123/"),
        )
    }

    @Test
    fun normalizeTikTokUrl_rejectsLookalikeAndInsecureHosts() {
        assertThrows(IllegalArgumentException::class.java) {
            api.normalizeTikTokUrl("https://tiktok.com.example.org/video/1")
        }
        assertThrows(IllegalArgumentException::class.java) {
            api.normalizeTikTokUrl("http://www.tiktok.com/@creator/video/1")
        }
    }

    @Test
    fun normalizeTikTokUrl_rejectsEmbeddedCredentials() {
        assertThrows(IllegalArgumentException::class.java) {
            api.normalizeTikTokUrl("https://name:secret@www.tiktok.com/video/1")
        }
    }
}
