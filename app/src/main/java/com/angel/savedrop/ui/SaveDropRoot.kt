package com.angel.savedrop.ui

import com.angel.savedrop.ui.convx.floatingtabbar.*
import com.angel.savedrop.ui.convx.currentGlassEffectConfig
import com.angel.savedrop.ui.convx.LocalGlassEffectConfig
import com.angel.savedrop.ui.theme.LocalVisualSettings
import com.angel.savedrop.ui.theme.VisualSettings
import com.angel.savedrop.ui.theme.LocalGlassQuality
import com.angel.savedrop.ui.theme.LiquidGlassQuality
import com.angel.savedrop.ui.theme.glassBudget
import com.angel.savedrop.ui.convx.shapes.ContinuousRoundedRectangle
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import com.angel.savedrop.i18n.tr

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import android.os.SystemClock
import com.angel.savedrop.ui.motion.MotionRuntime
import com.angel.savedrop.ui.motion.MotionPreference
import com.angel.savedrop.ui.motion.resistedTabPosition
import com.angel.savedrop.ui.motion.navigationLensPose
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import com.angel.savedrop.ui.motion.CanvasPage
import com.angel.savedrop.ui.motion.ContinuousPageCanvas
import com.angel.savedrop.ui.motion.PageCameraSpec
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.angel.savedrop.data.AppUiState
import com.angel.savedrop.ui.motion.motionPress
import com.angel.savedrop.ui.motion.MotionValue
import com.angel.savedrop.ui.motion.motionSpring
import com.angel.savedrop.ui.motion.motionTween
import com.angel.savedrop.ui.motion.rememberMotionFloatAsState
import com.angel.savedrop.ui.motion.rememberMotionValue
import com.angel.savedrop.ui.theme.LocalBackdropBlurState
import com.angel.savedrop.ui.theme.BackdropBlurStyle
import com.angel.savedrop.ui.theme.backdropBlur
import com.angel.savedrop.ui.theme.backdropBlurSource
import com.angel.savedrop.ui.theme.isSaveDropDarkTheme
import com.angel.savedrop.ui.theme.rememberAppBackdropBlurState
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class AppDestination(
    private val sourceLabel: String,
    val icon: ImageVector,
) {
    HOME("Inicio", Icons.Rounded.Home),
    HISTORY("Historial", Icons.Rounded.History),
    SETTINGS("Configuración", Icons.Rounded.Settings);
    val label: String get() = tr(sourceLabel)
}

@Composable
fun SaveDropRoot(
    state: AppUiState,
    viewModel: SaveDropViewModel,
) {
    var destination by rememberSaveable { mutableStateOf(AppDestination.HOME) }
    val dark = isSaveDropDarkTheme(state.themeMode)
    val backdropBlurState = rememberAppBackdropBlurState()
    val destinationState = rememberSaveableStateHolder()
    val camera = rememberMotionValue(destination.ordinal.toFloat())
    // Warm the asynchronous history query before its first navigation, never on the draw path.
    LaunchedEffect(viewModel) { viewModel.ensureHistoryLoaded() }
    val selectDestination: (AppDestination) -> Unit = remember(camera) {
        { next ->
            if (next != destination) {
                if (MotionRuntime.preference == MotionPreference.FULL) {
                    camera.retargetTo(next.ordinal.toFloat(), PageCameraSpec)
                } else {
                    camera.snapTo(next.ordinal.toFloat())
                }
            }
            destination = next
        }
    }

    LaunchedEffect(state.video?.id) {
        if (state.video != null) selectDestination(AppDestination.HOME)
    }

    CompositionLocalProvider(LocalBackdropBlurState provides backdropBlurState) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .semantics { contentDescription = tr("SaveDrop, sección %1\$s", destination.label) },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .backdropBlurSource(backdropBlurState, key = "active-destination", enabled = true),
            ) {
                // Never expose the ancestor capture state to descendants: Liquid documents that
                // doing so recursively draws the source. Screens may install their own local,
                // sibling-based source/effect pair (the home app bar and video player do).
                CompositionLocalProvider(LocalBackdropBlurState provides null) {
                    ContinuousPageCanvas(AppDestination.entries.size, camera) { index ->
                        val page = AppDestination.entries[index]
                        destinationState.SaveableStateProvider(page.name) {
                            CanvasPage(page.ordinal, AppDestination.entries.size, camera, page == destination) {
                                when (page) {
                                    AppDestination.HOME -> SaveDropApp(state = state, viewModel = viewModel)
                                    AppDestination.HISTORY -> HistoryScreen(
                                        viewModel = viewModel,
                                        darkTheme = dark,
                                        onToggleTheme = viewModel::cycleTheme,
                                        menuBackdropState = backdropBlurState,
                                    )
                                    AppDestination.SETTINGS -> SettingsScreen(
                                        themeMode = state.themeMode,
                                        onThemeModeChanged = viewModel::setThemeMode,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            BlurredBottomNavigation(
                selected = destination,
                onSelected = selectDestination,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 9.dp),
            )
        }
    }
}

@Composable
internal fun ProductBottomNavigation(selected: Int, onSelected: (Int) -> Unit, modifier: Modifier = Modifier) {
    BlurredBottomNavigation(
        AppDestination.entries[selected.coerceIn(0, 2)],
        { onSelected(it.ordinal) },
        modifier,
    )
}

/** Convx's actual floating navigation component, not the old simulated lens. */
@Composable
private fun BlurredBottomNavigation(
    selected: AppDestination,
    onSelected: (AppDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val settings = LocalVisualSettings.current ?: VisualSettings()
    val quality = LocalGlassQuality.current
    val budget = glassBudget(quality)
    val capture = LocalBackdropBlurState.current
    val shape = remember { ContinuousRoundedRectangle(percent = 50) }
    val connection = remember {
        FloatingTabBarScrollConnection(
            scrollThresholdPx = Float.MAX_VALUE,
            inlineBehavior = FloatingTabBarInlineBehavior.Never,
        )
    }
    val config = currentGlassEffectConfig()
    CompositionLocalProvider(LocalGlassEffectConfig provides config) {
        BoxWithConstraints(modifier.fillMaxWidth()) {
            FloatingTabBar(
                selectedTabKey = selected,
                scrollConnection = connection,
                modifier = Modifier.fillMaxWidth(),
                backdrop = capture.takeUnless { quality == LiquidGlassQuality.POWER_SAVER },
                accentColor = scheme.primary,
                colors = FloatingTabBarDefaults.colors(backgroundColor = Color.Transparent),
                shapes = FloatingTabBarShapes(shape, shape, shape, shape),
                sizes = FloatingTabBarDefaults.sizes(
                    tabWidth = (maxWidth - 8.dp) / 3,
                    tabExpandedContentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                ),
                elevations = FloatingTabBarDefaults.elevations(
                    expandedElevation = 6.dp * settings.shadows,
                ),
                tabBarContentModifier = Modifier.defaultMinSize(minHeight = 70.dp)
                    .backdropBlur(shape, liveContent = true),
            ) {
                AppDestination.entries.forEach { destination ->
                    val active = destination == selected
                    tab(
                        key = destination,
                        title = {
                            Text(destination.label, style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) scheme.primary else scheme.onSurfaceVariant,
                                maxLines = 1)
                        },
                        icon = {
                            Icon(destination.icon, null, Modifier.size(23.dp),
                                tint = if (active) scheme.primary else scheme.onSurfaceVariant)
                        },
                        onClick = { onSelected(destination) },
                        indication = null,
                    )
                }
            }
        }
    }
}
