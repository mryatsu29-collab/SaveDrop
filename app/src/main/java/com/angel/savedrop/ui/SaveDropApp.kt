package com.angel.savedrop.ui

import com.angel.savedrop.i18n.tr
import com.angel.savedrop.i18n.localizedMessage

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.angel.savedrop.R
import com.angel.savedrop.data.AppUiState
import com.angel.savedrop.data.DownloadWorkContract
import com.angel.savedrop.data.MediaType
import com.angel.savedrop.data.VideoData
import com.angel.savedrop.ui.components.ContentSurface
import com.angel.savedrop.ui.components.Footer
import com.angel.savedrop.ui.components.InfoCapsule
import com.angel.savedrop.ui.components.PrivacyNote
import com.angel.savedrop.ui.components.ResultSection
import com.angel.savedrop.ui.motion.MotionAnimatedContent
import com.angel.savedrop.ui.motion.MotionContentStyle
import com.angel.savedrop.ui.motion.MotionTokens
import com.angel.savedrop.ui.motion.MotionTransitionState
import com.angel.savedrop.ui.motion.MotionVisibility
import com.angel.savedrop.ui.motion.MotionVisibilityStyle
import com.angel.savedrop.ui.motion.motionPress
import com.angel.savedrop.ui.motion.motionSpring
import com.angel.savedrop.ui.motion.motionTween
import com.angel.savedrop.ui.theme.LocalBackdropBlurState
import com.angel.savedrop.ui.theme.backdropBlur
import com.angel.savedrop.ui.theme.backdropBlurSource
import com.angel.savedrop.ui.theme.isSaveDropDarkTheme
import com.angel.savedrop.ui.theme.rememberAppBackdropBlurState
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

