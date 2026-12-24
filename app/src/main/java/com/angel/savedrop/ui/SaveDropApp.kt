package com.angel.savedrop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.angel.savedrop.R
import com.angel.savedrop.data.AppUiState
import com.angel.savedrop.data.MediaType
import com.angel.savedrop.data.ThemeMode
import com.angel.savedrop.ui.components.ContentSurface
import com.angel.savedrop.ui.components.Footer
import com.angel.savedrop.ui.components.InfoCapsule
import com.angel.savedrop.ui.components.PrivacyNote
import com.angel.savedrop.ui.components.RecentSection
import com.angel.savedrop.ui.components.ResultSection
import com.angel.savedrop.ui.theme.isSaveDropDarkTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaveDropApp(
    state: AppUiState,
    viewModel: SaveDropViewModel,
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val isDark = isSaveDropDarkTheme(state.themeMode)

    val pasteFromClipboard: () -> Unit = {
        val clipboardText = readClipboard(context)
        if (clipboardText.isNullOrBlank()) {
            viewModel.showError("El portapapeles está vacío o Android no permitió leerlo.")
        } else {
            viewModel.pasteUrl(clipboardText)
        }
    }

    LaunchedEffect(state.video?.id) {
        if (state.video != null) listState.animateScrollToItem(3)
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Image(
                            painter = painterResource(R.drawable.logo_mark),
                            contentDescription = null,
                            modifier = Modifier.size(34.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = "SaveDrop",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Descargas simples",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    FilledTonalIconButton(
                        onClick = {
                            viewModel.setThemeMode(
                                if (isDark) ThemeMode.LIGHT else ThemeMode.DARK,
                            )
                        },
                    ) {
                        Icon(
                            imageVector = if (isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = if (isDark) "Usar tema claro" else "Usar tema oscuro",
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    FilledTonalIconButton(
                        onClick = {
                            shareText(
                                context = context,
                                subject = "SaveDrop",
                                text = "SaveDrop — guarda videos y audio directamente en tu teléfono.",
                            )
                        },
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = "Compartir SaveDrop")
                    }
                    Spacer(Modifier.width(8.dp))
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    actionIconContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 24.dp,
                    bottom = 36.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                item { Hero() }

                item {
                    SearchPanel(
                        state = state,
                        onUrlChange = viewModel::updateUrl,
                        onClear = viewModel::clearUrl,
                        onPaste = pasteFromClipboard,
                        onAnalyze = viewModel::analyzeVideo,
                    )
                }

                item {
                    FeedbackMessage(error = state.error, notice = state.notice)
                }

                state.video?.let { video ->
                    item {
                        ResultSection(
                            video = video,
                            state = state,
                            onPlay = {
                                openUrl(
                                    context,
                                    video.videoUrl.ifBlank { video.sourceUrl },
                                    viewModel,
                                )
                            },
                            onDownloadVideo = { viewModel.download(MediaType.VIDEO) },
                            onDownloadAudio = { viewModel.download(MediaType.AUDIO) },
                            onCopyLink = {
                                copyToClipboard(context, video.sourceUrl)
                                viewModel.showNotice("Enlace original copiado.")
                            },
                            onOpenOriginal = { openUrl(context, video.sourceUrl, viewModel) },
                            onShareFile = state.lastDownloadedFile?.let { file ->
                                { shareDownloadedFile(context, file, viewModel) }
                            },
                        )
                    }
                }

                if (state.history.isNotEmpty()) {
                    item {
                        RecentSection(
                            history = state.history,
                            onSelect = viewModel::selectRecent,
                            onClear = viewModel::clearHistory,
                        )
                    }
                }

                item { PrivacyNote() }
                item { Footer() }
            }
        }
    }
}

@Composable
private fun Hero() {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "Guarda videos sin complicarte.",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = "Pega un enlace de TikTok, revisa la vista previa y descarga el video o el audio.",
            modifier = Modifier.widthIn(max = 620.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SearchPanel(
    state: AppUiState,
    onUrlChange: (String) -> Unit,
    onClear: () -> Unit,
    onPaste: () -> Unit,
    onAnalyze: () -> Unit,
) {
    ContentSurface {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Nuevo enlace", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Acepta enlaces completos y enlaces cortos de TikTok.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            OutlinedTextField(
                value = state.url,
                onValueChange = onUrlChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "Enlace de TikTok" },
                enabled = !state.isLoading,
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                placeholder = { Text("https://www.tiktok.com/…") },
                leadingIcon = {
                    Icon(Icons.Rounded.Link, contentDescription = null)
                },
                trailingIcon = {
                    if (state.url.isBlank()) {
                        IconButton(onClick = onPaste) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = "Pegar enlace")
                        }
                    } else {
                        IconButton(onClick = onClear) {
                            Icon(Icons.Rounded.Close, contentDescription = "Borrar enlace")
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Search,
                ),
                keyboardActions = KeyboardActions(onSearch = { onAnalyze() }),
                isError = state.error.isNotBlank(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
            )

            Button(
                onClick = onAnalyze,
                enabled = state.url.isNotBlank() && !state.isLoading && state.downloading == null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    disabledContainerColor = if (state.isLoading) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    disabledContentColor = if (state.isLoading) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                ),
            ) {
                if (state.isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.4.dp,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Analizando…")
                } else {
                    Icon(Icons.Rounded.Search, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Analizar video")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                InfoCapsule(Icons.Rounded.Shield, "Sin iniciar sesión", Modifier.weight(1f))
                InfoCapsule(Icons.Rounded.Visibility, "Vista previa", Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun FeedbackMessage(error: String, notice: String) {
    AnimatedVisibility(visible = error.isNotBlank() || notice.isNotBlank()) {
        val isError = error.isNotBlank()
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .semantics { liveRegion = LiveRegionMode.Polite },
            shape = RoundedCornerShape(16.dp),
            color = if (isError) {
                MaterialTheme.colorScheme.errorContainer
            } else {
                MaterialTheme.colorScheme.primaryContainer
            },
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp),
            ) {
                Icon(
                    imageVector = if (isError) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = if (isError) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.size(21.dp),
                )
                Text(
                    text = if (isError) error else notice,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isError) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    },
                )
            }
        }
    }
}
