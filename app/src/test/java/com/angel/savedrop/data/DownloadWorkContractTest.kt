package com.angel.savedrop.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadWorkContractTest {
    @Test
    fun downloadKey_stripsUnsafeCharactersAndRemainsStable() {
        val key = DownloadWorkContract.downloadKey(
            SourcePlatform.X,
            "1234/../../ video?",
            MediaType.VIDEO,
        )

        assertEquals("X:1234video:VIDEO", key)
        assertFalse(key.contains('/'))
    }

    @Test
    fun uniqueName_isSafeAndDeterministic() {
        val key = "TIKTOK:123456:VIDEO"
        val first = DownloadWorkContract.uniqueName(key)
        val second = DownloadWorkContract.uniqueName(key)

        assertEquals(first, second)
        assertTrue(first.startsWith("savedrop-download-"))
        assertFalse(first.contains(':'))
    }

    @Test
    fun downloadKey_supportsYouTubeDeterministically() {
        val key = DownloadWorkContract.downloadKey(
            SourcePlatform.YOUTUBE,
            "dQw4w9WgXcQ",
            MediaType.VIDEO,
        )

        assertEquals("YOUTUBE:dQw4w9WgXcQ:VIDEO", key)
        val first = DownloadWorkContract.uniqueName(key)
        val second = DownloadWorkContract.uniqueName(key)
        assertEquals(first, second)
        assertTrue(first.startsWith("savedrop-download-"))
    }
}
