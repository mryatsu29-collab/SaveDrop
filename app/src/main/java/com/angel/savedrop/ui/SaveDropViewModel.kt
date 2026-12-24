package com.angel.savedrop.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.angel.savedrop.data.AppUiState
import com.angel.savedrop.data.HistoryStore
import com.angel.savedrop.data.MediaType
import com.angel.savedrop.data.NativeDownloader
import com.angel.savedrop.data.RecentVideo
import com.angel.savedrop.data.ThemeMode
import com.angel.savedrop.data.SocialVideoApi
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

class SaveDropViewModel(application: Application) : AndroidViewModel(application) {
    private val api = SocialVideoApi()
    private val historyStore = HistoryStore(application)
    private val downloader = NativeDownloader(application)
    private var analysisJob: Job? = null
    private var downloadJob: Job? = null

    private val _uiState = MutableStateFlow(
        AppUiState(
            history = historyStore.loadHistory(),
            themeMode = historyStore.loadThemeMode(),
        ),
    )
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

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

    fun clearUrl() {
        if (_uiState.value.downloading != null) {
            showError("Espera a que termine la descarga antes de iniciar otro enlace.")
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
            showError("Espera a que termine la descarga antes de analizar otro enlace.")
            return
        }

        val normalizedUrl = try {
            api.normalizeUrl(current.url)
        } catch (error: IllegalArgumentException) {
            _uiState.update { it.copy(error = error.message.orEmpty(), notice = "") }
            return
        }

        _uiState.update {
            it.copy(
                url = normalizedUrl,
                isLoading = true,
                error = "",
                notice = "Analizando el enlace…",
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

        _uiState.update {
            it.copy(
                downloading = mediaType,
                downloadProgress = null,
                error = "",
                notice = "Preparando la descarga…",
                lastDownloadedFile = null,
            )
        }

        downloadJob = viewModelScope.launch {
            try {
                val suffix = if (mediaType == MediaType.VIDEO) "video" else "audio"
                val baseName = "savedrop-${sanitize(video.id)}-$suffix"
                val file = downloader.download(remoteUrl, baseName, mediaType) { progress ->
                    _uiState.update { state ->
                        if (state.downloadProgress == progress) state else state.copy(downloadProgress = progress)
                    }
                }
                _uiState.update {
                    it.copy(
                        downloading = null,
                        downloadProgress = null,
                        lastDownloadedFile = file,
                        notice = "Guardado en Descargas/SaveDrop como ${file.fileName}.",
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                _uiState.update {
                    it.copy(
                        downloading = null,
                        downloadProgress = null,
                        error = error.message ?: "No se pudo guardar el archivo.",
                        notice = "",
                    )
                }
            } finally {
                if (downloadJob === currentCoroutineContext()[Job]) downloadJob = null
            }
        }
    }

    fun selectRecent(item: RecentVideo) {
        if (_uiState.value.downloading != null) {
            showError("Espera a que termine la descarga antes de cambiar de enlace.")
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

    override fun onCleared() {
        analysisJob?.cancel()
        downloadJob?.cancel()
        super.onCleared()
    }

    private fun sanitize(value: String): String {
        return INVALID_FILE_CHARACTERS.replace(value, "").take(64).ifBlank { "media" }
    }

    private companion object {
        val INVALID_FILE_CHARACTERS = Regex("[^a-zA-Z0-9_-]")
    }
}
