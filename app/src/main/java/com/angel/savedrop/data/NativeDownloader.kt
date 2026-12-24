package com.angel.savedrop.data

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.net.URL

internal class NativeDownloader(private val context: Context) {
    suspend fun download(
        remoteUrl: String,
        baseName: String,
        mediaType: MediaType,
        onProgress: (Int?) -> Unit,
    ): DownloadedFile = withContext(Dispatchers.IO) {
        val normalizedUrl = NetworkSupport.normalizeHttpsUrl(remoteUrl)
        require(normalizedUrl.isNotBlank()) { "El enlace de descarga no es válido o no es seguro." }

        val connection = NetworkSupport.openConnection(
            url = URL(normalizedUrl),
            connectTimeoutMillis = 25_000,
            readTimeoutMillis = 60_000,
            accept = when (mediaType) {
                MediaType.VIDEO -> "video/*,application/octet-stream;q=0.8"
                MediaType.AUDIO -> "audio/*,video/mp4,application/octet-stream;q=0.8"
            },
        )

        try {
            val status = connection.responseCode
            if (status !in 200..299) {
                throw IllegalStateException("No se pudo descargar el archivo (HTTP $status).")
            }

            val mimeType = resolveMimeType(connection.contentType, mediaType)
            if (!isCompatibleMimeType(mimeType, mediaType)) {
                throw IllegalStateException("El servidor devolvió un tipo de archivo incompatible.")
            }

            val extension = extensionFor(mimeType, mediaType)
            val fileName = "${FileNameSanitizer.sanitize(baseName)}.$extension"
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/SaveDrop")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }

            val destination = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Android no pudo crear el archivo de descarga.")

            try {
                val totalBytes = connection.contentLengthLong.takeIf { it > 0 }
                val outputStream = resolver.openOutputStream(destination, "w")
                    ?: throw IllegalStateException("Android no pudo abrir el archivo de destino.")

                BufferedOutputStream(outputStream, BUFFER_SIZE).use { output ->
                    BufferedInputStream(connection.inputStream, BUFFER_SIZE).use { input ->
                        val buffer = ByteArray(BUFFER_SIZE)
                        var copied = 0L
                        var lastReported: Int? = null

                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            copied += count

                            val progress = totalBytes?.let {
                                ((copied * 100L) / it).toInt().coerceIn(0, 99)
                            }
                            if (progress != lastReported) {
                                lastReported = progress
                                onProgress(progress)
                            }
                        }
                        output.flush()
                        if (copied <= 0L) {
                            throw IllegalStateException("El servidor devolvió un archivo vacío.")
                        }
                    }
                }

                currentCoroutineContext().ensureActive()
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                if (resolver.update(destination, values, null, null) <= 0) {
                    throw IllegalStateException("Android no pudo finalizar el archivo descargado.")
                }
                onProgress(100)

                DownloadedFile(destination, fileName, mimeType)
            } catch (error: Throwable) {
                resolver.delete(destination, null, null)
                throw error
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun resolveMimeType(rawMimeType: String?, mediaType: MediaType): String {
        val normalized = rawMimeType
            ?.substringBefore(';')
            ?.trim()
            ?.lowercase()
            .orEmpty()
        return when {
            normalized.isBlank() || normalized == "application/octet-stream" -> {
                if (mediaType == MediaType.VIDEO) "video/mp4" else "audio/mp4"
            }
            mediaType == MediaType.AUDIO && normalized == "video/mp4" -> "audio/mp4"
            else -> normalized
        }
    }

    private fun isCompatibleMimeType(mimeType: String, mediaType: MediaType): Boolean {
        return when (mediaType) {
            MediaType.VIDEO -> mimeType.startsWith("video/")
            MediaType.AUDIO -> mimeType.startsWith("audio/")
        }
    }

    private fun extensionFor(mimeType: String, mediaType: MediaType): String {
        return when {
            mimeType.contains("video/mp4") -> "mp4"
            mimeType.contains("video/webm") -> "webm"
            mimeType.contains("audio/mpeg") -> "mp3"
            mimeType.contains("audio/mp4") || mimeType.contains("audio/aac") -> "m4a"
            mimeType.contains("audio/webm") -> "webm"
            mediaType == MediaType.VIDEO -> "mp4"
            else -> "m4a"
        }
    }

    private companion object {
        const val BUFFER_SIZE = 64 * 1024
    }
}
