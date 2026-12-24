package com.angel.savedrop.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Launch
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.angel.savedrop.R
import com.angel.savedrop.data.AppUiState
import com.angel.savedrop.data.MediaType
import com.angel.savedrop.data.SourcePlatform
import com.angel.savedrop.data.VideoData
import com.angel.savedrop.ui.components.RemoteImage
import com.angel.savedrop.ui.theme.MotionFast
import com.angel.savedrop.ui.theme.MotionMedium
import com.angel.savedrop.ui.theme.MotionEasingStandard
import com.angel.savedrop.ui.theme.motionDuration
import com.angel.savedrop.ui.theme.reducedMotionEnabled
import com.angel.savedrop.ui.theme.smoothPress
import com.angel.savedrop.ui.theme.smoothSpring
import kotlinx.coroutines.delay

private sealed interface QuickShareContent {
    val key: String

    data class Loading(
        val message: String,
        val showRetry: Boolean,
    ) : QuickShareContent {
        override val key: String = "loading"
    }

    data class Ready(val video: VideoData) : QuickShareContent {
        override val key: String = "ready"
    }

    data object Downloading : QuickShareContent {
        override val key: String = "downloading"
    }

    data class Error(val message: String) : QuickShareContent {
        override val key: String = "error"
    }
}

/** Compact translucent bottom sheet used when SaveDrop is selected from another app's Share menu. */
@Composable
fun QuickShareSheet(
    state: AppUiState,
    viewModel: SaveDropViewModel,
    backgroundBlurAvailable: Boolean,
    onDismiss: () -> Unit,
    onOpenFullApp: () -> Unit,
) {
    val context = LocalContext.current
    val fastDuration = motionDuration(MotionFast)
    val mediumDuration = motionDuration(MotionMedium)
    val reduceMotion = reducedMotionEnabled()
    val panelSpring = smoothSpring<androidx.compose.ui.unit.IntOffset>(dampingRatio = 0.92f, stiffness = 330f)
    val stageOffsetSpring = smoothSpring<androidx.compose.ui.unit.IntOffset>(dampingRatio = 0.93f, stiffness = 360f)
    var panelVisible by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    var pendingPermissionDownload by remember { mutableStateOf(false) }
    var downloadQueued by remember { mutableStateOf(false) }
    var analysisTakingLong by remember { mutableStateOf(false) }

    fun dismissSmoothly() {
        if (closing) return
        closing = true
        panelVisible = false
    }

    LaunchedEffect(Unit) { panelVisible = true }
    LaunchedEffect(closing) {
        if (closing) {
            delay(mediumDuration.toLong())
            onDismiss()
        }
    }
    LaunchedEffect(downloadQueued) {
        if (downloadQueued) {
            // Keep the confirmation legible without forcing a long motion sequence.
            delay(if (reduceMotion) 180L else 620L)
            dismissSmoothly()
        }
    }
    LaunchedEffect(state.url, state.isLoading) {
        analysisTakingLong = false
        if (state.isLoading) {
            delay(10_000)
            if (state.isLoading) analysisTakingLong = true
        }
    }

    BackHandler(onBack = ::dismissSmoothly)

    val queueDownload = {
        if (viewModel.download(MediaType.VIDEO, fromQuickShare = true)) downloadQueued = true
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        if (pendingPermissionDownload) queueDownload()
        pendingPermissionDownload = false
    }

    val requestDownload = {
        val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED

        if (needsPermission) {
            pendingPermissionDownload = true
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            queueDownload()
        }
    }

    /*
     * AnimatedContent keeps its outgoing target composed during the transition. Capturing the
     * payload here prevents an outgoing READY frame from reading a newer state where video=null.
     */
    val content = when {
        downloadQueued -> QuickShareContent.Downloading
        state.error.isNotBlank() -> QuickShareContent.Error(state.error)
        state.video != null -> QuickShareContent.Ready(state.video)
        else -> QuickShareContent.Loading(
            message = state.notice,
            showRetry = analysisTakingLong,
        )
    }

    val darkSurface = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val scrimAlpha by animateFloatAsState(
        targetValue = if (panelVisible) {
            if (backgroundBlurAvailable) 0.18f else 0.32f
        } else {
            0f
        },
        animationSpec = tween(mediumDuration, easing = MotionEasingStandard),
        label = "quickShareScrim",
    )
    val panelAlpha by animateFloatAsState(
        targetValue = when {
            backgroundBlurAvailable && darkSurface -> 0.72f
            backgroundBlurAvailable -> 0.62f
            darkSurface -> 0.94f
            else -> 0.96f
        },
        animationSpec = tween(mediumDuration, easing = MotionEasingStandard),
        label = "quickSharePanelAlpha",
    )

    val outsideInteraction = remember { MutableInteractionSource() }
    val panelInteraction = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = scrimAlpha))
            .clickable(
                interactionSource = outsideInteraction,
                indication = null,
                onClick = ::dismissSmoothly,
            )
            .statusBarsPadding(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(
            visible = panelVisible,
            enter = slideInVertically(
                initialOffsetY = { height -> (height * 0.42f).toInt() },
                animationSpec = panelSpring,
            ) + fadeIn(
                animationSpec = tween(mediumDuration, easing = MotionEasingStandard),
            ),
            exit = slideOutVertically(
                targetOffsetY = { height -> (height * 0.36f).toInt() },
                animationSpec = tween(mediumDuration, easing = MotionEasingStandard),
            ) + fadeOut(
                animationSpec = tween(fastDuration, easing = MotionEasingStandard),
            ),
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .clickable(
                        interactionSource = panelInteraction,
                        indication = null,
                        onClick = {},
                ),
                shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = panelAlpha),
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(
                        alpha = if (backgroundBlurAvailable) 0.40f else 0.56f,
                    ),
                ),
                tonalElevation = 0.dp,
                shadowElevation = if (backgroundBlurAvailable) 2.dp else 4.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .width(38.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.outlineVariant)
                            .align(Alignment.CenterHorizontally),
                    )
                    Spacer(Modifier.height(14.dp))

                    QuickShareHeader(onClose = ::dismissSmoothly)
                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(18.dp))

                    AnimatedContent(
                        targetState = content,
                        contentKey = QuickShareContent::key,
                        transitionSpec = {
                            (fadeIn(
                                animationSpec = tween(
                                    durationMillis = mediumDuration,
                                    delayMillis = if (reduceMotion) 0 else 35,
                                    easing = MotionEasingStandard,
                                ),
                            ) + slideInVertically(
                                initialOffsetY = { height -> (height / 8).coerceAtMost(28) },
                                animationSpec = stageOffsetSpring,
                            )) togetherWith
                                (fadeOut(tween(fastDuration, easing = MotionEasingStandard)) +
                                    slideOutVertically(
                                        targetOffsetY = { height -> -(height / 18).coerceAtMost(14) },
                                        animationSpec = tween(fastDuration, easing = MotionEasingStandard),
                                    ))
                        },
                        label = "quickShareContent",
                    ) { currentContent ->
                        when (currentContent) {
                            is QuickShareContent.Loading -> QuickShareLoading(
                                message = currentContent.message,
                                showRetry = currentContent.showRetry,
                                onRetry = viewModel::retryAnalysis,
                            )
                            is QuickShareContent.Ready -> QuickShareReady(
                                video = currentContent.video,
                                onDownload = requestDownload,
                                onOpenFullApp = onOpenFullApp,
                            )
                            QuickShareContent.Downloading -> QuickShareDownloading()
                            is QuickShareContent.Error -> QuickShareError(
                                message = currentContent.message,
                                onRetry = viewModel::retryAnalysis,
                                onOpenFullApp = onOpenFullApp,
                                onClose = ::dismissSmoothly,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickShareHeader(onClose: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier.size(50.dp),
            shape = RoundedCornerShape(17.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Image(
                    painter = painterResource(R.mipmap.ic_launcher),
                    contentDescription = null,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(14.dp)),
                )
            }
        }
        Spacer(Modifier.width(13.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp)) {
            Text(
                text = "Guardar con SaveDrop",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Descarga rápida sin salir de aquí",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, contentDescription = "Cerrar")
            }
        }
    }
}

