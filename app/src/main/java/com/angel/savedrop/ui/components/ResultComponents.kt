package com.angel.savedrop.ui.components

import com.angel.savedrop.i18n.displayTitle
import com.angel.savedrop.i18n.displayName
import com.angel.savedrop.i18n.displayHandle

import com.angel.savedrop.i18n.tr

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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import com.angel.savedrop.data.MediaQualityOption
import com.angel.savedrop.data.SourcePlatform
import com.angel.savedrop.data.VideoData
import com.angel.savedrop.ui.formatDuration
import com.angel.savedrop.ui.initials
import com.angel.savedrop.ui.motion.MotionTokens
import com.angel.savedrop.ui.motion.MotionAnimatedContent
import com.angel.savedrop.ui.motion.MotionContentStyle
import com.angel.savedrop.ui.motion.motionPress
import com.angel.savedrop.ui.motion.motionTween
import com.angel.savedrop.ui.motion.rememberMotionFloatAsState

@Composable
internal fun ResultSection(
    video: VideoData,
    selectedQualityId: String = "",
    onSelectQuality: (String) -> Unit = {},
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
    val density = LocalDensity.current
    val mediaOffsetPx = with(density) { 18.dp.toPx() }
    val detailsOffsetPx = with(density) { 24.dp.toPx() }
    val mediaProgress = rememberMotionFloatAsState(
        targetValue = 1f,
        initialValue = 0f,
        restartKey = video.id,
        animationSpec = motionTween(
            durationMillis = MotionTokens.Emphasized,
            delayMillis = 35,
            easing = MotionTokens.EmphasizedEasing,
        ),
    )
    val detailsProgress = rememberMotionFloatAsState(
        targetValue = 1f,
        initialValue = 0f,
        restartKey = video.id,
        animationSpec = motionTween(
            durationMillis = MotionTokens.Emphasized,
            delayMillis = 105,
            easing = MotionTokens.EmphasizedEasing,
        ),
    )

    val mediaMotion = Modifier.graphicsLayer {
        val progress = mediaProgress.value.coerceIn(0f, 1f)
        alpha = progress
        translationY = (1f - progress) * mediaOffsetPx
        val scale = 0.975f + (0.025f * progress)
        scaleX = scale
        scaleY = scale
    }
    val detailsMotion = Modifier.graphicsLayer {
        val progress = detailsProgress.value.coerceIn(0f, 1f)
        alpha = progress
        translationY = (1f - progress) * detailsOffsetPx
        val scale = 0.985f + (0.015f * progress)
        scaleX = scale
        scaleY = scale
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle(eyebrow = tr("Resultado"), title = tr("Vista previa"))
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
                            selectedQualityId = selectedQualityId,
                            onSelectQuality = onSelectQuality,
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
                            selectedQualityId = selectedQualityId,
                            onSelectQuality = onSelectQuality,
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
    selectedQualityId: String,
    onSelectQuality: (String) -> Unit,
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
    val activeQuality: MediaQualityOption? = remember(video.qualityOptions, selectedQualityId) {
        video.qualityOptions.firstOrNull { it.id == selectedQualityId } ?: video.qualityOptions.firstOrNull()
    }
    Column(
        modifier = modifier.padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(17.dp),
    ) {
        AuthorRow(video)
        Text(
            text = video.displayTitle,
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
                if (video.audioUrl.isNotBlank()) tr("Video y audio") else tr("Video MP4"),
            )
        }

        if (video.platform == SourcePlatform.YOUTUBE && video.qualityOptions.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = tr("Calidad del video"),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    video.qualityOptions.forEach { option ->
                        val selected = option.id == activeQuality?.id
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectQuality(option.id) },
                            label = {
                                Text(
                                    if (option.detail.isNotBlank()) {
                                        "${option.label} · ${option.detail}"
                                    } else {
                                        option.label
                                    },
                                )
                            },
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        val videoSubtitle = if (video.platform == SourcePlatform.YOUTUBE && activeQuality != null) {
            "${activeQuality.label} · ${tr("continúa en segundo plano")}"
        } else {
            tr("Mejor calidad · continúa en segundo plano")
        }
        DownloadAction(
            title = tr("Guardar video"),
            subtitle = videoSubtitle,
            icon = Icons.Rounded.Download,
            isLoading = videoDownloading,
            progress = videoDownloadProgress,
            enabled = video.videoUrl.isNotBlank() && !videoDownloading,
            primary = true,
            onClick = onDownloadVideo,
        )

        val audioSubtitle = if (video.platform == SourcePlatform.YOUTUBE) {
            tr("Solo audio M4A · continúa en segundo plano")
        } else {
            tr("Solo audio · continúa en segundo plano")
        }
        if (video.audioUrl.isNotBlank()) {
            DownloadAction(
                title = tr("Guardar audio"),
                subtitle = audioSubtitle,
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
                        text = tr("Copiar enlace"),
                        icon = Icons.Rounded.ContentCopy,
                        onClick = onCopyLink,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    SecondaryAction(
                        text = tr("Abrir original"),
                        icon = Icons.AutoMirrored.Rounded.OpenInNew,
                        onClick = onOpenOriginal,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryAction(
                        text = tr("Copiar"),
                        icon = Icons.Rounded.ContentCopy,
                        onClick = onCopyLink,
                        modifier = Modifier.weight(1f),
                    )
                    SecondaryAction(
                        text = tr("Abrir original"),
                        icon = Icons.AutoMirrored.Rounded.OpenInNew,
                        onClick = onOpenOriginal,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        if (onShareFile != null) {
            SecondaryAction(
                text = tr("Compartir archivo guardado"),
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
                    initials(video.author.displayName),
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
                video.author.displayName,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                video.author.displayHandle,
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
    val container = targetContainer
    val contentColor = targetContentColor
    val interactionSource = remember { MutableInteractionSource() }

    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .motionPress(interactionSource)
                .semantics { role = Role.Button }
                .clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    onClick = onClick,
                ),
            shape = RoundedCornerShape(18.dp),
            color = container,
            shadowElevation = if (primary && active) 2.dp else 0.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MotionAnimatedContent(
                    targetState = isLoading,
                    style = MotionContentStyle(spec = motionTween(MotionTokens.Quick)),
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
            val animatedProgress by rememberMotionFloatAsState(
                targetValue = progress / 100f,
                animationSpec = motionTween(MotionTokens.Standard),
                initialValue = progress / 100f,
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
            .motionPress(interactionSource)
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
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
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
            Text(text, modifier = Modifier.weight(1f, fill = false),
                style = MaterialTheme.typography.labelMedium,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}
