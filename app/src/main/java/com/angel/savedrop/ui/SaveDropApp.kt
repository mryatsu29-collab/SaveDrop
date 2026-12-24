package com.angel.savedrop.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowForwardIos
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.angel.savedrop.R
import com.angel.savedrop.data.AppUiState
import com.angel.savedrop.data.DownloadedFile
import com.angel.savedrop.data.MediaType
import com.angel.savedrop.data.RecentVideo
import com.angel.savedrop.data.ThemeMode
import com.angel.savedrop.data.VideoData
import com.angel.savedrop.ui.components.RemoteImage
import com.angel.savedrop.ui.glass.LiveBackdropController
import java.text.NumberFormat
import java.util.Locale

private val ContentShape = RoundedCornerShape(28.dp)
private val ControlShape = RoundedCornerShape(18.dp)

@Composable
fun SaveDropContentScreen(
    state: AppUiState,
    viewModel: SaveDropViewModel,
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()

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

    CompositionLocalProvider(
        LocalContentColor provides MaterialTheme.colorScheme.onBackground,
    ) {
        Box(Modifier.fillMaxSize()) {
            AppleInspiredBackdrop()

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
                    .align(Alignment.TopCenter),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 92.dp,
                    bottom = 112.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(24.dp),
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
                            onPlay = { openUrl(context, video.videoUrl.ifBlank { video.sourceUrl }, viewModel) },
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
fun SaveDropTopOverlayScreen(
    state: AppUiState,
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

    GlassTopBar(
        backdropController = backdropController,
        isDark = isDark,
        onThemeClick = {
            viewModel.setThemeMode(if (isDark) ThemeMode.LIGHT else ThemeMode.DARK)
        },
        onShareClick = {
            shareText(
                context = context,
                subject = "SaveDrop",
                text = "SaveDrop — guarda videos y audio en tu teléfono.",
            )
        },
        modifier = Modifier.statusBarsPadding(),
    )
}

@Composable
fun SaveDropBottomOverlayScreen(
    state: AppUiState,
    viewModel: SaveDropViewModel,
    backdropController: LiveBackdropController,
) {
    val context = LocalContext.current
    val pasteFromClipboard: () -> Unit = {
        val clipboardText = readClipboard(context)
        if (clipboardText.isNullOrBlank()) {
            viewModel.showError("El portapapeles está vacío o Android no permitió leerlo.")
        } else {
            viewModel.pasteUrl(clipboardText)
        }
    }

    GlassBottomDock(
        backdropController = backdropController,
        state = state,
        onPaste = pasteFromClipboard,
        onAnalyze = viewModel::analyzeVideo,
        onNewSearch = viewModel::clearUrl,
        onDownloadVideo = { viewModel.download(MediaType.VIDEO) },
        onDownloadAudio = { viewModel.download(MediaType.AUDIO) },
        modifier = Modifier.navigationBarsPadding(),
    )
}

@Composable
private fun Hero() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "Guarda lo que te importa.",
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = "Pega un enlace, revisa el contenido y elige cómo guardarlo. Sin pasos innecesarios.",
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
                    "Compatible con enlaces completos y enlaces cortos de TikTok.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            UrlField(
                value = state.url,
                onValueChange = onUrlChange,
                onClear = onClear,
                onPaste = onPaste,
                onSearch = onAnalyze,
                hasError = state.error.isNotBlank(),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                InfoCapsule(Icons.Rounded.Shield, "Sin iniciar sesión")
                InfoCapsule(Icons.Rounded.Check, "Vista previa antes de guardar")
            }
        }
    }
}

