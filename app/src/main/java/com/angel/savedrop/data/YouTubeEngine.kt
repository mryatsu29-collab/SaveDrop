package com.angel.savedrop.data

import android.content.Context
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.youtubedl_android.YoutubeDLRequest
import com.yausername.youtubedl_android.mapper.VideoInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Lazily initializes and wraps `youtubedl-android` (`yt-dlp` + QuickJS EJS + FFmpeg).
 * Initialization never runs on cold app start, keeping startup cost zero when unused.
 */
internal object YouTubeEngine {
    private val initMutex = Mutex()
    @Volatile
    private var initialized = false

    suspend fun ensureInitialized(context: Context) {
        if (initialized) return
        val appContext = context.applicationContext
        initMutex.withLock {
            if (initialized) return
            withContext(Dispatchers.IO) {
                YoutubeDL.getInstance().init(appContext)
                FFmpeg.getInstance().init(appContext)
            }
            initialized = true
        }
    }

    suspend fun fetchVideoInfo(context: Context, sourceUrl: String): VideoInfo {
        ensureInitialized(context)
        val request = YoutubeDLRequest(sourceUrl)
            .addOption("--no-playlist")
            .addOption("--no-warnings")
            .addOption("--socket-timeout", "15")

        return withContext(Dispatchers.IO) {
            try {
                runInterruptible(Dispatchers.IO) {
                    YoutubeDL.getInstance().getInfo(request)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (cancelled: YoutubeDL.CanceledException) {
                throw CancellationException("Análisis cancelado.", cancelled)
            } catch (error: IllegalStateException) {
                throw error
            } catch (error: YoutubeDLException) {
                throw IllegalStateException(mapYoutubeError(error), error)
            } catch (error: Exception) {
                throw IllegalStateException(mapYoutubeError(error), error)
            }
        }
    }

    suspend fun executeDownload(
        context: Context,
        request: YoutubeDLRequest,
        processId: String,
        onProgressUpdate: (Float, Long, String) -> Unit,
    ) {
        ensureInitialized(context)
        withContext(Dispatchers.IO) {
            val handle = coroutineContext[Job]?.invokeOnCompletion { cause ->
                if (cause is CancellationException) {
                    destroyProcess(processId)
                }
            }
            try {
                runInterruptible(Dispatchers.IO) {
                    YoutubeDL.getInstance().execute(request, processId, onProgressUpdate)
                }
            } catch (cancelled: CancellationException) {
                destroyProcess(processId)
                throw cancelled
            } catch (cancelled: YoutubeDL.CanceledException) {
                throw CancellationException("Descarga cancelada.", cancelled)
            } catch (error: YoutubeDLException) {
                throw IllegalStateException(mapYoutubeError(error), error)
            } finally {
                handle?.dispose()
            }
        }
    }

    suspend fun versionName(context: Context): String? {
        ensureInitialized(context)
        val appContext = context.applicationContext
        return withContext(Dispatchers.IO) {
            runCatching { YoutubeDL.getInstance().versionName(appContext) }.getOrNull()
        }
    }

    suspend fun updateStable(context: Context): YoutubeDL.UpdateStatus? {
        ensureInitialized(context)
        val appContext = context.applicationContext
        return withContext(Dispatchers.IO) {
            YoutubeDL.getInstance().updateYoutubeDL(appContext, YoutubeDL.UpdateChannel.STABLE)
        }
    }

    fun destroyProcess(processId: String): Boolean {
        return runCatching { YoutubeDL.getInstance().destroyProcessById(processId) }
            .getOrDefault(false)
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
