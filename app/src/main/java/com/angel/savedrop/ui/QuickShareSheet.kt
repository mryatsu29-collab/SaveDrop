package com.angel.savedrop.ui

import com.angel.savedrop.i18n.displayTitle
import com.angel.savedrop.i18n.displayName
import com.angel.savedrop.i18n.displayHandle

import com.angel.savedrop.i18n.tr
import com.angel.savedrop.i18n.localizedMessage

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.angel.savedrop.R
import com.angel.savedrop.data.AppUiState
import com.angel.savedrop.data.DownloadWorkContract
import com.angel.savedrop.data.MediaType
import com.angel.savedrop.data.SourcePlatform
import com.angel.savedrop.data.VideoData
import com.angel.savedrop.ui.components.RemoteImage
import com.angel.savedrop.ui.motion.*

/**
 * One window and a contrast-safe surface. Android does not expose another app's pixels to
 * our Liquid shader; the common finish is a compatibility material, not external refraction.
 * WorkManager owns the transfer, independently of this panel's lifecycle.
 */
@Composable
fun QuickShareSheet(
    state: AppUiState,
    viewModel: SaveDropViewModel,
    onDismiss: () -> Unit,
    onOpenFullApp: () -> Unit,
) {
    val context = LocalContext.current
    val downloads by viewModel.activeDownloads.collectAsStateWithLifecycle()
    val outcomes by viewModel.downloadOutcomes.collectAsStateWithLifecycle()
    var queuedKey by rememberSaveable(state.url) { mutableStateOf<String?>(null) }
    var waitingPermission by rememberSaveable { mutableStateOf(false) }
    var pendingMediaType by rememberSaveable { mutableStateOf(MediaType.VIDEO) }
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(queuedKey) { queuedKey?.let(viewModel::trackDownload) }
    val visibility = remember { MotionTransitionState(false).apply { targetState = true } }
    val enter = motionSpring<Float>()
    val latestDismiss by rememberUpdatedState(onDismiss)
    fun close() {
        closing = true
        visibility.targetState = false
    }
    LaunchedEffect(closing, visibility.isIdle, visibility.currentState) {
        if (closing && visibility.isIdle && !visibility.currentState) latestDismiss()
    }
    BackHandler { close() }

    fun queue(mediaType: MediaType = pendingMediaType) {
        val video = state.video ?: return
        if (viewModel.download(mediaType, fromQuickShare = true)) {
            queuedKey = DownloadWorkContract.downloadKey(video.platform, video.id, mediaType)
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (waitingPermission) queue(pendingMediaType)
        waitingPermission = false
    }
    fun download(mediaType: MediaType = MediaType.VIDEO) {
        pendingMediaType = mediaType
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            waitingPermission = true
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else queue(mediaType)
    }

    val outcome = queuedKey?.let(outcomes::get)
    val outcomeError = outcome?.error
    val progress = queuedKey?.let(downloads::get)
    val active = queuedKey != null && outcome == null
    val message = when {
        outcome?.file != null -> tr("Guardado en Descargas/SaveDrop")
        outcome?.cancelled == true -> tr("Descarga cancelada")
        !outcomeError.isNullOrBlank() -> localizedMessage(outcomeError, unknownError = true)
        active && progress != null -> tr("Descargando · %1\$s%", progress)
        active -> tr("En cola · esperando conexión o preparando el archivo")
        state.error.isNotBlank() -> localizedMessage(state.error, unknownError = true)
        state.isLoading -> localizedMessage(state.notice).ifBlank { tr("Obteniendo información del enlace…") }
        state.video != null -> tr("Listo para guardar en tu dispositivo")
        else -> tr("Comparte un enlace de TikTok, X o YouTube para comenzar")
    }
    val title = when {
        outcome?.file != null -> tr("Descarga completada")
        outcome?.cancelled == true -> tr("Puedes volver a intentarlo")
        !outcome?.error.isNullOrBlank() || state.error.isNotBlank() -> tr("No se pudo completar")
        active -> tr("Guardando video")
        state.isLoading -> tr("Analizando enlace")
        state.video != null -> tr("Guardar video")
        else -> tr("Recibir contenido")
    }
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(28.dp)
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        Box(Modifier.fillMaxSize().background(scheme.scrim.copy(alpha = 0.22f)).clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null, onClick = ::close,
        ))
        MotionVisibility(
            visibleState = visibility,
            modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp),
            style = MotionVisibilityStyle(
                enterSpec = enter, exitSpec = motionTween(MotionTokens.Exit),
                enterScale = 0.99f, exitScale = 0.99f,
                enterOffsetYPx = 36f, exitOffsetYPx = 24f,
            ),
        ) {
            Surface(
                modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth()
                    .heightIn(max = maxHeight * 0.90f),
                shape = shape, color = scheme.surface,
                contentColor = scheme.onSurface, shadowElevation = 8.dp,
            ) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(painterResource(R.mipmap.ic_launcher), null,
                            Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)))
                        Text("SaveDrop", Modifier.weight(1f).padding(start = 12.dp),
                            style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
                        IconButton(onClick = ::close) { Icon(Icons.Rounded.Close, tr("Cerrar")) }
                    }
                    Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(title, Modifier.semantics { heading() },
                            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                        Text(message, style = MaterialTheme.typography.bodyMedium,
                            color = if (!outcome?.error.isNullOrBlank() || state.error.isNotBlank())
                                scheme.error else scheme.onSurfaceVariant)
                    }
                    state.video?.let { video ->
                        SharePreview(video)
                        if (video.platform == SourcePlatform.YOUTUBE &&
                            video.qualityOptions.isNotEmpty() &&
                            !active &&
                            outcome?.file == null
                        ) {
                            val activeQuality = video.qualityOptions.firstOrNull { it.id == state.selectedQualityId }
                                ?: video.qualityOptions.first()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                video.qualityOptions.forEach { option ->
                                    FilterChip(
                                        selected = option.id == activeQuality.id,
                                        onClick = { viewModel.selectQuality(option.id) },
                                        label = { Text(option.label) },
                                    )
                                }
                            }
                        }
                    }
                    if (state.isLoading || active) {
                        if (active && progress != null) {
                            LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                    when {
                        active -> {
                            Button(onClick = ::close, modifier = Modifier.fillMaxWidth()) {
                                Text(tr("Continuar en segundo plano"))
                            }
                            TextButton(onClick = { queuedKey?.let(viewModel::cancelDownload) },
                                modifier = Modifier.fillMaxWidth()) { Text(tr("Cancelar descarga")) }
                        }
                        outcome?.file != null -> {
                            Button(onClick = ::close, modifier = Modifier.fillMaxWidth()) { Text(tr("Listo")) }
                        }
                        state.video != null -> {
                            val interaction = remember { MutableInteractionSource() }
                            Button(onClick = { download(MediaType.VIDEO) }, enabled = !waitingPermission,
                                interactionSource = interaction,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).motionPress(interaction)) {
                                Icon(Icons.Rounded.Download, null)
                                Spacer(Modifier.width(8.dp))
                                Text(if (outcome != null) tr("Reintentar descarga") else tr("Descargar video"))
                            }
                            if (state.video.audioUrl.isNotBlank()) {
                                OutlinedButton(
                                    onClick = { download(MediaType.AUDIO) },
                                    enabled = !waitingPermission,
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                ) {
                                    Icon(Icons.Rounded.MusicNote, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(tr("Descargar solo audio"))
                                }
                            }
                        }
                        state.error.isNotBlank() -> {
                            Button(onClick = viewModel::retryAnalysis, modifier = Modifier.fillMaxWidth()) {
                                Text(tr("Reintentar análisis"))
                            }
                        }
                    }
                    TextButton(onClick = onOpenFullApp, modifier = Modifier.fillMaxWidth()) { Text(tr("Abrir SaveDrop")) }
                }
            }
        }
    }
}

@Composable
private fun SharePreview(video: VideoData) {
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (video.coverUrl.isNotBlank()) {
                RemoteImage(video.coverUrl, tr("Miniatura del video"),
                    Modifier.size(72.dp).clip(RoundedCornerShape(12.dp)))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(video.platform.displayName, style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary)
                Text(video.displayTitle, maxLines = 3,
                    overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                Text(video.author.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
