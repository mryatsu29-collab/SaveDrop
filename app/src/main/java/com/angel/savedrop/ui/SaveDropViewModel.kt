package com.angel.savedrop.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import androidx.lifecycle.viewModelScope
import androidx.work.BackoffPolicy
import androidx.work.Constraints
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.TimeUnit

class SaveDropViewModel(application: Application) : AndroidViewModel(application) {
    private val api = SocialVideoApi()
    private val historyStore = HistoryStore(application)
    private val workManager = WorkManager.getInstance(application)
    private val pendingDownloadStore = PendingDownloadStore(application)
    private var analysisJob: Job? = null

    // WorkManager can briefly emit null while a new request is being persisted.
    // Keep the nullable type all the way through the LiveData/Observer pair.
    private var observedWork: LiveData<WorkInfo?>? = null
    private var workObserver: Observer<WorkInfo?>? = null

    private val _uiState = MutableStateFlow(
        AppUiState(
            history = historyStore.loadHistory(),
            themeMode = historyStore.loadThemeMode(),
        ),
    )
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    init {
        restorePendingDownload()
    }

    fun updateUrl(value: String) {
        val current = _uiState.value
        if (value == current.url) return

        val cancelledAnalysis = current.isLoading
        if (cancelledAnalysis) analysisJob?.cancel()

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

    /** Receives text sent from TikTok/X and starts the analysis without making the user paste it. */
    fun handleSharedText(value: String) {
        if (_uiState.value.downloading != null) {
            showError("Ya hay una descarga en segundo plano. Espera a que termine para abrir otro enlace.")
            return
        }

        val normalizedUrl = try {
            api.normalizeUrl(value)
        } catch (error: IllegalArgumentException) {
            showError(error.message.orEmpty())
            return
        }

        analysisJob?.cancel()
        startAnalysis(
            normalizedUrl = normalizedUrl,
            initialNotice = "Enlace recibido desde Compartir. Analizando…",
        )
    }

    fun clearUrl() {
        if (_uiState.value.downloading != null) {
            showError("La descarga sigue en segundo plano. Espera a que termine antes de iniciar otro enlace.")
            return
        }
        analysisJob?.cancel()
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
        val current = _uiState.value
        if (current.isLoading) return
        if (current.downloading != null) {
            showError("La descarga sigue en segundo plano. Espera a que termine antes de analizar otro enlace.")
            return
        }

        val normalizedUrl = try {
            api.normalizeUrl(current.url)
        } catch (error: IllegalArgumentException) {
            _uiState.update { it.copy(error = error.message.orEmpty(), notice = "") }
            return
        }

        startAnalysis(normalizedUrl, "Analizando el enlace…")
    }

    private fun startAnalysis(normalizedUrl: String, initialNotice: String) {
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
                val video = api.fetchVideo(normalizedUrl)
                val history = withContext(Dispatchers.IO) { historyStore.saveVideo(video) }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        video = video,
                        history = history,
                        notice = if (video.audioUrl.isNotBlank()) {
                            "Video listo. Elige el formato que quieres guardar."
                        } else {
                            "Video de ${video.platform.displayName} listo para guardar."
                        },
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = error.message ?: "No se pudo conectar con el servicio de descarga.",
                        notice = "",
                    )
                }
            } finally {
                if (analysisJob === currentCoroutineContext()[Job]) analysisJob = null
            }
        }
    }

    /** Queues a persistent transfer that survives Activity and process recreation. */
    fun download(mediaType: MediaType) {
        val current = _uiState.value
        val video = current.video ?: return
        if (current.downloading != null) return

        val remoteUrl = when (mediaType) {
            MediaType.VIDEO -> video.videoUrl
            MediaType.AUDIO -> video.audioUrl
        }
        if (remoteUrl.isBlank()) {
            showError("Ese archivo no está disponible para este video.")
            return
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
                ),
            )
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .addTag(DownloadWorkContract.TAG)
            .build()

        pendingDownloadStore.save(request.id, mediaType)
        _uiState.update {
            it.copy(
                downloading = mediaType,
                downloadProgress = null,
                error = "",
                notice = "Descarga iniciada en segundo plano. Puedes minimizar o cerrar SaveDrop.",
                lastDownloadedFile = null,
            )
        }
        workManager.enqueue(request)
        observeDownload(request.id, mediaType)
    }

    fun selectRecent(item: RecentVideo) {
        if (_uiState.value.downloading != null) {
            showError("La descarga sigue en segundo plano. Espera a que termine antes de cambiar de enlace.")
            return
        }
        analysisJob?.cancel()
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
        historyStore.clearHistory()
        _uiState.update { it.copy(history = emptyList(), notice = "Historial local eliminado.") }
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

    private fun restorePendingDownload() {
        val pending = pendingDownloadStore.load() ?: return
        _uiState.update {
            it.copy(
                downloading = pending.mediaType,
                downloadProgress = null,
                notice = "Recuperando la descarga en segundo plano…",
            )
        }
        observeDownload(pending.workId, pending.mediaType)
    }

    private fun observeDownload(workId: UUID, mediaType: MediaType) {
        detachWorkObserver()
        val liveData = workManager.getWorkInfoByIdLiveData(workId)
        val observer = Observer<WorkInfo?> { info ->
            // The database can briefly return null while a newly enqueued request is being inserted.
            // Keep observing instead of losing the background transfer during that small race.
            if (info == null) return@Observer

            when (info.state) {
                WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> {
                    _uiState.update {
                        it.copy(
                            downloading = mediaType,
                            downloadProgress = null,
                            error = "",
                            notice = "Descarga en cola. Empezará cuando haya conexión; puedes cerrar SaveDrop.",
                        )
                    }
                }

                WorkInfo.State.RUNNING -> {
                    val rawProgress = info.progress.getInt(
                        DownloadWorkContract.KEY_PROGRESS,
                        DownloadWorkContract.UNKNOWN_PROGRESS,
                    )
                    val progress = rawProgress.takeIf { it in 0..100 }
                    _uiState.update {
                        it.copy(
                            downloading = mediaType,
                            downloadProgress = progress,
                            error = "",
                            notice = progress?.let { value ->
                                "Descargando en segundo plano… $value%. Puedes cerrar SaveDrop."
                            } ?: "Descargando en segundo plano… Puedes cerrar SaveDrop.",
                        )
                    }
                }

                WorkInfo.State.SUCCEEDED -> {
                    val uri = info.outputData.getString(DownloadWorkContract.KEY_URI)
                    val fileName = info.outputData.getString(DownloadWorkContract.KEY_FILE_NAME)
                    val mimeType = info.outputData.getString(DownloadWorkContract.KEY_MIME_TYPE)
                    val downloadedFile = if (!uri.isNullOrBlank() && !fileName.isNullOrBlank() && !mimeType.isNullOrBlank()) {
                        DownloadedFile(Uri.parse(uri), fileName, mimeType)
                    } else {
                        null
                    }

                    pendingDownloadStore.clear(workId)
                    _uiState.update {
                        it.copy(
                            downloading = null,
                            downloadProgress = null,
                            lastDownloadedFile = downloadedFile,
                            error = "",
                            notice = if (downloadedFile != null) {
                                "Guardado en Descargas/SaveDrop como ${downloadedFile.fileName}."
                            } else {
                                "Descarga completada y guardada en Descargas/SaveDrop."
                            },
                        )
                    }
                    detachWorkObserver()
                }

                WorkInfo.State.FAILED -> {
                    val message = info.outputData.getString(DownloadWorkContract.KEY_ERROR)
                        ?.takeIf { it.isNotBlank() }
                        ?: "No se pudo guardar el archivo."
                    pendingDownloadStore.clear(workId)
                    _uiState.update {
                        it.copy(
                            downloading = null,
                            downloadProgress = null,
                            error = message,
                            notice = "",
                        )
                    }
                    detachWorkObserver()
                }

                WorkInfo.State.CANCELLED -> {
                    pendingDownloadStore.clear(workId)
                    _uiState.update {
                        it.copy(
                            downloading = null,
                            downloadProgress = null,
                            error = "",
                            notice = "Descarga cancelada.",
                        )
                    }
                    detachWorkObserver()
                }
            }
        }

        observedWork = liveData
        workObserver = observer
        liveData.observeForever(observer)
    }

    private fun detachWorkObserver() {
        val liveData = observedWork
        val observer = workObserver
        if (liveData != null && observer != null) liveData.removeObserver(observer)
        observedWork = null
        workObserver = null
    }

    override fun onCleared() {
        analysisJob?.cancel()
        detachWorkObserver()
        // WorkManager owns active downloads; they intentionally continue after the ViewModel dies.
        super.onCleared()
    }

    private fun sanitize(value: String): String {
        return INVALID_FILE_CHARACTERS.replace(value, "").take(64).ifBlank { "media" }
    }

    private data class PendingDownload(val workId: UUID, val mediaType: MediaType)

    private class PendingDownloadStore(context: Context) {
        private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

        fun save(workId: UUID, mediaType: MediaType) {
            preferences.edit()
                .putString(KEY_WORK_ID, workId.toString())
                .putString(KEY_MEDIA_TYPE, mediaType.name)
                .apply()
        }

        fun load(): PendingDownload? {
            val workId = preferences.getString(KEY_WORK_ID, null)
                ?.let { runCatching { UUID.fromString(it) }.getOrNull() }
            val mediaType = preferences.getString(KEY_MEDIA_TYPE, null)
                ?.let { runCatching { MediaType.valueOf(it) }.getOrNull() }
            if (workId == null || mediaType == null) {
                clear(null)
                return null
            }
            return PendingDownload(workId, mediaType)
        }

        fun clear(expectedWorkId: UUID?) {
            if (expectedWorkId != null) {
                val stored = preferences.getString(KEY_WORK_ID, null)
                if (stored != expectedWorkId.toString()) return
            }
            preferences.edit().clear().apply()
        }

        private companion object {
            const val PREFERENCES_NAME = "savedrop_background_download"
            const val KEY_WORK_ID = "work_id"
            const val KEY_MEDIA_TYPE = "media_type"
        }
    }

    private companion object {
        val INVALID_FILE_CHARACTERS = Regex("[^a-zA-Z0-9_-]")
    }
}
