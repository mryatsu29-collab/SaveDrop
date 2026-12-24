package com.angel.savedrop.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Launch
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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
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
import com.angel.savedrop.ui.components.GlassSurface
import com.angel.savedrop.ui.components.RemoteImage
import com.angel.savedrop.ui.theme.MotionFast
import com.angel.savedrop.ui.theme.MotionMedium
import com.angel.savedrop.ui.theme.MotionEasingStandard
import com.angel.savedrop.ui.theme.smoothPress
import kotlinx.coroutines.delay

private enum class QuickShareStage {
    LOADING,
    READY,
    DOWNLOADING,
    ERROR,
}

/** Compact frosted-glass sheet used when SaveDrop is selected from another app's Share menu. */
@Composable
fun QuickShareSheet(
    state: AppUiState,
    viewModel: SaveDropViewModel,
    onDismiss: () -> Unit,
    onOpenFullApp: () -> Unit,
) {
    val context = LocalContext.current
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
            delay(MotionMedium.toLong())
            onDismiss()
        }
    }
    LaunchedEffect(downloadQueued) {
        if (downloadQueued) {
            delay(620)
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

    val stage = when {
        downloadQueued -> QuickShareStage.DOWNLOADING
        state.error.isNotBlank() -> QuickShareStage.ERROR
        state.video != null -> QuickShareStage.READY
        else -> QuickShareStage.LOADING
    }

    val scrimAlpha by animateFloatAsState(
        targetValue = if (panelVisible) 0.18f else 0f,
        animationSpec = tween(MotionMedium, easing = MotionEasingStandard),
        label = "quickShareScrim",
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
                animationSpec = spring(
                    dampingRatio = 0.78f,
                    stiffness = 310f,
                ),
            ) + fadeIn(
                animationSpec = tween(MotionMedium, easing = MotionEasingStandard),
            ),
            exit = slideOutVertically(
                targetOffsetY = { height -> (height * 0.36f).toInt() },
                animationSpec = tween(MotionMedium, easing = MotionEasingStandard),
            ) + fadeOut(
                animationSpec = tween(MotionFast, easing = MotionEasingStandard),
            ),
        ) {
            GlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .animateContentSize(
                        animationSpec = spring(
                            dampingRatio = 0.76f,
                            stiffness = 300f,
                        ),
                    )
                    .clickable(
                        interactionSource = panelInteraction,
                        indication = null,
                        onClick = {},
                    ),
                shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
                contentPadding = PaddingValues(0.dp),
                emphasized = true,
                elevation = 16.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .width(38.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f))
                            .align(Alignment.CenterHorizontally),
                    )
                    Spacer(Modifier.height(14.dp))

                    QuickShareHeader(onClose = ::dismissSmoothly)
                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(18.dp))

                    AnimatedContent(
                        targetState = stage,
                        transitionSpec = {
                            (fadeIn(
                                animationSpec = tween(
                                    durationMillis = MotionMedium,
                                    delayMillis = 35,
                                    easing = MotionEasingStandard,
                                ),
                            ) + slideInVertically(
                                initialOffsetY = { height -> (height / 8).coerceAtMost(28) },
                                animationSpec = spring(
                                    dampingRatio = 0.74f,
                                    stiffness = 340f,
                                ),
                            ) + scaleIn(
                                initialScale = 0.94f,
                                transformOrigin = TransformOrigin(0.5f, 0f),
                                animationSpec = spring(
                                    dampingRatio = 0.68f,
                                    stiffness = 390f,
                                ),
                            )) togetherWith
                                (fadeOut(tween(MotionFast, easing = MotionEasingStandard)) +
                                    slideOutVertically(
                                        targetOffsetY = { height -> -(height / 18).coerceAtMost(14) },
                                        animationSpec = tween(MotionFast, easing = MotionEasingStandard),
                                    ) + scaleOut(
                                        targetScale = 0.98f,
                                        transformOrigin = TransformOrigin(0.5f, 0f),
                                        animationSpec = tween(MotionFast, easing = MotionEasingStandard),
                                    ))
                        },
                        label = "quickShareContent",
                    ) { currentStage ->
                        when (currentStage) {
                            QuickShareStage.LOADING -> QuickShareLoading(
                                message = state.notice,
                                showRetry = analysisTakingLong,
                                onRetry = viewModel::retryAnalysis,
                            )
                            QuickShareStage.READY -> QuickShareReady(
                                video = requireNotNull(state.video),
                                onDownload = requestDownload,
                                onOpenFullApp = onOpenFullApp,
                            )
                            QuickShareStage.DOWNLOADING -> QuickShareDownloading()
                            QuickShareStage.ERROR -> QuickShareError(
                                message = state.error,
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
        Image(
            painter = painterResource(R.mipmap.ic_launcher),
            contentDescription = null,
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(13.dp)),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Guardar con SaveDrop",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Sin salir de la aplicación actual",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onClose) {
            Icon(Icons.Rounded.Close, contentDescription = "Cerrar")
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
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(38.dp),
            strokeWidth = 3.dp,
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Preparando el video…",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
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
        Spacer(Modifier.height(18.dp))
        LinearProgressIndicator(
            modifier = Modifier
                .fillMaxWidth()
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
    var revealPreview by remember(video.id) { mutableStateOf(false) }
    var revealActions by remember(video.id) { mutableStateOf(false) }
    val density = LocalDensity.current
    val previewOffset = with(density) { 16.dp.toPx() }
    val actionOffset = with(density) { 20.dp.toPx() }

    LaunchedEffect(video.id) {
        delay(45)
        revealPreview = true
        delay(115)
        revealActions = true
    }

    val previewProgress by animateFloatAsState(
        targetValue = if (revealPreview) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = 370f,
        ),
        label = "quickPreviewReveal",
    )
    val actionProgress by animateFloatAsState(
        targetValue = if (revealActions) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.76f,
            stiffness = 340f,
        ),
        label = "quickActionsReveal",
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    alpha = previewProgress.coerceIn(0f, 1f)
                    translationY = (1f - previewProgress) * previewOffset
                    val scale = 0.95f + (0.05f * previewProgress)
                    scaleX = scale
                    scaleY = scale
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassSurface(
                modifier = Modifier.size(92.dp),
                shape = RoundedCornerShape(18.dp),
                contentPadding = PaddingValues(0.dp),
                tint = MaterialTheme.colorScheme.surfaceVariant,
                elevation = 4.dp,
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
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
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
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

        Spacer(Modifier.height(20.dp))
        val interactionSource = remember { MutableInteractionSource() }
        Button(
            onClick = onDownload,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .graphicsLayer {
                    alpha = actionProgress.coerceIn(0f, 1f)
                    translationY = (1f - actionProgress) * actionOffset
                    val scale = 0.965f + (0.035f * actionProgress)
                    scaleX = scale
                    scaleY = scale
                }
                .smoothPress(interactionSource),
            interactionSource = interactionSource,
            shape = RoundedCornerShape(16.dp),
        ) {
            Icon(Icons.Rounded.Download, contentDescription = null)
            Spacer(Modifier.width(9.dp))
            Text(
                text = "Descargar video",
                fontWeight = FontWeight.Bold,
            )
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
                imageVector = Icons.Rounded.Launch,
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
