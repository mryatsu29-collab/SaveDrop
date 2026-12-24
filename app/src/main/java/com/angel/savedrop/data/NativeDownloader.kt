package com.angel.savedrop.data

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import kotlin.coroutines.coroutineContext

interface MediaDownloader {
    suspend fun download(
        remoteUrl: String,
        baseName: String,
        mediaType: MediaType,
        onProgress: suspend (Int?) -> Unit,
    ): DownloadedFile
}

class NativeDownloader(private val context: Context) : MediaDownloader {
    override suspend fun download(
        remoteUrl: String,
        baseName: String,
        mediaType: MediaType,
        onProgress: suspend (Int?) -> Unit,
    ): DownloadedFile = withContext(Dispatchers.IO) {
        val uri = runCatching { URI(remoteUrl) }.getOrNull()
        if (uri?.scheme?.equals("https", ignoreCase = true) != true || uri.host.isNullOrBlank()) {
            throw IllegalArgumentException("El servicio devolvió una dirección de descarga no segura.")
        }

        val connection = URL(uri.toASCIIString()).openConnection() as HttpURLConnection
        connection.connectTimeout = 25_000
        connection.readTimeout = 60_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty(
            "User-Agent",
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 SaveDrop/2.6",
        )
        connection.setRequestProperty("Accept", "*/*")
        connection.setRequestProperty("Accept-Encoding", "identity")
        if (uri.host.equals("video.twimg.com", ignoreCase = true)) {
            connection.setRequestProperty("Referer", "https://x.com/")
            connection.setRequestProperty("Origin", "https://x.com")
        }

        try {
            val status = connection.responseCode
            if (status !in 200..299) {
                throw IllegalStateException("No se pudo descargar el archivo (HTTP $status).")
            }
            if (!connection.url.protocol.equals("https", ignoreCase = true)) {
                throw IllegalStateException("La descarga fue redirigida a una conexión no segura.")
            }

            val reportedMimeType = connection.contentType
                ?.substringBefore(';')
                ?.trim()
                ?.takeIf { it.isNotBlank() }
            val mimeType = normalizedMimeType(reportedMimeType, mediaType)
            val extension = extensionFor(mimeType, mediaType)
            val fileName = "$baseName.$extension"
            val totalBytes = connection.contentLengthLong.takeIf { it > 0 }
            if (totalBytes != null && totalBytes > MAX_DOWNLOAD_BYTES) {
                throw IllegalStateException("El archivo supera el límite de seguridad de 1 GB.")
            }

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
                resolver.openOutputStream(destination, "w")?.use { rawOutput ->
                    BufferedOutputStream(rawOutput, BUFFER_SIZE).use { output ->
                        BufferedInputStream(connection.inputStream, BUFFER_SIZE).use { input ->
                            val buffer = ByteArray(BUFFER_SIZE)
                            var copied = 0L
                            var lastReported = -1
                            var lastReportAt = 0L
                            onProgress(null)

                            while (true) {
                                coroutineContext.ensureActive()
                                val count = input.read(buffer)
                                if (count < 0) break
                                output.write(buffer, 0, count)
                                copied += count
                                if (copied > MAX_DOWNLOAD_BYTES) {
                                    throw IllegalStateException("El archivo supera el límite de seguridad de 1 GB.")
                                }

                                val progress = totalBytes?.let {
                                    ((copied * 100L) / it).toInt().coerceIn(0, 100)
                                } ?: continue
                                val now = SystemClock.elapsedRealtime()
                                val shouldReport = progress == 100 ||
                                    lastReported < 0 ||
                                    progress - lastReported >= PROGRESS_STEP ||
                                    now - lastReportAt >= PROGRESS_INTERVAL_MS

                                if (shouldReport) {
                                    lastReported = progress
                                    lastReportAt = now
                                    onProgress(progress)
                                }
                            }
                            output.flush()
                        }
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

    private fun normalizedMimeType(reported: String?, mediaType: MediaType): String {
        val normalized = reported?.lowercase().orEmpty()
        val matchesMedia = when (mediaType) {
            MediaType.VIDEO -> normalized.startsWith("video/")
            MediaType.AUDIO -> normalized.startsWith("audio/")
        }
        return if (matchesMedia) normalized else when (mediaType) {
            MediaType.VIDEO -> "video/mp4"
            MediaType.AUDIO -> "audio/mp4"
        }
    }

    private companion object {
        const val BUFFER_SIZE = 128 * 1024
        const val PROGRESS_STEP = 2
        const val PROGRESS_INTERVAL_MS = 300L
        const val MAX_DOWNLOAD_BYTES = 1_073_741_824L
    }
}
