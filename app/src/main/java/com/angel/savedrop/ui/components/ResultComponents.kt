package com.angel.savedrop.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.angel.savedrop.R
import com.angel.savedrop.data.AppUiState
import com.angel.savedrop.data.MediaType
import com.angel.savedrop.data.VideoData
import com.angel.savedrop.ui.compactNumber
import com.angel.savedrop.ui.formatDuration
import com.angel.savedrop.ui.initials

private val PreviewFooter = Color(0xFF172033)

@Composable
internal fun ResultSection(
    video: VideoData,
    state: AppUiState,
    onPlay: () -> Unit,
    onDownloadVideo: () -> Unit,
    onDownloadAudio: () -> Unit,
    onCopyLink: () -> Unit,
    onOpenOriginal: () -> Unit,
    onShareFile: (() -> Unit)?,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle(eyebrow = "Resultado", title = "Vista previa")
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
    Column(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                if (video.coverUrl.isNotBlank()) {
                    RemoteImage(
                        url = video.coverUrl,
                        contentDescription = "Portada del video de ${video.author.nickname}",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Box(contentAlignment = Alignment.Center) {
                        androidx.compose.foundation.Image(
                            painter = painterResource(R.drawable.logo_mark),
                            contentDescription = null,
                            modifier = Modifier.size(96.dp),
                        )
                    }
                }
            }

            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(14.dp),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(17.dp),
                    )
                    Text(
                        "Disponible",
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(60.dp)
                    .semantics { role = Role.Button }
                    .clickable(onClick = onPlay),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.PlayArrow,
                        contentDescription = "Abrir vista previa",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(34.dp),
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 0.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = PreviewFooter,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PreviewStat(Icons.Rounded.Visibility, compactNumber(video.stats.plays))
                    PreviewStat(Icons.Rounded.Favorite, compactNumber(video.stats.likes))
                    PreviewStat(Icons.Rounded.ChatBubble, compactNumber(video.stats.comments))
                    PreviewStat(Icons.Rounded.Share, compactNumber(video.stats.shares))
                }
            }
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
        verticalArrangement = Arrangement.spacedBy(16.dp),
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
            if (video.region.isNotBlank()) {
                InfoCapsule(Icons.Rounded.Public, video.region)
            }
            InfoCapsule(Icons.Rounded.VideoLibrary, "Video y audio")
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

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

        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth < 340.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryAction(
                        text = "Copiar enlace",
                        icon = Icons.Rounded.ContentCopy,
                        onClick = onCopyLink,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    SecondaryAction(
                        text = "Abrir original",
                        icon = Icons.AutoMirrored.Rounded.OpenInNew,
                        onClick = onOpenOriginal,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryAction(
                        text = "Copiar",
                        icon = Icons.Rounded.ContentCopy,
                        onClick = onCopyLink,
                        modifier = Modifier.weight(1f),
                    )
                    SecondaryAction(
                        text = "Abrir original",
                        icon = Icons.AutoMirrored.Rounded.OpenInNew,
                        onClick = onOpenOriginal,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        if (onShareFile != null) {
            SecondaryAction(
                text = "Compartir archivo guardado",
                icon = Icons.Rounded.Share,
                onClick = onShareFile,
                modifier = Modifier.fillMaxWidth(),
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
        Surface(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    initials(video.author.nickname),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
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
        }

        Column(Modifier.weight(1f)) {
            Text(
                video.author.nickname,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "@${video.author.uniqueId}",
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
    icon: ImageVector,
    isLoading: Boolean,
    progress: Int?,
    enabled: Boolean,
    primary: Boolean,
    onClick: () -> Unit,
) {
    val active = enabled || isLoading
    val container = when {
        !active -> MaterialTheme.colorScheme.surfaceVariant
        primary -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.secondaryContainer
    }
    val contentColor = when {
        !active -> MaterialTheme.colorScheme.onSurfaceVariant
        primary -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSecondaryContainer
    }

    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .semantics { role = Role.Button }
                .clickable(enabled = enabled, onClick = onClick),
            shape = RoundedCornerShape(14.dp),
            color = container,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = contentColor,
                        strokeWidth = 2.4.dp,
                    )
                } else {
                    Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(22.dp))
                }

                Column(Modifier.weight(1f)) {
                    Text(title, color = contentColor, style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = if (isLoading && progress != null) "$progress%" else subtitle,
                        color = contentColor,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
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
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .semantics { role = Role.Button }
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(13.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(7.dp))
            Text(text, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

@Composable
private fun PreviewStat(icon: ImageVector, value: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
        Text(value, color = Color.White, style = MaterialTheme.typography.labelMedium)
    }
}
