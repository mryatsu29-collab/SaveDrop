@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.angel.savedrop.ui.components

import com.angel.savedrop.i18n.displayTitle
import com.angel.savedrop.i18n.displayName
import com.angel.savedrop.i18n.tr

import android.graphics.Color as AndroidColor
import android.view.InputDevice
import android.view.LayoutInflater
import android.view.MotionEvent
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.angel.savedrop.ui.convx.backdrop.catalog.components.LiquidSlider as Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.angel.savedrop.R
import com.angel.savedrop.data.NetworkDefaults
import com.angel.savedrop.data.SourcePlatform
import com.angel.savedrop.data.VideoData
import com.angel.savedrop.performance.DevicePerformance
import com.angel.savedrop.ui.motion.MotionPreference
import com.angel.savedrop.ui.motion.MotionRuntime
import com.angel.savedrop.ui.motion.MotionTokens
import com.angel.savedrop.ui.motion.motionSpring
import com.angel.savedrop.ui.motion.motionTween
import ui.feice.mochi.anim.mochiReduceMotion
import com.angel.savedrop.ui.theme.BackdropBlurDefaults
import com.angel.savedrop.ui.theme.LocalBackdropBlurState
import com.angel.savedrop.ui.theme.backdropBlur
import com.angel.savedrop.ui.theme.backdropBlurSource
import com.angel.savedrop.ui.theme.rememberAppBackdropBlurState
import kotlinx.coroutines.delay
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private val PlayerStage = Color(0xFF0A0F18)
private val PlayerMutedText = Color(0xFFC7D0DE)

private enum class PlayerTransportState {
    LOADING,
    PLAYING,
    PAUSED,
    ENDED,
    ERROR,
    DISABLED,
}

private class PlayerSurfaceBinding(
    var attachedView: PlayerView? = null,
    var lastMouseSignalMs: Long = 0L,
    var controlsVisibleAtTouchStart: Boolean = true,
    var seekingFromSurface: Boolean = false,
)

