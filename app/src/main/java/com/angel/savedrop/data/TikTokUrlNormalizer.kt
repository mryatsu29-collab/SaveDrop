package com.angel.savedrop.data

import java.net.URI

internal object TikTokUrlNormalizer {
    private val explicitUrl = Regex("https?://[^\\s<>\\\"']+", RegexOption.IGNORE_CASE)
    private val bareTikTokUrl = Regex(
        pattern = "(?i)(?<![a-z0-9.-])(?:[a-z0-9-]+\\.)*tiktok\\.com(?::\\d+)?(?=/|\\s|$)(?:/[^\\s<>\\\"']*)?",
    )

    fun normalize(rawValue: String): String {
        val trimmed = rawValue.trim()
        require(trimmed.isNotBlank()) { "Pega un enlace de TikTok para continuar." }

        val explicitMatches = explicitUrl.findAll(trimmed).toList()
        val validExplicit = explicitMatches.firstOrNull { match ->
            parseCandidate(match.value)?.let(::isAllowedTikTokUri) == true
        }
        val validBare = bareTikTokUrl.findAll(trimmed).firstOrNull { bare ->
            explicitMatches.none { explicit -> bare.range.overlaps(explicit.range) }
        }

        val extracted = validExplicit?.value
            ?: validBare?.value
            ?: explicitMatches.firstOrNull()?.value
            ?: trimmed
        val uri = parseCandidate(extracted)
            ?: throw IllegalArgumentException("El enlace no tiene un formato válido.")

        require(isAllowedTikTokUri(uri)) { "Ese enlace no pertenece a TikTok." }

        return runCatching {
            URI(
                "https",
                null,
                uri.host.lowercase(),
                -1,
                uri.rawPath.orEmpty().ifBlank { "/" },
                uri.rawQuery,
                null,
            ).toASCIIString()
        }.getOrElse {
            throw IllegalArgumentException("El enlace no tiene un formato válido.")
        }
    }

    private fun parseCandidate(rawValue: String): URI? {
        val cleaned = rawValue.trim().trimEnd(')', ']', '}', ',', '.', ';', '!', '?', ':')
        val candidate = if (cleaned.startsWith("http://", true) || cleaned.startsWith("https://", true)) {
            cleaned
        } else {
            "https://$cleaned"
        }
        return runCatching { URI(candidate) }.getOrNull()
    }

    private fun isAllowedTikTokUri(uri: URI): Boolean {
        val host = uri.host?.lowercase().orEmpty()
        val validHost = host == "tiktok.com" || host.endsWith(".tiktok.com")
        val validScheme = uri.scheme.equals("https", true) || uri.scheme.equals("http", true)
        val validPort = uri.port == -1 || uri.port == 443 || uri.port == 80
        return validHost && validScheme && validPort && uri.userInfo == null
    }

    private fun IntRange.overlaps(other: IntRange): Boolean = first <= other.last && other.first <= last
}
