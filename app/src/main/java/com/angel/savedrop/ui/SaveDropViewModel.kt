package com.angel.savedrop.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import androidx.lifecycle.viewModelScope
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.angel.savedrop.data.AppUiState
import com.angel.savedrop.data.DownloadWorkContract
import com.angel.savedrop.data.DownloadedFile
import com.angel.savedrop.data.HistoryStore
import com.angel.savedrop.data.MediaDownloadWorker
import com.angel.savedrop.data.MediaType
import com.angel.savedrop.data.RecentVideo
import com.angel.savedrop.data.SocialVideoApi
import com.angel.savedrop.data.ThemeMode
import com.angel.savedrop.performance.DevicePerformance
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

class SaveDropViewModel(application: Application) : AndroidViewModel(application) {
    private val performance = DevicePerformance.initialize(application)
    private val api = SocialVideoApi()
    private val historyStore = HistoryStore(application)
    private val workManager by lazy(LazyThreadSafetyMode.NONE) { WorkManager.getInstance(application) }

    private var analysisJob: Job? = null
    private var analysisGeneration = 0L

    private var downloadsLiveData: LiveData<List<WorkInfo>>? = null
    private var downloadsObserver: Observer<List<WorkInfo>>? = null
    private val previousWorkStates = mutableMapOf<UUID, WorkInfo.State>()
    private val locallyQueuedKeys = mutableMapOf<String, UUID>()
    private val sessionEnqueuedWorkIds = mutableSetOf<UUID>()

