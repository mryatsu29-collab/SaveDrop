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
import androidx.compose.ui.text.input.KeyboardType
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
import com.angel.savedrop.ui.components.ContentSurface
import com.angel.savedrop.ui.components.Footer
import com.angel.savedrop.ui.components.InfoCapsule
import com.angel.savedrop.ui.components.PrivacyNote
import com.angel.savedrop.ui.components.RecentSection
import com.angel.savedrop.ui.components.ResultSection
import com.angel.savedrop.ui.glass.LiveBackdropController
import com.angel.savedrop.ui.motion.rememberAmbientMotionEnabled
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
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
    val motionEnabled = rememberAmbientMotionEnabled()

    val pasteFromClipboard: () -> Unit = {
        val clipboardText = readClipboard(context)
        if (clipboardText.isNullOrBlank()) {
            viewModel.showError("El portapapeles está vacío o Android no permitió leerlo.")
        } else {
            viewModel.pasteUrl(clipboardText)
        }
    }

    LaunchedEffect(state.video?.id) {
        if (state.video != null) {
            if (motionEnabled) listState.animateScrollToItem(3) else listState.scrollToItem(3)
        }
    }

    CompositionLocalProvider(
        LocalContentColor provides MaterialTheme.colorScheme.onBackground,
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val horizontalPadding = if (maxWidth < 360.dp) 12.dp else 20.dp
            val compactLayout = maxWidth < 380.dp
            AppleInspiredBackdrop()

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
                    .align(Alignment.TopCenter),
                contentPadding = PaddingValues(
                    start = horizontalPadding,
                    end = horizontalPadding,
                    top = 92.dp,
                    bottom = 112.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                item { Hero(compactLayout) }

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
private fun Hero(compact: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "Guarda lo que te importa.",
            style = if (compact) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.displaySmall,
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
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = "Enlace de TikTok" },
        textStyle = MaterialTheme.typography.bodyLarge.copy(
            color = MaterialTheme.colorScheme.onSurface,
        ),
        singleLine = true,
        interactionSource = interaction,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Uri,
            imeAction = ImeAction.Search,
        ),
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
            modifier = Modifier
                .fillMaxWidth()
                .semantics { liveRegion = LiveRegionMode.Polite },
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
