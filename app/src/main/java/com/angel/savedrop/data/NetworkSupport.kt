package com.angel.savedrop.data

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

internal object NetworkSupport {
    const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 SaveDrop/1.7"

    fun openConnection(
        url: URL,
        connectTimeoutMillis: Int,
        readTimeoutMillis: Int,
        accept: String,
    ): HttpURLConnection {
        require(url.protocol.equals("https", ignoreCase = true)) {
            "Solo se permiten conexiones HTTPS."
        }

        return (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = connectTimeoutMillis
            readTimeout = readTimeoutMillis
            instanceFollowRedirects = true
            useCaches = false
            setRequestProperty("Accept", accept)
            setRequestProperty("Accept-Encoding", "identity")
            setRequestProperty("User-Agent", USER_AGENT)
        }
    }

    fun normalizeHttpsUrl(rawValue: String): String {
        val trimmed = rawValue.trim()
        if (trimmed.isBlank()) return ""

        val candidate = when {
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("http://", ignoreCase = true) ->
                "https://${trimmed.substringAfter("://")}"
            else -> trimmed
        }

        val uri = runCatching { URI(candidate) }.getOrNull() ?: return ""
        val host = uri.host?.lowercase().orEmpty()
        if (host.isBlank() || uri.userInfo != null) return ""
        if (!uri.scheme.equals("https", ignoreCase = true)) return ""

        return runCatching {
            URI(
                "https",
                null,
                host,
                uri.port,
                uri.rawPath.orEmpty().ifBlank { "/" },
                uri.rawQuery,
                null,
            ).toASCIIString()
        }.getOrDefault("")
    }

    fun readBytesLimited(input: InputStream, maxBytes: Int): ByteArray {
        val output = ByteArrayOutputStream(minOf(maxBytes, DEFAULT_BUFFER_SIZE * 4))
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 4)
        var total = 0

        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            if (total > maxBytes) {
                throw IllegalStateException("La respuesta del servidor es demasiado grande.")
            }
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }
}
