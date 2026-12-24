package com.angel.savedrop.data

import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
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
    private val sources: List<VideoMetadataSource> = listOf(TikWmApi(), TwitterVideoApi()),
) {
    fun normalizeUrl(rawValue: String): String {
        val candidate = extractCandidate(rawValue)
        val uri = parseHttpsUri(candidate)
        val host = uri.host?.lowercase().orEmpty()

        if (host == TCO_HOST) {
            require(uri.userInfo == null) { "Ese enlace corto contiene credenciales no permitidas." }
            return uri.normalize().toASCIIString()
        }

        val source = sources.firstOrNull { it.supports(uri) }
            ?: throw IllegalArgumentException("Usa un enlace de TikTok, X o Twitter.")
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
            ?: throw IllegalArgumentException("El enlace corto no dirige a TikTok, X o Twitter.")
        val normalized = source.normalizeUrl(resolvedUrl)

        if (!forceRefresh) MetadataCache.get(normalized)?.let { return it }
        return source.fetchVideo(normalized).also { video -> MetadataCache.put(normalized, video) }
    }

    private fun extractCandidate(rawValue: String): String {
        val trimmed = rawValue.trim()
        if (trimmed.isBlank()) {
            throw IllegalArgumentException("Pega un enlace de TikTok, X o Twitter para continuar.")
        }

        val match = URL_PATTERN.find(trimmed)?.value ?: trimmed
        val cleaned = match.trimEnd(')', ']', '}', '>', '"', '\'', ',', '.', ';', '!', '?', '…')
        return if (cleaned.startsWith("http://", true) || cleaned.startsWith("https://", true)) {
            cleaned
        } else {
            "https://$cleaned"
        }
    }

    private fun parseHttpsUri(value: String): URI {
        val uri = runCatching { URI(value) }.getOrNull()
            ?: throw IllegalArgumentException("Ese enlace no es válido.")
        if (!uri.scheme.equals("https", ignoreCase = true) || uri.host.isNullOrBlank()) {
            throw IllegalArgumentException("Usa un enlace HTTPS válido.")
        }
        return uri
    }

    private suspend fun resolveShortUrl(sourceUrl: String): String = withContext(Dispatchers.IO) {
        var current = sourceUrl
        repeat(MAX_REDIRECTS) {
            val connection = URL(current).openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "GET"
                connection.instanceFollowRedirects = false
                connection.useCaches = false
                connection.connectTimeout = 8_000
                connection.readTimeout = 10_000
                connection.setRequestProperty("Range", "bytes=0-0")
                connection.setRequestProperty("Cache-Control", "no-cache")
                connection.setRequestProperty("User-Agent", USER_AGENT)

                val status = connection.responseCode
                if (status in 300..399) {
                    val location = connection.getHeaderField("Location")
                        ?: throw IllegalStateException("El enlace corto no devolvió un destino.")
                    val next = URI(current).resolve(location)
                    if (!next.scheme.equals("https", true) || next.host.isNullOrBlank()) {
                        throw IllegalStateException("El enlace corto redirigió a una dirección no segura.")
                    }
                    current = next.toASCIIString()
                } else {
                    return@withContext current
                }
            } finally {
                connection.disconnect()
            }
        }
        throw IllegalStateException("El enlace corto realizó demasiadas redirecciones.")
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
                if (oldest.hasNext()) {
                    oldest.next()
                    oldest.remove()
                } else {
                    break
                }
            }
        }
    }

    private companion object {
        const val TCO_HOST = "t.co"
        const val MAX_REDIRECTS = 6
        const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 SaveDrop/2.6"
        const val METADATA_CACHE_TTL_MS = 60_000L
        const val MAX_METADATA_CACHE_ITEMS = 8
        val URL_PATTERN = Regex("https?://\\S+", RegexOption.IGNORE_CASE)
    }
}
