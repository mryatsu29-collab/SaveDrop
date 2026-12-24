package com.angel.savedrop.ui

import android.content.Intent
import android.net.Uri

/**
 * Extracts bounded text from the common forms used by TikTok, X and Android's Sharesheet.
 *
 * Exported activities receive untrusted data. This deliberately reads only already-present text
 * and HTTP(S) URIs; it never opens an arbitrary content URI on the main thread.
 */
internal fun extractSharedText(incoming: Intent?): String? {
    if (incoming == null || incoming.action !in SHARED_ACTIONS) return null

    val candidates = buildList {
        add(incoming.safeTextExtra(Intent.EXTRA_TEXT))
        add(incoming.safeStringExtra(Intent.EXTRA_HTML_TEXT))

        val clipData = runCatching { incoming.clipData }.getOrNull()
        if (clipData != null) {
            for (index in 0 until clipData.itemCount.coerceAtMost(MAX_CLIP_ITEMS)) {
                val item = runCatching { clipData.getItemAt(index) }.getOrNull() ?: continue
                add(item.text?.toString())
                add(item.htmlText)
                add(item.uri?.takeIf(Uri::isWebUri)?.toString())
            }
        }

        add(runCatching { incoming.data }.getOrNull()?.takeIf(Uri::isWebUri)?.toString())
        add(incoming.safeTextExtra(Intent.EXTRA_SUBJECT))
    }

    return selectSharedTextCandidate(candidates)
}

internal fun selectSharedTextCandidate(values: Iterable<String?>): String? {
    val cleaned = values.mapNotNull { value ->
        value
            ?.replace('\u0000', ' ')
            ?.trim()
            ?.takeIf(String::isNotBlank)
            ?.take(MAX_SHARED_TEXT_CHARS)
    }
    return cleaned.firstOrNull { WEB_LINK_PATTERN.containsMatchIn(it) } ?: cleaned.firstOrNull()
}

private fun Uri.isWebUri(): Boolean =
    scheme.equals("https", ignoreCase = true) || scheme.equals("http", ignoreCase = true)

private fun Intent.safeTextExtra(key: String): String? =
    runCatching { getCharSequenceExtra(key)?.toString() }.getOrNull()

private fun Intent.safeStringExtra(key: String): String? =
    runCatching { getStringExtra(key) }.getOrNull()

private val SHARED_ACTIONS = setOf(Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE)
private val WEB_LINK_PATTERN = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
private const val MAX_CLIP_ITEMS = 8
private const val MAX_SHARED_TEXT_CHARS = 16_384
