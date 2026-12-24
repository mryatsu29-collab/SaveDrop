package com.angel.savedrop.data

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.withContext
import java.net.URI
import java.net.URL

interface VideoMetadataSource {
    val platform: SourcePlatform
    fun supports(uri: URI): Boolean
    fun normalizeUrl(rawValue: String): String
    suspend fun fetchVideo(sourceUrl: String): VideoData
}

/** Routes supported social links to the correct metadata resolver. */
class SocialVideoApi(
    private val sources: List<VideoMetadataSource> = listOf(
        TikWmApi(),
        TwitterVideoApi(),
        YouTubeVideoApi(),
    ),
) {
    constructor(context: Context) : this(
        sources = listOf(
            TikWmApi(),
            TwitterVideoApi(),
            YouTubeVideoApi(context),
        ),
    )

    fun normalizeUrl(rawValue: String): String {
        val candidate = extractCandidate(rawValue)
        val uri = parseHttpsUri(candidate)
        val host = uri.host?.lowercase().orEmpty()

        if (host == TCO_HOST) {
            require(uri.userInfo == null) { "Ese enlace corto contiene credenciales no permitidas." }
            return uri.normalize().toASCIIString()
        }

        val source = sources.firstOrNull { it.supports(uri) }
            ?: throw IllegalArgumentException("Usa un enlace de TikTok, X o YouTube.")
        return source.normalizeUrl(candidate)
    }

    suspend fun fetchVideo(sourceUrl: String, forceRefresh: Boolean = false): VideoData {
        val initialUri = parseHttpsUri(sourceUrl)
        val resolvedUrl = if (initialUri.host.equals(TCO_HOST, ignoreCase = true)) {
            resolveShortUrl(sourceUrl)
        } else {
            sourceUrl
        }

        val resolvedUri = parseHttpsUri(resolvedUrl)
        val source = sources.firstOrNull { it.supports(resolvedUri) }
            ?: throw IllegalArgumentException("El enlace corto no dirige a TikTok, X o YouTube.")
        val normalized = source.normalizeUrl(resolvedUrl)

        if (!forceRefresh) MetadataCache.get(normalized)?.let { return it }
        return source.fetchVideo(normalized).also { video -> MetadataCache.put(normalized, video) }
    }

    private fun extractCandidate(rawValue: String): String {
        val trimmed = rawValue.trim()
        if (trimmed.isBlank()) {
            throw IllegalArgumentException("Pega un enlace de TikTok, X o YouTube para continuar.")
        }

        val explicitLinks = URL_PATTERN.findAll(trimmed).map { it.value }.toList()
        val knownHostLinks = KNOWN_HOST_LINK_PATTERN.findAll(trimmed).map { it.value }.toList()
        val rawCandidates = (explicitLinks + knownHostLinks).distinct().ifEmpty {
            listOf(trimmed)
        }
        val candidates = rawCandidates.map(::normalizeCandidateSyntax)
        return candidates.firstOrNull(::isSupportedCandidate) ?: candidates.first()
    }

    private fun normalizeCandidateSyntax(value: String): String {
        val cleaned = value.trim().trimEnd(
            ')',
            ']',
            '}',
            '>',
            '"',
            '\'',
            ',',
            '.',
            ';',
            '!',
            '?',
            '\u2026',
        )
        val withScheme = if (cleaned.startsWith("http://", true) || cleaned.startsWith("https://", true)) {
            cleaned
        } else {
            "https://$cleaned"
        }
        return upgradeKnownHttpToHttps(withScheme)
    }

    private fun upgradeKnownHttpToHttps(url: String): String {
        if (!url.startsWith("http://", ignoreCase = true)) return url
        val httpsUrl = "https://${url.substring("http://".length)}"
        val uri = runCatching { URI(httpsUrl) }.getOrNull() ?: return url
        val host = uri.host?.lowercase().orEmpty()
        if (host.isBlank()) return url
        return if (host == TCO_HOST || sources.any { it.supports(uri) }) httpsUrl else url
    }

    private fun isSupportedCandidate(value: String): Boolean {
        val uri = runCatching { URI(value) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true) || uri.host.isNullOrBlank()) return false
        return uri.host.equals(TCO_HOST, ignoreCase = true) || sources.any { it.supports(uri) }
    }

    private fun parseHttpsUri(value: String): URI {
        val uri = try {
            URI(value)
        } catch (_: Exception) {
            throw IllegalArgumentException("Ese enlace no es válido.")
        }
        if (!uri.scheme.equals("https", ignoreCase = true) || uri.host.isNullOrBlank()) {
            throw IllegalArgumentException("Usa un enlace HTTPS válido.")
        }
        if (uri.userInfo != null) {
            throw IllegalArgumentException("Ese enlace contiene credenciales no permitidas.")
        }
        return uri
    }

    private suspend fun resolveShortUrl(sourceUrl: String): String = withContext(NetworkDefaults.dispatcher) {
        NetworkDefaults.withHttpsConnection(
            endpoint = URL(sourceUrl),
            connectTimeoutMs = 7_000,
            readTimeoutMs = 8_000,
            headers = mapOf(
                "Range" to "bytes=0-0",
                "Cache-Control" to "no-cache, no-store",
                "Accept" to "text/html,application/xhtml+xml,*/*;q=0.8",
            ),
        ) { connection ->
            if (connection.responseCode !in 200..299) {
                throw IllegalStateException("El enlace corto respondió con un error HTTP ${connection.responseCode}.")
            }
            val finalUri = connection.url.toURI().normalize()
            if (!finalUri.scheme.equals("https", true) || finalUri.host.isNullOrBlank()) {
                throw IllegalStateException("El enlace corto redirigió a una dirección no segura.")
            }
            finalUri.toASCIIString()
        }
    }

    private object MetadataCache {
        private data class Entry(val video: VideoData, val storedAt: Long)

        private val entries = LinkedHashMap<String, Entry>(MAX_METADATA_CACHE_ITEMS, 0.75f, true)

        @Synchronized
        fun get(url: String): VideoData? {
            val entry = entries[url] ?: return null
            if (SystemClock.elapsedRealtime() - entry.storedAt > METADATA_CACHE_TTL_MS) {
                entries.remove(url)
                return null
            }
            return entry.video
        }

        @Synchronized
        fun put(url: String, video: VideoData) {
            entries[url] = Entry(video, SystemClock.elapsedRealtime())
            while (entries.size > MAX_METADATA_CACHE_ITEMS) {
                val oldest = entries.entries.iterator()
                if (!oldest.hasNext()) break
                oldest.next()
                oldest.remove()
            }
        }
    }

    private companion object {
        const val TCO_HOST = "t.co"
        const val METADATA_CACHE_TTL_MS = 90_000L
        const val MAX_METADATA_CACHE_ITEMS = 12
        val URL_PATTERN = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)
        val KNOWN_HOST_LINK_PATTERN = Regex(
            """(?:[\w-]+\.)*(?:tiktok\.com|x\.com|twitter\.com|t\.co|youtube\.com|youtube-nocookie\.com|youtu\.be)/[^\s<>"']+""",
            RegexOption.IGNORE_CASE,
        )
    }
}
