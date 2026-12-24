package com.angel.savedrop.data

import android.content.Context
import com.yausername.youtubedl_android.mapper.VideoFormat
import com.yausername.youtubedl_android.mapper.VideoInfo
import java.net.URI
import kotlin.math.roundToLong

/**
 * Resolves metadata and available stream qualities for YouTube URLs using `YouTubeEngine`.
 * URL validation/normalization are pure Kotlin and work without an Android `Context`.
 */
class YouTubeVideoApi(
    private val contextProvider: (() -> Context)? = null,
) : VideoMetadataSource {

    constructor(context: Context) : this({ context.applicationContext })

    override val platform: SourcePlatform = SourcePlatform.YOUTUBE

    override fun supports(uri: URI): Boolean {
        val host = uri.host?.lowercase()?.removePrefix("www.") ?: return false
        return host in YOUTUBE_HOSTS
    }

    override fun normalizeUrl(rawValue: String): String {
        val uri = try {
            URI(rawValue.trim())
        } catch (_: Exception) {
            throw IllegalArgumentException("Ese enlace de YouTube no es válido.")
        }
        if (!uri.scheme.equals("https", ignoreCase = true) || !supports(uri)) {
            throw IllegalArgumentException("Usa un enlace válido de YouTube.")
        }
        val videoId = extractVideoId(uri)
            ?: throw IllegalArgumentException("Usa el enlace directo de un video, Short o directo de YouTube.")
        return canonicalUrl(videoId)
    }

    override suspend fun fetchVideo(sourceUrl: String): VideoData {
        val normalized = normalizeUrl(sourceUrl)
        val context = contextProvider?.invoke()
            ?: throw IllegalStateException("Se requiere un contexto Android para analizar YouTube.")
        val info = YouTubeEngine.fetchVideoInfo(context, normalized)
        return toVideoData(normalized, info)
    }

    private fun toVideoData(normalizedUrl: String, info: VideoInfo): VideoData {
        val videoId = info.id?.takeIf { VALID_ID_PATTERN.matches(it) }
            ?: extractVideoId(URI(normalizedUrl))
            ?: "youtube"
        val title = info.fulltitle?.trim()?.takeIf { it.isNotBlank() }
            ?: info.title?.trim()?.takeIf { it.isNotBlank() }
            ?: "Video de YouTube"
        val coverUrl = selectBestThumbnail(info)
        val qualityOptions = buildQualityOptions(info.formats, info.duration.coerceAtLeast(0))

        return VideoData(
            id = videoId,
            sourceUrl = normalizedUrl,
            title = title,
            coverUrl = coverUrl,
            videoUrl = normalizedUrl,
            audioUrl = normalizedUrl,
            durationSeconds = info.duration.coerceAtLeast(0),
            region = "",
            author = Author(
                nickname = info.uploader?.trim().orEmpty(),
                uniqueId = info.uploaderId?.trim()?.removePrefix("@").orEmpty(),
                avatarUrl = "",
            ),
            stats = VideoStats(
                plays = info.viewCount?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
                likes = info.likeCount?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
            ),
            platform = SourcePlatform.YOUTUBE,
            qualityOptions = qualityOptions,
        )
    }

    private fun selectBestThumbnail(info: VideoInfo): String {
        val direct = info.thumbnail?.trim().orEmpty()
        val candidate = if (direct.isNotBlank()) {
            direct
        } else {
            info.thumbnails.orEmpty()
                .asReversed()
                .firstOrNull { !it.url.isNullOrBlank() }
                ?.url
                ?.trim()
                .orEmpty()
        }
        return when {
            candidate.startsWith("https://", ignoreCase = true) -> candidate
            candidate.startsWith("http://", ignoreCase = true) -> "https://${candidate.substring(7)}"
            else -> ""
        }
    }

    companion object {
        private val VALID_ID_PATTERN = Regex("^[A-Za-z0-9_-]{11}$")
        private val YOUTUBE_HOSTS = setOf(
            "youtube.com",
            "m.youtube.com",
            "music.youtube.com",
            "youtube-nocookie.com",
            "youtu.be",
        )
        private val STANDARD_TIERS = listOf(2160, 1440, 1080, 720, 480, 360)

        fun isYouTubeUrl(url: String): Boolean {
            val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return false
            val host = uri.host?.lowercase()?.removePrefix("www.") ?: return false
            return host in YOUTUBE_HOSTS
        }

        fun canonicalUrl(videoId: String): String = "https://www.youtube.com/watch?v=$videoId"

        fun extractVideoId(uri: URI): String? {
            val host = uri.host?.lowercase()?.removePrefix("www.") ?: return null
            if (host !in YOUTUBE_HOSTS) return null

            val segments = uri.path.orEmpty()
                .split('/')
                .filter { it.isNotBlank() }

            val candidate = when {
                host == "youtu.be" -> segments.firstOrNull()
                segments.firstOrNull() in setOf("shorts", "live", "embed", "v") -> segments.getOrNull(1)
                segments.firstOrNull().equals("watch", ignoreCase = true) || segments.isEmpty() ->
                    queryParam(uri.rawQuery, "v") ?: segments.getOrNull(1)
                else -> queryParam(uri.rawQuery, "v")
            }

            return candidate?.takeIf { VALID_ID_PATTERN.matches(it) }
        }

        private fun queryParam(rawQuery: String?, key: String): String? {
            if (rawQuery.isNullOrBlank()) return null
            for (pair in rawQuery.split('&')) {
                val eq = pair.indexOf('=')
                if (eq <= 0) continue
                if (pair.substring(0, eq) == key) {
                    return pair.substring(eq + 1).ifBlank { null }
                }
            }
            return null
        }

        fun buildQualityOptions(
            formats: List<VideoFormat>?,
            durationSeconds: Int = 0,
        ): List<MediaQualityOption> {
            val safeFormats = formats.orEmpty()
            val videoStreams = safeFormats.filter { format ->
                val vcodec = format.vcodec.orEmpty()
                format.height >= 144 && (vcodec.isNotBlank() && vcodec != "none")
            }
            val bestAudio = safeFormats
                .filter { format ->
                    val acodec = format.acodec.orEmpty()
                    val vcodec = format.vcodec.orEmpty()
                    (vcodec.isBlank() || vcodec == "none") && acodec.isNotBlank() && acodec != "none"
                }
                .maxByOrNull { maxOf(it.abr, it.tbr) }

            val bestAudioBytes = estimateFormatBytes(bestAudio, durationSeconds)

            if (videoStreams.isEmpty()) {
                return listOf(1080, 720, 480, 360).map { tier ->
                    MediaQualityOption(
                        id = "yt_$tier",
                        label = qualityTitle(tier),
                        detail = "MP4",
                        formatSelector = selectorForHeight(tier, preferAvc = tier <= 1080),
                        maxHeight = tier,
                    )
                }
            }

            fun shortSideOf(format: VideoFormat): Int {
                return if (format.width > 0 && format.height > 0) {
                    minOf(format.width, format.height)
                } else {
                    format.height
                }
            }

            val tierOptions = STANDARD_TIERS.mapNotNull { tier ->
                val matchingVideo = videoStreams
                    .filter { kotlin.math.abs(shortSideOf(it) - tier) <= 40 }
                    .maxWithOrNull(compareBy<VideoFormat> { shortSideOf(it) }.thenBy { it.tbr })
                    ?: return@mapNotNull null
                val selectorHeight = maxOf(matchingVideo.height, tier)
                val videoBytes = estimateFormatBytes(matchingVideo, durationSeconds)
                val totalBytes = if (videoBytes > 0L) videoBytes + bestAudioBytes else 0L
                MediaQualityOption(
                    id = "yt_$tier",
                    label = qualityTitle(tier),
                    detail = buildQualityDetail(matchingVideo, totalBytes),
                    formatSelector = selectorForHeight(selectorHeight, preferAvc = tier <= 1080),
                    maxHeight = tier,
                )
            }

            if (tierOptions.isNotEmpty()) {
                return tierOptions.take(5)
            }

            return videoStreams
                .groupBy(::shortSideOf)
                .entries
                .sortedByDescending { it.key }
                .take(5)
                .map { (shortSide, streams) ->
                    val matchingVideo = streams.maxByOrNull { it.tbr }
                    val selectorHeight = matchingVideo?.height ?: shortSide
                    val videoBytes = estimateFormatBytes(matchingVideo, durationSeconds)
                    val totalBytes = if (videoBytes > 0L) videoBytes + bestAudioBytes else 0L
                    MediaQualityOption(
                        id = "yt_$shortSide",
                        label = qualityTitle(shortSide),
                        detail = buildQualityDetail(matchingVideo, totalBytes),
                        formatSelector = selectorForHeight(selectorHeight, preferAvc = shortSide <= 1080),
                        maxHeight = shortSide,
                    )
                }
        }

        internal fun selectorForHeight(maxHeight: Int, preferAvc: Boolean = maxHeight <= 1080): String {
            return if (preferAvc) {
                "bv*[height<=$maxHeight][vcodec^=avc]+ba[acodec^=mp4a]/bv*[height<=$maxHeight]+ba/b[height<=$maxHeight]/bv*+ba/b"
            } else {
                "bv*[height<=$maxHeight]+ba/b[height<=$maxHeight]/bv*+ba/b"
            }
        }

        private fun qualityTitle(height: Int): String = when {
            height >= 2160 -> "2160p · 4K"
            height >= 1440 -> "1440p · QHD"
            height >= 1080 -> "1080p · Full HD"
            height >= 720 -> "720p · HD"
            height >= 480 -> "480p · SD"
            else -> "${height}p"
        }

        private fun buildQualityDetail(format: VideoFormat?, estimatedBytes: Long): String {
            val parts = mutableListOf<String>()
            if (format != null && format.fps >= 50) {
                parts += "${format.fps} fps"
            }
            if (estimatedBytes > 0L) {
                parts += "~${formatApproxSize(estimatedBytes)}"
            } else {
                parts += "MP4"
            }
            return parts.joinToString(" · ")
        }

        private fun estimateFormatBytes(format: VideoFormat?, durationSeconds: Int): Long {
            if (format == null) return 0L
            if (format.fileSize > 0L) return format.fileSize
            if (format.fileSizeApproximate > 0L) return format.fileSizeApproximate
            if (format.tbr > 0 && durationSeconds > 0) {
                return ((format.tbr.toDouble() * 1_000.0 / 8.0) * durationSeconds).roundToLong()
            }
            return 0L
        }

        private fun formatApproxSize(bytes: Long): String {
            val mb = bytes / (1024.0 * 1024.0)
            return if (mb >= 1024.0) {
                String.format(java.util.Locale.US, "%.1f GB", mb / 1024.0)
            } else {
                String.format(java.util.Locale.US, "%.0f MB", mb.coerceAtLeast(1.0))
            }
        }
    }
}
