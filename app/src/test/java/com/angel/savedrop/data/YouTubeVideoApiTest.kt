package com.angel.savedrop.data

import com.yausername.youtubedl_android.mapper.VideoFormat
import java.net.URI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeVideoApiTest {
    private val api = YouTubeVideoApi()

    @Test
    fun supportsAndNormalizesSupportedYouTubeUrls() {
        val canonical = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"
        val inputs = listOf(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            "https://m.youtube.com/watch?v=dQw4w9WgXcQ&t=42",
            "https://youtu.be/dQw4w9WgXcQ?si=abc123",
            "https://www.youtube.com/shorts/dQw4w9WgXcQ",
            "https://www.youtube.com/live/dQw4w9WgXcQ",
            "https://www.youtube.com/embed/dQw4w9WgXcQ",
            "https://www.youtube.com/v/dQw4w9WgXcQ",
            "https://music.youtube.com/watch?v=dQw4w9WgXcQ",
            "https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ",
        )

        for (raw in inputs) {
            assertTrue("Expected supports($raw)", api.supports(URI(raw)))
            assertEquals("Expected canonical URL for $raw", canonical, api.normalizeUrl(raw))
        }
    }

    @Test
    fun rejectsChannelPlaylistHomeAndForeignUrls() {
        assertFalse(api.supports(URI("https://example.com/watch?v=dQw4w9WgXcQ")))

        val invalid = listOf(
            "https://www.youtube.com/@channel",
            "https://www.youtube.com/playlist?list=PL1234567890",
            "https://www.youtube.com/",
            "https://example.com/watch?v=dQw4w9WgXcQ",
        )
        for (raw in invalid) {
            assertThrows(IllegalArgumentException::class.java) {
                api.normalizeUrl(raw)
            }
        }
    }

    @Test
    fun buildQualityOptionsOrdersHorizontalStreamsAndPreservesFpsDetail() {
        val formats = listOf(
            makeFormat(width = 1280, height = 720, vcodec = "avc1", tbr = 2200, fps = 30),
            makeFormat(width = 3840, height = 2160, vcodec = "vp9", tbr = 15000, fps = 30),
            makeFormat(width = 1920, height = 1080, vcodec = "avc1", tbr = 5400, fps = 60, fileSize = 50L * 1024L * 1024L),
            makeFormat(width = 0, height = 0, vcodec = "none", acodec = "mp4a.40.2", abr = 128, tbr = 128, fileSize = 4L * 1024L * 1024L),
        )

        val options = YouTubeVideoApi.buildQualityOptions(formats, durationSeconds = 180)
        assertEquals(listOf("yt_2160", "yt_1080", "yt_720"), options.map { it.id })
        assertEquals("2160p · 4K", options[0].label)
        assertEquals("1080p · Full HD", options[1].label)
        assertEquals("720p · HD", options[2].label)
        assertTrue(options[1].detail.contains("60 fps"))
        assertTrue(options[1].detail.contains("54 MB"))
    }

    @Test
    fun buildQualityOptionsClassifiesVerticalShortsByShortSideWithFullHeightSelector() {
        val formats = listOf(
            makeFormat(width = 1080, height = 1920, vcodec = "avc1", tbr = 4200, fps = 60),
            makeFormat(width = 720, height = 1280, vcodec = "avc1", tbr = 2000, fps = 30),
            makeFormat(width = 0, height = 0, vcodec = "none", acodec = "mp4a.40.2", abr = 128),
        )

        val options = YouTubeVideoApi.buildQualityOptions(formats, durationSeconds = 30)
        assertEquals(listOf("yt_1080", "yt_720"), options.map { it.id })
        val fullHd = options.first { it.id == "yt_1080" }
        assertTrue(
            "Expected Shorts selector height<=1920, got: ${fullHd.formatSelector}",
            fullHd.formatSelector.contains("height<=1920"),
        )
        assertFalse(fullHd.formatSelector.contains("height<=1080"))
    }

    @Test
    fun buildQualityOptionsOmitsUnbackedStandardTiersOnSparseStreams() {
        val formats = listOf(
            makeFormat(width = 1280, height = 720, vcodec = "avc1", tbr = 2100),
            makeFormat(width = 640, height = 360, vcodec = "avc1", tbr = 700),
        )

        val options = YouTubeVideoApi.buildQualityOptions(formats, durationSeconds = 60)
        assertEquals(listOf("yt_720", "yt_360"), options.map { it.id })
        assertFalse(options.any { it.id == "yt_480" })
    }

    private fun makeFormat(
        width: Int = 0,
        height: Int = 0,
        vcodec: String? = "avc1",
        acodec: String? = "none",
        tbr: Int = 0,
        abr: Int = 0,
        fps: Int = 30,
        fileSize: Long = 0L,
        fileSizeApproximate: Long = 0L,
        ext: String? = "mp4",
        url: String? = "https://example.invalid/stream",
    ): VideoFormat = VideoFormat().also { fmt ->
        setField(fmt, "width", width)
        setField(fmt, "height", height)
        setField(fmt, "vcodec", vcodec)
        setField(fmt, "acodec", acodec)
        setField(fmt, "tbr", tbr)
        setField(fmt, "abr", abr)
        setField(fmt, "fps", fps)
        setField(fmt, "fileSize", fileSize)
        setField(fmt, "fileSizeApproximate", fileSizeApproximate)
        setField(fmt, "ext", ext)
        setField(fmt, "url", url)
    }

    private fun setField(target: Any, name: String, value: Any?) {
        val field = VideoFormat::class.java.getDeclaredField(name)
        field.isAccessible = true
        field.set(target, value)
    }
}
