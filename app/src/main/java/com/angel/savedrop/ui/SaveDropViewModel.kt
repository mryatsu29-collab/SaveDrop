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
import com.angel.savedrop.data.TikWmApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class SaveDropViewModel(application: Application) : AndroidViewModel(application) {
    private val api = TikWmApi()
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
        if (_uiState.value.isLoading && value != _uiState.value.url) {
            analysisJob?.cancel()
        }
        _uiState.update { state ->
            state.copy(
                url = value,
                isLoading = false,
                error = if (state.error.isNotBlank()) "" else state.error,
                notice = if (state.isLoading) "Análisis cancelado." else state.notice,
            )
        }
    }

    fun pasteUrl(value: String) {
        _uiState.update {
            it.copy(
                url = value,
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
        if (_uiState.value.isLoading) return
        if (_uiState.value.downloading != null) {
            showError("Espera a que termine la descarga antes de analizar otro enlace.")
            return
        }

        val normalizedUrl = try {
            api.normalizeTikTokUrl(_uiState.value.url)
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
                val history = historyStore.saveVideo(video)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        video = video,
                        history = history,
                        notice = "Video listo. Elige el formato que quieres guardar.",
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
        val video = _uiState.value.video ?: return
        if (_uiState.value.downloading != null) return

        val remoteUrl = when (mediaType) {
            MediaType.VIDEO -> video.videoUrl
            MediaType.AUDIO -> video.audioUrl
        }
        if (remoteUrl.isBlank()) {
            _uiState.update { it.copy(error = "Ese archivo no está disponible para este video.") }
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
                    _uiState.update { it.copy(downloadProgress = progress) }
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
        historyStore.saveThemeMode(mode)
        _uiState.update { it.copy(themeMode = mode) }
    }

    /** Kept for compatibility with older UI code; it now toggles only light/dark. */
    fun cycleTheme() {
        val next = when (_uiState.value.themeMode) {
            ThemeMode.DARK -> ThemeMode.LIGHT
            ThemeMode.LIGHT, ThemeMode.SYSTEM -> ThemeMode.DARK
        }
        setThemeMode(next)
    }

    fun showError(message: String) {
        _uiState.update { it.copy(error = message, notice = "") }
    }

    fun showNotice(message: String) {
        _uiState.update { it.copy(error = "", notice = message) }
    }

    override fun onCleared() {
        analysisJob?.cancel()
        downloadJob?.cancel()
        super.onCleared()
    }

    private fun sanitize(value: String): String {
        return value.replace(Regex("[^a-zA-Z0-9_-]"), "").take(64).ifBlank { "media" }
    }
}
