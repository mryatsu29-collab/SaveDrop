package com.angel.savedrop.ui

import android.content.Context
import android.content.Intent

/** Extracts text from the common forms used by TikTok, X and Android's share sheet. */
internal fun extractSharedText(context: Context, incoming: Intent?): String? {
    if (incoming?.action != Intent.ACTION_SEND) return null
    val mimeType = incoming.type
    if (mimeType != null && !mimeType.startsWith("text/", ignoreCase = true)) return null

    return incoming.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
        ?: incoming.clipData
            ?.takeIf { it.itemCount > 0 }
            ?.getItemAt(0)
            ?.coerceToText(context)
            ?.toString()
        ?: incoming.dataString
}