@Composable
private fun UrlField(
    value: String,
    onValueChange: (String) -> Unit,
    onClear: () -> Unit,
    onPaste: () -> Unit,
    onSearch: () -> Unit,
    hasError: Boolean,
) {
    val interaction = remember { MutableInteractionSource() }

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        textStyle = MaterialTheme.typography.bodyLarge.copy(
            color = MaterialTheme.colorScheme.onSurface,
        ),
        singleLine = true,
        interactionSource = interaction,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        decorationBox = { innerTextField ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ControlShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(
                        width = 1.dp,
                        color = if (hasError) {
                            MaterialTheme.colorScheme.error.copy(alpha = 0.72f)
                        } else {
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.70f)
                        },
                        shape = ControlShape,
                    )
                    .padding(start = 15.dp, end = 7.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Link,
                    contentDescription = null,
                    modifier = Modifier.size(21.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(11.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (value.isBlank()) {
                        Text(
                            "Pega el enlace de TikTok",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    innerTextField()
                }

                if (value.isBlank()) {
                    TextActionButton(text = "Pegar", icon = Icons.Rounded.ContentPaste, onClick = onPaste)
                } else {
                    IconButton(onClick = onClear, modifier = Modifier.size(42.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Borrar enlace", modifier = Modifier.size(19.dp))
                    }
                }
            }
        },
    )
}

@Composable
private fun TextActionButton(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(17.dp))
        Text(text, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun FeedbackMessage(error: String, notice: String) {
    AnimatedVisibility(visible = error.isNotBlank() || notice.isNotBlank()) {
        val isError = error.isNotBlank()
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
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
                    tint = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(21.dp),
                )
                Text(
                    text = if (isError) error else notice,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun ResultSection(
    video: VideoData,
    state: AppUiState,
    onPlay: () -> Unit,
    onDownloadVideo: () -> Unit,
    onDownloadAudio: () -> Unit,
    onCopyLink: () -> Unit,
    onOpenOriginal: () -> Unit,
    onShareFile: (() -> Unit)?,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle(eyebrow = "LISTO PARA GUARDAR", title = "Vista previa")

        ContentSurface(contentPadding = PaddingValues(0.dp)) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                if (maxWidth >= 680.dp) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        PreviewPanel(
                            video = video,
                            onPlay = onPlay,
                            modifier = Modifier
                                .weight(0.44f)
                                .aspectRatio(0.78f),
                        )
                        ResultDetails(
                            video = video,
                            state = state,
                            onDownloadVideo = onDownloadVideo,
                            onDownloadAudio = onDownloadAudio,
                            onCopyLink = onCopyLink,
                            onOpenOriginal = onOpenOriginal,
                            onShareFile = onShareFile,
                            modifier = Modifier.weight(0.56f),
                        )
                    }
                } else {
                    Column {
                        PreviewPanel(
                            video = video,
                            onPlay = onPlay,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.92f),
                        )
                        ResultDetails(
                            video = video,
                            state = state,
                            onDownloadVideo = onDownloadVideo,
                            onDownloadAudio = onDownloadAudio,
                            onCopyLink = onCopyLink,
                            onOpenOriginal = onOpenOriginal,
                            onShareFile = onShareFile,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewPanel(
    video: VideoData,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        if (video.coverUrl.isNotBlank()) {
            RemoteImage(
                url = video.coverUrl,
                contentDescription = "Portada del video de ${video.author.nickname}",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Image(
                painter = painterResource(R.drawable.logo_mark),
                contentDescription = null,
                modifier = Modifier
                    .size(104.dp)
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(30.dp)),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Transparent, Color.Black.copy(alpha = 0.58f)),
                    ),
                ),
        )

        Surface(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(14.dp),
            shape = RoundedCornerShape(16.dp),
            color = Color.White.copy(alpha = 0.90f),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Rounded.CheckCircle, null, tint = Color(0xFF0A84FF), modifier = Modifier.size(17.dp))
                Text("Disponible", color = Color(0xFF111114), style = MaterialTheme.typography.labelMedium)
            }
        }

        Surface(
            modifier = Modifier
                .align(Alignment.Center)
                .size(64.dp)
                .shadow(10.dp, CircleShape)
                .clickable(onClick = onPlay),
            shape = CircleShape,
            color = Color.White.copy(alpha = 0.92f),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Rounded.PlayArrow,
                    contentDescription = "Abrir vista previa",
                    tint = Color(0xFF0A84FF),
                    modifier = Modifier.size(34.dp),
                )
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PreviewStat(Icons.Rounded.Visibility, compactNumber(video.stats.plays))
            PreviewStat(Icons.Rounded.Favorite, compactNumber(video.stats.likes))
            PreviewStat(Icons.Rounded.ChatBubble, compactNumber(video.stats.comments))
            PreviewStat(Icons.Rounded.Share, compactNumber(video.stats.shares))
        }
    }
}

