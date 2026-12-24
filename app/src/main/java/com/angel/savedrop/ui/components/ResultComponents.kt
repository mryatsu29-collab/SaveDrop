package com.angel.savedrop.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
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
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle(eyebrow = "LISTO PARA GUARDAR", title = "Vista previa")
        ContentSurface(contentPadding = PaddingValues(0.dp)) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                if (maxWidth >= 680.dp) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        PreviewPanel(
                            video,
                            onPlay,
                            Modifier.weight(0.44f).aspectRatio(0.78f),
                        )
                        ResultDetails(
                            video,
                            state,
                            onDownloadVideo,
                            onDownloadAudio,
                            onCopyLink,
                            onOpenOriginal,
                            onShareFile,
                            Modifier.weight(0.56f),
                        )
                    }
                } else {
                    Column {
                        PreviewPanel(
                            video,
                            onPlay,
                            Modifier.fillMaxWidth().aspectRatio(0.92f),
                        )
                        ResultDetails(
                            video,
                            state,
                            onDownloadVideo,
                            onDownloadAudio,
                            onCopyLink,
                            onOpenOriginal,
                            onShareFile,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewPanel(video: VideoData, onPlay: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant)) {
        if (video.coverUrl.isNotBlank()) {
            RemoteImage(
                url = video.coverUrl,
                contentDescription = "Portada del video de ${video.author.nickname}",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            androidx.compose.foundation.Image(
                painter = painterResource(R.drawable.logo_mark),
                contentDescription = null,
                modifier = Modifier
                    .size(104.dp)
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(30.dp)),
            )
        }

        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Transparent, Color.Black.copy(alpha = 0.58f)),
                    ),
                ),
        )

        Surface(
            modifier = Modifier.align(Alignment.TopStart).padding(14.dp),
            shape = RoundedCornerShape(16.dp),
            color = Color.White.copy(alpha = 0.90f),
        ) {
            Row(
                Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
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
                .semantics { role = Role.Button }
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
    Column(modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(17.dp)) {
        AuthorRow(video)
        Text(
            video.title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
        )

        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            InfoCapsule(Icons.Rounded.Schedule, formatDuration(video.durationSeconds))
            if (video.region.isNotBlank()) InfoCapsule(Icons.Rounded.Public, video.region)
            InfoCapsule(Icons.Rounded.VideoLibrary, "Video y audio")
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
        DownloadAction(
            "Guardar video",
            "Mejor calidad disponible",
            Icons.Rounded.Download,
            state.downloading == MediaType.VIDEO,
            state.downloadProgress,
            video.videoUrl.isNotBlank() && state.downloading == null,
            true,
            onDownloadVideo,
        )
        DownloadAction(
            "Guardar audio",
            "Solo la pista de audio",
            Icons.Rounded.MusicNote,
            state.downloading == MediaType.AUDIO,
            state.downloadProgress,
            video.audioUrl.isNotBlank() && state.downloading == null,
            false,
            onDownloadAudio,
        )

        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth < 330.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryAction("Copiar", Icons.Rounded.ContentCopy, onCopyLink, Modifier.fillMaxWidth())
                    SecondaryAction("Abrir original", Icons.AutoMirrored.Rounded.OpenInNew, onOpenOriginal, Modifier.fillMaxWidth())
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryAction("Copiar", Icons.Rounded.ContentCopy, onCopyLink, Modifier.weight(1f))
                    SecondaryAction("Abrir original", Icons.AutoMirrored.Rounded.OpenInNew, onOpenOriginal, Modifier.weight(1f))
                }
            }
        }

        if (onShareFile != null) {
            SecondaryAction(
                "Compartir archivo guardado",
                Icons.Rounded.Share,
                onShareFile,
                Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun AuthorRow(video: VideoData) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(initials(video.author.nickname), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            if (video.author.avatarUrl.isNotBlank()) {
                RemoteImage(video.author.avatarUrl, null, Modifier.fillMaxSize(), ContentScale.Crop)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(video.author.nickname, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("@${video.author.uniqueId}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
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
    val container = if (primary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val contentColor = if (primary) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(17.dp))
                .background(container.copy(alpha = if (enabled) 1f else 0.50f))
                .semantics { role = Role.Button }
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (isLoading) {
                CircularProgressIndicator(Modifier.size(22.dp), color = contentColor, strokeWidth = 2.4.dp)
            } else {
                Icon(icon, null, tint = contentColor, modifier = Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f)) {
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
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
            )
        }
    }
}

@Composable
private fun SecondaryAction(text: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .clip(RoundedCornerShape(15.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .semantics { role = Role.Button }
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
private fun PreviewStat(icon: ImageVector, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(16.dp))
        Text(value, color = Color.White, style = MaterialTheme.typography.labelMedium)
    }
}