@Composable
internal fun IntegratedVideoPlayer(
    video: VideoData,
    modifier: Modifier = Modifier,
    initialPositionMs: Long = 0L,
    onPositionChanged: (Long) -> Unit = {},
    onDismiss: (() -> Unit)? = null,
    autoPlay: Boolean = false,
    audioOnly: Boolean = false,
    allowFullscreen: Boolean = true,
) {
    var activated by rememberSaveable(video.id) {
        mutableStateOf(autoPlay && video.videoUrl.isNotBlank())
    }

    Box(modifier = modifier.background(PlayerStage)) {
        if (activated && video.videoUrl.isNotBlank()) {
            ActiveVideoPlayer(
                video = video,
                modifier = Modifier.fillMaxSize(),
                initialPositionMs = initialPositionMs,
                onPositionChanged = onPositionChanged,
                onDismiss = onDismiss,
                audioOnly = audioOnly,
                allowFullscreen = allowFullscreen,
            )
        } else {
            VideoPoster(
                video = video,
                enabled = video.videoUrl.isNotBlank(),
                onPlay = { activated = true },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun VideoPoster(
    video: VideoData,
    enabled: Boolean,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val backdropBlurState = rememberAppBackdropBlurState()
    val posterInteraction = remember { MutableInteractionSource() }

    CompositionLocalProvider(LocalBackdropBlurState provides backdropBlurState) {
        Box(
            modifier = modifier
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .semantics { role = Role.Button }
                .clickable(
                    interactionSource = posterInteraction,
                    indication = null,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onPlay,
                ),
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .backdropBlurSource(backdropBlurState, key = "video-poster", enabled = true),
            ) {
                if (video.coverUrl.isNotBlank()) {
                    RemoteImage(
                        url = video.coverUrl,
                        contentDescription = tr("Portada del video de %1\$s", video.author.displayName),
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(R.drawable.logo_mark),
                            contentDescription = null,
                            modifier = Modifier.size(112.dp),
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
                        tr("Vista previa integrada"),
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }

            PlayerTransportButton(
                state = if (enabled) PlayerTransportState.PAUSED else PlayerTransportState.DISABLED,
                onClick = onPlay,
                modifier = Modifier.align(Alignment.Center),
                size = 68.dp,
                iconSize = 40.dp,
            )

            val promptShape = RoundedCornerShape(12.dp)
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(14.dp)
                    .backdropBlur(
                        shape = promptShape,
                        style = BackdropBlurDefaults.media(tintAlpha = 0.30f),
                        blurRadius = 12.dp,
                    ),
                shape = promptShape,
                color = Color.Transparent,
            ) {
                Text(
                    text = if (enabled) {
                        tr("Toca para reproducir sin salir de la app")
                    } else {
                        tr("Este video no incluye una URL reproducible")
                    },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

@Composable
private fun ActiveVideoPlayer(
    video: VideoData,
    modifier: Modifier = Modifier,
    initialPositionMs: Long,
    onPositionChanged: (Long) -> Unit,
    onDismiss: (() -> Unit)?,
    audioOnly: Boolean,
    allowFullscreen: Boolean,
) {
    val context = LocalContext.current.applicationContext
    val lifecycleOwner = LocalLifecycleOwner.current
    val hostView = LocalView.current
    val fallbackDurationMs = video.durationSeconds.coerceAtLeast(0) * 1_000L
    val performance = remember(context) { DevicePerformance.current(context) }
    var savedPositionMs by rememberSaveable(video.id) {
        mutableLongStateOf(initialPositionMs.coerceAtLeast(0L))
    }

    val player = remember(video.id, video.videoUrl, performance) {
        val httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(NetworkDefaults.USER_AGENT)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(45_000)
            .setAllowCrossProtocolRedirects(false)

        if (video.platform == SourcePlatform.X) {
            httpDataSourceFactory.setDefaultRequestProperties(
                mapOf(
                    "Referer" to "https://x.com/",
                    "Origin" to "https://x.com",
                ),
            )
        }

        val mediaSourceFactory = DefaultMediaSourceFactory(context)
            .setDataSourceFactory(DefaultDataSource.Factory(context, httpDataSourceFactory))
        val renderersFactory = DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                performance.playerMinBufferMs,
                performance.playerMaxBufferMs,
                performance.playerStartBufferMs,
                performance.playerRebufferMs,
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        ExoPlayer.Builder(context)
            .setRenderersFactory(renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .build()
            .apply {
                setMediaItem(MediaItem.fromUri(video.videoUrl))
                setHandleAudioBecomingNoisy(true)
                setAudioAttributes(androidx.media3.common.AudioAttributes.DEFAULT, true)
                if (savedPositionMs > 0L) seekTo(savedPositionMs)
                playWhenReady = true
                prepare()
            }
    }

    var playbackState by remember(player) { mutableIntStateOf(player.playbackState) }
    var isPlaying by remember(player) { mutableStateOf(player.isPlaying) }
    var isMuted by remember(player) { mutableStateOf(player.volume <= 0f) }
    var error by remember(player) { mutableStateOf<PlaybackException?>(null) }
    var controlsVisible by remember(player) { mutableStateOf(true) }
    var controlsLocked by remember(player) { mutableStateOf(false) }
    var interactionToken by remember(player) { mutableIntStateOf(0) }
    var hasRenderedFirstFrame by remember(player) { mutableStateOf(audioOnly) }
    var fullscreen by rememberSaveable(video.id) { mutableStateOf(false) }
    val surfaceBinding = remember(player) { PlayerSurfaceBinding() }
    val latestPositionCallback by rememberUpdatedState(onPositionChanged)

    val showControls: () -> Unit = {
        controlsVisible = true
        interactionToken++
    }
    val toggleControls: () -> Unit = {
        controlsVisible = !controlsVisible
        interactionToken++
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                playbackState = state
                if (state == Player.STATE_IDLE) hasRenderedFirstFrame = audioOnly
            }

            override fun onIsPlayingChanged(value: Boolean) {
                isPlaying = value
            }

            override fun onVolumeChanged(volume: Float) {
                isMuted = volume <= 0f
            }

            override fun onPlayerError(playerError: PlaybackException) {
                error = playerError
                hasRenderedFirstFrame = false
                showControls()
            }

            override fun onRenderedFirstFrame() {
                hasRenderedFirstFrame = true
            }
        }
        player.addListener(listener)

        onDispose {
            val finalPosition = player.currentPosition.coerceAtLeast(0L)
            savedPositionMs = finalPosition
            latestPositionCallback(finalPosition)
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(player, isPlaying) {
        if (!isPlaying) {
            val currentPosition = player.currentPosition.coerceAtLeast(0L)
            savedPositionMs = currentPosition
            latestPositionCallback(currentPosition)
            return@LaunchedEffect
        }
        while (isActive) {
            savedPositionMs = player.currentPosition.coerceAtLeast(0L)
            delay(1_000L)
        }
    }

    DisposableEffect(lifecycleOwner, player) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                player.pause()
                val stopPosition = player.currentPosition.coerceAtLeast(0L)
                savedPositionMs = stopPosition
                latestPositionCallback(stopPosition)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(isPlaying, fullscreen, hostView) {
        hostView.keepScreenOn = isPlaying && !fullscreen
        onDispose { hostView.keepScreenOn = false }
    }

    LaunchedEffect(isPlaying, controlsVisible, controlsLocked, interactionToken) {
        if (isPlaying && controlsVisible && !controlsLocked) {
            delay(CONTROLS_HIDE_DELAY_MS)
            controlsVisible = false
        }
    }

    val togglePlayback: () -> Unit = {
        error = null
        showControls()
        when {
            playbackState == Player.STATE_ENDED -> {
                player.seekTo(0L)
                player.play()
            }
            player.isPlaying -> player.pause()
            else -> player.play()
        }
    }

    val retry: () -> Unit = {
        error = null
        hasRenderedFirstFrame = audioOnly
        player.seekTo(0L)
        player.prepare()
        player.playWhenReady = true
        showControls()
    }

    val toggleMuted: () -> Unit = {
        player.volume = if (isMuted) 1f else 0f
        showControls()
    }

    val playerContent: @Composable (Modifier, Boolean) -> Unit = { contentModifier, inFullscreen ->
        PlayerCanvas(
            player = player,
            title = video.displayTitle,
            fallbackDurationMs = fallbackDurationMs,
            playbackState = playbackState,
            isPlaying = isPlaying,
            isMuted = isMuted,
            error = error,
            controlsVisible = controlsVisible,
            hasRenderedFirstFrame = hasRenderedFirstFrame,
            inFullscreen = inFullscreen,
            surfaceBinding = surfaceBinding,
            onTogglePlayback = togglePlayback,
            onRetry = retry,
            onToggleMute = toggleMuted,
            onToggleFullscreen = if (allowFullscreen) ({
                fullscreen = !fullscreen
                showControls()
            }) else null,
            onToggleControls = toggleControls,
            onInteraction = showControls,
            onSeekingChanged = { controlsLocked = it },
            onDismiss = if (inFullscreen) {
                {
                    fullscreen = false
                    showControls()
                }
            } else {
                onDismiss
            },
            modifier = contentModifier,
        )
    }

    Box(modifier = modifier.background(PlayerStage)) {
        if (!fullscreen) {
            playerContent(Modifier.fillMaxSize(), false)
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.logo_mark),
                    contentDescription = null,
                    modifier = Modifier.size(72.dp),
                )
            }
        }
    }

    if (fullscreen) {
        BackHandler { fullscreen = false }
        Dialog(
            onDismissRequest = { fullscreen = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            val dialogView = LocalView.current
            DisposableEffect(isPlaying, dialogView) {
                dialogView.keepScreenOn = isPlaying
                onDispose { dialogView.keepScreenOn = false }
            }
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
                color = PlayerStage,
            ) {
                playerContent(Modifier.fillMaxSize(), true)
            }
        }
    }
}

@Composable
private fun PlayerCanvas(
    player: ExoPlayer,
    title: String,
    fallbackDurationMs: Long,
    playbackState: Int,
    isPlaying: Boolean,
    isMuted: Boolean,
    error: PlaybackException?,
    controlsVisible: Boolean,
    hasRenderedFirstFrame: Boolean,
    inFullscreen: Boolean,
    surfaceBinding: PlayerSurfaceBinding,
    onTogglePlayback: () -> Unit,
    onRetry: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleFullscreen: (() -> Unit)?,
    onToggleControls: () -> Unit,
    onInteraction: () -> Unit,
    onSeekingChanged: (Boolean) -> Unit,
    onDismiss: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val controlsAreVisible = shouldDisplayPlayerControls(
        controlsRequested = controlsVisible,
        hasError = error != null,
        isBuffering = playbackState == Player.STATE_BUFFERING,
    )
    val latestInteraction by rememberUpdatedState(onInteraction)
    val backdropBlurState = rememberAppBackdropBlurState()
    val mediaBlurStyle = remember { BackdropBlurDefaults.media(tintAlpha = 0.18f) }
    val contrastScrim = remember {
        Brush.verticalGradient(
            0f to Color.Black.copy(alpha = 0.56f),
            0.24f to Color.Transparent,
            0.68f to Color.Transparent,
            1f to Color.Black.copy(alpha = 0.64f),
        )
    }
    val transportState = when {
        error != null -> PlayerTransportState.ERROR
        playbackState == Player.STATE_BUFFERING || !hasRenderedFirstFrame ->
            PlayerTransportState.LOADING
        playbackState == Player.STATE_ENDED -> PlayerTransportState.ENDED
        isPlaying -> PlayerTransportState.PLAYING
        else -> PlayerTransportState.PAUSED
    }

    CompositionLocalProvider(LocalBackdropBlurState provides backdropBlurState) {
        Box(modifier = modifier.background(PlayerStage).pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    if (event.type == PointerEventType.Move &&
                        event.changes.any { it.type == PointerType.Mouse }
                    ) {
                        val now = event.changes.firstOrNull()?.uptimeMillis ?: 0L
                        if (now - surfaceBinding.lastMouseSignalMs >= MOUSE_WAKE_THROTTLE_MS) {
                            surfaceBinding.lastMouseSignalMs = now
                            latestInteraction()
                        }
                    }
                }
            }
        }) {
            AndroidView(
                factory = { viewContext ->
                    (LayoutInflater.from(viewContext).inflate(
                        R.layout.view_texture_player,
                        FrameLayout(viewContext),
                        false,
                    ) as PlayerView).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShutterBackgroundColor(AndroidColor.BLACK)
                    setKeepContentOnPlayerReset(true)
                    this.player = null
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .backdropBlurSource(backdropBlurState, key = "video-frame", enabled = controlsAreVisible),
            onReset = { view ->
                view.setOnTouchListener(null)
                view.setOnHoverListener(null)
                if (surfaceBinding.attachedView === view) {
                    PlayerView.switchTargetView(player, view, null)
                    surfaceBinding.attachedView = null
                } else {
                    view.player = null
                }
            },
            onRelease = { view ->
                view.setOnTouchListener(null)
                view.setOnHoverListener(null)
                if (surfaceBinding.attachedView === view) {
                    PlayerView.switchTargetView(player, view, null)
                    surfaceBinding.attachedView = null
                } else {
                    view.player = null
                }
            },
            update = { view ->
                if (surfaceBinding.attachedView !== view) {
                    PlayerView.switchTargetView(player, surfaceBinding.attachedView, view)
                    surfaceBinding.attachedView = view
                } else if (view.player !== player) {
                    view.player = player
                }
                view.setOnTouchListener(null)
                view.setOnHoverListener { _, event ->
                    val mouseMove = event.isFromSource(InputDevice.SOURCE_MOUSE) &&
                        (
                            event.actionMasked == MotionEvent.ACTION_HOVER_ENTER ||
                                event.actionMasked == MotionEvent.ACTION_HOVER_MOVE
                            )
                    if (
                        mouseMove &&
                        event.eventTime - surfaceBinding.lastMouseSignalMs >= MOUSE_WAKE_THROTTLE_MS
                    ) {
                        surfaceBinding.lastMouseSignalMs = event.eventTime
                        onInteraction()
                    }
                    false
                }
            },
        )

        // Real Compose hit testing: this tap target is behind all controls, never a parent
        // gesture handler and never a guessed native rectangle.
        Box(
            Modifier.fillMaxSize().clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = if (controlsAreVisible) tr("Ocultar controles") else tr("Mostrar controles"),
                onClick = onToggleControls,
            ),
        )

        PlayerControlsVisibility(
            visible = controlsAreVisible,
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(Modifier.fillMaxSize()) {
                // Contrast protection follows the controls and never alters the video itself.
                // It avoids white-on-white controls on bright frames without adding a light veil
                // over dark frames.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(contrastScrim),
                )

                Surface(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(12.dp)
                        .backdropBlur(
                            shape = RoundedCornerShape(20.dp),
                            blurRadius = 14.dp,
                            style = mediaBlurStyle,
                            liveContent = true,
                        ),
                    shape = RoundedCornerShape(20.dp),
                    color = Color.Transparent,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (onDismiss != null) {
                            IconButton(onClick = onDismiss) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = if (inFullscreen) {
                                        tr("Cerrar pantalla completa")
                                    } else {
                                        tr("Cerrar reproductor")
                                    },
                                    tint = Color.White,
                                )
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = tr("Reproduciendo en SaveDrop"),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = title,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                if (error == null) {
                    PlayerTransportButton(
                        state = transportState,
                        onClick = onTogglePlayback,
                        modifier = Modifier.align(Alignment.Center),
                        size = 66.dp,
                        iconSize = 38.dp,
                        liveContent = true,
                    )
                }

                if (error != null) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp)
                            .backdropBlur(
                                shape = RoundedCornerShape(18.dp),
                                blurRadius = 14.dp,
                                style = mediaBlurStyle,
                                liveContent = true,
                            ),
                        shape = RoundedCornerShape(18.dp),
                        color = Color.Transparent,
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            PlayerTransportButton(
                                state = PlayerTransportState.ERROR,
                                onClick = onRetry,
                                size = 58.dp,
                                iconSize = 30.dp,
                                liveContent = true,
                            )
                            Text(
                                tr("No se pudo cargar la vista previa"),
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                tr("El enlace puede haber vencido o la conexión fue interrumpida."),
                                color = PlayerMutedText,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Button(onClick = onRetry) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null)
                                Spacer(Modifier.width(7.dp))
                                Text(tr("Reintentar"))
                            }
                        }
                    }
                }

                if (error == null) {
                    PlayerControls(
                        player = player,
                        fallbackDurationMs = fallbackDurationMs,
                        isPlaying = isPlaying,
                        playbackState = playbackState,
                        hasRenderedFirstFrame = hasRenderedFirstFrame,
                        isMuted = isMuted,
                        inFullscreen = inFullscreen,
                        onTogglePlayback = onTogglePlayback,
                        onToggleMute = onToggleMute,
                        onToggleFullscreen = onToggleFullscreen,
                        onInteraction = onInteraction,
                        onSeekingChanged = onSeekingChanged,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(12.dp),
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun PlayerControlsVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val reduceMotion = MotionRuntime.preference == MotionPreference.OFF || mochiReduceMotion()
    val progress = remember { Animatable(if (visible) 1f else 0f) }
    val revealSpring = motionSpring<Float>()
    val verticalOffsetPx = with(androidx.compose.ui.platform.LocalDensity.current) { 8.dp.toPx() }
    var composed by remember { mutableStateOf(visible) }

    LaunchedEffect(visible, reduceMotion) {
        if (visible) composed = true
        val target = if (visible) 1f else 0f
        if (reduceMotion) {
            progress.snapTo(target)
        } else {
            progress.animateTo(
                target,
                if (visible) revealSpring else motionTween(MotionTokens.Exit),
            )
        }
        if (!visible) composed = false
    }

    if (composed) {
        Box(
            modifier = modifier.graphicsLayer {
                val resolvedProgress = progress.value.coerceIn(0f, 1f)
                alpha = resolvedProgress
                val scale = 0.96f + resolvedProgress * 0.04f
                scaleX = scale
                scaleY = scale
                translationY = (1f - resolvedProgress) * verticalOffsetPx
            },
        ) {
            content()
        }
    }
}

@Composable
private fun PlayerTransportButton(
    state: PlayerTransportState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 66.dp,
    iconSize: androidx.compose.ui.unit.Dp = 36.dp,
    liveContent: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val enabled = state != PlayerTransportState.LOADING &&
        state != PlayerTransportState.DISABLED
    val stateLabel = when (state) {
        PlayerTransportState.LOADING -> tr("Cargando video")
        PlayerTransportState.PLAYING -> tr("Pausar")
        PlayerTransportState.PAUSED -> tr("Reproducir")
        PlayerTransportState.ENDED -> tr("Reproducir de nuevo")
        PlayerTransportState.ERROR -> tr("Reintentar reproducción")
        PlayerTransportState.DISABLED -> tr("Reproducción no disponible")
    }
    val blurStyle = remember(state) {
        BackdropBlurDefaults.media(
            tintAlpha = if (state == PlayerTransportState.DISABLED) 0.68f else 0.54f,
        )
    }

    Box(
        modifier = modifier
            .size(size)
            .backdropBlur(
                shape = CircleShape,
                interactionSource = interactionSource,
                blurRadius = 14.dp,
                style = blurStyle,
                liveContent = liveContent,
            )
            .semantics {
                role = Role.Button
                stateDescription = stateLabel
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        when (state) {
            PlayerTransportState.LOADING -> CircularProgressIndicator(
                modifier = Modifier.size(iconSize * 0.72f),
                color = Color.White,
                strokeWidth = 3.dp,
            )
            PlayerTransportState.PLAYING -> Icon(
                Icons.Rounded.Pause,
                contentDescription = stateLabel,
                modifier = Modifier.size(iconSize),
                tint = Color.White,
            )
            PlayerTransportState.PAUSED -> Icon(
                Icons.Rounded.PlayArrow,
                contentDescription = stateLabel,
                modifier = Modifier.size(iconSize),
                tint = Color.White,
            )
            PlayerTransportState.ENDED,
            PlayerTransportState.ERROR -> Icon(
                Icons.Rounded.Refresh,
                contentDescription = stateLabel,
                modifier = Modifier.size(iconSize),
                tint = Color.White,
            )
            PlayerTransportState.DISABLED -> Icon(
                Icons.Rounded.PlayArrow,
                contentDescription = stateLabel,
                modifier = Modifier.size(iconSize),
                tint = Color.White.copy(alpha = 0.56f),
            )
        }
    }
}

@Composable
private fun PlayerControls(
    player: ExoPlayer,
    fallbackDurationMs: Long,
    isPlaying: Boolean,
    playbackState: Int,
    hasRenderedFirstFrame: Boolean,
    isMuted: Boolean,
    inFullscreen: Boolean,
    onTogglePlayback: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleFullscreen: (() -> Unit)?,
    onInteraction: () -> Unit,
    onSeekingChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val controlShape = RoundedCornerShape(20.dp)
    Surface(
        modifier = modifier.backdropBlur(
            shape = controlShape,
            blurRadius = 14.dp,
            style = BackdropBlurDefaults.media(),
            liveContent = true,
        ),
        shape = controlShape,
        color = Color.Transparent,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // The high-frequency timeline is isolated from the static buttons so MediaTek/Mali
            // devices do not recompose the whole controller while the thumb is moving.
            PlayerTimeline(
                player = player,
                fallbackDurationMs = fallbackDurationMs,
                isPlaying = isPlaying,
                onInteraction = onInteraction,
                onSeekingChanged = onSeekingChanged,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                IconButton(
                    onClick = {
                        player.seekTo((player.currentPosition - SEEK_INCREMENT_MS).coerceAtLeast(0L))
                        onInteraction()
                    },
                ) {
                    Icon(
                        Icons.Rounded.Replay10,
                        contentDescription = tr("Retroceder 10 segundos"),
                        tint = Color.White,
                    )
                }
                PlayerTransportButton(
                    state = when {
                        playbackState == Player.STATE_BUFFERING || !hasRenderedFirstFrame ->
                            PlayerTransportState.LOADING
                        playbackState == Player.STATE_ENDED -> PlayerTransportState.ENDED
                        isPlaying -> PlayerTransportState.PLAYING
                        else -> PlayerTransportState.PAUSED
                    },
                    onClick = onTogglePlayback,
                    size = 48.dp,
                    iconSize = 26.dp,
                    liveContent = true,
                )
                IconButton(
                    onClick = {
                        val knownDuration = player.duration.takeIf { it != C.TIME_UNSET && it > 0L }
                            ?: fallbackDurationMs.takeIf { it > 0L }
                            ?: Long.MAX_VALUE
                        player.seekTo((player.currentPosition + SEEK_INCREMENT_MS).coerceAtMost(knownDuration))
                        onInteraction()
                    },
                ) {
                    Icon(
                        Icons.Rounded.Forward10,
                        contentDescription = tr("Avanzar 10 segundos"),
                        tint = Color.White,
                    )
                }
                IconButton(onClick = onToggleMute) {
                    Icon(
                        if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = if (isMuted) tr("Activar sonido") else tr("Silenciar"),
                        tint = Color.White,
                    )
                }
                if (onToggleFullscreen != null) IconButton(onClick = onToggleFullscreen) {
                    Icon(
                        if (inFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                        contentDescription = if (inFullscreen) tr("Salir de pantalla completa") else tr("Pantalla completa"),
                        tint = Color.White,
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerTimeline(
    player: ExoPlayer,
    fallbackDurationMs: Long,
    isPlaying: Boolean,
    onInteraction: () -> Unit,
    onSeekingChanged: (Boolean) -> Unit,
) {
    var durationMs by remember(player, fallbackDurationMs) { mutableLongStateOf(fallbackDurationMs) }
    var sliderPositionMs by remember(player) {
        mutableFloatStateOf(player.currentPosition.coerceAtLeast(0L).toFloat())
    }
    var displayedSecond by remember(player) {
        mutableLongStateOf((sliderPositionMs / 1_000f).toLong().coerceAtLeast(0L))
    }
    var seeking by remember(player) { mutableStateOf(false) }
    val sliderInteraction = remember { MutableInteractionSource() }
    val latestSeekingCallback by rememberUpdatedState(onSeekingChanged)
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                if (!seeking) {
                    val current = player.currentPosition.coerceAtLeast(0L)
                    sliderPositionMs = current.toFloat()
                    val sec = current / 1_000L
                    if (sec != displayedSecond) displayedSecond = sec
                }
                val duration = player.duration
                if (duration > 0 && duration != C.TIME_UNSET) durationMs = duration
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            latestSeekingCallback(false)
        }
    }
    LaunchedEffect(sliderInteraction) {
        sliderInteraction.interactions.collect { interaction ->
            if (interaction is DragInteraction.Cancel) {
                seeking = false
                latestSeekingCallback(false)
                val current = player.currentPosition.coerceAtLeast(0L)
                sliderPositionMs = current.toFloat()
                val sec = current / 1_000L
                if (sec != displayedSecond) displayedSecond = sec
            }
        }
    }

    LaunchedEffect(player, isPlaying, seeking) {
        if (!isPlaying || seeking) {
            if (!seeking) {
                val current = player.currentPosition.coerceAtLeast(0L)
                sliderPositionMs = current.toFloat()
                val sec = current / 1_000L
                if (sec != displayedSecond) displayedSecond = sec
            }
            val knownDuration = player.duration
            if (knownDuration != C.TIME_UNSET && knownDuration > 0L) durationMs = knownDuration
            return@LaunchedEffect
        }
        while (isActive) {
            withFrameNanos {
                val current = player.currentPosition.coerceAtLeast(0L)
                sliderPositionMs = current.toFloat()
                val sec = current / 1_000L
                if (sec != displayedSecond) displayedSecond = sec
                val knownDuration = player.duration
                if (knownDuration != C.TIME_UNSET && knownDuration > 0L) durationMs = knownDuration
            }
        }
    }

    val safeDuration = durationMs.coerceAtLeast(1L)
    val durationSecond = durationMs.coerceAtLeast(0L) / 1_000L
    val positionLabel = remember(displayedSecond) { formatPlayerSeconds(displayedSecond) }
    val durationLabel = remember(durationSecond) { formatPlayerSeconds(durationSecond) }

    Slider(
        valueProvider = { sliderPositionMs.coerceIn(0f, safeDuration.toFloat()) },
        onValueChange = { nextPos ->
            if (!seeking) {
                seeking = true
                onSeekingChanged(true)
                onInteraction()
            }
            sliderPositionMs = nextPos
            val sec = (nextPos / 1_000f).toLong().coerceAtLeast(0L)
            if (sec != displayedSecond) displayedSecond = sec
        },
        enabled = durationMs > 0L,
        onValueChangeFinished = {
            player.seekTo(sliderPositionMs.toLong().coerceIn(0L, safeDuration))
            seeking = false
            onSeekingChanged(false)
            onInteraction()
        },
        valueRange = 0f..safeDuration.toFloat(),
        interactionSource = sliderInteraction,
        colors = SliderDefaults.colors(
            thumbColor = MaterialTheme.colorScheme.primary,
            activeTrackColor = MaterialTheme.colorScheme.primary,
            inactiveTrackColor = Color.White.copy(alpha = 0.28f),
        ),
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(positionLabel, color = Color.White, style = MaterialTheme.typography.labelSmall)
        Spacer(Modifier.weight(1f))
        Text(durationLabel, color = PlayerMutedText, style = MaterialTheme.typography.labelSmall)
    }
}

private const val CONTROLS_HIDE_DELAY_MS = 2_800L
private const val MOUSE_WAKE_THROTTLE_MS = 180L
private const val SEEK_INCREMENT_MS = 10_000L

internal fun shouldDisplayPlayerControls(
    controlsRequested: Boolean,
    hasError: Boolean,
    isBuffering: Boolean,
): Boolean = controlsRequested || hasError || isBuffering

private fun formatPlayerSeconds(totalSeconds: Long): String {
    if (totalSeconds <= 0L) return "0:00"
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    val paddedSeconds = seconds.toString().padStart(2, '0')
    return if (hours > 0L) {
        "$hours:${minutes.toString().padStart(2, '0')}:$paddedSeconds"
    } else {
        "$minutes:$paddedSeconds"
    }
}