    private val _uiState = MutableStateFlow(
        AppUiState(themeMode = historyStore.loadThemeMode()),
    )
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    private val _activeDownloads = MutableStateFlow<Map<String, Int?>>(emptyMap())
    val activeDownloads: StateFlow<Map<String, Int?>> = _activeDownloads.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val storedHistory = historyStore.loadHistory()
            if (storedHistory.isNotEmpty()) {
                _uiState.update { state ->
                    if (state.history.isEmpty()) state.copy(history = storedHistory) else state
                }
            }
        }
        viewModelScope.launch {
            // Keep first-frame work off the startup critical path on mid-range devices.
            delay(if (performance.isLowRam) 260L else 140L)
            observeAllDownloads()
        }
    }

    fun updateUrl(value: String) {
        val current = _uiState.value
        if (value == current.url) return

        val cancelledAnalysis = current.isLoading
        if (cancelledAnalysis) cancelAnalysis()

        _uiState.update { state ->
            state.copy(
                url = value,
                isLoading = false,
                error = "",
                notice = if (cancelledAnalysis) "Análisis cancelado." else state.notice,
            )
        }
    }

    fun pasteUrl(value: String) {
        val cleaned = value.trim()
        if (cleaned == _uiState.value.url) return
        _uiState.update {
            it.copy(
                url = cleaned,
                error = "",
                notice = "Enlace pegado. Ya puedes analizarlo.",
            )
        }
    }

    /** Receives text sent from TikTok/X and retries transient resolver failures automatically. */
    fun handleSharedText(value: String) {
        val normalizedUrl = try {
            api.normalizeUrl(value)
        } catch (error: IllegalArgumentException) {
            showError(error.message.orEmpty())
            return
        }

        startAnalysis(
            normalizedUrl = normalizedUrl,
            initialNotice = "Enlace recibido desde Compartir. Analizando…",
        )
    }

    fun retryAnalysis() {
        val normalizedUrl = try {
            api.normalizeUrl(_uiState.value.url)
        } catch (error: IllegalArgumentException) {
            showError(error.message.orEmpty())
            return
        }
        startAnalysis(normalizedUrl, "Reintentando el análisis…")
    }

    fun clearUrl() {
        cancelAnalysis()
        _uiState.update {
            it.copy(
                url = "",
                isLoading = false,
                video = null,
                error = "",
                notice = "",
                lastDownloadedFile = null,
            )
        }
    }

    fun analyzeVideo() {
        val normalizedUrl = try {
            api.normalizeUrl(_uiState.value.url)
        } catch (error: IllegalArgumentException) {
            _uiState.update { it.copy(error = error.message.orEmpty(), notice = "") }
            return
        }

        startAnalysis(normalizedUrl, "Analizando el enlace…")
    }

    private fun startAnalysis(normalizedUrl: String, initialNotice: String) {
        cancelAnalysis()
        val generation = ++analysisGeneration

        _uiState.update {
            it.copy(
                url = normalizedUrl,
                isLoading = true,
                error = "",
                notice = initialNotice,
                video = null,
                lastDownloadedFile = null,
            )
        }

        analysisJob = viewModelScope.launch {
            try {
                val video = fetchVideoReliably(normalizedUrl, generation)
                if (generation != analysisGeneration) return@launch

                val history = withContext(Dispatchers.IO) { historyStore.saveVideo(video) }
                if (generation != analysisGeneration) return@launch

                _uiState.update {
                    it.copy(
                        isLoading = false,
                        video = video,
                        history = history,
                        error = "",
                        notice = if (video.audioUrl.isNotBlank()) {
                            "Video listo. Elige el formato que quieres guardar."
                        } else {
                            "Video de ${video.platform.displayName} listo para guardar."
                        },
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (generation != analysisGeneration) return@launch
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = error.message ?: "No se pudo conectar con el servicio de descarga.",
                        notice = "",
                    )
                }
            } finally {
                if (generation == analysisGeneration) analysisJob = null
            }
        }
    }

    private suspend fun fetchVideoReliably(normalizedUrl: String, generation: Long): com.angel.savedrop.data.VideoData {
        var lastError: Exception? = null

        for (attempt in 0 until ANALYSIS_ATTEMPTS) {
            if (generation != analysisGeneration) throw CancellationException("Análisis reemplazado")

            if (attempt > 0) {
                _uiState.update {
                    it.copy(
                        isLoading = true,
                        error = "",
                        notice = "El servicio tardó en responder. Reintentando automáticamente…",
                    )
                }
                delay(RETRY_DELAY_MS * attempt)
            }

            try {
                return withTimeout(ANALYSIS_ATTEMPT_TIMEOUT_MS) {
                    api.fetchVideo(normalizedUrl)
                }
            } catch (timeout: TimeoutCancellationException) {
                lastError = IllegalStateException(
                    "El servicio tardó demasiado en responder. Inténtalo de nuevo.",
                    timeout,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                lastError = error
                if (!isRetryableAnalysisError(error)) throw error
            }
        }

        throw lastError ?: IllegalStateException("No se pudo analizar el enlace.")
    }

    private fun isRetryableAnalysisError(error: Exception): Boolean {
        if (error is IOException) return true
        val message = error.message.orEmpty().lowercase()
        if (NON_RETRYABLE_ANALYSIS_MESSAGES.any { token -> message.contains(token) }) return false
        return RETRYABLE_ANALYSIS_MESSAGES.any { token -> message.contains(token) } || error is IllegalStateException
    }

    /** Queues a transfer. Different videos/media types run in parallel through WorkManager. */
    fun download(mediaType: MediaType, fromQuickShare: Boolean = false): Boolean {
        val current = _uiState.value
        val video = current.video ?: return false
        val downloadKey = DownloadWorkContract.downloadKey(video.platform, video.id, mediaType)

        if (_activeDownloads.value.containsKey(downloadKey) || locallyQueuedKeys.containsKey(downloadKey)) {
            showNotice("Ese archivo ya está descargándose en segundo plano.")
            return true
        }

        val remoteUrl = when (mediaType) {
            MediaType.VIDEO -> video.videoUrl
            MediaType.AUDIO -> video.audioUrl
        }
        if (remoteUrl.isBlank()) {
            showError("Ese archivo no está disponible para este video.")
            return false
        }

        val suffix = if (mediaType == MediaType.VIDEO) "video" else "audio"
        val baseName = "savedrop-${sanitize(video.id)}-$suffix"
        val request = OneTimeWorkRequestBuilder<MediaDownloadWorker>()
            .setInputData(
                workDataOf(
                    DownloadWorkContract.KEY_REMOTE_URL to remoteUrl,
                    DownloadWorkContract.KEY_SOURCE_URL to video.sourceUrl,
                    DownloadWorkContract.KEY_BASE_NAME to baseName,
                    DownloadWorkContract.KEY_MEDIA_TYPE to mediaType.name,
                    DownloadWorkContract.KEY_DOWNLOAD_KEY to downloadKey,
                    DownloadWorkContract.KEY_QUICK_SHARE_ORIGIN to fromQuickShare,
                ),
            )
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .addTag(DownloadWorkContract.TAG)
            .addTag(DownloadWorkContract.mediaTag(mediaType))
            .addTag(DownloadWorkContract.keyTag(downloadKey))
            .build()

        locallyQueuedKeys[downloadKey] = request.id
        sessionEnqueuedWorkIds += request.id
        val optimisticDownloads = _activeDownloads.value + (downloadKey to null)
        _activeDownloads.value = optimisticDownloads
        _uiState.update {
            it.copy(
                error = "",
                notice = if (optimisticDownloads.size == 1) {
                    "Descarga iniciada en segundo plano. Puedes minimizar o cerrar SaveDrop."
                } else {
                    "${optimisticDownloads.size} descargas activas en paralelo. Puedes cerrar SaveDrop."
                },
                lastDownloadedFile = null,
            )
        }
        val uniqueName = DownloadWorkContract.uniqueName(downloadKey)
        workManager.enqueueUniqueWork(uniqueName, ExistingWorkPolicy.KEEP, request)
        scheduleOptimisticQueueReconciliation(downloadKey, uniqueName, request.id)
        return true
    }

    fun selectRecent(item: RecentVideo) {
        cancelAnalysis()
        _uiState.update {
            it.copy(
                url = item.sourceUrl,
                isLoading = false,
                video = null,
                error = "",
                notice = "Enlace recuperado del historial. Presiona “Analizar video”.",
                lastDownloadedFile = null,
            )
        }
    }

    fun clearHistory() {
        _uiState.update { it.copy(history = emptyList(), notice = "Historial local eliminado.") }
        viewModelScope.launch(Dispatchers.IO) { historyStore.clearHistory() }
    }

    fun setThemeMode(mode: ThemeMode) {
        if (_uiState.value.themeMode == mode) return
        historyStore.saveThemeMode(mode)
        _uiState.update { it.copy(themeMode = mode) }
    }

    fun cycleTheme() {
        val next = when (_uiState.value.themeMode) {
            ThemeMode.DARK -> ThemeMode.LIGHT
            ThemeMode.LIGHT, ThemeMode.SYSTEM -> ThemeMode.DARK
        }
        setThemeMode(next)
    }

    fun showError(message: String) {
        _uiState.update { state ->
            if (state.error == message && state.notice.isBlank()) state
            else state.copy(error = message, notice = "")
        }
    }

    fun showNotice(message: String) {
        _uiState.update { state ->
            if (state.notice == message && state.error.isBlank()) state
            else state.copy(error = "", notice = message)
        }
    }

    private fun observeAllDownloads() {
        val liveData = workManager.getWorkInfosByTagLiveData(DownloadWorkContract.TAG)
        val observer = Observer<List<WorkInfo>> { infos ->
            val activeDownloads = LinkedHashMap<String, Int?>()

            infos.forEach { info ->
                if (!info.state.isActive()) return@forEach
                val key = DownloadWorkContract.downloadKeyFrom(info.tags) ?: return@forEach
                val rawProgress = info.progress.getInt(
                    DownloadWorkContract.KEY_PROGRESS,
                    DownloadWorkContract.UNKNOWN_PROGRESS,
                )
                activeDownloads[key] = rawProgress.takeIf { it in 0..100 }
            }

            infos.forEach { info ->
                val previous = previousWorkStates[info.id]
                val becameFinished = info.id in sessionEnqueuedWorkIds &&
                    info.state.isFinishedState() &&
                    previous?.isFinishedState() != true

                if (becameFinished) handleFinishedWork(info, activeDownloads.size)

                if (info.state.isActive()) {
                    previousWorkStates[info.id] = info.state
                } else {
                    previousWorkStates.remove(info.id)
                }
            }

            if (locallyQueuedKeys.isNotEmpty()) {
                val keyByWorkId = locallyQueuedKeys.entries.associate { (key, workId) -> workId to key }
                infos.forEach { info ->
                    val key = keyByWorkId[info.id] ?: return@forEach
                    if (info.state.isFinishedState()) locallyQueuedKeys.remove(key)
                }
                locallyQueuedKeys.keys.forEach { key -> activeDownloads.putIfAbsent(key, null) }
            }

            if (_activeDownloads.value != activeDownloads) {
                _activeDownloads.value = activeDownloads
            }
        }

        downloadsLiveData = liveData
        downloadsObserver = observer
        liveData.observeForever(observer)
    }

    private fun handleFinishedWork(info: WorkInfo, remainingActiveCount: Int) {
        sessionEnqueuedWorkIds.remove(info.id)
        when (info.state) {
            WorkInfo.State.SUCCEEDED -> {
                val uri = info.outputData.getString(DownloadWorkContract.KEY_URI)
                val fileName = info.outputData.getString(DownloadWorkContract.KEY_FILE_NAME)
                val mimeType = info.outputData.getString(DownloadWorkContract.KEY_MIME_TYPE)
                val downloadedFile = if (!uri.isNullOrBlank() && !fileName.isNullOrBlank() && !mimeType.isNullOrBlank()) {
                    DownloadedFile(Uri.parse(uri), fileName, mimeType)
                } else {
                    null
                }
                _uiState.update { state ->
                    state.copy(
                        lastDownloadedFile = downloadedFile ?: state.lastDownloadedFile,
                        error = if (state.isLoading) state.error else "",
                        notice = if (state.isLoading) {
                            state.notice
                        } else if (remainingActiveCount > 0) {
                            "Descarga completada. Quedan $remainingActiveCount en segundo plano."
                        } else if (downloadedFile != null) {
                            "Guardado en Descargas/SaveDrop como ${downloadedFile.fileName}."
                        } else {
                            "Descarga completada y guardada en Descargas/SaveDrop."
                        },
                    )
                }
            }

            WorkInfo.State.FAILED -> {
                val message = info.outputData.getString(DownloadWorkContract.KEY_ERROR)
                    ?.takeIf { it.isNotBlank() }
                    ?: "No se pudo guardar uno de los archivos."
                _uiState.update { state ->
                    if (state.isLoading) state else state.copy(error = "", notice = "Una descarga falló: $message")
                }
            }

            WorkInfo.State.CANCELLED -> {
                _uiState.update { state ->
                    if (state.isLoading) state else state.copy(error = "", notice = "Descarga cancelada.")
                }
            }

            else -> Unit
        }
    }

    private fun scheduleOptimisticQueueReconciliation(
        downloadKey: String,
        uniqueName: String,
        requestedId: UUID,
    ) {
        viewModelScope.launch {
            delay(2_500L)
            if (locallyQueuedKeys[downloadKey] != requestedId) return@launch

            val activeInfo = withContext(Dispatchers.IO) {
                try {
                    workManager.getWorkInfosForUniqueWork(uniqueName).get()
                        .firstOrNull { it.state.isActive() }
                } catch (_: Exception) {
                    null
                }
            }
            if (activeInfo == null) {
                locallyQueuedKeys.remove(downloadKey)
                sessionEnqueuedWorkIds.remove(requestedId)
                _activeDownloads.update { it - downloadKey }
            } else if (activeInfo.id != requestedId) {
                // Existing unique work won the race; track it instead of leaving a phantom entry.
                locallyQueuedKeys[downloadKey] = activeInfo.id
                sessionEnqueuedWorkIds.remove(requestedId)
                sessionEnqueuedWorkIds += activeInfo.id
            }
        }
    }

    private fun cancelAnalysis() {
        analysisGeneration++
        analysisJob?.cancel()
        analysisJob = null
    }

    private fun detachDownloadsObserver() {
        val liveData = downloadsLiveData
        val observer = downloadsObserver
        if (liveData != null && observer != null) liveData.removeObserver(observer)
        downloadsLiveData = null
        downloadsObserver = null
    }

    override fun onCleared() {
        cancelAnalysis()
        detachDownloadsObserver()
        // WorkManager owns all active downloads; they continue after this ViewModel dies.
        super.onCleared()
    }

    private fun sanitize(value: String): String {
        return INVALID_FILE_CHARACTERS.replace(value, "").take(64).ifBlank { "media" }
    }

    private fun WorkInfo.State.isActive(): Boolean {
        return this == WorkInfo.State.ENQUEUED || this == WorkInfo.State.RUNNING || this == WorkInfo.State.BLOCKED
    }

    private fun WorkInfo.State.isFinishedState(): Boolean {
        return this == WorkInfo.State.SUCCEEDED || this == WorkInfo.State.FAILED || this == WorkInfo.State.CANCELLED
    }

    private companion object {
        val INVALID_FILE_CHARACTERS = Regex("[^a-zA-Z0-9_-]")
        const val ANALYSIS_ATTEMPTS = 2
        const val ANALYSIS_ATTEMPT_TIMEOUT_MS = 16_000L
        const val RETRY_DELAY_MS = 650L
        val NON_RETRYABLE_ANALYSIS_MESSAGES = listOf(
            "privada",
            "privado",
            "eliminada",
            "eliminado",
            "no contiene",
            "no existe",
            "enlace no es válido",
            "enlace debe apuntar",
        )
        val RETRYABLE_ANALYSIS_MESSAGES = listOf(
            "timeout",
            "tiempo",
            "temporal",
            "conectar",
            "connection",
            "http 429",
            "http 500",
            "http 502",
            "http 503",
            "http 504",
            "respuesta vacía",
        )
    }
}
