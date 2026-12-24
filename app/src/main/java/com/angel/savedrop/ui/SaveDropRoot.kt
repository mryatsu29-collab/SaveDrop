package com.angel.savedrop.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import com.angel.savedrop.data.AppUiState
import com.angel.savedrop.ui.theme.LocalBackdropBlurState
import com.angel.savedrop.ui.theme.backdropBlur
import com.angel.savedrop.ui.theme.backdropBlurSource
import com.angel.savedrop.ui.theme.isSaveDropDarkTheme
import com.angel.savedrop.ui.theme.motionDuration
import com.angel.savedrop.ui.theme.rememberAppBackdropBlurState
import com.angel.savedrop.ui.theme.reducedMotionEnabled
import com.angel.savedrop.ui.theme.smoothPress

private enum class AppDestination(
    val label: String,
    val icon: ImageVector,
) {
    HOME("Inicio", Icons.Rounded.Home),
    HISTORY("Historial", Icons.Rounded.History),
}

@Composable
fun SaveDropRoot(
    state: AppUiState,
    viewModel: SaveDropViewModel,
) {
    var destination by rememberSaveable { mutableStateOf(AppDestination.HOME) }
    val dark = isSaveDropDarkTheme(state.themeMode)
    val navigationDuration = motionDuration(170)
    val backdropBlurState = rememberAppBackdropBlurState()

    LaunchedEffect(state.video?.id) {
        if (state.video != null) destination = AppDestination.HOME
    }

    CompositionLocalProvider(LocalBackdropBlurState provides backdropBlurState) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .semantics { contentDescription = "SaveDrop, sección ${destination.label}" },
        ) {
            AnimatedContent(
                targetState = destination,
                modifier = Modifier
                    .fillMaxSize()
                    .backdropBlurSource(backdropBlurState, key = "active-destination"),
                transitionSpec = {
                    fadeIn(tween(navigationDuration)) togetherWith
                        fadeOut(tween(navigationDuration))
                },
                label = "mainDestination",
            ) { target ->
                when (target) {
                    AppDestination.HOME -> SaveDropApp(state = state, viewModel = viewModel)
                    AppDestination.HISTORY -> HistoryScreen(
                        viewModel = viewModel,
                        darkTheme = dark,
                        onToggleTheme = viewModel::cycleTheme,
                    )
                }
            }

            BlurredBottomNavigation(
                selected = destination,
                onSelected = { destination = it },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 9.dp),
            )
        }
    }
}

@Composable
private fun BlurredBottomNavigation(
    selected: AppDestination,
    onSelected: (AppDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val destinations = AppDestination.entries
    val navShape = RoundedCornerShape(29.dp)
    val reduceMotion = reducedMotionEnabled()
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(70.dp)
            .backdropBlur(shape = navShape, blurRadius = 22.dp)
            .padding(5.dp),
    ) {
        val cellWidth = maxWidth / destinations.size
        val indicatorX = animateDpAsState(
            targetValue = cellWidth * selected.ordinal,
            animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.80f, stiffness = 360f),
            label = "selectedIndicatorPosition",
        )

        Box(
            modifier = Modifier
                .offset { IntOffset(indicatorX.value.roundToPx(), 0) }
                .width(cellWidth)
                .fillMaxHeight()
                .padding(2.dp)
                .background(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.62f),
                    shape = RoundedCornerShape(24.dp),
                )
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.58f),
                    shape = RoundedCornerShape(24.dp),
                ),
        )

        Row(Modifier.fillMaxSize()) {
            destinations.forEach { destination ->
                val interaction = remember(destination) { MutableInteractionSource() }
                val isSelected = destination == selected
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .smoothPress(interaction, pressedScale = 0.92f)
                        .semantics {
                            role = Role.Tab
                            this.selected = isSelected
                            contentDescription = "${destination.label}${if (isSelected) ", seleccionada" else ""}"
                        }
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            onClick = { onSelected(destination) },
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = destination.icon,
                        contentDescription = null,
                        modifier = Modifier.size(23.dp),
                        tint = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    Text(
                        destination.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
    }
}
