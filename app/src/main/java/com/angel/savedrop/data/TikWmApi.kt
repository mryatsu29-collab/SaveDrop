package com.angel.savedrop.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

internal class TikWmApi {
    suspend fun fetchVideo(sourceUrl: String): VideoData = withContext(Dispatchers.IO) {
        val encodedUrl = URLEncoder.encode(sourceUrl, StandardCharsets.UTF_8.toString())
        val endpoint = URL("https://www.tikwm.com/api/?url=$encodedUrl")
        val connection = NetworkSupport.openConnection(
            url = endpoint,
            connectTimeoutMillis = 20_000,
            readTimeoutMillis = 25_000,
            accept = "application/json",
        )

        try {
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.use {
                NetworkSupport.readBytesLimited(it, MAX_RESPONSE_BYTES)
                    .toString(StandardCharsets.UTF_8)
            }.orEmpty()

            if (status !in 200..299) {
                throw IllegalStateException("El servicio respondió con un error HTTP $status.")
            }
            if (body.isBlank()) {
                throw IllegalStateException("El servicio devolvió una respuesta vacía.")
            }

            val root = try {
                JSONObject(body)
            } catch (_: JSONException) {
                throw IllegalStateException("El servicio devolvió una respuesta que no se pudo interpretar.")
            }

            if (root.optInt("code", -1) != 0) {
                throw IllegalStateException(
                    root.optString("msg").takeIf { it.isNotBlank() }
                        ?: "No se pudo obtener el video. Puede ser privado, eliminado o estar restringido.",
                )
            }

            val data = root.optJSONObject("data")
                ?: throw IllegalStateException("El servicio no devolvió información del video.")
            val authorJson = data.optJSONObject("author") ?: JSONObject()

            val videoUrl = firstRemoteUrl(
                data.optString("hdplay"),
                data.optString("play"),
                data.optString("wmplay"),
            )
            val audioUrl = firstRemoteUrl(data.optString("music"))

            if (videoUrl.isBlank() && audioUrl.isBlank()) {
                throw IllegalStateException("El servicio no devolvió archivos descargables para este enlace.")
            }

            VideoData(
                id = firstText(
                    data.optString("id"),
                    data.optString("aweme_id"),
                    System.currentTimeMillis().toString(),
                ),
                sourceUrl = sourceUrl,
                title = data.optString("title").trim().ifBlank { "Sin descripción" },
                coverUrl = firstRemoteUrl(
                    data.optString("cover"),
                    data.optString("origin_cover"),
                    data.optString("dynamic_cover"),
                ),
                videoUrl = videoUrl,
                audioUrl = audioUrl,
                durationSeconds = data.optInt("duration", 0).coerceAtLeast(0),
                region = data.optString("region").trim(),
                author = Author(
                    nickname = authorJson.optString("nickname").trim().ifBlank { "Creador de TikTok" },
                    uniqueId = firstText(
                        authorJson.optString("unique_id"),
                        authorJson.optString("uniqueId"),
                        "usuario",
                    ),
                    avatarUrl = firstRemoteUrl(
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
            )
        } finally {
            connection.disconnect()
        }
    }

    fun normalizeTikTokUrl(rawValue: String): String = TikTokUrlNormalizer.normalize(rawValue)

    private fun firstText(vararg values: String): String =
        values.firstOrNull { it.isNotBlank() }?.trim().orEmpty()

    private fun firstRemoteUrl(vararg values: String): String =
        values.asSequence()
            .map(NetworkSupport::normalizeHttpsUrl)
            .firstOrNull { it.isNotBlank() }
            .orEmpty()

    private companion object {
        const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024
    }
}
