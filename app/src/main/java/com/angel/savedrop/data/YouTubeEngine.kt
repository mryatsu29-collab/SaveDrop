package com.angel.savedrop.data

import android.content.Context
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.youtubedl_android.YoutubeDLRequest
import com.yausername.youtubedl_android.mapper.VideoInfo
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * Lazily initializes and wraps `youtubedl-android` (`yt-dlp` + QuickJS EJS + FFmpeg).
 * Initialization never runs on cold app start, keeping startup cost zero when unused.
 */
internal object YouTubeEngine {
    private const val MAX_ACTIVE_PROCESSES = 4
    private val initMutex = Mutex()
    private val updateMutex = Mutex()
    private val processSlots = Semaphore(MAX_ACTIVE_PROCESSES)
    @Volatile
    private var initialized = false

    private suspend fun ensureInitialized(context: Context) {
        if (initialized) return
        val appContext = context.applicationContext
        initMutex.withLock {
            if (initialized) return
            withContext(Dispatchers.IO) {
                YouTubeEngineBinary.installBundledIfNeeded(appContext)
                try {
                    YoutubeDL.getInstance().init(appContext)
                    FFmpeg.getInstance().init(appContext)
                } catch (error: LinkageError) {
                    throw IllegalStateException(mapYoutubeError(error), error)
                }
            }
            initialized = true
        }
    }

    fun newRequest(context: Context, sourceUrl: String): YoutubeDLRequest = YoutubeDLRequest(sourceUrl)
        .addOption("--ignore-config")
        .addOption("--no-playlist")
        .addOption("--cache-dir", File(context.cacheDir, "yt_dlp_cache").absolutePath)

    suspend fun fetchVideoInfo(context: Context, sourceUrl: String): VideoInfo {
        return try {
            ensureInitialized(context)
            val request = newRequest(context, sourceUrl).addOption("--socket-timeout", "15")
            processSlots.withPermit {
                runInterruptible(Dispatchers.IO) {
                    YoutubeDL.getInstance().getInfo(request)
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (cancelled: YoutubeDL.CanceledException) {
            throw CancellationException("Análisis cancelado.", cancelled)
        } catch (error: Exception) {
            throw IllegalStateException(mapYoutubeError(error), error)
        }
    }

    suspend fun executeDownload(
        context: Context,
        processId: String,
        requestFactory: (checkFormats: Boolean) -> YoutubeDLRequest,
        onProgressUpdate: (Float, Long, String) -> Unit,
    ) {
        try {
            ensureInitialized(context)
            processSlots.withPermit {
                runInterruptible(Dispatchers.IO) {
                    val youtubeDL = YoutubeDL.getInstance()
                    try {
                        youtubeDL.execute(requestFactory(false), processId, onProgressUpdate)
                    } catch (firstError: YoutubeDLException) {
                        if (!shouldCheckAlternateFormats(firstError)) throw firstError
                        try {
                            youtubeDL.execute(requestFactory(true), processId, onProgressUpdate)
                        } catch (retryError: YoutubeDLException) {
                            retryError.addSuppressed(firstError)
                            throw retryError
                        }
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            destroyProcess(processId)
            throw cancelled
        } catch (cancelled: YoutubeDL.CanceledException) {
            throw CancellationException("Descarga cancelada.", cancelled)
        } catch (error: Exception) {
            throw IllegalStateException(mapYoutubeError(error), error)
        }
    }

    suspend fun versionName(context: Context): String? {
        ensureInitialized(context)
        return withContext(Dispatchers.IO) {
            YouTubeEngineBinary.version(context.applicationContext)
        }
    }

    suspend fun updateStable(context: Context): YoutubeDL.UpdateStatus {
        ensureInitialized(context)
        // Python may reopen the zipapp during a session, so replace it between sessions.
        return updateMutex.withLock {
            var acquired = 0
            try {
                repeat(MAX_ACTIVE_PROCESSES) {
                    processSlots.acquire()
                    acquired++
                }
                withContext(Dispatchers.IO) { YouTubeEngineBinary.updateStable(context.applicationContext) }
            } finally {
                repeat(acquired) { processSlots.release() }
            }
        }
    }

    fun destroyProcess(processId: String): Boolean {
        return runCatching { YoutubeDL.getInstance().destroyProcessById(processId) }
            .getOrDefault(false)
    }

    internal fun shouldCheckAlternateFormats(error: Throwable): Boolean {
        val detail = error.message.orEmpty().lowercase()
        return detail.contains("http error 403") || detail.contains("requested format is not available")
    }

    internal fun mapYoutubeError(error: Throwable): String {
        val raw = error.message.orEmpty()
        val lower = raw.lowercase()
        return when {
            lower.contains("private video") || lower.contains("video is private") ->
                "Este video de YouTube es privado y no se puede descargar."
            lower.contains("video unavailable") || lower.contains("has been removed") ->
                "Este video de YouTube no está disponible o fue eliminado."
            lower.contains("sign in to confirm") || lower.contains("age") && lower.contains("restrict") ->
                "YouTube exige verificación de cuenta para este video."
            lower.contains("http error 429") || lower.contains("too many requests") ->
                "YouTube limitó temporalmente las peticiones desde tu red. Inténtalo más tarde."
            lower.contains("no space left") || lower.contains("enospc") ->
                "No hay espacio suficiente en el dispositivo para guardar este archivo."
            lower.contains("unable to resolve host") || lower.contains("timed out") || lower.contains("network") ->
                "No se pudo conectar con YouTube. Comprueba tu conexión a internet."
            else ->
                "No se pudo procesar el enlace de YouTube. Actualiza el motor yt-dlp en Ajustes si el problema continúa."
        }
    }
}
