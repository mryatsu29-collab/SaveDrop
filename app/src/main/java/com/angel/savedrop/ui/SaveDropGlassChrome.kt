package com.angel.savedrop.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.angel.savedrop.R
import com.angel.savedrop.data.AppUiState
import com.angel.savedrop.data.MediaType
import com.angel.savedrop.ui.glass.LiveBackdropController
import com.angel.savedrop.ui.glass.LiveBackdropGlassSurface
import com.angel.savedrop.ui.motion.rememberAmbientMotionEnabled
import kotlin.math.cos
import kotlin.math.sin

/**
 * A calm, content-first backdrop. It is intentionally made of broad fields of
 * color rather than dark noise: glass needs meaningful pixels behind it to
 * reveal refraction, but the content must remain the visual priority.
 */
@Composable
internal fun AppleInspiredBackdrop() {
    val phase = if (rememberAmbientMotionEnabled()) {
        val transition = rememberInfiniteTransition(label = "ambientBackdrop")
        val animatedPhase by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(24_000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "ambientPhase",
        )
        animatedPhase
    } else {
        0.18f
    }

    val background = MaterialTheme.colorScheme.background
    val isDark = background.luminance() < 0.25f
    val colorSpec = tween<Color>(620, easing = FastOutSlowInEasing)
    val baseTop by animateColorAsState(
        if (isDark) Color(0xFF0A1A2A) else Color(0xFFF8FBFF),
        colorSpec,
        label = "backdropTop",
    )
    val baseMiddle by animateColorAsState(
        if (isDark) Color(0xFF10283D) else Color(0xFFF1F6FC),
        colorSpec,
        label = "backdropMiddle",
    )
    val baseBottom by animateColorAsState(
        if (isDark) Color(0xFF0A111B) else Color(0xFFF7F7FB),
        colorSpec,
        label = "backdropBottom",
    )
    val blueGlow by animateColorAsState(
        if (isDark) Color(0xFF2697FF).copy(alpha = 0.48f) else Color(0xFF8DCDFF).copy(alpha = 0.55f),
        colorSpec,
        label = "blueGlow",
    )
    val cyanGlow by animateColorAsState(
        if (isDark) Color(0xFF52E8EE).copy(alpha = 0.27f) else Color(0xFFB7F4F1).copy(alpha = 0.64f),
        colorSpec,
        label = "cyanGlow",
    )
    val violetGlow by animateColorAsState(
        if (isDark) Color(0xFF817AFF).copy(alpha = 0.22f) else Color(0xFFD9D2FF).copy(alpha = 0.52f),
        colorSpec,
        label = "violetGlow",
    )

    Canvas(Modifier.fillMaxSize()) {
        drawRect(
            brush = Brush.verticalGradient(listOf(baseTop, baseMiddle, baseBottom)),
        )

        val angle = phase * 6.28318f
        val radius = size.minDimension

        val blueCenter = Offset(
            x = size.width * (0.12f + sin(angle) * 0.055f),
            y = size.height * (0.08f + cos(angle * 0.72f) * 0.025f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(blueGlow, Color.Transparent),
                center = blueCenter,
                radius = radius * 0.73f,
            ),
            center = blueCenter,
            radius = radius * 0.73f,
        )

        val cyanCenter = Offset(
            x = size.width * (0.92f + cos(angle * 0.83f) * 0.045f),
            y = size.height * (0.27f + sin(angle * 0.61f) * 0.04f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(cyanGlow, Color.Transparent),
                center = cyanCenter,
                radius = radius * 0.62f,
            ),
            center = cyanCenter,
            radius = radius * 0.62f,
        )

        val violetCenter = Offset(
            x = size.width * (0.24f + cos(angle * 0.46f) * 0.055f),
            y = size.height * 0.78f,
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(violetGlow, Color.Transparent),
                center = violetCenter,
                radius = radius * 0.72f,
            ),
            center = violetCenter,
            radius = radius * 0.72f,
        )
    }
}

@Composable
internal fun GlassTopBar(
    backdropController: LiveBackdropController,
    isDark: Boolean,
    onThemeClick: () -> Unit,
    onShareClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val contentColor by animateColorAsState(
        targetValue = if (isDark) Color(0xFFF7FAFF) else Color(0xFF121316),
        animationSpec = tween(360, easing = FastOutSlowInEasing),
        label = "topBarContent",
    )
    val secondaryColor by animateColorAsState(
        targetValue = if (isDark) Color(0xFFC3CDD9) else Color(0xFF62666D),
        animationSpec = tween(360, easing = FastOutSlowInEasing),
        label = "topBarSecondary",
    )

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LiveBackdropGlassSurface(
            controller = backdropController,
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .fillMaxWidth()
                .widthIn(max = 760.dp),
        cornerRadius = 25.dp,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
        tint = if (isDark) Color(0xFFCFE6FF).copy(alpha = 0.050f) else Color.White.copy(alpha = 0.032f),
        strength = 1.48f,
        elevation = 7.dp,
        ) {
            Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            ) {
            Image(
                painter = painterResource(R.drawable.logo_mark),
                contentDescription = null,
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp)),
            )

            Spacer(Modifier.width(11.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "SaveDrop",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor,
                    maxLines = 1,
                )
                Text(
                    text = "Biblioteca personal",
                    style = MaterialTheme.typography.labelMedium,
                    color = secondaryColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            ChromeIconButton(onClick = onThemeClick, contentColor = contentColor) {
                AnimatedContent(
                    targetState = isDark,
                    transitionSpec = {
                        (fadeIn(tween(220)) + scaleIn(initialScale = 0.78f)) togetherWith
                            (fadeOut(tween(160)) + scaleOut(targetScale = 0.78f))
                    },
                    label = "themeIcon",
                ) { dark ->
                    Icon(
                        imageVector = if (dark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                        contentDescription = if (dark) "Usar modo claro" else "Usar modo oscuro",
                        tint = contentColor,
                    )
                }
            }

            ChromeIconButton(onClick = onShareClick, contentColor = contentColor) {
                Icon(
                    Icons.Rounded.Share,
                    contentDescription = "Compartir SaveDrop",
                    tint = contentColor,
                )
            }
            }
        }
    }
}