@Composable
private fun QuickShareLoading(
    message: String,
    showRetry: Boolean,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            modifier = Modifier.size(66.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    modifier = Modifier.size(32.dp),
                    strokeWidth = 3.dp,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Spacer(Modifier.height(17.dp))
        Text(
            text = "Preparando el video…",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = message.ifBlank { "Obteniendo la mejor calidad disponible." },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (showRetry) {
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onRetry) {
                Text("Reintentar ahora")
            }
        }
        Spacer(Modifier.height(20.dp))
        LinearProgressIndicator(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(CircleShape),
        )
    }
}

@Composable
private fun QuickShareReady(
    video: VideoData,
    onDownload: () -> Unit,
    onOpenFullApp: () -> Unit,
) {
    val reduceMotion = reducedMotionEnabled()
    val previewDelay = motionDuration(35)
    val actionsDelay = motionDuration(95)
    var revealPreview by remember(video.id, reduceMotion) { mutableStateOf(reduceMotion) }
    var revealActions by remember(video.id, reduceMotion) { mutableStateOf(reduceMotion) }
    val density = LocalDensity.current
    val previewSpring = smoothSpring<Float>(dampingRatio = 0.93f, stiffness = 390f)
    val actionsSpring = smoothSpring<Float>(dampingRatio = 0.94f, stiffness = 410f)
    val previewOffset = with(density) { 14.dp.toPx() }
    val actionOffset = with(density) { 16.dp.toPx() }

    LaunchedEffect(video.id) {
        if (reduceMotion) return@LaunchedEffect
        delay(previewDelay.toLong())
        revealPreview = true
        delay(actionsDelay.toLong())
        revealActions = true
    }

    val previewProgress by animateFloatAsState(
        targetValue = if (revealPreview) 1f else 0f,
        animationSpec = previewSpring,
        label = "quickPreviewReveal",
    )
    val actionProgress by animateFloatAsState(
        targetValue = if (revealActions) 1f else 0f,
        animationSpec = actionsSpring,
        label = "quickActionsReveal",
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    alpha = previewProgress.coerceIn(0f, 1f)
                    translationY = (1f - previewProgress) * previewOffset
                    val scale = 0.98f + (0.02f * previewProgress)
                    scaleX = scale
                    scaleY = scale
                },
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(92.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    if (video.coverUrl.isNotBlank()) {
                        RemoteImage(
                            url = video.coverUrl,
                            contentDescription = "Vista previa del video",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Movie,
                            contentDescription = null,
                            modifier = Modifier.size(34.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    PlatformBadge(video.platform)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = video.title.ifBlank { "Video listo para descargar" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = "@${video.author.uniqueId.ifBlank { video.author.nickname }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        val interactionSource = remember { MutableInteractionSource() }
        Button(
            onClick = onDownload,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .graphicsLayer {
                    alpha = actionProgress.coerceIn(0f, 1f)
                    translationY = (1f - actionProgress) * actionOffset
                    val scale = 0.985f + (0.015f * actionProgress)
                    scaleX = scale
                    scaleY = scale
                }
                .smoothPress(interactionSource),
            interactionSource = interactionSource,
            shape = RoundedCornerShape(18.dp),
        ) {
            Icon(Icons.Rounded.Download, contentDescription = null)
            Spacer(Modifier.width(9.dp))
            Text(text = "Descargar video", fontWeight = FontWeight.Bold)
        }

        TextButton(
            onClick = onOpenFullApp,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .graphicsLayer {
                    alpha = actionProgress.coerceIn(0f, 1f)
                    translationY = (1f - actionProgress) * (actionOffset * 0.65f)
                },
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Launch,
                contentDescription = null,
                modifier = Modifier.size(17.dp),
            )
            Spacer(Modifier.width(7.dp))
            Text("Abrir la app completa")
        }
    }
}

@Composable
private fun PlatformBadge(platform: SourcePlatform) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shape = CircleShape,
    ) {
        Text(
            text = platform.displayName,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun QuickShareDownloading() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            modifier = Modifier.size(58.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(32.dp),
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = "Descarga iniciada",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Continuará en segundo plano.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        LinearProgressIndicator(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CircleShape),
        )
    }
}

@Composable
private fun QuickShareError(
    message: String,
    onRetry: () -> Unit,
    onOpenFullApp: () -> Unit,
    onClose: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            modifier = Modifier.size(58.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    modifier = Modifier.size(32.dp),
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = "No se pudo preparar el video",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(7.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(18.dp))
        Button(
            onClick = onRetry,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
        ) {
            Text("Reintentar")
        }
        TextButton(onClick = onOpenFullApp) {
            Text("Abrir la app completa")
        }
        TextButton(onClick = onClose) {
            Text("Cerrar")
        }
    }
}
