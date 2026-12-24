package com.angel.savedrop.ui.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.angel.savedrop.data.DownloadedFile

internal fun readClipboardText(context: Context): String? {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = manager.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()
}

internal fun copyToClipboard(context: Context, value: String): Result<Unit> = runCatching {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    manager.setPrimaryClip(ClipData.newPlainText("Enlace de TikTok", value))
}

internal fun shareText(context: Context, subject: String, text: String): Result<Unit> = runCatching {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Compartir con"))
}

internal fun shareDownloadedFile(context: Context, file: DownloadedFile): Result<Unit> = runCatching {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = file.mimeType
        putExtra(Intent.EXTRA_STREAM, file.uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Compartir ${file.fileName}"))
}

internal fun openUrl(context: Context, value: String): Result<Unit> = runCatching {
    val uri = Uri.parse(value)
    require(uri.scheme.equals("https", true)) { "El enlace no es seguro." }
    context.startActivity(Intent(Intent.ACTION_VIEW, uri))
}
