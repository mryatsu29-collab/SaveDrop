package com.angel.savedrop.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.InputStream
import java.net.HttpURLConnection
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
    override suspend fun fetchVideo(sourceUrl: String): VideoData = withContext(Dispatchers.IO) {
        val encodedUrl = URLEncoder.encode(sourceUrl, StandardCharsets.UTF_8.toString())
        val endpoint = URL("https://www.tikwm.com/api/?url=$encodedUrl")
        val connection = endpoint.openConnection() as HttpURLConnection

        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 10_000
            connection.readTimeout = 14_000
            connection.instanceFollowRedirects = true
            connection.useCaches = false
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Cache-Control", "no-cache")
            connection.setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 SaveDrop/2.4",
            )

            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.use { it.readUtf8Limited(MAX_RESPONSE_BYTES) }.orEmpty()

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

            val videoUrl = firstNonBlank(
                data.optString("hdplay"),
                data.optString("play"),
                data.optString("wmplay"),
            )
            val audioUrl = normalizeRemoteUrl(data.optString("music"))

            if (videoUrl.isBlank() && audioUrl.isBlank()) {
                throw IllegalStateException("El servicio no devolvió archivos descargables para este enlace.")
            }

            VideoData(
                id = firstNonBlank(data.optString("id"), data.optString("aweme_id"), System.currentTimeMillis().toString()),
                sourceUrl = sourceUrl,
                title = data.optString("title").trim().ifBlank { "Sin descripción" },
                coverUrl = firstNonBlank(
                    data.optString("cover"),
                    data.optString("origin_cover"),
                    data.optString("dynamic_cover"),
                ),
                videoUrl = videoUrl,
                audioUrl = audioUrl,
                durationSeconds = data.optInt("duration", 0),
                region = data.optString("region"),
                author = Author(
                    nickname = authorJson.optString("nickname").ifBlank { "Creador de TikTok" },
                    uniqueId = firstNonBlank(
                        authorJson.optString("unique_id"),
                        authorJson.optString("uniqueId"),
                        "usuario",
                    ),
                    avatarUrl = firstNonBlank(
                        authorJson.optString("avatar"),
                        authorJson.optString("avatar_larger"),
                    ),
                ),
                stats = VideoStats(
                    plays = data.optLong("play_count", 0),
                    likes = data.optLong("digg_count", 0),
                    comments = data.optLong("comment_count", 0),
                    shares = data.optLong("share_count", 0),
                ),
                platform = SourcePlatform.TIKTOK,
            )
        } finally {
            connection.disconnect()
        }
    }

    override fun normalizeUrl(rawValue: String): String {
        val trimmed = rawValue.trim()
        if (trimmed.isBlank()) {
            throw IllegalArgumentException("Pega un enlace de TikTok para continuar.")
        }

        val match = URL_PATTERN.find(trimmed)?.value ?: trimmed
        val cleaned = match.trimEnd(')', ',', '.', ';', '!', '?')
        val candidate = if (cleaned.startsWith("http://", true) || cleaned.startsWith("https://", true)) {
            cleaned
        } else {
            "https://$cleaned"
        }

        val uri = runCatching { URI(candidate) }.getOrNull()
            ?: throw IllegalArgumentException("Ese enlace no es válido.")
        val host = uri.host?.lowercase().orEmpty()
        val validHost = host == "tiktok.com" || host.endsWith(".tiktok.com")
        val validScheme = uri.scheme.equals("https", true)

        if (!validHost || !validScheme) {
            throw IllegalArgumentException("Usa un enlace HTTPS válido de TikTok.")
        }

        if (uri.userInfo != null) {
            throw IllegalArgumentException("Ese enlace de TikTok contiene credenciales no permitidas.")
        }

        return uri.normalize().toASCIIString()
    }

    private fun firstNonBlank(vararg values: String): String {
        return values.firstOrNull { it.isNotBlank() }?.let(::normalizeRemoteUrl).orEmpty()
    }

    private fun normalizeRemoteUrl(value: String): String {
        return when {
            value.startsWith("//") -> "https:$value"
            else -> value
        }
    }

    private fun InputStream.readUtf8Limited(maxBytes: Int): String {
        val output = java.io.ByteArrayOutputStream(minOf(maxBytes, 32 * 1024))
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val count = read(buffer)
            if (count < 0) break
            total += count
            if (total > maxBytes) {
                throw IllegalStateException("La respuesta del servicio es demasiado grande.")
            }
            output.write(buffer, 0, count)
        }
        return output.toString(StandardCharsets.UTF_8.name())
    }

    private companion object {
        val URL_PATTERN = Regex("https?://\\S+", RegexOption.IGNORE_CASE)
        const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024
    }
}
