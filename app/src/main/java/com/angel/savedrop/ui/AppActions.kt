package com.angel.savedrop.ui

import com.angel.savedrop.i18n.tr
import com.angel.savedrop.i18n.AppLanguages
import com.angel.savedrop.i18n.formatCompactCount

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import com.angel.savedrop.data.DownloadedFile
import java.text.NumberFormat
import java.util.Locale

internal fun readClipboard(context: Context): String? {
    return try {
        val manager = context.getSystemService(ClipboardManager::class.java) ?: return null
        val clip = manager.primaryClip ?: return null
        if (clip.itemCount == 0) return null
        // coerceToText can synchronously open an external ContentProvider on the UI thread.
        val item = clip.getItemAt(0)
        (item.text?.toString() ?: item.uri?.takeIf { it.scheme == "https" }?.toString())
            ?.take(16_384)
    } catch (error: Exception) {
        android.util.Log.w("SaveDropClipboard", "Clipboard unavailable", error)
        null
    }
}

internal fun copyToClipboard(context: Context, value: String) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    manager.setPrimaryClip(ClipData.newPlainText(tr("Enlace de video"), value))
}

internal fun shareText(context: Context, subject: String, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    launchChooser(context, intent, tr("Compartir con"), null)
}

internal fun shareDownloadedFile(
    context: Context,
    file: DownloadedFile,
    viewModel: SaveDropViewModel,
) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = file.mimeType
        putExtra(Intent.EXTRA_STREAM, file.uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    launchChooser(
        context,
        intent,
        tr("Compartir %1\$s", file.fileName),
        "Android no encontró una aplicación compatible para compartir el archivo.",
        viewModel,
    )
}

internal fun openUrl(context: Context, value: String, viewModel: SaveDropViewModel) {
    runCatching {
        val uri = value.toUri()
        require(uri.scheme.equals("https", ignoreCase = true))
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    }.onFailure {
        viewModel.showError("No hay una aplicación disponible para abrir ese enlace.")
    }
}

private fun launchChooser(
    context: Context,
    intent: Intent,
    title: String,
    errorMessage: String?,
    viewModel: SaveDropViewModel? = null,
) {
    runCatching { context.startActivity(Intent.createChooser(intent, title)) }
        .onFailure { if (errorMessage != null) viewModel?.showError(errorMessage) }
}

internal fun compactNumber(value: Long): String {
    return formatCompactCount(value, AppLanguages.locale)
}

internal fun formatDuration(totalSeconds: Int): String {
    if (totalSeconds <= 0) return tr("Duración variable")
    val hours = totalSeconds / 3_600
    val minutes = (totalSeconds % 3_600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

internal fun initials(value: String): String {
    return value
        .trim()
        .split(Regex("\\s+"))
        .filter(String::isNotBlank)
        .take(2)
        .mapNotNull { it.firstOrNull()?.uppercaseChar() }
        .joinToString("")
        .ifBlank { "SD" }
}
