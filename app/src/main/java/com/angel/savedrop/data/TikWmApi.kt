package com.angel.savedrop.data

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

class TikWmApi {
    suspend fun fetchVideo(sourceUrl: String): VideoData = withContext(Dispatchers.IO) {
        val encodedUrl = URLEncoder.encode(sourceUrl, StandardCharsets.UTF_8.toString())
        val endpoint = URL("https://www.tikwm.com/api/?url=$encodedUrl")
        val connection = endpoint.openConnection() as HttpURLConnection

        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 20_000
            connection.readTimeout = 20_000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 SaveDrop/1.0",
            )

            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.let {
                BufferedReader(InputStreamReader(it)).use { reader -> reader.readText() }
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
            )
        } finally {
            connection.disconnect()
        }
    }

    fun normalizeTikTokUrl(rawValue: String): String {
        val trimmed = rawValue.trim()
        if (trimmed.isBlank()) {
            throw IllegalArgumentException("Pega un enlace de TikTok para continuar.")
        }

        val match = Regex("https?://\\S+", RegexOption.IGNORE_CASE).find(trimmed)?.value ?: trimmed
        val cleaned = match.trimEnd(')', ',', '.', ';', '!', '?')
        val candidate = if (cleaned.startsWith("http://", true) || cleaned.startsWith("https://", true)) {
            cleaned
        } else {
            "https://$cleaned"
        }

        val uri = Uri.parse(candidate)
        val host = uri.host?.lowercase().orEmpty()
        val validHost = host == "tiktok.com" || host.endsWith(".tiktok.com")
        val validScheme = uri.scheme.equals("https", true) || uri.scheme.equals("http", true)

        if (!validHost || !validScheme) {
            throw IllegalArgumentException("Ese enlace no pertenece a TikTok.")
        }

        return uri.toString()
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
}
