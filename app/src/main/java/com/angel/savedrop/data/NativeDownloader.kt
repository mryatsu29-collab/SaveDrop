package com.angel.savedrop.data

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import com.angel.savedrop.performance.DevicePerformance
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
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

class NativeDownloader(context: Context) : MediaDownloader {
    private val appContext = context.applicationContext

    override suspend fun download(
        remoteUrl: String,
        baseName: String,
        mediaType: MediaType,
        onProgress: suspend (Int?) -> Unit,
    ): DownloadedFile = withContext(DevicePerformance.downloadDispatcher) {
        val profile = DevicePerformance.current(appContext)
        val uri = try {
            URI(remoteUrl)
        } catch (_: Exception) {
            throw IllegalArgumentException("El servicio devolvió una dirección de descarga inválida.")
        }
        if (!uri.scheme.equals("https", ignoreCase = true) || uri.host.isNullOrBlank() || uri.userInfo != null) {
            throw IllegalArgumentException("El servicio devolvió una dirección de descarga no segura.")
        }

        val requestHeaders = buildMap {
            put("Accept", "video/*,audio/*,application/octet-stream;q=0.9,*/*;q=0.5")
            put("Accept-Encoding", "identity")
            put("Cache-Control", "no-cache")
            if (uri.host.equals("video.twimg.com", ignoreCase = true)) {
                put("Referer", "https://x.com/")
                put("Origin", "https://x.com")
            }
        }
        val connection = NetworkDefaults.openHttpsConnection(
            endpoint = URL(uri.toASCIIString()),
            connectTimeoutMs = 20_000,
            readTimeoutMs = 60_000,
            headers = requestHeaders,
        )

        try {
            val status = connection.responseCode
            if (status !in 200..299) {
                throw IllegalStateException("No se pudo descargar el archivo (HTTP $status).")
            }

            val reportedMimeType = connection.contentType
                ?.substringBefore(';')
                ?.trim()
                ?.lowercase()
                ?.takeIf(String::isNotBlank)
            validateResponseType(reportedMimeType)

            val mimeType = normalizedMimeType(reportedMimeType, mediaType)
            val extension = extensionFor(mimeType, mediaType)
            val fileName = "$baseName.$extension"
            val totalBytes = connection.contentLengthLong.takeIf { it > 0 }
            if (totalBytes != null && totalBytes > MAX_DOWNLOAD_BYTES) {
                throw IllegalStateException("El archivo supera el límite de seguridad de 1 GB.")
            }

            val resolver = appContext.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/SaveDrop/")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }

            val destination = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Android no pudo crear el archivo de descarga.")

            try {
                resolver.openOutputStream(destination, "w")?.use { rawOutput ->
                    BufferedOutputStream(rawOutput, profile.downloadBufferBytes).use { output ->
                        BufferedInputStream(connection.inputStream, profile.downloadBufferBytes).use { input ->
                            val buffer = ByteArray(profile.downloadBufferBytes)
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

                                val progress = totalBytes?.let { total ->
                                    ((copied * 100L) / total).toInt().coerceIn(0, 100)
                                } ?: continue
                                val now = SystemClock.elapsedRealtime()
                                val shouldReport = progress == 100 ||
                                    lastReported < 0 ||
                                    progress - lastReported >= profile.downloadProgressStep ||
                                    now - lastReportAt >= profile.downloadProgressIntervalMs

                                if (shouldReport) {
                                    lastReported = progress
                                    lastReportAt = now
                                    onProgress(progress)
                                }
                            }
                            if (copied <= 0L) {
                                throw java.io.IOException("El servidor devolvió un archivo vacío.")
                            }
                            if (totalBytes != null && copied < totalBytes) {
                                throw java.io.IOException("La conexión terminó antes de completar el archivo.")
                            }
                            output.flush()
                        }
                    }
                } ?: throw IllegalStateException("Android no pudo abrir el archivo de destino.")

                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                if (resolver.update(destination, values, null, null) <= 0) {
                    throw IllegalStateException("Android no pudo publicar el archivo descargado.")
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

    private fun validateResponseType(reported: String?) {
        val type = reported.orEmpty()
        if (
            type.startsWith("text/") ||
            type.contains("json") ||
            type.contains("xml") ||
            type.contains("javascript")
        ) {
            throw IllegalStateException(
                "El servidor devolvió una página en lugar del archivo multimedia. Analiza el enlace de nuevo.",
            )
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

    private fun normalizedMimeType(reported: String?, mediaType: MediaType): String {
        val normalized = reported.orEmpty()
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
        const val MAX_DOWNLOAD_BYTES = 1_073_741_824L
    }
}
