package com.angel.savedrop.data

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

class NativeDownloader(private val context: Context) {
    suspend fun download(
        remoteUrl: String,
        baseName: String,
        mediaType: MediaType,
        onProgress: (Int?) -> Unit,
    ): DownloadedFile = withContext(Dispatchers.IO) {
        val connection = URL(remoteUrl).openConnection() as HttpURLConnection
        connection.connectTimeout = 25_000
        connection.readTimeout = 60_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty(
            "User-Agent",
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 SaveDrop/1.0",
        )
        connection.setRequestProperty("Accept", "*/*")

        try {
            val status = connection.responseCode
            if (status !in 200..299) {
                throw IllegalStateException("No se pudo descargar el archivo (HTTP $status).")
            }

            val mimeType = connection.contentType
                ?.substringBefore(';')
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: if (mediaType == MediaType.VIDEO) "video/mp4" else "audio/mp4"
            val extension = extensionFor(mimeType, mediaType)
            val fileName = "$baseName.$extension"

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
                resolver.openOutputStream(destination, "w")?.use { output ->
                    connection.inputStream.use { input ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        var copied = 0L
                        var lastReported: Int? = null

                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            copied += count

                            val progress = totalBytes?.let {
                                ((copied * 100L) / it).toInt().coerceIn(0, 100)
                            }
                            if (progress != lastReported) {
                                lastReported = progress
                                onProgress(progress)
                            }
                        }
                        output.flush()
                    }
                } ?: throw IllegalStateException("Android no pudo abrir el archivo de destino.")

                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(destination, values, null, null)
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

    private fun extensionFor(mimeType: String, mediaType: MediaType): String {
        val normalized = mimeType.lowercase()
        return when {
            normalized.contains("video/mp4") -> "mp4"
            normalized.contains("video/webm") -> "webm"
            normalized.contains("audio/mpeg") -> "mp3"
            normalized.contains("audio/mp4") || normalized.contains("audio/aac") -> "m4a"
            normalized.contains("audio/webm") -> "webm"
            mediaType == MediaType.VIDEO -> "mp4"
            else -> "m4a"
        }
    }
}