@Composable
fun SaveDropApp(
    state: AppUiState,
    viewModel: SaveDropViewModel,
) {
    val backdropState = rememberAppBackdropBlurState()
    CompositionLocalProvider(LocalBackdropBlurState provides backdropState) {
        SaveDropAppContent(state = state, viewModel = viewModel)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SaveDropAppContent(
    state: AppUiState,
    viewModel: SaveDropViewModel,
) {
    val context = LocalContext.current
    val backdropState = checkNotNull(LocalBackdropBlurState.current)
    val listState = rememberLazyListState()
    val isDark = isSaveDropDarkTheme(state.themeMode)
    val resultScrollProgress = remember { Animatable(0f) }


    var pendingDownloadPermission by remember { mutableStateOf<MediaType?>(null) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        pendingDownloadPermission?.let(viewModel::download)
        pendingDownloadPermission = null
    }

    val requestBackgroundDownload: (MediaType) -> Unit = remember(
        context,
        viewModel,
        notificationPermissionLauncher,
    ) {
        { mediaType ->
            val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED

            if (needsPermission) {
                pendingDownloadPermission = mediaType
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                viewModel.download(mediaType)
            }
        }
    }

    val onUrlChange = remember(viewModel) { { value: String -> viewModel.updateUrl(value) } }
    val onClear = remember(viewModel) { { viewModel.clearUrl() } }
    val onAnalyze = remember(viewModel) { { viewModel.analyzeVideo() } }
    val onDownloadVideo = remember(requestBackgroundDownload) {
        { requestBackgroundDownload(MediaType.VIDEO) }
    }
    val onDownloadAudio = remember(requestBackgroundDownload) {
        { requestBackgroundDownload(MediaType.AUDIO) }
    }
    val onToggleTheme = remember(viewModel) { { viewModel.cycleTheme() } }
    val onShareApp = remember(context) {
        {
            shareText(
                context = context,
                subject = "SaveDrop",
                text = tr("SaveDrop — guarda videos de TikTok y X directamente en tu teléfono."),
            )
        }
    }
    val onPaste = remember(context, viewModel) {
        {
            val clipboardText = readClipboard(context)
            if (clipboardText.isNullOrBlank()) {
                viewModel.showError("El portapapeles está vacío o Android no permitió leerlo.")
            } else {
                viewModel.pasteUrl(clipboardText)
            }
        }
    }

    val hasFeedback = state.error.isNotBlank() || state.notice.isNotBlank()
    var lastScrolledVideo by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(state.video?.id) {
        if (state.video != null && lastScrolledVideo != state.video.id) {
            lastScrolledVideo = state.video.id
            val resultIndex = RESULT_ITEM_BASE_INDEX + if (hasFeedback) 1 else 0
            motionScrollToItem(
                state = listState,
                index = resultIndex,
                progress = resultScrollProgress,
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
            TopAppBar(
                modifier = Modifier.backdropBlur(
                    shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
                    blurRadius = 12.dp,
                    showBorder = false,
                    glassEnabled = true,
                ),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Image(
                            painter = painterResource(R.drawable.logo_mark),
                            contentDescription = null,
                            modifier = Modifier.size(34.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = "SaveDrop",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = tr("Descargas simples"),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    ThemeToggleButton(isDark, onToggleTheme)
                    Spacer(Modifier.width(4.dp))
                    IconButton(
                        onClick = onShareApp,
                        modifier = Modifier.backdropBlur(
                            shape = androidx.compose.foundation.shape.CircleShape,
                            blurRadius = 10.dp,
                        ),
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = tr("Compartir SaveDrop"))
                    }
                    Spacer(Modifier.width(8.dp))
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    actionIconContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
    ) { innerPadding ->
        val layoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
        Box(
            modifier = Modifier
                .fillMaxSize()
                .backdropBlurSource(backdropState, key = "home-content", enabled = true),
            contentAlignment = Alignment.TopCenter,
        ) {
            CompositionLocalProvider(LocalBackdropBlurState provides null) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = innerPadding.calculateStartPadding(layoutDirection) + 16.dp,
                        end = innerPadding.calculateEndPadding(layoutDirection) + 16.dp,
                        top = innerPadding.calculateTopPadding() + 24.dp,
                        bottom = innerPadding.calculateBottomPadding() + 126.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                item(key = "hero", contentType = "static") { Hero() }

                item(key = "search", contentType = "search") {
                    SearchPanel(
                        url = state.url,
                        isLoading = state.isLoading,
                        hasError = state.error.isNotBlank(),
                        onUrlChange = onUrlChange,
                        onClear = onClear,
                        onPaste = onPaste,
                        onAnalyze = onAnalyze,
                    )
                }

                if (hasFeedback) {
                    item(key = "feedback", contentType = "feedback") {
                        SmoothAppear(appearanceKey = if (state.error.isNotBlank()) "error" else "notice") {
                            FeedbackMessage(error = localizedMessage(state.error, unknownError = true), notice = localizedMessage(state.notice))
                        }
                    }
                }

                state.video?.let { video ->
                    item(key = "result-${video.id}", contentType = "result") {
                        SmoothAppear(
                            appearanceKey = video.id,
                            elastic = true,
                        ) {
                            ResultSectionHost(
                                video = video,
                                onDownloadVideo = onDownloadVideo,
                                onDownloadAudio = onDownloadAudio,
                                lastDownloadedFile = state.lastDownloadedFile,
                                viewModel = viewModel,
                            )
                        }
                    }
                }

                item(key = "privacy", contentType = "static") { PrivacyNote() }
                item(key = "footer", contentType = "static") { Footer() }
                }
            }
        }
        }

    }
}

/**
 * AndroidX drives the progress; LazyList only consumes the resulting pixel deltas. Starting one
 * item before a distant result bounds the animated work and avoids traversing every intermediate
 * item on long lists.
 */
private suspend fun motionScrollToItem(
    state: LazyListState,
    index: Int,
    progress: Animatable<Float, AnimationVector1D>,
) {
    var target = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
    if (target == null) {
        state.scrollToItem((index - 1).coerceAtLeast(0))
        withFrameNanos { }
        target = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
    }
    if (target == null) {
        state.scrollToItem(index)
        return
    }

    val distance = (target.offset - state.layoutInfo.viewportStartOffset).toFloat()
    if (kotlin.math.abs(distance) < 0.5f) return

    progress.snapTo(0f)
    var applied = 0f
    state.scroll {
    coroutineScope {
        val animation = launch {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = motionTween(
                    durationMillis = MotionTokens.Emphasized,
                    easing = MotionTokens.DecelerateEasing,
                ),
            )
        }
        while (animation.isActive) {
            withFrameNanos { }
            val requested = distance * progress.value
            scrollBy(requested - applied)
            applied = requested
        }
        animation.join()
    }
    scrollBy(distance - applied)
    }
}

@Composable
private fun SmoothAppear(
    appearanceKey: Any?,
    elastic: Boolean = false,
    content: @Composable () -> Unit,
) {
    val visibility = remember(appearanceKey) {
        MotionTransitionState(false).apply { targetState = true }
    }
    val density = LocalDensity.current
    val enterOffsetYPx = remember(density, elastic) {
        with(density) { (if (elastic) 24.dp else 28.dp).toPx() }
    }
    val exitOffsetYPx = remember(density) {
        with(density) { (-12).dp.toPx() }
    }
    MotionVisibility(
        visibleState = visibility,
        style = MotionVisibilityStyle(
            enterSpec = if (elastic) {
                motionSpring<Float>()
            } else {
                motionTween(
                    durationMillis = MotionTokens.Emphasized,
                    easing = MotionTokens.EmphasizedEasing,
                )
            },
            exitSpec = motionTween(MotionTokens.Exit),
            enterScale = if (elastic) 0.95f else 0.985f,
            exitScale = if (elastic) 0.99f else 0.996f,
            enterOffsetYPx = enterOffsetYPx,
            exitOffsetYPx = exitOffsetYPx,
        ),
    ) {
        content()
    }
}

@Composable
internal fun ResultSectionHost(
    video: VideoData,
    onDownloadVideo: () -> Unit,
    onDownloadAudio: () -> Unit,
    lastDownloadedFile: com.angel.savedrop.data.DownloadedFile?,
    viewModel: SaveDropViewModel,
) {
    val context = LocalContext.current
    val activeDownloads by viewModel.activeDownloads.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val onCopyLink = remember(context, video.sourceUrl, viewModel) {
        {
            copyToClipboard(context, video.sourceUrl)
            viewModel.showNotice("Enlace original copiado.")
        }
    }
    val onOpenOriginal = remember(context, video.sourceUrl, viewModel) {
        { openUrl(context, video.sourceUrl, viewModel) }
    }
    val onShareFile: (() -> Unit)? = remember(context, lastDownloadedFile, viewModel) {
        lastDownloadedFile?.let { file ->
            { shareDownloadedFile(context, file, viewModel) }
        }
    }

    val videoKey = DownloadWorkContract.downloadKey(video.platform, video.id, MediaType.VIDEO)
    val audioKey = DownloadWorkContract.downloadKey(video.platform, video.id, MediaType.AUDIO)

    ResultSection(
        video = video,
        selectedQualityId = uiState.selectedQualityId,
        onSelectQuality = viewModel::selectQuality,
        videoDownloading = activeDownloads.containsKey(videoKey),
        videoDownloadProgress = activeDownloads[videoKey],
        audioDownloading = activeDownloads.containsKey(audioKey),
        audioDownloadProgress = activeDownloads[audioKey],
        onDownloadVideo = onDownloadVideo,
        onDownloadAudio = onDownloadAudio,
        onCopyLink = onCopyLink,
        onOpenOriginal = onOpenOriginal,
        onShareFile = onShareFile,
    )
}

@Composable
private fun Hero() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Text(
                        text = "TIKTOK + X + YOUTUBE",
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = tr("Guarda videos sin complicarte."),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    text = tr("Comparte el video o pega su enlace. SaveDrop lo prepara y continúa descargando aunque cierres la app."),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f),
                )
            }

            Surface(
                modifier = Modifier.size(62.dp),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shadowElevation = 3.dp,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = null,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchPanel(
    url: String,
    isLoading: Boolean,
    hasError: Boolean,
    onUrlChange: (String) -> Unit,
    onClear: () -> Unit,
    onPaste: () -> Unit,
    onAnalyze: () -> Unit,
) {
    val analyzeInteraction = remember { MutableInteractionSource() }

    ContentSurface {
        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    modifier = Modifier.size(44.dp),
                    shape = RoundedCornerShape(15.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(22.dp))
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(tr("Nuevo enlace"), style = MaterialTheme.typography.titleLarge)
                    Text(
                        tr("Pega un enlace o comparte el video directamente a SaveDrop."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            OutlinedTextField(
                value = url,
                onValueChange = onUrlChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = tr("Enlace de TikTok, X o YouTube") },
                enabled = !isLoading,
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                placeholder = { Text("https://www.tiktok.com/…, x.com/… o youtu.be/…") },
                leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null) },
                trailingIcon = {
                    MotionAnimatedContent(
                        targetState = url.isBlank(),
                        style = MotionContentStyle(spec = motionTween(MotionTokens.Quick)),
                    ) { isBlank ->
                        if (isBlank) {
                            IconButton(onClick = onPaste) {
                                Icon(Icons.Rounded.ContentPaste, contentDescription = tr("Pegar enlace"))
                            }
                        } else {
                            IconButton(onClick = onClear) {
                                Icon(Icons.Rounded.Close, contentDescription = tr("Borrar enlace"))
                            }
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Search,
                ),
                keyboardActions = KeyboardActions(onSearch = { onAnalyze() }),
                isError = hasError,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    disabledBorderColor = MaterialTheme.colorScheme.outlineVariant,
                ),
            )

            Button(
                onClick = onAnalyze,
                enabled = url.isNotBlank() && !isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .motionPress(analyzeInteraction),
                shape = RoundedCornerShape(18.dp),
                contentPadding = PaddingValues(horizontal = 20.dp),
                interactionSource = analyzeInteraction,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    disabledContainerColor = if (isLoading) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    disabledContentColor = if (isLoading) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                ),
            ) {
                Crossfade(
                    targetState = isLoading,
                    animationSpec = motionTween(MotionTokens.Standard),
                    label = "analyzeButtonContent",
                ) { loading ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (loading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.4.dp,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(tr("Analizando…"))
                        } else {
                            Icon(Icons.Rounded.Search, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(tr("Analizar video"), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                InfoCapsule(Icons.Rounded.Share, tr("Compartir directo"), Modifier.weight(1f))
                InfoCapsule(Icons.Rounded.Shield, tr("Segundo plano"), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun FeedbackMessage(error: String, notice: String) {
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
            modifier = Modifier.padding(horizontal = 17.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            Crossfade(
                targetState = isError,
                animationSpec = motionTween(MotionTokens.Quick),
                label = "feedbackIcon",
            ) { errorState ->
                Icon(
                    imageVector = if (errorState) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = if (errorState) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(21.dp),
                )
            }
            Text(
                text = if (isError) error else notice,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = if (isError) {
                    MaterialTheme.colorScheme.onErrorContainer
                } else {
                    MaterialTheme.colorScheme.onPrimaryContainer
                },
            )
        }
    }
}

private const val RESULT_ITEM_BASE_INDEX = 2
