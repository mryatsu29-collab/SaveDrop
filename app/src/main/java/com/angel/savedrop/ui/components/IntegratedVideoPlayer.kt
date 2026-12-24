@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.angel.savedrop.ui.components

import android.graphics.Color as AndroidColor
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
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
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.angel.savedrop.R
import com.angel.savedrop.data.SourcePlatform
import com.angel.savedrop.data.VideoData
import com.angel.savedrop.ui.compactNumber
import com.angel.savedrop.ui.theme.MotionFast
import com.angel.savedrop.ui.theme.MotionMedium
import com.angel.savedrop.ui.theme.MotionEasingStandard
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private val PlayerChrome = Color(0xE8172033)
private val PlayerStage = Color(0xFF0B0F16)
private val PlayerMutedText = Color(0xFFCAD3E0)

@Composable
internal fun IntegratedVideoPlayer(
    video: VideoData,
    modifier: Modifier = Modifier,
) {
    var activated by rememberSaveable(video.id) { mutableStateOf(false) }

    Column(modifier = modifier.background(PlayerStage)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            if (activated && video.videoUrl.isNotBlank()) {
                ActiveVideoPlayer(
                    video = video,
                    modifier = Modifier.fillMaxSize(),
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

        PlayerStats(video)
    }
}

@Composable
private fun VideoPoster(
    video: VideoData,
    enabled: Boolean,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .semantics { role = Role.Button }
            .clickable(enabled = enabled, onClick = onPlay),
    ) {
        if (video.coverUrl.isNotBlank()) {
            RemoteImage(
                url = video.coverUrl,
                contentDescription = "Portada del video de ${video.author.nickname}",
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

        GlassSurface(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(14.dp),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(0.dp),
            tint = MaterialTheme.colorScheme.secondaryContainer,
            elevation = 4.dp,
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
                    "Vista previa integrada",
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }

        Surface(
            modifier = Modifier
                .align(Alignment.Center)
                .size(68.dp),
            shape = CircleShape,
            color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
            shadowElevation = 8.dp,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Rounded.PlayArrow,
                    contentDescription = if (enabled) "Reproducir dentro de SaveDrop" else "Vista previa no disponible",
                    tint = Color.White,
                    modifier = Modifier.size(40.dp),
                )
            }
        }

        GlassSurface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(14.dp),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(0.dp),
            tint = PlayerChrome,
            elevation = 4.dp,
        ) {
            Text(
                text = if (enabled) "Toca para reproducir sin salir de la app" else "Este video no incluye una URL reproducible",
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                color = Color.White,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

@Composable
private fun ActiveVideoPlayer(
    video: VideoData,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current.applicationContext
    val lifecycleOwner = LocalLifecycleOwner.current
    val hostView = LocalView.current
    val fallbackDurationMs = video.durationSeconds.coerceAtLeast(0) * 1_000L

    val player = remember(video.id, video.videoUrl) {
        val httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 SaveDrop/2.6")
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
            .setDataSourceFactory(httpDataSourceFactory)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                PLAYER_MIN_BUFFER_MS,
                PLAYER_MAX_BUFFER_MS,
                PLAYER_START_BUFFER_MS,
                PLAYER_REBUFFER_MS,
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        ExoPlayer.Builder(context)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .build()
            .apply {
                setMediaItem(MediaItem.fromUri(video.videoUrl))
                setHandleAudioBecomingNoisy(true)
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
    var fullscreen by rememberSaveable(video.id) { mutableStateOf(false) }

    val showControls: () -> Unit = {
        controlsVisible = true
        interactionToken++
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                playbackState = state
            }

            override fun onIsPlayingChanged(value: Boolean) {
                isPlaying = value
            }

            override fun onVolumeChanged(volume: Float) {
                isMuted = volume <= 0f
            }

            override fun onPlayerError(playerError: PlaybackException) {
                error = playerError
                showControls()
            }
        }
        player.addListener(listener)

        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    DisposableEffect(lifecycleOwner, player) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) player.pause()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(isPlaying, hostView) {
        hostView.keepScreenOn = isPlaying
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
            title = video.title,
            fallbackDurationMs = fallbackDurationMs,
            playbackState = playbackState,
            isPlaying = isPlaying,
            isMuted = isMuted,
            error = error,
            controlsVisible = controlsVisible,
            inFullscreen = inFullscreen,
            onToggleControls = {
                if (controlsVisible) controlsVisible = false else showControls()
            },
            onTogglePlayback = togglePlayback,
            onRetry = retry,
            onToggleMute = toggleMuted,
            onToggleFullscreen = {
                fullscreen = !fullscreen
                showControls()
            },
            onInteraction = showControls,
            onSeekingChanged = { controlsLocked = it },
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
    inFullscreen: Boolean,
    onToggleControls: () -> Unit,
    onTogglePlayback: () -> Unit,
    onRetry: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onInteraction: () -> Unit,
    onSeekingChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val controlsAreVisible = controlsVisible || !isPlaying || error != null || playbackState == Player.STATE_BUFFERING
    val interactionSource = remember { MutableInteractionSource() }

    Box(modifier = modifier.background(PlayerStage)) {
        AndroidView(
            factory = { viewContext ->
                PlayerView(viewContext).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShutterBackgroundColor(AndroidColor.BLACK)
                    setKeepContentOnPlayerReset(true)
                    this.player = player
                }
            },
            modifier = Modifier.fillMaxSize(),
            onReset = { it.player = null },
            onRelease = { it.player = null },
            update = { view -> if (view.player !== player) view.player = player },
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onToggleControls,
                ),
        )

        AnimatedVisibility(
            visible = controlsAreVisible,
            enter = fadeIn(tween(MotionFast, easing = MotionEasingStandard)),
            exit = fadeOut(tween(MotionMedium, easing = MotionEasingStandard)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(Modifier.fillMaxSize()) {
                GlassSurface(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(18.dp),
                    contentPadding = PaddingValues(0.dp),
                    tint = PlayerChrome,
                    emphasized = true,
                    elevation = 4.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (inFullscreen) {
                            IconButton(onClick = onToggleFullscreen) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Cerrar pantalla completa",
                                    tint = Color.White,
                                )
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Reproduciendo en SaveDrop",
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
                        IconButton(onClick = onToggleMute) {
                            Icon(
                                if (isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                                contentDescription = if (isMuted) "Activar sonido" else "Silenciar",
                                tint = Color.White,
                            )
                        }
                    }
                }

                if (playbackState == Player.STATE_BUFFERING && error == null) {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center),
                        color = MaterialTheme.colorScheme.primary,
                    )
                } else if (error == null && !isPlaying) {
                    FilledIconButton(
                        onClick = onTogglePlayback,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(66.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Icon(
                            Icons.Rounded.PlayArrow,
                            contentDescription = "Reproducir",
                            modifier = Modifier.size(38.dp),
                        )
                    }
                }

                if (error != null) {
                    GlassSurface(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                        shape = RoundedCornerShape(18.dp),
                        contentPadding = PaddingValues(0.dp),
                        tint = PlayerChrome,
                        emphasized = true,
                        elevation = 8.dp,
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(30.dp),
                            )
                            Text(
                                "No se pudo cargar la vista previa",
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                "El enlace puede haber vencido o la conexión fue interrumpida.",
                                color = PlayerMutedText,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Button(onClick = onRetry) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null)
                                Spacer(Modifier.width(7.dp))
                                Text("Reintentar")
                            }
                        }
                    }
                }

                if (error == null) {
                    PlayerControls(
                        player = player,
                        fallbackDurationMs = fallbackDurationMs,
                        isPlaying = isPlaying,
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

@Composable
private fun PlayerControls(
    player: ExoPlayer,
    fallbackDurationMs: Long,
    isPlaying: Boolean,
    isMuted: Boolean,
    inFullscreen: Boolean,
    onTogglePlayback: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onInteraction: () -> Unit,
    onSeekingChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var positionMs by remember(player) { mutableLongStateOf(player.currentPosition.coerceAtLeast(0L)) }
    var durationMs by remember(player, fallbackDurationMs) { mutableLongStateOf(fallbackDurationMs) }
    var seeking by remember(player) { mutableStateOf(false) }

    DisposableEffect(player) {
        onDispose { onSeekingChanged(false) }
    }

    LaunchedEffect(player, isPlaying, seeking) {
        while (isActive) {
            if (!seeking) positionMs = player.currentPosition.coerceAtLeast(0L)
            val knownDuration = player.duration
            if (knownDuration != C.TIME_UNSET && knownDuration > 0L) durationMs = knownDuration
            delay(if (isPlaying) PLAYER_PROGRESS_INTERVAL_MS else PLAYER_IDLE_PROGRESS_INTERVAL_MS)
        }
    }

    val safeDuration = durationMs.coerceAtLeast(1L)
    val targetPosition = positionMs.coerceIn(0L, safeDuration).toFloat()
    val displayedPosition by animateFloatAsState(
        targetValue = targetPosition,
        animationSpec = tween(
            durationMillis = if (seeking) 0 else PLAYER_PROGRESS_ANIMATION_MS,
            easing = LinearEasing,
        ),
        label = "playerProgress",
    )

    GlassSurface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        contentPadding = PaddingValues(0.dp),
        tint = PlayerChrome,
        emphasized = true,
        elevation = 5.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Slider(
                value = displayedPosition.coerceIn(0f, safeDuration.toFloat()),
                onValueChange = {
                    if (!seeking) {
                        seeking = true
                        onSeekingChanged(true)
                        onInteraction()
                    }
                    positionMs = it.toLong()
                },
                onValueChangeFinished = {
                    player.seekTo(positionMs)
                    seeking = false
                    onSeekingChanged(false)
                    onInteraction()
                },
                valueRange = 0f..safeDuration.toFloat(),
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
                Text(
                    formatPlayerTime(displayedPosition.toLong()),
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    formatPlayerTime(durationMs),
                    color = PlayerMutedText,
                    style = MaterialTheme.typography.labelSmall,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                IconButton(
                    onClick = {
                        val next = (player.currentPosition - SEEK_INCREMENT_MS).coerceAtLeast(0L)
                        player.seekTo(next)
                        positionMs = next
                        onInteraction()
                    },
                ) {
                    Icon(
                        Icons.Rounded.Replay10,
                        contentDescription = "Retroceder 10 segundos",
                        tint = Color.White,
                    )
                }
                FilledIconButton(
                    onClick = onTogglePlayback,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Icon(
                        if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pausar" else "Reproducir",
                    )
                }
                IconButton(
                    onClick = {
                        val maxPosition = durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
                        val next = (player.currentPosition + SEEK_INCREMENT_MS).coerceAtMost(maxPosition)
                        player.seekTo(next)
                        positionMs = next
                        onInteraction()
                    },
                ) {
                    Icon(
                        Icons.Rounded.Forward10,
                        contentDescription = "Avanzar 10 segundos",
                        tint = Color.White,
                    )
                }
                IconButton(onClick = onToggleMute) {
                    Icon(
                        if (isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                        contentDescription = if (isMuted) "Activar sonido" else "Silenciar",
                        tint = Color.White,
                    )
                }
                IconButton(onClick = onToggleFullscreen) {
                    Icon(
                        if (inFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                        contentDescription = if (inFullscreen) "Salir de pantalla completa" else "Pantalla completa",
                        tint = Color.White,
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerStats(video: VideoData) {
    GlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        shape = RoundedCornerShape(0.dp),
        contentPadding = PaddingValues(0.dp),
        tint = PlayerChrome,
        elevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlayerStat(Icons.Rounded.Visibility, compactNumber(video.stats.plays))
            PlayerStat(Icons.Rounded.Favorite, compactNumber(video.stats.likes))
            PlayerStat(Icons.Rounded.ChatBubble, compactNumber(video.stats.comments))
            PlayerStat(Icons.Rounded.Share, compactNumber(video.stats.shares))
        }
    }
}

@Composable
private fun PlayerStat(icon: androidx.compose.ui.graphics.vector.ImageVector, value: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
        Text(value, color = Color.White, style = MaterialTheme.typography.labelMedium)
    }
}


private const val PLAYER_MIN_BUFFER_MS = 3_000
private const val PLAYER_MAX_BUFFER_MS = 20_000
private const val PLAYER_START_BUFFER_MS = 700
private const val PLAYER_REBUFFER_MS = 1_200
private const val CONTROLS_HIDE_DELAY_MS = 2_800L
private const val PLAYER_PROGRESS_INTERVAL_MS = 600L
private const val PLAYER_IDLE_PROGRESS_INTERVAL_MS = 1_500L
private const val PLAYER_PROGRESS_ANIMATION_MS = 560
private const val SEEK_INCREMENT_MS = 10_000L

private fun formatPlayerTime(milliseconds: Long): String {
    if (milliseconds <= 0L) return "0:00"
    val totalSeconds = milliseconds / 1_000L
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}
