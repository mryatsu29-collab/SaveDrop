package com.angel.savedrop.data

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import com.angel.savedrop.environment.VariantAccess
import com.angel.savedrop.performance.DevicePerformance
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.IOException
import java.util.Locale

/**
 * Downloads YouTube streams via `YouTubeEngine` (`yt-dlp` + QuickJS + FFmpeg) into a temporary
 * staging directory, muxes to MP4/M4A, publishes directly to `MediaStore.Downloads`, and cleans
 * up temporary staging files even on error or cancellation.
 */
internal class YouTubeDownloader(context: Context) {
    private val appContext = context.applicationContext

    suspend fun download(
        sourceUrl: String,
        baseName: String,
        mediaType: MediaType,
        formatSelector: String?,
        processId: String,
        onProgress: suspend (Int?) -> Unit,
    ): DownloadedFile {
        YouTubeEngine.ensureInitialized(appContext)
        VariantAccess.awaitTransfer(baseName)
        onProgress(null)

        val stageDir = File(appContext.cacheDir, "yt_stage/$processId").apply {
            deleteRecursively()
            mkdirs()
        }

        return try {
            val request = buildRequest(sourceUrl, stageDir, baseName, mediaType, formatSelector)
            coroutineScope {
                val progressChannel = Channel<Int?>(Channel.CONFLATED)
                val progressCollector = launch {
                    var lastEmitted = -2
                    for (value in progressChannel) {
                        val code = value ?: -1
                        if (code != lastEmitted) {
                            lastEmitted = code
                            onProgress(value)
                        }
                    }
                }
                val downloadTask = async(Dispatchers.IO) {
                    YouTubeEngine.executeDownload(appContext, request, processId) { pct, _, _ ->
                        val mapped = if (pct >= 0f) pct.toInt().coerceIn(0, 96) else null
                        progressChannel.trySend(mapped)
                    }
                }
                try {
                    downloadTask.await()
                } finally {
                    progressChannel.close()
                    progressCollector.join()
                }
            }

            coroutineContext.ensureActive()
            onProgress(98)
            val stagedFile = locateOutputFile(stageDir, mediaType)
                ?: throw IOException("No se generó el archivo final tras la descarga.")

            publishToMediaStore(stagedFile, baseName, mediaType, onProgress)
        } finally {
            stageDir.deleteRecursively()
        }
    }

    private fun buildRequest(
        sourceUrl: String,
        stageDir: File,
        baseName: String,
        mediaType: MediaType,
        formatSelector: String?,
    ): YoutubeDLRequest {
        val outputTemplate = File(stageDir, "$baseName.%(ext)s").absolutePath
        val request = YoutubeDLRequest(sourceUrl)
            .addOption("--no-playlist")
            .addOption("--no-mtime")
            .addOption("--no-warnings")
            .addOption("--socket-timeout", "20")
            .addOption("--retries", "3")
            .addOption("--fragment-retries", "3")
            .addOption("--output", outputTemplate)

        if (mediaType == MediaType.VIDEO) {
            val selector = formatSelector?.takeIf { it.isNotBlank() } ?: DEFAULT_VIDEO_SELECTOR
            request
                .addOption("-f", selector)
                .addOption("--merge-output-format", "mp4")
        } else {
            request
                .addOption("-f", "ba/b")
                .addOption("-x")
                .addOption("--audio-format", "m4a")
                .addOption("--audio-quality", "0")
        }
        return request
    }

    private fun locateOutputFile(stageDir: File, mediaType: MediaType): File? {
        val candidates = stageDir.listFiles()
            ?.filter { file ->
                file.isFile &&
                    file.length() > 0L &&
                    !file.name.endsWith(".part", ignoreCase = true) &&
                    !file.name.endsWith(".ytdl", ignoreCase = true) &&
                    !file.name.endsWith(".tmp", ignoreCase = true)
            }
            .orEmpty()
        if (candidates.isEmpty()) return null
        val preferredExts = if (mediaType == MediaType.VIDEO) {
            listOf("mp4", "mkv", "webm")
        } else {
            listOf("m4a", "mp3", "opus", "ogg")
        }
        for (ext in preferredExts) {
            candidates.firstOrNull { it.extension.equals(ext, ignoreCase = true) }?.let { return it }
        }
        return candidates.maxByOrNull { it.length() }
    }

    private suspend fun publishToMediaStore(
        sourceFile: File,
        baseName: String,
        mediaType: MediaType,
        onProgress: suspend (Int?) -> Unit,
    ): DownloadedFile = withContext(Dispatchers.IO) {
        val ext = sourceFile.extension.lowercase(Locale.ROOT).ifBlank {
            if (mediaType == MediaType.VIDEO) "mp4" else "m4a"
        }
        val mimeType = when (ext) {
            "mp4" -> "video/mp4"
            "webm" -> if (mediaType == MediaType.VIDEO) "video/webm" else "audio/webm"
            "mkv" -> "video/x-matroska"
            "m4a" -> "audio/mp4"
            "mp3" -> "audio/mpeg"
            "opus", "ogg" -> "audio/ogg"
            else -> if (mediaType == MediaType.VIDEO) "video/mp4" else "audio/mp4"
        }
        val requestedName = "$baseName.$ext"
        val resolver = appContext.contentResolver
        val profile = DevicePerformance.current(appContext)
        val totalBytes = sourceFile.length().takeIf { it > 0L }

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, requestedName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(
                MediaStore.MediaColumns.RELATIVE_PATH,
                "${Environment.DIRECTORY_DOWNLOADS}/${VariantAccess.downloadDirectory}/",
            )
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        val destination = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Android no pudo crear el archivo de descarga.")

        try {
            resolver.openOutputStream(destination, "w")?.use { rawOut ->
                BufferedOutputStream(rawOut, profile.downloadBufferBytes).use { output ->
                    BufferedInputStream(sourceFile.inputStream(), profile.downloadBufferBytes).use { input ->
                        val buffer = ByteArray(profile.downloadBufferBytes)
                        var copied = 0L
                        while (true) {
                            coroutineContext.ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            try {
                                output.write(buffer, 0, count)
                            } catch (ioError: IOException) {
                                throw DownloadStorageException(ioError)
                            }
                            copied += count
                            VariantAccess.progress(baseName, copied, totalBytes)
                        }
                        if (copied <= 0L) {
                            throw IOException("El archivo descargado resultó vacío.")
                        }
                        try {
                            output.flush()
                        } catch (ioError: IOException) {
                            throw DownloadStorageException(ioError)
                        }
                    }
                }
            } ?: throw IllegalStateException("Android no pudo abrir el archivo de destino.")

            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            if (resolver.update(destination, values, null, null) <= 0) {
                throw IllegalStateException("Android no pudo publicar el archivo descargado.")
            }
            val actualName = runCatching {
                resolver.query(
                    destination,
                    arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0)?.takeIf { it.isNotBlank() } else null
                }
            }.getOrNull() ?: requestedName

            onProgress(100)
            DownloadedFile(destination, actualName, mimeType)
        } catch (error: Throwable) {
            runCatching { resolver.delete(destination, null, null) }
                .onFailure { error.addSuppressed(it) }
            throw error
        }
    }

    private companion object {
        const val DEFAULT_VIDEO_SELECTOR =
            "bv*[height<=1080][vcodec^=avc]+ba[acodec^=mp4a]/bv*[height<=1080]+ba/b[height<=1080]/bv*+ba/b"
    }
}
