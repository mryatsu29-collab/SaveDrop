package com.angel.savedrop.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.angel.savedrop.data.AppUiState
import com.angel.savedrop.data.DefaultSaveDropRepository
import com.angel.savedrop.data.FileNameSanitizer
import com.angel.savedrop.data.MediaType
import com.angel.savedrop.data.RecentVideo
import com.angel.savedrop.data.SaveDropRepository
import com.angel.savedrop.data.ThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SaveDropViewModel internal constructor(
    application: Application,
    private val repository: SaveDropRepository,
) : AndroidViewModel(application) {
    constructor(application: Application) : this(
        application = application,
        repository = DefaultSaveDropRepository(application),
    )

    private val _uiState = MutableStateFlow(
        AppUiState(
            history = repository.loadHistory(),
            themeMode = repository.loadThemeMode(),
        ),
    )
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    private var analysisJob: Job? = null
    private var downloadJob: Job? = null
    private var analysisGeneration = 0L
    private var downloadGeneration = 0L

    fun updateUrl(value: String) {
        val normalizedInput = value.take(MAX_URL_LENGTH)
        if (normalizedInput != _uiState.value.url && analysisJob?.isActive == true) {
            analysisGeneration++
            analysisJob?.cancel()
        }
        _uiState.update { state ->
            state.copy(
                url = normalizedInput,
                isLoading = false,
                video = if (normalizedInput == state.url) state.video else null,
                error = "",
                notice = "",
                lastDownloadedFile = if (normalizedInput == state.url) state.lastDownloadedFile else null,
            )
        }
    }

    fun pasteUrl(value: String) {
        analysisGeneration++
        analysisJob?.cancel()
        _uiState.update {
            it.copy(
                url = value.trim().take(MAX_URL_LENGTH),
                isLoading = false,
                video = null,
                error = "",
                notice = "Enlace pegado. Ya puedes analizarlo.",
                lastDownloadedFile = null,
            )
        }
    }

    fun clearUrl() {
        cancelActiveWork()
        _uiState.update {
            it.copy(
                url = "",
                isLoading = false,
                video = null,
                downloading = null,
                downloadProgress = null,
                error = "",
                notice = "",
                lastDownloadedFile = null,
            )
        }
    }

    fun analyzeVideo() {
        if (_uiState.value.isLoading || _uiState.value.downloading != null) return

        val normalizedUrl = try {
            repository.normalizeTikTokUrl(_uiState.value.url)
        } catch (error: IllegalArgumentException) {
            _uiState.update { it.copy(error = error.message.orEmpty(), notice = "") }
            return
        }

        val requestGeneration = ++analysisGeneration
        analysisJob?.cancel()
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
                val video = repository.fetchVideo(normalizedUrl)
                currentCoroutineContext().ensureActive()
                if (requestGeneration != analysisGeneration || _uiState.value.url != normalizedUrl) return@launch
                val history = repository.saveVideo(video)

                _uiState.update {
                    it.copy(
                        isLoading = false,
                        video = video,
                        history = history,
                        notice = "Video listo. Elige el formato que quieres guardar.",
                    )
                }
            } catch (error: CancellationException) {
                if (requestGeneration == analysisGeneration) {
                    _uiState.update { state ->
                        if (state.url == normalizedUrl) state.copy(isLoading = false) else state
                    }
                }
                throw error
            } catch (error: Throwable) {
                if (requestGeneration != analysisGeneration || _uiState.value.url != normalizedUrl) return@launch
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = error.userFacingMessage(
                            fallback = "No se pudo conectar con el servicio de descarga.",
                        ),
                        notice = "",
                    )
                }
            }
        }
    }

    fun download(mediaType: MediaType) {
        val video = _uiState.value.video ?: return
        if (_uiState.value.downloading != null || _uiState.value.isLoading) return

        val remoteUrl = when (mediaType) {
            MediaType.VIDEO -> video.videoUrl
            MediaType.AUDIO -> video.audioUrl
        }
        if (remoteUrl.isBlank()) {
            _uiState.update { it.copy(error = "Ese archivo no está disponible para este video.") }
            return
        }

        val requestGeneration = ++downloadGeneration
        downloadJob?.cancel()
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
                val baseName = "savedrop-${FileNameSanitizer.sanitize(video.id)}-$suffix"
                val file = repository.download(remoteUrl, baseName, mediaType) { progress ->
                    _uiState.update { state ->
                        if (requestGeneration == downloadGeneration && state.downloading == mediaType) {
                            state.copy(downloadProgress = progress)
                        } else {
                            state
                        }
                    }
                }

                if (requestGeneration != downloadGeneration) return@launch
                _uiState.update {
                    it.copy(
                        downloading = null,
                        downloadProgress = null,
                        lastDownloadedFile = file,
                        notice = "Guardado en Descargas/SaveDrop como ${file.fileName}.",
                    )
                }
            } catch (error: CancellationException) {
                if (requestGeneration == downloadGeneration) {
                    _uiState.update {
                        it.copy(
                            downloading = null,
                            downloadProgress = null,
                            notice = "",
                        )
                    }
                }
                throw error
            } catch (error: Throwable) {
                if (requestGeneration != downloadGeneration) return@launch
                _uiState.update {
                    it.copy(
                        downloading = null,
                        downloadProgress = null,
                        error = error.userFacingMessage("No se pudo guardar el archivo."),
                        notice = "",
                    )
                }
            }
        }
    }

    fun selectRecent(item: RecentVideo) {
        if (_uiState.value.downloading != null) {
            showError("Espera a que termine la descarga antes de cambiar de video.")
            return
        }
        analysisGeneration++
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
        repository.clearHistory()
        _uiState.update { it.copy(history = emptyList(), notice = "Historial local eliminado.") }
    }

    fun setThemeMode(mode: ThemeMode) {
        repository.saveThemeMode(mode)
        _uiState.update { it.copy(themeMode = mode) }
    }

    fun showError(message: String) {
        _uiState.update { it.copy(error = message, notice = "") }
    }

    fun showNotice(message: String) {
        _uiState.update { it.copy(error = "", notice = message) }
    }

    private fun cancelActiveWork() {
        analysisGeneration++
        downloadGeneration++
        analysisJob?.cancel()
        downloadJob?.cancel()
        analysisJob = null
        downloadJob = null
    }

    private fun Throwable.userFacingMessage(fallback: String): String {
        return message
            ?.trim()
            ?.takeIf { it.isNotBlank() && it.length <= 240 }
            ?: fallback
    }

    private companion object {
        const val MAX_URL_LENGTH = 2_048
    }
}
