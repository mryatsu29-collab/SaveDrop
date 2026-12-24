package com.angel.savedrop.data

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class YouTubeDownloaderTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun selectsFinalVideoAndIgnoresUnmergedStreamsAndPartialFiles() {
        val stage = temporaryFolder.newFolder()
        File(stage, "download.f137.mp4").writeText("video track")
        File(stage, "download.f140.m4a").writeText("audio track")
        File(stage, "download.mp4.part").writeText("partial")
        assertNull(YouTubeDownloader.locateOutputFile(stage, MediaType.VIDEO))

        val finalVideo = File(stage, "download.mkv").apply { writeText("muxed video") }
        assertEquals(finalVideo, YouTubeDownloader.locateOutputFile(stage, MediaType.VIDEO))
    }

    @Test
    fun audioNeedsANonemptyM4aOutput() {
        val stage = temporaryFolder.newFolder()
        File(stage, "download.webm").writeText("source audio")
        val finalAudio = File(stage, "download.m4a").apply { createNewFile() }
        assertNull(YouTubeDownloader.locateOutputFile(stage, MediaType.AUDIO))

        finalAudio.writeText("converted audio")
        assertEquals(finalAudio, YouTubeDownloader.locateOutputFile(stage, MediaType.AUDIO))
    }

    @Test
    fun probesAlternateFormatsAfterFormatOrMediaAccessErrors() {
        assertTrue(YouTubeEngine.shouldCheckAlternateFormats(Exception("HTTP Error 403: Forbidden")))
        assertTrue(YouTubeEngine.shouldCheckAlternateFormats(Exception("Requested format is not available")))
        assertFalse(YouTubeEngine.shouldCheckAlternateFormats(Exception("Sign in to confirm your age")))
        assertFalse(YouTubeEngine.shouldCheckAlternateFormats(Exception("No space left on device")))
    }
}
