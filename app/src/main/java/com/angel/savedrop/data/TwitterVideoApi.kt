package com.angel.savedrop.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.nio.charset.StandardCharsets
import kotlin.math.roundToInt

/** Resolves public X/Twitter posts to the direct MP4 hosted by video.twimg.com. */
class TwitterVideoApi : VideoMetadataSource {
    override val platform: SourcePlatform = SourcePlatform.X

    override fun supports(uri: URI): Boolean {
        val host = uri.host?.lowercase() ?: return false
        return host in SUPPORTED_HOSTS
    }

    override fun normalizeUrl(rawValue: String): String {
        val candidate = rawValue.trim()
        val uri = runCatching { URI(candidate) }.getOrNull()
            ?: throw IllegalArgumentException("Ese enlace de X/Twitter no es válido.")

        if (!uri.scheme.equals("https", true) || !supports(uri)) {
            throw IllegalArgumentException("Usa un enlace HTTPS válido de x.com o twitter.com.")
        }
        if (uri.userInfo != null) {
            throw IllegalArgumentException("Ese enlace de X/Twitter contiene credenciales no permitidas.")
        }

        val parts = parseTweetParts(uri)
            ?: throw IllegalArgumentException("El enlace debe apuntar a una publicación de X/Twitter.")
        return "https://x.com/${parts.screenName}/status/${parts.id}"
    }

    override suspend fun fetchVideo(sourceUrl: String): VideoData = withContext(Dispatchers.IO) {
        val uri = URI(sourceUrl)
        val parts = parseTweetParts(uri)
            ?: throw IllegalArgumentException("No se encontró el identificador de la publicación de X/Twitter.")

        val primary = runCatching { fetchFromFxTwitter(parts) }
        primary.getOrNull() ?: runCatching { fetchFromVxTwitter(parts) }
            .getOrElse { fallbackError ->
                val primaryMessage = primary.exceptionOrNull()?.message.orEmpty()
                val fallbackMessage = fallbackError.message.orEmpty()
                throw IllegalStateException(
                    when {
                        primaryMessage.contains("privad", ignoreCase = true) -> primaryMessage
                        primaryMessage.contains("eliminad", ignoreCase = true) -> primaryMessage
                        fallbackMessage.contains("privad", ignoreCase = true) -> fallbackMessage
                        primaryMessage.contains("no contiene", ignoreCase = true) -> primaryMessage
                        fallbackMessage.contains("no contiene", ignoreCase = true) -> fallbackMessage
                        else -> "No se pudo obtener el video de X/Twitter. La publicación puede ser privada, no contener video o estar temporalmente restringida."
                    },
                )
            }
    }

    private fun fetchFromFxTwitter(parts: TweetParts): VideoData {
        val endpoint = URL("https://api.fxtwitter.com/${parts.screenName}/status/${parts.id}")
        val root = getJson(endpoint)
        val code = root.optInt("code", 200)
        if (code != 200) {
            throw IllegalStateException(fxError(root.optString("message"), code))
        }

        val tweet = root.optJSONObject("tweet")
            ?: throw IllegalStateException("FxTwitter no devolvió información de la publicación.")
        val resolved = findFxVideo(tweet)
            ?: throw IllegalStateException("La publicación de X/Twitter no contiene un video descargable.")
        val ownerTweet = resolved.first
        val video = resolved.second
        val author = ownerTweet.optJSONObject("author") ?: JSONObject()

        val directVideoUrl = requireTwitterVideoUrl(video.optString("url"))
        val resolvedParts = sourceParts(ownerTweet.optString("url")) ?: parts
        val canonicalUrl = canonicalUrl(resolvedParts)
        val duration = video.optDouble("duration", 0.0)
            .takeIf { it.isFinite() && it > 0.0 }
            ?.roundToInt()
            ?: 0

        return VideoData(
            id = ownerTweet.optString("id").ifBlank { resolvedParts.id },
            sourceUrl = canonicalUrl,
            title = cleanText(ownerTweet.optString("text")).ifBlank { "Video de X" },
            coverUrl = validTwitterImageUrl(video.optString("thumbnail_url")),
            videoUrl = directVideoUrl,
            audioUrl = "",
            durationSeconds = duration,
            region = "",
            author = Author(
                nickname = author.optString("name").ifBlank { "Creador de X" },
                uniqueId = author.optString("screen_name").ifBlank { resolvedParts.screenName },
                avatarUrl = validTwitterImageUrl(author.optString("avatar_url")),
            ),
            stats = VideoStats(
                plays = ownerTweet.optLong("views", 0).coerceAtLeast(0),
                likes = ownerTweet.optLong("likes", 0).coerceAtLeast(0),
                comments = ownerTweet.optLong("replies", 0).coerceAtLeast(0),
                shares = ownerTweet.optLong("retweets", 0).coerceAtLeast(0),
            ),
            platform = SourcePlatform.X,
        )
    }

