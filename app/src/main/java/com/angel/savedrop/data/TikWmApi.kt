package com.angel.savedrop.data

import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

class TikWmApi : VideoMetadataSource {
    override val platform: SourcePlatform = SourcePlatform.TIKTOK

    override fun supports(uri: URI): Boolean {
        val host = uri.host?.lowercase().orEmpty()
        return host == "tiktok.com" || host.endsWith(".tiktok.com")
    }

    override suspend fun fetchVideo(sourceUrl: String): VideoData = withContext(NetworkDefaults.dispatcher) {
        val endpoint = metadataEndpoint(sourceUrl)
        NetworkDefaults.withHttpsConnection(
            endpoint = endpoint,
            connectTimeoutMs = 8_000,
            readTimeoutMs = 12_000,
            headers = mapOf(
                "Accept" to "application/json",
                "Cache-Control" to "no-cache, no-store",
            ),
        ) { connection ->
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.use { input ->
                with(NetworkDefaults) { input.readUtf8Limited(MAX_RESPONSE_BYTES) }
            }.orEmpty()

            if (status !in 200..299) {
                throw IllegalStateException("El servicio respondió con un error HTTP $status.")
            }

            val root = JSONObject(body)
            if (root.optInt("code", -1) != 0) {
                throw IllegalStateException(
                    root.optString("msg").takeIf { it.isNotBlank() }
                        ?: "No se pudo obtener el video. Puede ser privado, eliminado o estar restringido.",
                )
            }

            val data = root.optJSONObject("data")
                ?: throw IllegalStateException("El servicio no devolvió información del video.")
            val authorJson = data.optJSONObject("author") ?: JSONObject()

            val videoUrl = firstSecureUrl(
                data.optString("hdplay"),
                data.optString("play"),
                data.optString("wmplay"),
            )
            val audioUrl = firstSecureUrl(data.optString("music"))

            if (videoUrl.isBlank() && audioUrl.isBlank()) {
                throw IllegalStateException("El servicio no devolvió archivos descargables seguros para este enlace.")
            }

            VideoData(
                id = firstTextNonBlank(
                    data.optString("id"),
                    data.optString("aweme_id"),
                    System.currentTimeMillis().toString(),
                ),
                sourceUrl = sourceUrl,
                title = data.optString("title").trim(),
                coverUrl = firstSecureUrl(
                    data.optString("cover"),
                    data.optString("origin_cover"),
                    data.optString("dynamic_cover"),
                ),
                videoUrl = videoUrl,
                audioUrl = audioUrl,
                durationSeconds = data.optInt("duration", 0).coerceAtLeast(0),
                region = data.optString("region").trim(),
                author = Author(
                    nickname = authorJson.optString("nickname").trim(),
                    uniqueId = firstTextNonBlank(
                        authorJson.optString("unique_id"),
                        authorJson.optString("uniqueId"),
                        "",
                    ),
                    avatarUrl = firstSecureUrl(
                        authorJson.optString("avatar"),
                        authorJson.optString("avatar_larger"),
                    ),
                ),
                stats = VideoStats(
                    plays = data.optLong("play_count", 0).coerceAtLeast(0),
                    likes = data.optLong("digg_count", 0).coerceAtLeast(0),
                    comments = data.optLong("comment_count", 0).coerceAtLeast(0),
                    shares = data.optLong("share_count", 0).coerceAtLeast(0),
                ),
                platform = SourcePlatform.TIKTOK,
            )
        }
    }

    override fun normalizeUrl(rawValue: String): String {
        val trimmed = rawValue.trim()
        if (trimmed.isBlank()) {
            throw IllegalArgumentException("Pega un enlace de TikTok para continuar.")
        }

        val match = URL_PATTERN.find(trimmed)?.value ?: trimmed
        val cleaned = match.trimEnd(')', ']', '}', ',', '.', ';', '!', '?')
        val candidate = if (
            cleaned.startsWith("http://", true) || cleaned.startsWith("https://", true)
        ) {
            cleaned
        } else {
            "https://$cleaned"
        }

        val uri = try {
            URI(candidate)
        } catch (_: Exception) {
            throw IllegalArgumentException("Ese enlace no es válido.")
        }
        val host = uri.host?.lowercase().orEmpty()
        val validHost = host == "tiktok.com" || host.endsWith(".tiktok.com")

        if (!validHost || !uri.scheme.equals("https", true)) {
            throw IllegalArgumentException("Usa un enlace HTTPS válido de TikTok.")
        }
        if (uri.userInfo != null) {
            throw IllegalArgumentException("Ese enlace de TikTok contiene credenciales no permitidas.")
        }

        return uri.normalize().toASCIIString()
    }

    private fun firstTextNonBlank(vararg values: String): String {
        return values.firstOrNull { it.isNotBlank() }?.trim().orEmpty()
    }

    internal fun metadataEndpoint(sourceUrl: String): URL {
        val encodedUrl = URLEncoder.encode(sourceUrl, StandardCharsets.UTF_8.toString())
        return URL("https://www.tikwm.com/api/?url=$encodedUrl&hd=1")
    }

    internal fun firstSecureUrl(vararg values: String): String {
        return values.firstNotNullOfOrNull { raw -> secureRemoteUrlOrNull(raw) }.orEmpty()
    }

    private fun secureRemoteUrlOrNull(value: String): String? {
        if (value.isBlank()) return null
        val trimmed = value.trim()
        val normalized = when {
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("/") -> "https://www.tikwm.com$trimmed"
            else -> trimmed
        }
        val uri = try {
            URI(normalized)
        } catch (_: Exception) {
            return null
        }
        if (!uri.scheme.equals("https", true) || uri.host.isNullOrBlank() || uri.userInfo != null) {
            return null
        }
        return uri.normalize().toASCIIString()
    }

    private companion object {
        val URL_PATTERN = Regex("https?://\\S+", RegexOption.IGNORE_CASE)
        const val MAX_RESPONSE_BYTES = 1024 * 1024
    }
}