@Composable
private fun ResultDetails(
    video: VideoData,
    state: AppUiState,
    onDownloadVideo: () -> Unit,
    onDownloadAudio: () -> Unit,
    onCopyLink: () -> Unit,
    onOpenOriginal: () -> Unit,
    onShareFile: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(17.dp),
    ) {
        AuthorRow(video)

        Text(
            text = video.title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            InfoCapsule(Icons.Rounded.Schedule, formatDuration(video.durationSeconds))
            if (video.region.isNotBlank()) InfoCapsule(Icons.Rounded.Public, video.region)
            InfoCapsule(Icons.Rounded.VideoLibrary, "Video y audio")
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))

        DownloadAction(
            title = "Guardar video",
            subtitle = "Mejor calidad disponible",
            icon = Icons.Rounded.Download,
            isLoading = state.downloading == MediaType.VIDEO,
            progress = state.downloadProgress,
            enabled = video.videoUrl.isNotBlank() && state.downloading == null,
            primary = true,
            onClick = onDownloadVideo,
        )

        DownloadAction(
            title = "Guardar audio",
            subtitle = "Solo la pista de audio",
            icon = Icons.Rounded.MusicNote,
            isLoading = state.downloading == MediaType.AUDIO,
            progress = state.downloadProgress,
            enabled = video.audioUrl.isNotBlank() && state.downloading == null,
            primary = false,
            onClick = onDownloadAudio,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SecondaryAction(
                modifier = Modifier.weight(1f),
                text = "Copiar",
                icon = Icons.Rounded.ContentCopy,
                onClick = onCopyLink,
            )
            SecondaryAction(
                modifier = Modifier.weight(1f),
                text = "Abrir original",
                icon = Icons.Rounded.OpenInNew,
                onClick = onOpenOriginal,
            )
        }

        if (onShareFile != null) {
            SecondaryAction(
                modifier = Modifier.fillMaxWidth(),
                text = "Compartir archivo guardado",
                icon = Icons.Rounded.Share,
                onClick = onShareFile,
            )
        }
    }
}

@Composable
private fun AuthorRow(video: VideoData) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = initials(video.author.nickname),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            if (video.author.avatarUrl.isNotBlank()) {
                RemoteImage(
                    url = video.author.avatarUrl,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = video.author.nickname,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "@${video.author.uniqueId}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun DownloadAction(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isLoading: Boolean,
    progress: Int?,
    enabled: Boolean,
    primary: Boolean,
    onClick: () -> Unit,
) {
    val container = if (primary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val contentColor = if (primary) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface

    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(17.dp))
                .background(container.copy(alpha = if (enabled) 1f else 0.50f))
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.4.dp,
                    color = contentColor,
                )
            } else {
                Icon(icon, null, tint = contentColor, modifier = Modifier.size(22.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = contentColor, style = MaterialTheme.typography.labelLarge)
                Text(
                    if (isLoading && progress != null) "$progress%" else subtitle,
                    color = contentColor.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }

        if (isLoading && progress != null) {
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape),
            )
        }
    }
}