    private fun fetchFromVxTwitter(parts: TweetParts): VideoData {
        val safeScreenName = parts.screenName.takeIf { SCREEN_NAME_PATTERN.matches(it) } ?: "Twitter"
        val endpoint = URL("https://api.vxtwitter.com/$safeScreenName/status/${parts.id}")
        val root = getJson(endpoint)

        val media = firstVxVideo(root)
            ?: throw IllegalStateException("La publicación de X/Twitter no contiene un video descargable.")
        val directVideoUrl = requireTwitterVideoUrl(media.optString("url"))
        val durationMs = media.optLong("duration_millis", 0).coerceAtLeast(0)
        val resolvedParts = sourceParts(root.optString("tweetURL")) ?: parts
        val canonicalUrl = canonicalUrl(resolvedParts)

        return VideoData(
            id = root.optString("tweetID").ifBlank { resolvedParts.id },
            sourceUrl = canonicalUrl,
            title = cleanText(root.optString("text")).ifBlank { "Video de X" },
            coverUrl = validTwitterImageUrl(media.optString("thumbnail_url")),
            videoUrl = directVideoUrl,
            audioUrl = "",
            durationSeconds = ((durationMs + 500L) / 1_000L).toInt(),
            region = "",
            author = Author(
                nickname = root.optString("user_name").ifBlank { "Creador de X" },
                uniqueId = root.optString("user_screen_name").ifBlank { resolvedParts.screenName },
                avatarUrl = validTwitterImageUrl(root.optString("user_profile_image_url")),
            ),
            stats = VideoStats(
                plays = root.optLong("views", 0).coerceAtLeast(0),
                likes = root.optLong("likes", 0).coerceAtLeast(0),
                comments = root.optLong("replies", 0).coerceAtLeast(0),
                shares = root.optLong("retweets", 0).coerceAtLeast(0),
            ),
            platform = SourcePlatform.X,
        )
    }

    private fun findFxVideo(tweet: JSONObject, depth: Int = 0): Pair<JSONObject, JSONObject>? {
        val videos = tweet.optJSONObject("media")?.optJSONArray("videos")
        firstVideo(videos)?.let { return tweet to it }

        if (depth < MAX_QUOTE_DEPTH) {
            val quote = tweet.optJSONObject("quote")
            if (quote != null) return findFxVideo(quote, depth + 1)
        }
        return null
    }

    private fun firstVxVideo(root: JSONObject): JSONObject? {
        val extended = root.optJSONArray("media_extended")
        if (extended != null) {
            for (index in 0 until extended.length()) {
                val item = extended.optJSONObject(index) ?: continue
                val type = item.optString("type")
                if ((type == "video" || type == "gif") && item.optString("url").isNotBlank()) {
                    return item
                }
            }
        }

        val mediaUrls = root.optJSONArray("mediaURLs") ?: return null
        for (index in 0 until mediaUrls.length()) {
            val value = mediaUrls.optString(index)
            if (value.substringBefore('?').endsWith(".mp4", ignoreCase = true)) {
                return JSONObject().apply {
                    put("type", "video")
                    put("url", value)
                    put("thumbnail_url", "")
                    put("duration_millis", 0)
                }
            }
        }
        return null
    }