@Composable
internal fun GlassBottomDock(
    backdropController: LiveBackdropController,
    state: AppUiState,
    onPaste: () -> Unit,
    onAnalyze: () -> Unit,
    onNewSearch: () -> Unit,
    onDownloadVideo: () -> Unit,
    onDownloadAudio: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val mode = if (state.video == null) DockMode.SEARCH else DockMode.DOWNLOAD
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.25f
    val contentColor by animateColorAsState(
        targetValue = if (isDark) Color(0xFFF8FAFF) else Color(0xFF15171A),
        animationSpec = tween(360, easing = FastOutSlowInEasing),
        label = "dockContent",
    )

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        LiveBackdropGlassSurface(
            controller = backdropController,
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .fillMaxWidth()
                .widthIn(max = 620.dp),
        cornerRadius = 29.dp,
        contentPadding = PaddingValues(6.dp),
        tint = if (isDark) Color(0xFFCFE5FF).copy(alpha = 0.052f) else Color.White.copy(alpha = 0.034f),
        strength = 1.55f,
        elevation = 8.dp,
        ) {
            AnimatedContent(
            targetState = mode,
            transitionSpec = {
                (fadeIn(tween(280, easing = FastOutSlowInEasing)) + scaleIn(initialScale = 0.985f)) togetherWith
                    (fadeOut(tween(190, easing = FastOutSlowInEasing)) + scaleOut(targetScale = 1.01f))
            },
            label = "dockMorph",
            ) { current ->
                when (current) {
                DockMode.SEARCH -> Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DockIconAction(
                        icon = Icons.Rounded.ContentPaste,
                        contentDescription = "Pegar enlace",
                        enabled = !state.isLoading,
                        contentColor = contentColor,
                        onClick = onPaste,
                    )
                    DockPrimaryAction(
                        modifier = Modifier.weight(1f),
                        title = if (state.isLoading) "Analizando" else "Analizar enlace",
                        icon = Icons.Rounded.Search,
                        enabled = !state.isLoading,
                        loading = state.isLoading,
                        onClick = onAnalyze,
                    )
                }

                DockMode.DOWNLOAD -> Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DockIconAction(
                        icon = Icons.Rounded.Add,
                        contentDescription = "Nuevo enlace",
                        enabled = state.downloading == null,
                        contentColor = contentColor,
                        onClick = onNewSearch,
                    )
                    DockPrimaryAction(
                        modifier = Modifier.weight(1f),
                        title = if (state.downloading == MediaType.VIDEO) "Guardando" else "Guardar video",
                        icon = Icons.Rounded.Download,
                        enabled = state.downloading == null && state.video?.videoUrl?.isNotBlank() == true,
                        loading = state.downloading == MediaType.VIDEO,
                        onClick = onDownloadVideo,
                    )
                    DockIconAction(
                        icon = Icons.Rounded.MusicNote,
                        contentDescription = "Guardar audio",
                        enabled = state.downloading == null && state.video?.audioUrl?.isNotBlank() == true,
                        loading = state.downloading == MediaType.AUDIO,
                        contentColor = contentColor,
                        onClick = onDownloadAudio,
                    )
                }
                }
            }
        }
    }
}

private enum class DockMode { SEARCH, DOWNLOAD }

@Composable
private fun ChromeIconButton(
    onClick: () -> Unit,
    contentColor: Color,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.84f, stiffness = 360f),
        label = "chromePress",
    )

    Box(
        modifier = Modifier
            .size(44.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(
                contentColor.copy(alpha = if (pressed) 0.10f else 0.045f),
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun DockIconAction(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    contentColor: Color,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.84f, stiffness = 360f),
        label = "dockIconPress",
    )

    Box(
        modifier = Modifier
            .size(50.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.38f
            }
            .clip(CircleShape)
            .background(contentColor.copy(alpha = if (pressed) 0.10f else 0.05f))
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(21.dp),
                strokeWidth = 2.2.dp,
                color = MaterialTheme.colorScheme.primary,
            )
        } else {
            Icon(
                icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(22.dp),
                tint = contentColor,
            )
        }
    }
}

@Composable
private fun DockPrimaryAction(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = spring(dampingRatio = 0.84f, stiffness = 340f),
        label = "dockPrimaryPress",
    )

    Row(
        modifier = modifier
            .height(50.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.48f
            }
            .clip(RoundedCornerShape(25.dp))
            .background(MaterialTheme.colorScheme.primary)
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.2.dp,
                color = MaterialTheme.colorScheme.onPrimary,
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(21.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = title,
            color = MaterialTheme.colorScheme.onPrimary,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}
