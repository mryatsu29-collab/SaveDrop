package com.angel.savedrop.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import androidx.lifecycle.viewModelScope
import androidx.core.net.toUri
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkQuery
import androidx.work.workDataOf
import com.angel.savedrop.data.AppUiState
import com.angel.savedrop.data.DownloadHistoryRepository
import com.angel.savedrop.data.DownloadWorkContract
import com.angel.savedrop.data.DownloadedFile
import com.angel.savedrop.data.HistoryQuery
import com.angel.savedrop.data.HistoryStore
import com.angel.savedrop.data.MediaDownloadWorker
import com.angel.savedrop.data.MediaType
import com.angel.savedrop.data.SocialVideoApi
import com.angel.savedrop.data.SourcePlatform
import com.angel.savedrop.data.ThemeMode
import com.angel.savedrop.data.YouTubeEngine
import com.angel.savedrop.data.YouTubeVideoApi
import com.yausername.youtubedl_android.YoutubeDL
import com.angel.savedrop.performance.DevicePerformance
import com.angel.savedrop.performance.DeviceTier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

data class DownloadOutcome(
    val file: DownloadedFile? = null,
    val error: String = "",
    val cancelled: Boolean = false,
)

class SaveDropViewModel(application: Application) : AndroidViewModel(application) {
    private val performance = DevicePerformance.initialize(application)
    private val api = SocialVideoApi(application)
    private val historyStore = HistoryStore(application)
    private val downloadHistory = DownloadHistoryRepository.get(application)
    private val workManager by lazy(LazyThreadSafetyMode.NONE) { WorkManager.getInstance(application) }

    private var analysisJob: Job? = null
    private var historyBootstrapJob: Job? = null
    private var historyLoadJob: Job? = null
    private var historySearchJob: Job? = null
    private var historyAvailabilityJob: Job? = null
    private var analysisGeneration = 0L
    private var historyGeneration = 0L

    private var downloadsLiveData: LiveData<List<WorkInfo>>? = null
    private var downloadsObserver: Observer<List<WorkInfo>>? = null
    private val completionObservers =
        mutableMapOf<UUID, Pair<LiveData<WorkInfo?>, Observer<WorkInfo?>>>()
    private val handledFinishedWorkIds = LinkedHashSet<UUID>()
    private val locallyQueuedKeys = mutableMapOf<String, UUID>()

    private val _uiState = MutableStateFlow(
        AppUiState(themeMode = historyStore.loadThemeMode()),
    )
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    private val _activeDownloads = MutableStateFlow<Map<String, Int?>>(emptyMap())
    val activeDownloads: StateFlow<Map<String, Int?>> = _activeDownloads.asStateFlow()
    private val _downloadOutcomes = MutableStateFlow<Map<String, DownloadOutcome>>(emptyMap())
    val downloadOutcomes = _downloadOutcomes.asStateFlow()
    private val _historyState = MutableStateFlow(HistoryUiState())
    val historyState: StateFlow<HistoryUiState> = _historyState.asStateFlow()
    private val _ytDlpVersion = MutableStateFlow<String?>(null)
    val ytDlpVersion: StateFlow<String?> = _ytDlpVersion.asStateFlow()
    private val _updatingYouTubeEngine = MutableStateFlow(false)
    val updatingYouTubeEngine: StateFlow<Boolean> = _updatingYouTubeEngine.asStateFlow()

    fun ensureHistoryLoaded() {
        if (historyBootstrapJob != null) return
        historyBootstrapJob = viewModelScope.launch {
            val initialized = runCatching {
                withContext(Dispatchers.IO) { downloadHistory.initialize() }
            }.isSuccess
            if (!initialized) {
                _historyState.update {
                    it.copy(
                        initialLoading = false,
                        refreshing = false,
                        error = "No se pudo abrir el historial local.",
                    )
                }
                return@launch
            }

            // Paint the first database page before doing the optional MediaStore migration.
            launchHistoryLoad(reset = true, showInitialLoading = true)?.join()
            delay(if (performance.isLowRam) 700L else 420L)

            val importedExistingMedia = runCatching {
                withContext(Dispatchers.IO) {
                    downloadHistory.importExistingSaveDropMediaIfNeeded()
                }
            }.getOrDefault(false)
            if (importedExistingMedia) {
                launchHistoryLoad(reset = true)?.join()
            }

            // A bounded stale check avoids opening every file during application startup.
            delay(if (performance.isLowRam) 900L else 520L)
            refreshOneStaleAvailabilityBatch()
        }
    }

