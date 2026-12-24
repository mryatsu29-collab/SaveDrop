package com.angel.savedrop.data

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import com.angel.savedrop.environment.VariantAccess
import com.angel.savedrop.performance.DevicePerformance
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/**
 * Downloads YouTube streams via `YouTubeEngine` (`yt-dlp` + QuickJS + FFmpeg) into a temporary
 * staging directory, muxes to MP4/MKV/M4A, publishes directly to `MediaStore.Downloads`, and cleans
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
    ): DownloadedFile = withContext(Dispatchers.IO) {
        VariantAccess.awaitTransfer(baseName)
        onProgress(null)

        val stagingRoot = Files.createDirectories(File(appContext.cacheDir, "yt_stage").toPath())
        val stageDir = Files.createTempDirectory(stagingRoot, "$processId-").toFile()

        try {
            var outputDir = Files.createDirectory(File(stageDir, "primary").toPath()).toFile()
            coroutineScope {
                val progressChannel = Channel<Int?>(Channel.CONFLATED)
                launch {
                    var lastEmitted = -2
                    for (value in progressChannel) {
                        val code = value ?: -1
                        if (code != lastEmitted) {
                            lastEmitted = code
                            onProgress(value)
                        }
                    }
                }
                try {
                    YouTubeEngine.executeDownload(
                        context = appContext,
                        processId = processId,
                        requestFactory = { checkFormats ->
                            if (checkFormats) {
                                outputDir.deleteRecursively()
                                outputDir = Files.createDirectory(File(stageDir, "retry").toPath()).toFile()
                                progressChannel.trySend(null)
                            }
                            buildRequest(sourceUrl, outputDir, mediaType, formatSelector, checkFormats)
                        },
                    ) { pct, _, _ ->
                        val mapped = if (pct >= 0f) pct.toInt().coerceIn(0, 96) else null
                        progressChannel.trySend(mapped)
                    }
                } finally {
                    progressChannel.close()
                }
            }

            coroutineContext.ensureActive()
            onProgress(98)
            val stagedFile = locateOutputFile(outputDir, mediaType)
                ?: throw IOException("No se generó el archivo final tras la descarga.")

            publishToMediaStore(stagedFile, baseName, onProgress)
        } finally {
            stageDir.deleteRecursively()
        }
    }

    private fun buildRequest(
        sourceUrl: String,
        stageDir: File,
        mediaType: MediaType,
        formatSelector: String?,
        checkFormats: Boolean,
    ): YoutubeDLRequest {
        val request = YouTubeEngine.newRequest(appContext, sourceUrl)
            .addOption("--no-mtime")
            .addOption("--socket-timeout", "20")
            .addOption("--retries", "3")
            .addOption("--fragment-retries", "3")
            .addOption("--paths", stageDir.absolutePath)
            .addOption("--output", "$STAGED_FILE_NAME.%(ext)s")
        if (checkFormats) request.addOption("--check-formats")

        if (mediaType == MediaType.VIDEO) {
            val selector = formatSelector?.takeIf { it.isNotBlank() } ?: YouTubeVideoApi.selectorForHeight(1080)
            request
                .addOption("-f", selector)
                .addOption("--merge-output-format", "mp4/mkv")
        } else {
            request
                .addOption("-f", "ba[acodec^=mp4a]/ba/b")
                .addOption("-x")
                .addOption("--audio-format", "m4a")
                .addOption("--audio-quality", "0")
        }
        return request
    }

    private suspend fun publishToMediaStore(
        sourceFile: File,
        baseName: String,
        onProgress: suspend (Int?) -> Unit,
    ): DownloadedFile {
        val ext = sourceFile.extension
        val mimeType = when (ext) {
            "mp4" -> "video/mp4"
            "webm" -> "video/webm"
            "mkv" -> "video/x-matroska"
            "3gp" -> "video/3gpp"
            "mov" -> "video/quicktime"
            else -> "audio/mp4"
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
            return DownloadedFile(destination, actualName, mimeType)
        } catch (error: Throwable) {
            runCatching { resolver.delete(destination, null, null) }
                .onFailure { error.addSuppressed(it) }
            throw error
        }
    }

    companion object {
        private const val STAGED_FILE_NAME = "download"
        private val videoExtensions = listOf("mp4", "mkv", "webm", "3gp", "mov")

        internal fun locateOutputFile(stageDir: File, mediaType: MediaType): File? {
            val extensions = if (mediaType == MediaType.VIDEO) videoExtensions else listOf("m4a")
            return extensions.firstNotNullOfOrNull { extension ->
                File(stageDir, "$STAGED_FILE_NAME.$extension").takeIf { it.isFile && it.length() > 0L }
            }
        }
    }
}