    private fun firstVideo(array: JSONArray?): JSONObject? {
        if (array == null) return null
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val type = item.optString("type")
            if ((type == "video" || type == "gif" || type.isBlank()) && item.optString("url").isNotBlank()) {
                return item
            }
        }
        return null
    }

    private fun getJson(endpoint: URL): JSONObject {
        val connection = endpoint.openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 9_000
            connection.readTimeout = 13_000
            connection.instanceFollowRedirects = true
            connection.useCaches = false
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Cache-Control", "no-cache")
            connection.setRequestProperty("User-Agent", USER_AGENT)

            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.use { it.readUtf8Limited(MAX_RESPONSE_BYTES) }.orEmpty()
            if (status !in 200..299) {
                val message = runCatching { JSONObject(body).optString("message") }.getOrNull().orEmpty()
                throw IllegalStateException(
                    when (status) {
                        401, 403 -> "La publicación de X/Twitter es privada o está restringida."
                        404 -> "La publicación de X/Twitter no existe o fue eliminada."
                        429 -> "X/Twitter está limitando temporalmente las consultas. Inténtalo de nuevo en un momento."
                        else -> message.ifBlank { "El servicio de X/Twitter respondió con un error HTTP $status." }
                    },
                )
            }
            if (body.isBlank()) throw IllegalStateException("El servicio de X/Twitter devolvió una respuesta vacía.")
            return JSONObject(body)
        } finally {
            connection.disconnect()
        }
    }

    private fun requireTwitterVideoUrl(value: String): String {
        val uri = runCatching { URI(value) }.getOrNull()
            ?: throw IllegalStateException("X/Twitter devolvió una dirección de video inválida.")
        val host = uri.host?.lowercase().orEmpty()
        if (!uri.scheme.equals("https", true) || host != VIDEO_HOST) {
            throw IllegalStateException("X/Twitter no devolvió un archivo MP4 seguro.")
        }
        return uri.toASCIIString()
    }

    private fun validTwitterImageUrl(value: String): String {
        if (value.isBlank()) return ""
        val uri = runCatching { URI(value) }.getOrNull() ?: return ""
        val host = uri.host?.lowercase().orEmpty()
        return if (uri.scheme.equals("https", true) && host.endsWith("twimg.com")) {
            uri.toASCIIString()
        } else {
            ""
        }
    }

    private fun sourceParts(value: String): TweetParts? {
        val uri = runCatching { URI(value) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", true) || !supports(uri)) return null
        return parseTweetParts(uri)
    }

    private fun canonicalUrl(parts: TweetParts): String {
        return "https://x.com/${parts.screenName}/status/${parts.id}"
    }

    private fun parseTweetParts(uri: URI): TweetParts? {
        val match = STATUS_PATH_PATTERN.find(uri.path.orEmpty()) ?: return null
        val rawScreenName = match.groupValues[1]
        val screenName = rawScreenName.takeIf { SCREEN_NAME_PATTERN.matches(it) } ?: "i"
        val id = match.groupValues[2]
        if (!TWEET_ID_PATTERN.matches(id)) return null
        return TweetParts(screenName, id)
    }

    private fun cleanText(value: String): String {
        return value
            .replace(URL_IN_TEXT_PATTERN, "")
            .replace(WHITESPACE_PATTERN, " ")
            .trim()
    }

    private fun fxError(message: String, code: Int): String {
        return when (message.uppercase()) {
            "PRIVATE_TWEET" -> "La publicación de X/Twitter es privada o está restringida."
            "NOT_FOUND" -> "La publicación de X/Twitter no existe o fue eliminada."
            "API_FAIL" -> "X/Twitter no pudo procesar esa publicación en este momento."
            else -> "No se pudo consultar X/Twitter (código $code)."
        }
    }

    private fun InputStream.readUtf8Limited(maxBytes: Int): String {
        val output = ByteArrayOutputStream(minOf(maxBytes, 32 * 1024))
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val count = read(buffer)
            if (count < 0) break
            total += count
            if (total > maxBytes) throw IllegalStateException("La respuesta de X/Twitter es demasiado grande.")
            output.write(buffer, 0, count)
        }
        return output.toString(StandardCharsets.UTF_8.name())
    }

    private data class TweetParts(val screenName: String, val id: String)

    private companion object {
        const val VIDEO_HOST = "video.twimg.com"
        const val MAX_QUOTE_DEPTH = 2
        const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024
        const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 SaveDrop/2.6"

        val SUPPORTED_HOSTS = setOf(
            "x.com",
            "www.x.com",
            "mobile.x.com",
            "twitter.com",
            "www.twitter.com",
            "mobile.twitter.com",
        )
        val STATUS_PATH_PATTERN = Regex("^/(?:i/web/)?(?:([^/]+)/)?status(?:es)?/(\\d+)(?:/.*)?$", RegexOption.IGNORE_CASE)
        val TWEET_ID_PATTERN = Regex("\\d{5,20}")
        val SCREEN_NAME_PATTERN = Regex("[A-Za-z0-9_]{1,15}")
        val URL_IN_TEXT_PATTERN = Regex("https?://\\S+", RegexOption.IGNORE_CASE)
        val WHITESPACE_PATTERN = Regex("\\s+")
    }
}