    init {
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
                video = null,
                lastDownloadedFile = null,
                error = "",
                notice = if (cancelledAnalysis) "Análisis cancelado." else "",
            )
        }
    }

    fun pasteUrl(value: String) {
        val cleaned = value.trim()
        val current = _uiState.value
        if (cleaned == current.url) return
        if (current.isLoading) cancelAnalysis()
        _uiState.update {
            it.copy(
                url = cleaned,
                isLoading = false,
                video = null,
                lastDownloadedFile = null,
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
            clearUrl()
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

    fun analyzeSourceUrl(value: String) {
        val normalizedUrl = try {
            api.normalizeUrl(value)
        } catch (error: IllegalArgumentException) {
            showError(error.message.orEmpty())
            return
        }
        startAnalysis(normalizedUrl, "Recuperando el video desde el historial…")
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
                selectedQualityId = "",
                lastDownloadedFile = null,
            )
        }

        analysisJob = viewModelScope.launch {
            try {
                val video = fetchVideoReliably(normalizedUrl, generation)
                if (generation != analysisGeneration) return@launch

                _uiState.update {
                    it.copy(
                        isLoading = false,
                        video = video,
                        selectedQualityId = video.qualityOptions.firstOrNull()?.id.orEmpty(),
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
        val isYouTube = YouTubeVideoApi.isYouTubeUrl(normalizedUrl)
        val timeoutMs = if (isYouTube) YOUTUBE_ANALYSIS_TIMEOUT_MS else ANALYSIS_ATTEMPT_TIMEOUT_MS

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
                return withTimeout(timeoutMs) {
                    api.fetchVideo(normalizedUrl)
                }
            } catch (timeout: TimeoutCancellationException) {
                val timeoutError = IllegalStateException(
                    "El servicio tardó demasiado en responder. Inténtalo de nuevo.",
                    timeout,
                )
                // A retry restarts the local YouTube JavaScript solver from the beginning.
                if (isYouTube) throw timeoutError
                lastError = timeoutError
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

    fun selectQuality(qualityId: String) {
        _uiState.update { state ->
            if (state.selectedQualityId == qualityId) state else state.copy(selectedQualityId = qualityId)
        }
    }

    /** Queues a transfer. Different videos/media types run in parallel through WorkManager. */
    fun download(
        mediaType: MediaType,
        fromQuickShare: Boolean = false,
        qualityId: String? = null,
    ): Boolean {
        return try {
            enqueueDownload(mediaType, fromQuickShare, qualityId)
        } catch (error: Exception) {
            android.util.Log.e("SaveDropDownload", "Could not enqueue download", error)
            showError("No se pudo preparar la descarga. Intenta analizar el enlace de nuevo.")
            false
        }
    }

    fun cancelDownload(key: String) {
        workManager.cancelUniqueWork(DownloadWorkContract.uniqueName(key))
    }

    fun trackDownload(key: String) {
        viewModelScope.launch {
            try {
                val info = withContext(Dispatchers.IO) {
                    workManager.getWorkInfosForUniqueWork(DownloadWorkContract.uniqueName(key))
                        .get().firstOrNull()
                }
                if (info != null) observeWorkCompletion(info.id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                android.util.Log.e("SaveDropDownload", "Could not restore download observer", error)
                showError("No se pudo consultar el estado de la descarga.")
            }
        }
    }

    private fun enqueueDownload(
        mediaType: MediaType,
        fromQuickShare: Boolean,
        explicitQualityId: String?,
    ): Boolean {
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

        val activeQualityId = explicitQualityId ?: current.selectedQualityId
        val selectedOption = if (mediaType == MediaType.VIDEO && video.platform == SourcePlatform.YOUTUBE) {
            video.qualityOptions.firstOrNull { it.id == activeQualityId } ?: video.qualityOptions.firstOrNull()
        } else {
            null
        }
        val suffix = if (mediaType == MediaType.VIDEO) "video" else "audio"
        val qualitySuffix = selectedOption?.maxHeight?.takeIf { it > 0 }?.let { "-${it}p" }.orEmpty()
        val baseName = "savedrop-${sanitize(video.id)}$qualitySuffix-$suffix"
        val request = OneTimeWorkRequestBuilder<MediaDownloadWorker>()
            .setInputData(
                workDataOf(
                    DownloadWorkContract.KEY_REMOTE_URL to remoteUrl,
                    DownloadWorkContract.KEY_SOURCE_URL to video.sourceUrl,
                    DownloadWorkContract.KEY_BASE_NAME to baseName,
                    DownloadWorkContract.KEY_MEDIA_TYPE to mediaType.name,
                    DownloadWorkContract.KEY_DOWNLOAD_KEY to downloadKey,
                    DownloadWorkContract.KEY_QUICK_SHARE_ORIGIN to fromQuickShare,
                    DownloadWorkContract.KEY_TITLE to video.title.take(512),
                    DownloadWorkContract.KEY_AUTHOR_NAME to video.author.nickname.take(120),
                    DownloadWorkContract.KEY_COVER_URL to video.coverUrl.takeIf { it.length <= 2048 }.orEmpty(),
                    DownloadWorkContract.KEY_DURATION_MS to video.durationSeconds.coerceAtLeast(0) * 1_000L,
                    DownloadWorkContract.KEY_PLATFORM to video.platform.name,
                    DownloadWorkContract.KEY_FORMAT_SELECTOR to selectedOption?.formatSelector.orEmpty(),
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

        val denied = com.angel.savedrop.environment.VariantAccess.admit(
            getApplication(), mediaType == MediaType.AUDIO, request.id.toString(),
        )
        if (denied != null) {
            showError(denied)
            return false
        }
        _downloadOutcomes.update { it - downloadKey }
        val operation = try {
            workManager.enqueueUniqueWork(
                DownloadWorkContract.uniqueName(downloadKey), ExistingWorkPolicy.KEEP, request,
            )
        } catch (error: Exception) {
            com.angel.savedrop.environment.VariantAccess.refund(getApplication(), request.id.toString())
            throw error
        }
        locallyQueuedKeys[downloadKey] = request.id
        com.angel.savedrop.environment.VariantAccess.queued(getApplication(), request.id.toString(), baseName, video.title, video.sourceUrl)
        observeWorkCompletion(request.id)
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
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { operation.result.get() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                android.util.Log.e("SaveDropDownload", "Queue persistence failed", error)
                com.angel.savedrop.environment.VariantAccess.refund(getApplication(), request.id.toString())
                locallyQueuedKeys.remove(downloadKey)
                detachCompletionObserver(request.id)
                _activeDownloads.update { it - downloadKey }
                _downloadOutcomes.update {
                    it + (downloadKey to DownloadOutcome(error = "No se pudo registrar la descarga. Reintenta."))
                }
            }
        }
        scheduleOptimisticQueueReconciliation(downloadKey, uniqueName, request.id)
        return true
    }

    fun clearHistory() {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) { downloadHistory.clearHistory() }
            }.onSuccess {
                showNotice("Historial local eliminado.")
                reloadHistory()
            }.onFailure {
                showError("No se pudo limpiar el historial.")
            }
        }
    }

    fun removeHistoryRecords(ids: Collection<Long>) {
        val recordIds = ids.distinct()
        if (recordIds.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) { downloadHistory.removeRecords(recordIds) }
            }.onSuccess {
                showNotice(
                    if (recordIds.size == 1) "Registro eliminado del historial."
                    else "${recordIds.size} registros eliminados del historial.",
                )
                reloadHistory()
            }.onFailure {
                showError("No se pudieron eliminar los registros seleccionados.")
            }
        }
    }

    fun deleteHistoryFiles(ids: Collection<Long>, removeRecords: Boolean) {
        val recordIds = ids.distinct()
        if (recordIds.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    downloadHistory.deleteFiles(recordIds, removeRecords)
                }
            }.onSuccess { result ->
                // Keep an unlocalized message in state; the UI resolves it in the current language.
                val message = "Archivos eliminados: ${result.deletedFiles}. No eliminados: ${result.failedFiles}."
                showNotice(message)
                reloadHistory()
            }.onFailure {
                showError("No se pudieron eliminar los archivos seleccionados.")
            }
        }
    }

    /**
     * Changes SQL-backed filters. Text changes are debounced, while chips and sort changes are
     * applied immediately. The previous page remains visible until its replacement is ready.
     */
    fun updateHistoryQuery(query: HistoryQuery) {
        val normalized = query.copy(text = query.text.take(MAX_HISTORY_SEARCH_LENGTH))
        val previous = _historyState.value.query
        if (previous == normalized) return

        historySearchJob?.cancel()
        historyLoadJob?.cancel()
        historyGeneration++
        _historyState.update { state ->
            state.copy(
                query = normalized,
                initialLoading = state.records.isEmpty(),
                refreshing = state.records.isNotEmpty(),
                loadingMore = false,
                error = "",
            )
        }

        historySearchJob = viewModelScope.launch {
            if (previous.text != normalized.text) delay(HISTORY_SEARCH_DEBOUNCE_MS)
            launchHistoryLoad(reset = true)?.join()
        }
    }

    fun loadMoreHistory() {
        val state = _historyState.value
        if (
            state.initialLoading ||
            state.refreshing ||
            state.loadingMore ||
            !state.canLoadMore
        ) {
            return
        }
        launchHistoryLoad(reset = false)
    }

    /** Reloads only the first page rather than materializing the complete history. */
    fun reloadHistory() {
        historySearchJob?.cancel()
        launchHistoryLoad(reset = true)
    }

    fun refreshHistoryAvailability() {
        if (_historyState.value.checkingFiles) return
        historyAvailabilityJob?.cancel()
        historyAvailabilityJob = viewModelScope.launch {
            _historyState.update { it.copy(checkingFiles = true, error = "") }
            val staleBefore = System.currentTimeMillis()
            val batchSize = historyAvailabilityBatchSize()
            var inspected = 0
            var changed = 0
            val outcome = runCatching {
                withContext(Dispatchers.IO) {
                    while (isActive) {
                        val result = downloadHistory.refreshAvailabilityBatch(
                            staleBefore = staleBefore,
                            limit = batchSize,
                            refreshMetadata = false,
                        )
                        inspected += result.inspected
                        changed += result.changed
                        if (result.inspected < batchSize) break
                        yield()
                    }
                }
            }
            _historyState.update { it.copy(checkingFiles = false) }
            outcome.onSuccess {
                if (changed > 0) reloadHistory()
                showNotice(
                    when {
                        inspected == 0 -> "El historial ya estaba actualizado."
                        changed == 0 -> "Se comprobaron $inspected archivos."
                        else -> "Se comprobaron $inspected archivos; $changed cambiaron."
                    },
                )
            }.onFailure { error ->
                if (error !is CancellationException) {
                    _historyState.update {
                        it.copy(error = "No se pudo comprobar la disponibilidad de los archivos.")
                    }
                }
            }
        }
    }

    fun savePlaybackPosition(recordId: Long, positionMs: Long) {
        val cleanPosition = positionMs.coerceAtLeast(0L)
        _historyState.update { state ->
            if (state.records.none { it.id == recordId && it.lastPositionMs != cleanPosition }) {
                state
            } else {
                state.copy(
                    records = state.records.map { record ->
                        if (record.id == recordId) record.copy(lastPositionMs = cleanPosition) else record
                    },
                )
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                downloadHistory.updatePlaybackPosition(recordId, cleanPosition)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                android.util.Log.e("SaveDropHistory", "Could not persist playback position", error)
                showError("No se pudo guardar la posición de reproducción.")
            }
        }
    }

    fun relinkHistoryRecord(recordId: Long, uri: Uri) {
        viewModelScope.launch {
            val linked = runCatching {
                withContext(Dispatchers.IO) {
                    downloadHistory.relinkRecord(recordId, uri)
                }
            }.getOrDefault(false)
            if (linked) {
                showNotice("Archivo localizado y registro actualizado.")
                reloadHistory()
            } else {
                showError("No se pudo abrir el archivo seleccionado.")
            }
        }
    }

    private fun launchHistoryLoad(
        reset: Boolean,
        showInitialLoading: Boolean = false,
    ): Job? {
        val snapshot = _historyState.value
        if (
            !reset &&
            (
                snapshot.initialLoading ||
                    snapshot.refreshing ||
                    snapshot.loadingMore ||
                    !snapshot.canLoadMore
                )
        ) {
            return null
        }

        if (reset) {
            historyLoadJob?.cancel()
        } else if (historyLoadJob?.isActive == true) {
            return null
        }

        val generation = ++historyGeneration
        val query = snapshot.query
        val offset = if (reset) 0 else snapshot.records.size
        _historyState.update { state ->
            state.copy(
                initialLoading = reset && (showInitialLoading || state.records.isEmpty()),
                refreshing = reset && !showInitialLoading && state.records.isNotEmpty(),
                loadingMore = !reset,
                error = "",
            )
        }

        val job = viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    downloadHistory.loadPage(
                        query = query,
                        offset = offset,
                        limit = historyPageSize(),
                        includeFilterOptions = reset,
                    )
                }
            }
            if (generation != historyGeneration || _historyState.value.query != query) {
                return@launch
            }

            result.onSuccess { page ->
                _historyState.update { state ->
                    if (state.query != query) {
                        state
                    } else {
                        val records = if (reset) {
                            page.records
                        } else {
                            (state.records + page.records).distinctBy { it.id }
                        }
                        state.copy(
                            records = records,
                            allCount = page.allCount.takeIf { it >= 0 } ?: state.allCount,
                            filteredCount = page.filteredCount.takeIf { it >= 0 }
                                ?: state.filteredCount,
                            formats = if (reset) page.formats else state.formats,
                            resolutions = if (reset) page.resolutions else state.resolutions,
                            initialLoading = false,
                            refreshing = false,
                            loadingMore = false,
                            error = "",
                        )
                    }
                }
            }.onFailure { error ->
                if (error !is CancellationException) {
                    _historyState.update { state ->
                        if (state.query != query) {
                            state
                        } else {
                            state.copy(
                                initialLoading = false,
                                refreshing = false,
                                loadingMore = false,
                                error = "No se pudo cargar el historial.",
                            )
                        }
                    }
                }
            }
            if (generation == historyGeneration) historyLoadJob = null
        }
        historyLoadJob = job
        return job
    }

    private fun refreshOneStaleAvailabilityBatch() {
        if (historyAvailabilityJob?.isActive == true) return
        historyAvailabilityJob = viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    downloadHistory.refreshAvailabilityBatch(
                        staleBefore = System.currentTimeMillis() - AVAILABILITY_STALE_AFTER_MS,
                        limit = if (performance.isLowRam) 10 else 24,
                        refreshMetadata = false,
                    )
                }
            }.getOrNull()
            if (result != null && result.changed > 0) reloadHistory()
        }
    }

    private fun historyPageSize(): Int {
        return when (performance.tier) {
            DeviceTier.LOW -> 32
            DeviceTier.BALANCED -> 56
            DeviceTier.HIGH -> 72
        }
    }

    private fun historyAvailabilityBatchSize(): Int {
        return when (performance.tier) {
            DeviceTier.LOW -> 24
            DeviceTier.BALANCED -> 48
            DeviceTier.HIGH -> 72
        }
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
        val activeQuery = WorkQuery.Builder
            .fromTags(listOf(DownloadWorkContract.TAG))
            .addStates(
                listOf(
                    WorkInfo.State.ENQUEUED,
                    WorkInfo.State.RUNNING,
                    WorkInfo.State.BLOCKED,
                ),
            )
            .build()
        val liveData = workManager.getWorkInfosLiveData(activeQuery)
        val observer = Observer<List<WorkInfo>> { infos ->
            val activeDownloads = LinkedHashMap<String, Int?>()

            infos.forEach { info ->
                val key = DownloadWorkContract.downloadKeyFrom(info.tags) ?: return@forEach
                val rawProgress = info.progress.getInt(
                    DownloadWorkContract.KEY_PROGRESS,
                    DownloadWorkContract.UNKNOWN_PROGRESS,
                )
                activeDownloads[key] = rawProgress.takeIf { it in 0..100 }
                // Observe only the handful of active ids individually for their terminal event.
                observeWorkCompletion(info.id)
            }

            if (locallyQueuedKeys.isNotEmpty()) {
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

    private fun observeWorkCompletion(workId: UUID) {
        if (
            workId in completionObservers ||
            workId in handledFinishedWorkIds
        ) {
            return
        }
        val liveData = workManager.getWorkInfoByIdLiveData(workId)
        lateinit var observer: Observer<WorkInfo?>
        observer = Observer { info ->
            if (info == null || !info.state.isFinishedState()) return@Observer
            if (handledFinishedWorkIds.add(info.id)) {
                while (handledFinishedWorkIds.size > MAX_HANDLED_WORK_IDS) {
                    val oldest = handledFinishedWorkIds.firstOrNull() ?: break
                    handledFinishedWorkIds.remove(oldest)
                }
                locallyQueuedKeys.entries
                    .firstOrNull { (_, queuedId) -> queuedId == info.id }
                    ?.let { (key, _) -> locallyQueuedKeys.remove(key) }
                _activeDownloads.update { active ->
                    val key = DownloadWorkContract.downloadKeyFrom(info.tags)
                    if (key == null) active else active - key
                }
                handleFinishedWork(info, _activeDownloads.value.size)
            }
            liveData.removeObserver(observer)
            completionObservers.remove(info.id)
        }
        completionObservers[workId] = liveData to observer
        liveData.observeForever(observer)
    }

    private fun handleFinishedWork(info: WorkInfo, remainingActiveCount: Int) {
        DownloadWorkContract.downloadKeyFrom(info.tags)?.let { key ->
            val uri = info.outputData.getString(DownloadWorkContract.KEY_URI)
            val file = if (info.state == WorkInfo.State.SUCCEEDED && !uri.isNullOrBlank()) {
                DownloadedFile(uri.toUri(),
                    info.outputData.getString(DownloadWorkContract.KEY_FILE_NAME).orEmpty(),
                    info.outputData.getString(DownloadWorkContract.KEY_MIME_TYPE).orEmpty())
            } else null
            val outcome = DownloadOutcome(
                file = file,
                cancelled = info.state == WorkInfo.State.CANCELLED,
                error = if (info.state == WorkInfo.State.FAILED) {
                    info.outputData.getString(DownloadWorkContract.KEY_ERROR) ?: "No se pudo guardar el archivo."
                } else "",
            )
            _downloadOutcomes.update { (it + (key to outcome)).entries.toList().takeLast(64).associate { entry -> entry.toPair() } }
        }
        when (info.state) {
            WorkInfo.State.SUCCEEDED -> {
                val uri = info.outputData.getString(DownloadWorkContract.KEY_URI)
                val fileName = info.outputData.getString(DownloadWorkContract.KEY_FILE_NAME)
                val mimeType = info.outputData.getString(DownloadWorkContract.KEY_MIME_TYPE)
                val downloadedFile = if (!uri.isNullOrBlank() && !fileName.isNullOrBlank() && !mimeType.isNullOrBlank()) {
                    DownloadedFile(uri.toUri(), fileName, mimeType)
                } else {
                    null
                }
                _uiState.update { state ->
                    val belongsToCurrentVideo = state.video?.let { video ->
                        MediaType.entries.any { type ->
                            DownloadWorkContract.downloadKey(video.platform, video.id, type) ==
                                DownloadWorkContract.downloadKeyFrom(info.tags)
                        }
                    } == true
                    state.copy(
                        lastDownloadedFile = if (belongsToCurrentVideo) {
                            downloadedFile ?: state.lastDownloadedFile
                        } else state.lastDownloadedFile,
                        error = if (state.isLoading) state.error else "",
                        notice = if (state.isLoading) {
                            state.notice
                        } else if (remainingActiveCount > 0) {
                            "Descarga completada. Quedan $remainingActiveCount en segundo plano."
                        } else if (downloadedFile != null) {
                            val folderName = com.angel.savedrop.environment.VariantAccess.downloadDirectory
                            if (folderName == "SaveDrop") {
                                "Guardado en Descargas/SaveDrop como ${downloadedFile.fileName}."
                            } else {
                                "Guardado en Descargas/$folderName como ${downloadedFile.fileName}."
                            }
                        } else {
                            val folderName = com.angel.savedrop.environment.VariantAccess.downloadDirectory
                            if (folderName == "SaveDrop") {
                                "Descarga completada y guardada en Descargas/SaveDrop."
                            } else {
                                "Descarga completada y guardada en Descargas/$folderName."
                            }
                        },
                    )
                }
                // The worker commits its history row before reporting success.
                if (historyBootstrapJob != null) reloadHistory()
            }

            WorkInfo.State.FAILED -> {
                val message = info.outputData.getString(DownloadWorkContract.KEY_ERROR)
                    ?.takeIf { it.isNotBlank() }
                    ?: "No se pudo guardar uno de los archivos."
                _uiState.update { state ->
                    if (state.isLoading) state else state.copy(error = message, notice = "")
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
                detachCompletionObserver(requestedId)
                _activeDownloads.update { it - downloadKey }
            } else if (activeInfo.id != requestedId) {
                // Existing unique work won the race; track it instead of leaving a phantom entry.
                locallyQueuedKeys[downloadKey] = activeInfo.id
                detachCompletionObserver(requestedId)
                observeWorkCompletion(activeInfo.id)
            }
        }
    }

    private fun cancelAnalysis() {
        analysisGeneration++
        analysisJob?.cancel()
        analysisJob = null
    }

    fun loadYouTubeVersionIfNeeded() {
        if (_ytDlpVersion.value != null) return
        viewModelScope.launch {
            _ytDlpVersion.value = runCatching {
                YouTubeEngine.versionName(getApplication())
            }.getOrNull().orEmpty()
        }
    }

    fun updateYouTubeEngine() {
        if (_updatingYouTubeEngine.value) return
        _updatingYouTubeEngine.value = true
        viewModelScope.launch {
            try {
                val status = YouTubeEngine.updateStable(getApplication())
                _ytDlpVersion.value = YouTubeEngine.versionName(getApplication()).orEmpty()
                when (status) {
                    YoutubeDL.UpdateStatus.DONE ->
                        showNotice("Motor de YouTube actualizado correctamente.")
                    YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE, null ->
                        showNotice("El motor de YouTube ya está en la última versión.")
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                android.util.Log.e("SaveDropYouTube", "yt-dlp update failed", error)
                showError("No se pudo actualizar el motor de YouTube. Comprueba tu conexión.")
            } finally {
                _updatingYouTubeEngine.value = false
            }
        }
    }

    private fun detachDownloadsObserver() {
        val liveData = downloadsLiveData
        val observer = downloadsObserver
        if (liveData != null && observer != null) liveData.removeObserver(observer)
        downloadsLiveData = null
        downloadsObserver = null
        completionObservers.keys.toList().forEach(::detachCompletionObserver)
    }

    private fun detachCompletionObserver(workId: UUID) {
        val (liveData, observer) = completionObservers.remove(workId) ?: return
        liveData.removeObserver(observer)
    }

    override fun onCleared() {
        cancelAnalysis()
        historyBootstrapJob?.cancel()
        historyLoadJob?.cancel()
        historySearchJob?.cancel()
        historyAvailabilityJob?.cancel()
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
        const val YOUTUBE_ANALYSIS_TIMEOUT_MS = 120_000L
        const val RETRY_DELAY_MS = 650L
        const val HISTORY_SEARCH_DEBOUNCE_MS = 210L
        const val MAX_HISTORY_SEARCH_LENGTH = 200
        const val AVAILABILITY_STALE_AFTER_MS = 6 * 60 * 60 * 1_000L
        const val MAX_HANDLED_WORK_IDS = 256
        val NON_RETRYABLE_ANALYSIS_MESSAGES = listOf(
            "privada",
            "privado",
            "eliminada",
            "eliminado",
            "no está disponible",
            "verificación de cuenta",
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