@Composable
private fun SecondaryAction(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(15.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(7.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

@Composable
private fun RecentSection(
    history: List<RecentVideo>,
    onSelect: (RecentVideo) -> Unit,
    onClear: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
        ) {
            SectionTitle(
                eyebrow = "EN ESTE DISPOSITIVO",
                title = "Recientes",
                modifier = Modifier.weight(1f),
            )
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(13.dp))
                    .clickable(onClick = onClear)
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(Icons.Rounded.DeleteOutline, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Text("Borrar", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
            }
        }

        ContentSurface(contentPadding = PaddingValues(0.dp)) {
            Column {
                history.take(6).forEachIndexed { index, item ->
                    RecentRow(item = item, onClick = { onSelect(item) })
                    if (index < history.take(6).lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 84.dp),
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentRow(item: RecentVideo, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (item.coverUrl.isNotBlank()) {
                RemoteImage(
                    url = item.coverUrl,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Icon(Icons.Rounded.VideoLibrary, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.authorName,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Icon(
            Icons.Rounded.ArrowForwardIos,
            contentDescription = null,
            modifier = Modifier.size(15.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
        )
    }
}

@Composable
private fun PrivacyNote() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Rounded.Shield, null, tint = MaterialTheme.colorScheme.primary)
            Column(modifier = Modifier.weight(1f)) {
                Text("Tu historial permanece aquí", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Los enlaces recientes se guardan localmente en este dispositivo.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Footer() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Text("SaveDrop", style = MaterialTheme.typography.titleMedium)
        Text(
            "Usa únicamente contenido propio o autorizado. SaveDrop no está afiliado con TikTok.",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun SectionTitle(
    eyebrow: String,
    title: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = eyebrow,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(text = title, style = MaterialTheme.typography.headlineMedium)
    }
}

@Composable
private fun ContentSurface(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(20.dp),
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .shadow(2.dp, ContentShape),
        shape = ContentShape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        border = androidx.compose.foundation.BorderStroke(
            0.7.dp,
            MaterialTheme.colorScheme.outline.copy(alpha = 0.58f),
        ),
    ) {
        Box(modifier = Modifier.padding(contentPadding)) { content() }
    }
}

@Composable
private fun InfoCapsule(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(icon, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
            Text(text, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun PreviewStat(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(16.dp))
        Text(value, color = Color.White, style = MaterialTheme.typography.labelMedium)
    }
}

private fun readClipboard(context: Context): String? {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    return manager.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
}

private fun copyToClipboard(context: Context, value: String) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    manager.setPrimaryClip(ClipData.newPlainText("Enlace de TikTok", value))
}

private fun shareText(context: Context, subject: String, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Compartir con"))
}

private fun shareDownloadedFile(
    context: Context,
    file: DownloadedFile,
    viewModel: SaveDropViewModel,
) {
    runCatching {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = file.mimeType
            putExtra(Intent.EXTRA_STREAM, file.uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Compartir ${file.fileName}"))
    }.onFailure {
        viewModel.showError("Android no encontró una aplicación compatible para compartir el archivo.")
    }
}

private fun openUrl(context: Context, value: String, viewModel: SaveDropViewModel) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(value)))
    }.onFailure {
        viewModel.showError("No hay una aplicación disponible para abrir ese enlace.")
    }
}

private fun compactNumber(value: Long): String {
    return when {
        value >= 1_000_000_000 -> String.format(Locale.US, "%.1fB", value / 1_000_000_000.0)
        value >= 1_000_000 -> String.format(Locale.US, "%.1fM", value / 1_000_000.0)
        value >= 1_000 -> String.format(Locale.US, "%.1fK", value / 1_000.0)
        else -> NumberFormat.getIntegerInstance().format(value)
    }.replace(".0", "")
}

private fun formatDuration(totalSeconds: Int): String {
    if (totalSeconds <= 0) return "Duración variable"
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}

private fun initials(value: String): String {
    return value
        .trim()
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
        .take(2)
        .mapNotNull { it.firstOrNull()?.uppercaseChar() }
        .joinToString("")
        .ifBlank { "SD" }
}
