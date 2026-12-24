package com.angel.savedrop.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URL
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
        val uri = try {
            URI(candidate)
        } catch (_: Exception) {
            throw IllegalArgumentException("Ese enlace de X/Twitter no es válido.")
        }

        if (!uri.scheme.equals("https", true) || !supports(uri)) {
            throw IllegalArgumentException("Usa un enlace HTTPS válido de x.com o twitter.com.")
        }
        if (uri.userInfo != null) {
            throw IllegalArgumentException("Ese enlace de X/Twitter contiene credenciales no permitidas.")
        }

        val parts = parseTweetParts(uri)
            ?: throw IllegalArgumentException("El enlace debe apuntar a una publicación de X/Twitter.")
        return canonicalUrl(parts)
    }

    override suspend fun fetchVideo(sourceUrl: String): VideoData = withContext(NetworkDefaults.dispatcher) {
        val parts = parseTweetParts(URI(sourceUrl))
            ?: throw IllegalArgumentException("No se encontró el identificador de la publicación de X/Twitter.")
        raceResolvers(parts)
    }

    /**
     * FxTwitter usually responds first, while vxTwitter starts shortly afterwards as a hedge.
     * This avoids waiting for a complete timeout before trying the backup service.
     */
    private suspend fun raceResolvers(parts: TweetParts): VideoData = supervisorScope {
        val results = Channel<Result<VideoData>>(capacity = Channel.UNLIMITED)

        launch {
            try {
                results.send(Result.success(fetchFromFxTwitter(parts)))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                results.send(Result.failure<VideoData>(error))
            }
        }
        launch {
            delay(FALLBACK_STAGGER_MS)
            try {
                results.send(Result.success(fetchFromVxTwitter(parts)))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                results.send(Result.failure<VideoData>(error))
            }
        }

        val errors = ArrayList<Throwable>(2)
        repeat(2) {
            val result = results.receive()
            result.getOrNull()?.let { video ->
                coroutineContext.cancelChildren()
                results.close()
                return@supervisorScope video
            }
            result.exceptionOrNull()?.let(errors::add)
        }
        results.close()
        throw combinedResolverError(errors)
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
        val duration = video.optDouble("duration", 0.0)
            .takeIf { it.isFinite() && it > 0.0 }
            ?.roundToInt()
            ?: 0

        return VideoData(
            id = ownerTweet.optString("id").ifBlank { resolvedParts.id },
            sourceUrl = canonicalUrl(resolvedParts),
            title = cleanText(ownerTweet.optString("text")).ifBlank { "Video de X" },
            coverUrl = validTwitterImageUrl(video.optString("thumbnail_url")),
            videoUrl = directVideoUrl,
            audioUrl = "",
            durationSeconds = duration.coerceAtLeast(0),
            region = "",
            author = Author(
                nickname = author.optString("name").trim().ifBlank { "Creador de X" },
                uniqueId = author.optString("screen_name").trim().ifBlank { resolvedParts.screenName },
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

        return VideoData(
            id = root.optString("tweetID").ifBlank { resolvedParts.id },
            sourceUrl = canonicalUrl(resolvedParts),
            title = cleanText(root.optString("text")).ifBlank { "Video de X" },
            coverUrl = validTwitterImageUrl(media.optString("thumbnail_url")),
            videoUrl = directVideoUrl,
            audioUrl = "",
            durationSeconds = ((durationMs + 500L) / 1_000L).toInt(),
            region = "",
            author = Author(
                nickname = root.optString("user_name").trim().ifBlank { "Creador de X" },
                uniqueId = root.optString("user_screen_name").trim().ifBlank { resolvedParts.screenName },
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
        firstVideo(tweet.optJSONObject("media")?.optJSONArray("videos"))?.let { return tweet to it }
        if (depth < MAX_QUOTE_DEPTH) {
            tweet.optJSONObject("quote")?.let { quote -> return findFxVideo(quote, depth + 1) }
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
        val connection = NetworkDefaults.openHttpsConnection(
            endpoint = endpoint,
            connectTimeoutMs = 6_500,
            readTimeoutMs = 9_000,
            headers = mapOf(
                "Accept" to "application/json",
                "Cache-Control" to "no-cache, no-store",
            ),
        )
        try {
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.use { input ->
                with(NetworkDefaults) { input.readUtf8Limited(MAX_RESPONSE_BYTES) }
            }.orEmpty()
            if (status !in 200..299) {
                val message = try {
                    JSONObject(body).optString("message")
                } catch (_: Exception) {
                    ""
                }
                throw IllegalStateException(
                    when (status) {
                        401, 403 -> "La publicación de X/Twitter es privada o está restringida."
                        404 -> "La publicación de X/Twitter no existe o fue eliminada."
                        429 -> "X/Twitter está limitando temporalmente las consultas. Inténtalo de nuevo en un momento."
                        else -> message.ifBlank { "El servicio de X/Twitter respondió con un error HTTP $status." }
                    },
                )
            }
            if (body.isBlank()) {
                throw IllegalStateException("El servicio de X/Twitter devolvió una respuesta vacía.")
            }
            return JSONObject(body)
        } finally {
            connection.disconnect()
        }
    }

    private fun combinedResolverError(errors: List<Throwable>): IllegalStateException {
        val messages = errors.mapNotNull { it.message?.takeIf(String::isNotBlank) }
        val preferred = messages.firstOrNull { message ->
            message.contains("privad", ignoreCase = true) ||
                message.contains("restringid", ignoreCase = true) ||
                message.contains("eliminad", ignoreCase = true) ||
                message.contains("no existe", ignoreCase = true) ||
                message.contains("no contiene", ignoreCase = true) ||
                message.contains("limitando", ignoreCase = true)
        }
        return IllegalStateException(
            preferred
                ?: "No se pudo obtener el video de X/Twitter. La publicación puede ser privada, no contener video o estar temporalmente restringida.",
        )
    }

    private fun requireTwitterVideoUrl(value: String): String {
        val uri = try {
            URI(value)
        } catch (_: Exception) {
            throw IllegalStateException("X/Twitter devolvió una dirección de video inválida.")
        }
        if (!uri.scheme.equals("https", true) || uri.host?.lowercase() != VIDEO_HOST || uri.userInfo != null) {
            throw IllegalStateException("X/Twitter no devolvió un archivo MP4 seguro.")
        }
        return uri.normalize().toASCIIString()
    }

    private fun validTwitterImageUrl(value: String): String {
        if (value.isBlank()) return ""
        val uri = try {
            URI(value)
        } catch (_: Exception) {
            return ""
        }
        val host = uri.host?.lowercase().orEmpty()
        return if (
            uri.scheme.equals("https", true) &&
            host.endsWith("twimg.com") &&
            uri.userInfo == null
        ) {
            uri.normalize().toASCIIString()
        } else {
            ""
        }
    }

    private fun sourceParts(value: String): TweetParts? {
        val uri = try {
            URI(value)
        } catch (_: Exception) {
            return null
        }
        if (!uri.scheme.equals("https", true) || !supports(uri)) return null
        return parseTweetParts(uri)
    }

    private fun canonicalUrl(parts: TweetParts): String =
        "https://x.com/${parts.screenName}/status/${parts.id}"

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

    private data class TweetParts(val screenName: String, val id: String)

    private companion object {
        const val VIDEO_HOST = "video.twimg.com"
        const val MAX_QUOTE_DEPTH = 2
        const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024
        const val FALLBACK_STAGGER_MS = 280L

        val SUPPORTED_HOSTS = setOf(
            "x.com",
            "www.x.com",
            "mobile.x.com",
            "m.x.com",
            "twitter.com",
            "www.twitter.com",
            "mobile.twitter.com",
            "m.twitter.com",
        )
        val STATUS_PATH_PATTERN = Regex(
            "^/(?:i/web/)?(?:([^/]+)/)?status(?:es)?/(\\d+)(?:/.*)?$",
            RegexOption.IGNORE_CASE,
        )
        val TWEET_ID_PATTERN = Regex("\\d{5,20}")
        val SCREEN_NAME_PATTERN = Regex("[A-Za-z0-9_]{1,15}")
        val URL_IN_TEXT_PATTERN = Regex("https?://\\S+", RegexOption.IGNORE_CASE)
        val WHITESPACE_PATTERN = Regex("\\s+")
    }
}
