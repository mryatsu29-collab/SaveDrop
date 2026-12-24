package com.angel.savedrop.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateBottomPadding
import androidx.compose.foundation.layout.calculateTopPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.angel.savedrop.data.AppUiState
import com.angel.savedrop.data.MediaType
import com.angel.savedrop.data.ThemeMode
import com.angel.savedrop.performance.VisualCapabilities
import com.angel.savedrop.ui.components.FeedbackBanner
import com.angel.savedrop.ui.components.Footer
import com.angel.savedrop.ui.components.HeroSection
import com.angel.savedrop.ui.components.HistorySection
import com.angel.savedrop.ui.components.PrivacyNote
import com.angel.savedrop.ui.components.ResultSection
import com.angel.savedrop.ui.components.SearchSection
import com.angel.savedrop.ui.glass.AppleInspiredBackdrop
import com.angel.savedrop.ui.glass.BackdropContentTracker
import com.angel.savedrop.ui.glass.GlassBottomDock
import com.angel.savedrop.ui.glass.GlassTopBar
import com.angel.savedrop.ui.glass.LiveBackdropController
import com.angel.savedrop.ui.util.copyToClipboard
import com.angel.savedrop.ui.util.openUrl
import com.angel.savedrop.ui.util.readClipboardText
import com.angel.savedrop.ui.util.shareDownloadedFile
import com.angel.savedrop.ui.util.shareText

@Composable
fun SaveDropContentScreen(
    state: AppUiState,
    capabilities: VisualCapabilities,
    viewModel: SaveDropViewModel,
    backdropTracker: BackdropContentTracker,
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val pasteFromClipboard: () -> Unit = {
        val clipboardText = readClipboardText(context)
        if (clipboardText.isNullOrBlank()) {
            viewModel.showError("El portapapeles está vacío o Android no permitió leerlo.")
        } else {
            viewModel.pasteUrl(clipboardText)
        }
    }

    LaunchedEffect(state.video?.id) {
        if (state.video != null) {
            if (capabilities.motionEnabled) listState.animateScrollToItem(3) else listState.scrollToItem(3)
        }
    }

    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
        Box(
            Modifier
                .fillMaxSize()
                .drawWithContent {
                    backdropTracker.markDrawn()
                    drawContent()
                },
        ) {
            AppleInspiredBackdrop(capabilities)

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter,
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth()
                        .widthIn(max = 760.dp)
                        .imePadding(),
                    contentPadding = PaddingValues(
                        start = 20.dp,
                        end = 20.dp,
                        top = topInset + 82.dp,
                        bottom = bottomInset + 102.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    item(key = "hero") { HeroSection() }
                    item(key = "search") {
                        SearchSection(
                            state = state,
                            onUrlChange = viewModel::updateUrl,
                            onClear = viewModel::clearUrl,
                            onPaste = pasteFromClipboard,
                            onAnalyze = viewModel::analyzeVideo,
                        )
                    }
                    item(key = "feedback") {
                        FeedbackBanner(error = state.error, notice = state.notice)
                    }

                    state.video?.let { video ->
                        item(key = "result-${video.id}") {
                            ResultSection(
                                video = video,
                                state = state,
                                motionEnabled = capabilities.motionEnabled,
                                onPlay = {
                                    openUrl(context, video.videoUrl.ifBlank { video.sourceUrl })
                                        .onFailure { viewModel.showError("No hay una aplicación disponible para abrir ese enlace.") }
                                },
                                onDownloadVideo = { viewModel.download(MediaType.VIDEO) },
                                onDownloadAudio = { viewModel.download(MediaType.AUDIO) },
                                onCopyLink = {
                                    copyToClipboard(context, video.sourceUrl)
                                        .onSuccess { viewModel.showNotice("Enlace original copiado.") }
                                        .onFailure { viewModel.showError("Android no permitió copiar el enlace.") }
                                },
                                onOpenOriginal = {
                                    openUrl(context, video.sourceUrl)
                                        .onFailure { viewModel.showError("No hay una aplicación disponible para abrir ese enlace.") }
                                },
                                onShareFile = state.lastDownloadedFile?.let { file ->
                                    {
                                        shareDownloadedFile(context, file).onFailure {
                                            viewModel.showError(
                                                "Android no encontró una aplicación compatible para compartir el archivo.",
                                            )
                                        }
                                    }
                                },
                            )
                        }
                    }

                    if (state.history.isNotEmpty()) {
                        item(key = "history") {
                            HistorySection(
                                history = state.history,
                                onSelect = viewModel::selectRecent,
                                onClear = viewModel::clearHistory,
                            )
                        }
                    }

                    item(key = "privacy") { PrivacyNote() }
                    item(key = "footer") { Footer() }
                }
            }
        }
    }
}

@Composable
fun SaveDropTopOverlayScreen(
    state: AppUiState,
    capabilities: VisualCapabilities,
    viewModel: SaveDropViewModel,
    backdropController: LiveBackdropController,
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val isDark = when (state.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        GlassTopBar(
            backdropController = backdropController,
            capabilities = capabilities,
            isDark = isDark,
            onThemeClick = {
                viewModel.setThemeMode(if (isDark) ThemeMode.LIGHT else ThemeMode.DARK)
            },
            onShareClick = {
                shareText(
                    context = context,
                    subject = "SaveDrop",
                    text = "SaveDrop — guarda videos y audio en tu teléfono.",
                ).onFailure {
                    viewModel.showError("Android no encontró una aplicación para compartir SaveDrop.")
                }
            },
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxWidth(),
        )
    }
}

@Composable
fun SaveDropBottomOverlayScreen(
    state: AppUiState,
    capabilities: VisualCapabilities,
    viewModel: SaveDropViewModel,
    backdropController: LiveBackdropController,
) {
    val context = LocalContext.current
    val pasteFromClipboard: () -> Unit = {
        val clipboardText = readClipboardText(context)
        if (clipboardText.isNullOrBlank()) {
            viewModel.showError("El portapapeles está vacío o Android no permitió leerlo.")
        } else {
            viewModel.pasteUrl(clipboardText)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        GlassBottomDock(
            backdropController = backdropController,
            capabilities = capabilities,
            state = state,
            onPaste = pasteFromClipboard,
            onAnalyze = viewModel::analyzeVideo,
            onNewSearch = viewModel::clearUrl,
            onDownloadVideo = { viewModel.download(MediaType.VIDEO) },
            onDownloadAudio = { viewModel.download(MediaType.AUDIO) },
            modifier = Modifier
                .widthIn(max = 620.dp)
                .fillMaxWidth(),
        )
    }
}
