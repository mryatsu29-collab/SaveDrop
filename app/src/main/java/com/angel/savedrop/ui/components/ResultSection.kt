package com.angel.savedrop.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.angel.savedrop.R
import com.angel.savedrop.data.AppUiState
import com.angel.savedrop.data.MediaType
import com.angel.savedrop.data.VideoData
import com.angel.savedrop.ui.util.compactNumber
import com.angel.savedrop.ui.util.formatDuration
import com.angel.savedrop.ui.util.initials

@Composable
internal fun ResultSection(
    video: VideoData,
    state: AppUiState,
    motionEnabled: Boolean,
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
                            motionEnabled = motionEnabled,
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
                            motionEnabled = motionEnabled,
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
    Box(modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant)) {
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
                        listOf(Color.Transparent, Color.Transparent, Color.Black.copy(alpha = 0.60f)),
                    ),
                ),
        )

        Surface(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(14.dp),
            shape = RoundedCornerShape(16.dp),
            color = Color.White.copy(alpha = 0.91f),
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
            color = Color.White.copy(alpha = 0.93f),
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
    motionEnabled: Boolean,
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
            motionEnabled = motionEnabled,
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
            motionEnabled = motionEnabled,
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
