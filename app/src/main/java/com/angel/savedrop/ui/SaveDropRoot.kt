package com.angel.savedrop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.angel.savedrop.data.AppUiState
import com.angel.savedrop.data.ThemeMode
import com.angel.savedrop.i18n.tr
import com.angel.savedrop.ui.convx.backdrop.backdrops.LayerBackdrop
import com.angel.savedrop.ui.motion.MotionPreference
import com.angel.savedrop.ui.theme.LocalBackdropBlurState
import com.angel.savedrop.ui.theme.LocalVisualSettings
import com.angel.savedrop.ui.theme.VisualSettings
import com.angel.savedrop.ui.theme.isSaveDropDarkTheme
import com.angel.savedrop.ui.theme.rememberAppBackdropBlurState
import kotlinx.coroutines.launch
import ui.feice.mochi.anim.mochiReduceMotion
import ui.feice.mochi.effect.overscroll.MochiOverscrollSpec
import ui.feice.mochi.effect.overscroll.ProvideMochiOverscroll

internal val LocalChromeBackdrop = compositionLocalOf<LayerBackdrop?> { null }
internal val LocalChromeInMotion = compositionLocalOf<() -> Boolean> { { false } }

internal enum class AppDestination(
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
    themeMode: ThemeMode,
    state: State<AppUiState>,
    viewModel: SaveDropViewModel,
) {
    val pages = AppDestination.entries
    val pager = rememberPagerState(initialPage = AppDestination.HOME.ordinal) { pages.size }
    val homeBackdrop = rememberAppBackdropBlurState()
    val historyBackdrop = rememberAppBackdropBlurState()
    val settingsBackdrop = rememberAppBackdropBlurState()
    val backdrops = remember(homeBackdrop, historyBackdrop, settingsBackdrop) {
        listOf(homeBackdrop, historyBackdrop, settingsBackdrop)
    }
    val navPreview = remember { mutableStateOf<VisualSettings?>(null) }
    val publishNavPreview = remember(navPreview) { { settings: VisualSettings? -> navPreview.value = settings } }
    val scope = rememberCoroutineScope()
    val dark = isSaveDropDarkTheme(themeMode)
    val preferences = LocalVisualSettings.current
    val motion = preferences?.motionPreference ?: MotionPreference.FULL
    val reduceMotion = mochiReduceMotion()
    val overscrollSpec = remember(motion) {
        MochiOverscrollSpec(rubberBand = if (motion == MotionPreference.OFF) 0f else 0.48f)
    }
    val pageInMotion = remember(pager) { { pager.isScrollInProgress } }

    LaunchedEffect(viewModel) { viewModel.ensureHistoryLoaded() }
    LaunchedEffect(state, pager) {
        snapshotFlow { state.value.video?.id }.collect { videoId ->
            if (videoId != null && pager.currentPage != AppDestination.HOME.ordinal) {
                pager.scrollToPage(AppDestination.HOME.ordinal)
            }
        }
    }

    ProvideMochiOverscroll(spec = overscrollSpec) {
        val activePage = pager.currentPage
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .semantics { contentDescription = tr("SaveDrop, sección %1\$s", pages[activePage].label) },
        ) {
            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxSize(),
                key = { pages[it] },
            ) { page ->
                CompositionLocalProvider(
                    LocalChromeBackdrop provides backdrops[page],
                    LocalChromeInMotion provides pageInMotion,
                ) {
                    when (pages[page]) {
                        AppDestination.HOME -> SaveDropApp(state = state, viewModel = viewModel)
                        AppDestination.HISTORY -> HistoryScreen(
                            viewModel = viewModel,
                            darkTheme = dark,
                            onToggleTheme = viewModel::cycleTheme,
                        )
                        AppDestination.SETTINGS -> SettingsScreen(
                            themeMode = themeMode,
                            onThemeModeChanged = viewModel::setThemeMode,
                            viewModel = viewModel,
                            onGlassPreview = publishNavPreview,
                        )
                    }
                }
            }
            SaveDropNavigation(
                pager = pager,
                backdrops = backdrops,
                preview = navPreview,
                pageInMotion = pageInMotion,
                onSelect = { page ->
                    scope.launch {
                        if (reduceMotion) pager.scrollToPage(page) else pager.animateScrollToPage(page)
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun SaveDropNavigation(
    pager: PagerState,
    backdrops: List<LayerBackdrop>,
    preview: State<VisualSettings?>,
    pageInMotion: () -> Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier,
) {
    val active = pager.currentPage
    val persisted = LocalVisualSettings.current
    val settings = if (active == AppDestination.SETTINGS.ordinal) preview.value ?: persisted else persisted
    CompositionLocalProvider(
        LocalChromeInMotion provides pageInMotion,
        LocalBackdropBlurState provides backdrops[pager.settledPage],
        LocalVisualSettings provides settings,
    ) {
        ProductBottomNavigation(selected = active, onSelected = onSelect, modifier = modifier)
    }
}
