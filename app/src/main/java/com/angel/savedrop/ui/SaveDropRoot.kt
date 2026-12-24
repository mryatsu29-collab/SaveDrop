package com.angel.savedrop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.angel.savedrop.data.AppUiState
import com.angel.savedrop.i18n.AppLanguages
import com.angel.savedrop.i18n.tr
import com.angel.savedrop.ui.motion.MotionPreference
import com.angel.savedrop.ui.motion.MotionRuntime
import com.angel.savedrop.ui.theme.LiquidGlassQuality
import com.angel.savedrop.ui.theme.LocalBackdropBlurState
import com.angel.savedrop.ui.theme.LocalGlassQuality
import com.angel.savedrop.ui.theme.isSaveDropDarkTheme
import com.angel.savedrop.ui.theme.rememberAppBackdropBlurState
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiTabBar
import ui.feice.mochi.basic.MochiTabBarDefaults
import ui.feice.mochi.basic.MochiTabItem
import ui.feice.mochi.effect.glass.LocalMochiBackdrop
import ui.feice.mochi.effect.overscroll.MochiOverscrollSpec
import ui.feice.mochi.effect.overscroll.ProvideMochiOverscroll
import ui.feice.mochi.navigation.MochiTabScaffold
import ui.feice.mochi.navigation.rememberMochiTabScaffoldState
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.utils.MochiHapticProfile

private enum class AppDestination(
    private val sourceLabel: String,
    val icon: ImageVector,
) {
    HOME("Inicio", Icons.Rounded.Home),
    HISTORY("Historial", Icons.Rounded.History),
    SETTINGS("Ajustes", Icons.Rounded.Settings);

    val label: String get() = tr(sourceLabel)
}

@Composable
fun SaveDropRoot(
    state: AppUiState,
    viewModel: SaveDropViewModel,
) {
    val scaffoldState = rememberMochiTabScaffoldState(initialIndex = AppDestination.HOME.ordinal)
    val dark = isSaveDropDarkTheme(state.themeMode)
    val overlayBackdrop = rememberAppBackdropBlurState()
    val overscrollSpec = remember {
        val disabled = MotionRuntime.preference == MotionPreference.OFF
        MochiOverscrollSpec(rubberBand = if (disabled) 0f else 0.48f)
    }

    LaunchedEffect(viewModel) { viewModel.ensureHistoryLoaded() }
    LaunchedEffect(state.video?.id) {
        if (state.video != null && scaffoldState.selectedIndex != AppDestination.HOME.ordinal) {
            scaffoldState.select(AppDestination.HOME.ordinal)
        }
    }

    val currentDestination = AppDestination.entries[
        scaffoldState.selectedIndex.coerceIn(0, AppDestination.entries.lastIndex)
    ]

    val tabItems = remember(AppLanguages.locale) {
        persistentListOf(
            MochiTabItem(
                label = AppDestination.HOME.label,
                icon = { tint ->
                    Icon(Icons.Rounded.Home, contentDescription = null, modifier = Modifier.size(21.dp), tint = tint)
                },
            ),
            MochiTabItem(
                label = AppDestination.HISTORY.label,
                icon = { tint ->
                    Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(21.dp), tint = tint)
                },
            ),
            MochiTabItem(
                label = AppDestination.SETTINGS.label,
                icon = { tint ->
                    Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(21.dp), tint = tint)
                },
            ),
        )
    }

    val scheme = MaterialTheme.colorScheme
    val barColors = MochiTabBarDefaults.colors(
        container = scheme.surface.copy(
            alpha = if (LocalGlassQuality.current == LiquidGlassQuality.POWER_SAVER) 0.94f else 0.72f,
        ),
        indicator = scheme.primaryContainer.copy(alpha = 0.78f),
        selectedContent = scheme.primary,
        content = scheme.onSurfaceVariant,
    )
    val barBehavior = remember {
        MochiTabBarDefaults.behavior(
            hapticProfile = MochiHapticProfile.IosLike,
            showLabels = true,
        )
    }

    CompositionLocalProvider(
        LocalBackdropBlurState provides overlayBackdrop,
    ) {
        ProvideMochiOverscroll(spec = overscrollSpec) {
            MochiTabScaffold(
                items = tabItems,
                modifier = Modifier
                    .fillMaxSize()
                    .semantics { contentDescription = tr("SaveDrop, sección %1\$s", currentDestination.label) },
                state = scaffoldState,
                colors = barColors,
                behavior = barBehavior,
                background = scheme.background,
                swipeBetweenTabs = true,
                collapseOnScroll = false,
            ) { pageIndex ->
                when (AppDestination.entries[pageIndex.coerceIn(0, AppDestination.entries.lastIndex)]) {
                    AppDestination.HOME -> SaveDropApp(state = state, viewModel = viewModel)
                    AppDestination.HISTORY -> HistoryScreen(
                        viewModel = viewModel,
                        darkTheme = dark,
                        onToggleTheme = viewModel::cycleTheme,
                        menuBackdropState = overlayBackdrop,
                    )
                    AppDestination.SETTINGS -> SettingsScreen(
                        themeMode = state.themeMode,
                        onThemeModeChanged = viewModel::setThemeMode,
                        viewModel = viewModel,
                    )
                }
            }
        }
    }
}

@Composable
internal fun ProductBottomNavigation(
    selected: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val mochiBackdrop = LocalMochiBackdrop.current
    val safeSelected = selected.coerceIn(0, AppDestination.entries.lastIndex)
    val tabItems = remember(AppLanguages.locale) {
        persistentListOf(
            MochiTabItem(
                label = AppDestination.HOME.label,
                icon = { tint -> Icon(Icons.Rounded.Home, null, Modifier.size(21.dp), tint = tint) },
            ),
            MochiTabItem(
                label = AppDestination.HISTORY.label,
                icon = { tint -> Icon(Icons.Rounded.History, null, Modifier.size(21.dp), tint = tint) },
            ),
            MochiTabItem(
                label = AppDestination.SETTINGS.label,
                icon = { tint -> Icon(Icons.Rounded.Settings, null, Modifier.size(21.dp), tint = tint) },
            ),
        )
    }
    MochiTabBar(
        selectedIndex = safeSelected,
        onSelect = onSelected,
        items = tabItems,
        modifier = modifier,
        windowInsets = WindowInsets(0, 0, 0, 0),
        backdrop = mochiBackdrop,
    )
}
