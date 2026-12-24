package com.angel.savedrop.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RectangleShape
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
import androidx.compose.material3.FilledTonalIconButton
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
import com.angel.savedrop.data.RecentVideo
import com.angel.savedrop.data.ThemeMode
import com.angel.savedrop.data.VideoData
import com.angel.savedrop.ui.components.ContentSurface
import com.angel.savedrop.ui.components.FrostedBackdrop
import com.angel.savedrop.ui.components.GlassSurface
import com.angel.savedrop.ui.components.Footer
import com.angel.savedrop.ui.components.InfoCapsule
import com.angel.savedrop.ui.components.PrivacyNote
import com.angel.savedrop.ui.components.RecentSection
import com.angel.savedrop.ui.components.ResultSection
import com.angel.savedrop.ui.theme.CanvasDark
import com.angel.savedrop.ui.theme.CanvasLight
import com.angel.savedrop.ui.theme.MotionFast
import com.angel.savedrop.ui.theme.MotionMedium
import com.angel.savedrop.ui.theme.MotionSlow
import com.angel.savedrop.ui.theme.MotionEasingEmphasized
import com.angel.savedrop.ui.theme.MotionEasingStandard
import com.angel.savedrop.ui.theme.isSaveDropDarkTheme
import com.angel.savedrop.ui.theme.smoothPress
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaveDropApp(
    state: AppUiState,
    viewModel: SaveDropViewModel,
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val isDark = isSaveDropDarkTheme(state.themeMode)
    val themeTransitionScope = rememberCoroutineScope()
    val themeOverlayAlpha = remember { Animatable(0f) }
    val themeContentScale = remember { Animatable(1f) }
    var themeOverlayColor by remember { mutableStateOf(if (isDark) CanvasDark else CanvasLight) }
    var isThemeTransitionRunning by remember { mutableStateOf(false) }

    val themeIconRotation by animateFloatAsState(
        targetValue = if (isDark) 180f else 0f,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = 420f,
        ),
        label = "themeIconRotation",
    )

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
    val onSelectRecent = remember(viewModel) { { item: RecentVideo -> viewModel.selectRecent(item) } }
    val onClearHistory = remember(viewModel) { { viewModel.clearHistory() } }
    val onToggleTheme = remember(viewModel, isDark, themeTransitionScope) {
        {
            if (!isThemeTransitionRunning) {
                val targetMode = if (isDark) ThemeMode.LIGHT else ThemeMode.DARK
                themeOverlayColor = if (targetMode == ThemeMode.DARK) CanvasDark else CanvasLight

                themeTransitionScope.launch {
                    isThemeTransitionRunning = true

                    // A single full-window wash covers the complete old interface. It is rendered
                    // as one GPU layer, so cards, text, buttons and the player never animate at
                    // different speeds.
                    coroutineScope {
                        launch {
                            themeOverlayAlpha.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(
                                    durationMillis = THEME_COVER_MS,
                                    easing = MotionEasingStandard,
                                ),
                            )
                        }
                        launch {
                            themeContentScale.animateTo(
                                targetValue = THEME_HIDDEN_SCALE,
                                animationSpec = tween(
                                    durationMillis = THEME_COVER_MS,
                                    easing = MotionEasingStandard,
                                ),
                            )
                        }
                    }

                    // The palette swaps only while the wash is fully opaque. After Compose commits
                    // that frame, the new interface is revealed as one synchronized surface.
                    viewModel.setThemeMode(targetMode)
                    withFrameNanos { }

                    coroutineScope {
                        launch {
                            themeOverlayAlpha.animateTo(
                                targetValue = 0f,
                                animationSpec = tween(
                                    durationMillis = THEME_REVEAL_MS,
                                    easing = MotionEasingEmphasized,
                                ),
                            )
                        }
                        launch {
                            themeContentScale.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(
                                    dampingRatio = 0.9f,
                                    stiffness = 460f,
                                ),
                            )
                        }
                    }

                    isThemeTransitionRunning = false
                }
            }
        }
    }
    val onShareApp = remember(context) {
        {
            shareText(
                context = context,
                subject = "SaveDrop",
                text = "SaveDrop — guarda videos de TikTok y X directamente en tu teléfono.",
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
    LaunchedEffect(state.video?.id) {
        if (state.video != null) {
            delay(110L)
            val resultIndex = RESULT_ITEM_BASE_INDEX + if (hasFeedback) 1 else 0
            listState.animateScrollToItem(resultIndex)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        FrostedBackdrop(modifier = Modifier.fillMaxSize())

        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = themeContentScale.value
                    scaleY = themeContentScale.value
                },
            containerColor = Color.Transparent,
            topBar = {
                GlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RectangleShape,
                    contentPadding = PaddingValues(0.dp),
                    emphasized = true,
                    elevation = 3.dp,
                ) {
                    TopAppBar(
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
                                        text = "Descargas simples",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        },
                        actions = {
                            FilledTonalIconButton(
                                onClick = onToggleTheme,
                                enabled = !isThemeTransitionRunning,
                            ) {
                                Box(
                                    modifier = Modifier.graphicsLayer {
                                        rotationZ = themeIconRotation
                                    },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    AnimatedContent(
                                        targetState = isDark,
                                        transitionSpec = {
                                            (fadeIn(tween(MotionMedium, easing = MotionEasingStandard)) +
                                                scaleIn(
                                                    initialScale = 0.72f,
                                                    animationSpec = spring(
                                                        dampingRatio = 0.72f,
                                                        stiffness = 460f,
                                                    ),
                                                )) togetherWith
                                                (fadeOut(tween(MotionFast, easing = MotionEasingStandard)) +
                                                    scaleOut(
                                                        targetScale = 0.72f,
                                                        animationSpec = tween(
                                                            MotionFast,
                                                            easing = MotionEasingStandard,
                                                        ),
                                                    ))
                                        },
                                        label = "themeIcon",
                                    ) { dark ->
                                        Icon(
                                            imageVector = if (dark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                            contentDescription = if (dark) "Usar tema claro" else "Usar tema oscuro",
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.width(4.dp))
                            FilledTonalIconButton(onClick = onShareApp) {
                                Icon(Icons.Rounded.Share, contentDescription = "Compartir SaveDrop")
                            }
                            Spacer(Modifier.width(8.dp))
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = Color.Transparent,
                            titleContentColor = MaterialTheme.colorScheme.onSurface,
                            actionIconContentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    )
                }
            },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 24.dp,
                    bottom = 36.dp,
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
                            FeedbackMessage(error = state.error, notice = state.notice)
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

                if (state.history.isNotEmpty()) {
                    item(key = "history", contentType = "history") {
                        SmoothAppear(appearanceKey = "history") {
                            RecentSection(
                                history = state.history,
                                onSelect = onSelectRecent,
                                onClear = onClearHistory,
                            )
                        }
                    }
                }

                item(key = "privacy", contentType = "static") { PrivacyNote() }
                item(key = "footer", contentType = "static") { Footer() }
            }
        }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = themeOverlayAlpha.value }
                .background(themeOverlayColor),
        )
    }
}

@Composable
private fun SmoothAppear(
    appearanceKey: Any?,
    elastic: Boolean = false,
    content: @Composable () -> Unit,
) {
    var visible by remember(appearanceKey) { mutableStateOf(false) }
    LaunchedEffect(appearanceKey) { visible = true }

    val enterTransition = if (elastic) {
        expandVertically(
            expandFrom = Alignment.Top,
            animationSpec = spring(
                dampingRatio = 0.74f,
                stiffness = 330f,
            ),
        ) + fadeIn(
            animationSpec = tween(
                durationMillis = MotionMedium,
                delayMillis = 45,
                easing = MotionEasingStandard,
            ),
        ) + scaleIn(
            initialScale = 0.93f,
            transformOrigin = TransformOrigin(0.5f, 0f),
            animationSpec = spring(
                dampingRatio = 0.68f,
                stiffness = 390f,
            ),
        )
    } else {
        fadeIn(tween(MotionMedium, easing = MotionEasingStandard)) +
            slideInVertically(
                initialOffsetY = { height -> (height / 12).coerceAtMost(30) },
                animationSpec = tween(MotionSlow, easing = MotionEasingEmphasized),
            ) +
            scaleIn(
                initialScale = 0.985f,
                animationSpec = tween(MotionMedium, easing = MotionEasingEmphasized),
            )
    }

    val exitTransition = if (elastic) {
        shrinkVertically(
            shrinkTowards = Alignment.Top,
            animationSpec = tween(MotionMedium, easing = MotionEasingStandard),
        ) + fadeOut(tween(MotionFast, easing = MotionEasingStandard)) +
            scaleOut(
                targetScale = 0.97f,
                transformOrigin = TransformOrigin(0.5f, 0f),
                animationSpec = tween(MotionFast, easing = MotionEasingStandard),
            )
    } else {
        fadeOut(tween(MotionFast, easing = MotionEasingStandard)) +
            slideOutVertically(
                targetOffsetY = { height -> -(height / 24).coerceAtMost(16) },
                animationSpec = tween(MotionFast, easing = MotionEasingStandard),
            ) +
            scaleOut(
                targetScale = 0.996f,
                animationSpec = tween(MotionFast, easing = MotionEasingStandard),
            )
    }

    AnimatedVisibility(
        visible = visible,
        enter = enterTransition,
        exit = exitTransition,
    ) {
        content()
    }
}

@Composable
private fun ResultSectionHost(
    video: VideoData,
    onDownloadVideo: () -> Unit,
    onDownloadAudio: () -> Unit,
    lastDownloadedFile: com.angel.savedrop.data.DownloadedFile?,
    viewModel: SaveDropViewModel,
) {
    val context = LocalContext.current
    val activeDownloads by viewModel.activeDownloads.collectAsStateWithLifecycle()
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
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "Guarda videos sin complicarte.",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = "Compártelo desde TikTok o X, o pega el enlace. SaveDrop lo analiza y lo guarda incluso si cierras la app.",
            modifier = Modifier.widthIn(max = 620.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Nuevo enlace", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Comparte el video directamente a SaveDrop o pega un enlace de TikTok, X/Twitter o t.co.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            OutlinedTextField(
                value = url,
                onValueChange = onUrlChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "Enlace de TikTok o X/Twitter" },
                enabled = !isLoading,
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                placeholder = { Text("https://www.tiktok.com/… o https://x.com/…") },
                leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null) },
                trailingIcon = {
                    AnimatedContent(
                        targetState = url.isBlank(),
                        transitionSpec = { fadeIn(tween(MotionFast, easing = MotionEasingStandard)) togetherWith fadeOut(tween(MotionFast, easing = MotionEasingStandard)) },
                        label = "urlAction",
                    ) { isBlank ->
                        if (isBlank) {
                            IconButton(onClick = onPaste) {
                                Icon(Icons.Rounded.ContentPaste, contentDescription = "Pegar enlace")
                            }
                        } else {
                            IconButton(onClick = onClear) {
                                Icon(Icons.Rounded.Close, contentDescription = "Borrar enlace")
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
                    focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.66f),
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.54f),
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.54f),
                    focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.82f),
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.56f),
                ),
            )

            Button(
                onClick = onAnalyze,
                enabled = url.isNotBlank() && !isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .smoothPress(analyzeInteraction),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 18.dp),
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
                AnimatedContent(
                    targetState = isLoading,
                    transitionSpec = {
                        (fadeIn(tween(MotionFast, easing = MotionEasingStandard)) + scaleIn(initialScale = 0.97f, animationSpec = tween(MotionFast, easing = MotionEasingEmphasized))) togetherWith
                            (fadeOut(tween(MotionFast, easing = MotionEasingStandard)) + scaleOut(targetScale = 0.97f, animationSpec = tween(MotionFast, easing = MotionEasingStandard)))
                    },
                    label = "analyzeButton",
                ) { loading ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (loading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.4.dp,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("Analizando…")
                        } else {
                            Icon(Icons.Rounded.Search, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Analizar video")
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                InfoCapsule(Icons.Rounded.Share, "Compartir directo", Modifier.weight(1f))
                InfoCapsule(Icons.Rounded.Shield, "Segundo plano", Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun FeedbackMessage(error: String, notice: String) {
    val isError = error.isNotBlank()
    GlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
            .semantics { liveRegion = LiveRegionMode.Polite },
        shape = RoundedCornerShape(16.dp),
        contentPadding = PaddingValues(0.dp),
        tint = if (isError) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.colorScheme.primaryContainer
        },
        elevation = 4.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            AnimatedContent(
                targetState = isError,
                transitionSpec = { fadeIn(tween(MotionFast, easing = MotionEasingStandard)) togetherWith fadeOut(tween(MotionFast, easing = MotionEasingStandard)) },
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
private const val THEME_COVER_MS = 175
private const val THEME_REVEAL_MS = 310
private const val THEME_HIDDEN_SCALE = 0.996f
