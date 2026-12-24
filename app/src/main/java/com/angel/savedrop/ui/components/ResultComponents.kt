package com.angel.savedrop.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.angel.savedrop.data.VideoData
import com.angel.savedrop.ui.formatDuration
import com.angel.savedrop.ui.initials
import com.angel.savedrop.ui.theme.MotionFast
import com.angel.savedrop.ui.theme.MotionMedium
import com.angel.savedrop.ui.theme.MotionEasingStandard
import com.angel.savedrop.ui.theme.smoothPress
import kotlinx.coroutines.delay

@Composable
internal fun ResultSection(
    video: VideoData,
    videoDownloading: Boolean,
    videoDownloadProgress: Int?,
    audioDownloading: Boolean,
    audioDownloadProgress: Int?,
    onDownloadVideo: () -> Unit,
    onDownloadAudio: () -> Unit,
    onCopyLink: () -> Unit,
    onOpenOriginal: () -> Unit,
    onShareFile: (() -> Unit)?,
) {
    var revealMedia by remember(video.id) { mutableStateOf(false) }
    var revealDetails by remember(video.id) { mutableStateOf(false) }
    val density = LocalDensity.current
    val mediaOffsetPx = with(density) { 18.dp.toPx() }
    val detailsOffsetPx = with(density) { 24.dp.toPx() }

    LaunchedEffect(video.id) {
        revealMedia = false
        revealDetails = false
        delay(90)
        revealMedia = true
        delay(105)
        revealDetails = true
    }

    val mediaProgress by animateFloatAsState(
        targetValue = if (revealMedia) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = 360f,
        ),
        label = "resultMediaReveal",
    )
    val detailsProgress by animateFloatAsState(
        targetValue = if (revealDetails) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.76f,
            stiffness = 330f,
        ),
        label = "resultDetailsReveal",
    )

    val mediaMotion = Modifier.graphicsLayer {
        alpha = mediaProgress.coerceIn(0f, 1f)
        translationY = (1f - mediaProgress) * mediaOffsetPx
        val scale = 0.955f + (0.045f * mediaProgress)
        scaleX = scale
        scaleY = scale
    }
    val detailsMotion = Modifier.graphicsLayer {
        alpha = detailsProgress.coerceIn(0f, 1f)
        translationY = (1f - detailsProgress) * detailsOffsetPx
        val scale = 0.97f + (0.03f * detailsProgress)
        scaleX = scale
        scaleY = scale
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle(eyebrow = "Resultado", title = "Vista previa")
        ContentSurface(contentPadding = PaddingValues(0.dp)) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                if (maxWidth >= 680.dp) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        IntegratedVideoPlayer(
                            video = video,
                            modifier = Modifier
                                .weight(0.44f)
                                .aspectRatio(0.78f)
                                .then(mediaMotion),
                        )
                        ResultDetails(
                            video = video,
                            videoDownloading = videoDownloading,
                            videoDownloadProgress = videoDownloadProgress,
                            audioDownloading = audioDownloading,
                            audioDownloadProgress = audioDownloadProgress,
                            onDownloadVideo = onDownloadVideo,
                            onDownloadAudio = onDownloadAudio,
                            onCopyLink = onCopyLink,
                            onOpenOriginal = onOpenOriginal,
                            onShareFile = onShareFile,
                            modifier = Modifier
                                .weight(0.56f)
                                .then(detailsMotion),
                        )
                    }
                } else {
                    Column {
                        IntegratedVideoPlayer(
                            video = video,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.72f)
                                .then(mediaMotion),
                        )
                        ResultDetails(
                            video = video,
                            videoDownloading = videoDownloading,
                            videoDownloadProgress = videoDownloadProgress,
                            audioDownloading = audioDownloading,
                            audioDownloadProgress = audioDownloadProgress,
                            onDownloadVideo = onDownloadVideo,
                            onDownloadAudio = onDownloadAudio,
                            onCopyLink = onCopyLink,
                            onOpenOriginal = onOpenOriginal,
                            onShareFile = onShareFile,
                            modifier = detailsMotion,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultDetails(
    video: VideoData,
    videoDownloading: Boolean,
    videoDownloadProgress: Int?,
    audioDownloading: Boolean,
    audioDownloadProgress: Int?,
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
            InfoCapsule(Icons.Rounded.Public, video.platform.displayName)
            if (video.region.isNotBlank()) {
                InfoCapsule(Icons.Rounded.Public, video.region)
            }
            InfoCapsule(
                Icons.Rounded.VideoLibrary,
                if (video.audioUrl.isNotBlank()) "Video y audio" else "Video MP4",
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        DownloadAction(
            title = "Guardar video",
            subtitle = "Mejor calidad · continúa en segundo plano",
            icon = Icons.Rounded.Download,
            isLoading = videoDownloading,
            progress = videoDownloadProgress,
            enabled = video.videoUrl.isNotBlank() && !videoDownloading,
            primary = true,
            onClick = onDownloadVideo,
        )

        if (video.audioUrl.isNotBlank()) {
            DownloadAction(
                title = "Guardar audio",
                subtitle = "Solo audio · continúa en segundo plano",
                icon = Icons.Rounded.MusicNote,
                isLoading = audioDownloading,
                progress = audioDownloadProgress,
                enabled = !audioDownloading,
                primary = false,
                onClick = onDownloadAudio,
            )
        }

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
    val targetContainer = when {
        !active -> MaterialTheme.colorScheme.surfaceVariant
        primary -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.secondaryContainer
    }
    val targetContentColor = when {
        !active -> MaterialTheme.colorScheme.onSurfaceVariant
        primary -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSecondaryContainer
    }
    val container by animateColorAsState(targetContainer, tween(MotionMedium, easing = MotionEasingStandard), label = "downloadContainer")
    val contentColor by animateColorAsState(targetContentColor, tween(MotionMedium, easing = MotionEasingStandard), label = "downloadContent")
    val interactionSource = remember { MutableInteractionSource() }

    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .smoothPress(interactionSource)
                .semantics { role = Role.Button }
                .clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    onClick = onClick,
                ),
            shape = RoundedCornerShape(14.dp),
            color = container,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AnimatedContent(
                    targetState = isLoading,
                    transitionSpec = { fadeIn(tween(MotionFast, easing = MotionEasingStandard)) togetherWith fadeOut(tween(MotionFast, easing = MotionEasingStandard)) },
                    label = "downloadIcon",
                ) { loading ->
                    if (loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = contentColor,
                            strokeWidth = 2.4.dp,
                        )
                    } else {
                        Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(22.dp))
                    }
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
            val animatedProgress by animateFloatAsState(
                targetValue = progress / 100f,
                animationSpec = tween(MotionMedium, easing = MotionEasingStandard),
                label = "downloadProgress",
            )
            LinearProgressIndicator(
                progress = { animatedProgress },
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
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .smoothPress(interactionSource)
            .semantics { role = Role.Button }
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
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

