package com.angel.savedrop.ui.glass

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.angel.savedrop.R
import com.angel.savedrop.data.AppUiState
import com.angel.savedrop.data.MediaType
import com.angel.savedrop.performance.VisualCapabilities

@Composable
fun GlassTopBar(
    backdropController: LiveBackdropController,
    capabilities: VisualCapabilities,
    isDark: Boolean,
    onThemeClick: () -> Unit,
    onShareClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val duration = if (capabilities.motionEnabled) 360 else 0
    val contentColor by animateColorAsState(
        targetValue = if (isDark) Color(0xFFF7FAFF) else Color(0xFF121316),
        animationSpec = tween(duration, easing = FastOutSlowInEasing),
        label = "topBarContent",
    )
    val secondaryColor by animateColorAsState(
        targetValue = if (isDark) Color(0xFFC3CDD9) else Color(0xFF62666D),
        animationSpec = tween(duration, easing = FastOutSlowInEasing),
        label = "topBarSecondary",
    )

    LiveBackdropGlassSurface(
        controller = backdropController,
        capabilities = capabilities,
        modifier = modifier,
        cornerRadius = 25.dp,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
        tint = if (isDark) Color(0xFFCFE6FF).copy(alpha = 0.050f) else Color.White.copy(alpha = 0.032f),
        strength = 1.42f,
        elevation = 8.dp,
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

            ChromeIconButton(
                onClick = onThemeClick,
                contentColor = contentColor,
                motionEnabled = capabilities.motionEnabled,
            ) {
                AnimatedContent(
                    targetState = isDark,
                    transitionSpec = {
                        if (capabilities.motionEnabled) {
                            (fadeIn(tween(220)) + scaleIn(initialScale = 0.78f)) togetherWith
                                (fadeOut(tween(160)) + scaleOut(targetScale = 0.78f))
                        } else {
                            fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                        }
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

            ChromeIconButton(
                onClick = onShareClick,
                contentColor = contentColor,
                motionEnabled = capabilities.motionEnabled,
            ) {
                Icon(
                    Icons.Rounded.Share,
                    contentDescription = "Compartir SaveDrop",
                    tint = contentColor,
                )
            }
        }
    }
}

@Composable
fun GlassBottomDock(
    backdropController: LiveBackdropController,
    capabilities: VisualCapabilities,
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
        animationSpec = tween(
            durationMillis = if (capabilities.motionEnabled) 360 else 0,
            easing = FastOutSlowInEasing,
        ),
        label = "dockContent",
    )

    LiveBackdropGlassSurface(
        controller = backdropController,
        capabilities = capabilities,
        modifier = modifier,
        cornerRadius = 29.dp,
        contentPadding = PaddingValues(6.dp),
        tint = if (isDark) Color(0xFFCFE5FF).copy(alpha = 0.052f) else Color.White.copy(alpha = 0.034f),
        strength = 1.50f,
        elevation = 9.dp,
    ) {
        AnimatedContent(
            targetState = mode,
            transitionSpec = {
                if (capabilities.motionEnabled) {
                    (fadeIn(tween(280, easing = FastOutSlowInEasing)) + scaleIn(initialScale = 0.985f)) togetherWith
                        (fadeOut(tween(190, easing = FastOutSlowInEasing)) + scaleOut(targetScale = 1.01f))
                } else {
                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                }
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
                        enabled = !state.isLoading && state.downloading == null,
                        contentColor = contentColor,
                        motionEnabled = capabilities.motionEnabled,
                        onClick = onPaste,
                    )
                    DockPrimaryAction(
                        modifier = Modifier.weight(1f),
                        title = if (state.isLoading) "Analizando" else "Analizar enlace",
                        icon = Icons.Rounded.Search,
                        enabled = !state.isLoading && state.downloading == null,
                        loading = state.isLoading,
                        motionEnabled = capabilities.motionEnabled,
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
                        motionEnabled = capabilities.motionEnabled,
                        onClick = onNewSearch,
                    )
                    DockPrimaryAction(
                        modifier = Modifier.weight(1f),
                        title = if (state.downloading == MediaType.VIDEO) "Guardando" else "Guardar video",
                        icon = Icons.Rounded.Download,
                        enabled = state.downloading == null && state.video?.videoUrl?.isNotBlank() == true,
                        loading = state.downloading == MediaType.VIDEO,
                        motionEnabled = capabilities.motionEnabled,
                        onClick = onDownloadVideo,
                    )
                    DockIconAction(
                        icon = Icons.Rounded.MusicNote,
                        contentDescription = "Guardar audio",
                        enabled = state.downloading == null && state.video?.audioUrl?.isNotBlank() == true,
                        loading = state.downloading == MediaType.AUDIO,
                        contentColor = contentColor,
                        motionEnabled = capabilities.motionEnabled,
                        onClick = onDownloadAudio,
                    )
                }

                else -> Unit
            }
        }
    }
}

private enum class DockMode { SEARCH, DOWNLOAD }

@Composable
private fun ChromeIconButton(
    onClick: () -> Unit,
    contentColor: Color,
    motionEnabled: Boolean,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = if (motionEnabled) spring(dampingRatio = 0.84f, stiffness = 360f) else snap(),
        label = "chromePress",
    )

    Box(
        modifier = Modifier
            .size(48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(contentColor.copy(alpha = if (pressed) 0.10f else 0.045f))
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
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
    motionEnabled: Boolean,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = if (motionEnabled) spring(dampingRatio = 0.84f, stiffness = 360f) else snap(),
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
                role = Role.Button,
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
    motionEnabled: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = if (motionEnabled) spring(dampingRatio = 0.84f, stiffness = 340f) else snap(),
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
                role = Role.Button,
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
