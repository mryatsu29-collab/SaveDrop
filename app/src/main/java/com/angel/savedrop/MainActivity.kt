package com.angel.savedrop

import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.angel.savedrop.data.ThemeMode
import com.angel.savedrop.performance.GlassQuality
import com.angel.savedrop.performance.VisualCapabilitiesMonitor
import com.angel.savedrop.ui.SaveDropBottomOverlayScreen
import com.angel.savedrop.ui.SaveDropContentScreen
import com.angel.savedrop.ui.SaveDropTopOverlayScreen
import com.angel.savedrop.ui.SaveDropViewModel
import com.angel.savedrop.ui.glass.BackdropContentTracker
import com.angel.savedrop.ui.glass.LiveBackdropController
import com.angel.savedrop.ui.theme.SaveDropTheme
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val saveDropViewModel: SaveDropViewModel by viewModels()
    private lateinit var visualCapabilities: VisualCapabilitiesMonitor

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        window.isStatusBarContrastEnforced = false
        window.isNavigationBarContrastEnforced = false

        visualCapabilities = VisualCapabilitiesMonitor(this)
        lifecycle.addObserver(visualCapabilities)

        val root = FrameLayout(this).apply {
            clipChildren = false
            clipToPadding = false
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }

        val backdropTracker = BackdropContentTracker()

        val contentView = composeView {
            val state by saveDropViewModel.uiState.collectAsStateWithLifecycle()
            val capabilities by visualCapabilities.state.collectAsStateWithLifecycle()
            SaveDropTheme(
                mode = state.themeMode,
                motionEnabled = capabilities.motionEnabled,
            ) {
                SaveDropContentScreen(
                    state = state,
                    capabilities = capabilities,
                    viewModel = saveDropViewModel,
                    backdropTracker = backdropTracker,
                )
            }
        }

        val backdropController = LiveBackdropController(contentView, lifecycle, backdropTracker)

        val topOverlayView = composeView(transparent = true) {
            val state by saveDropViewModel.uiState.collectAsStateWithLifecycle()
            val capabilities by visualCapabilities.state.collectAsStateWithLifecycle()
            SaveDropTheme(
                mode = state.themeMode,
                motionEnabled = capabilities.motionEnabled,
            ) {
                SaveDropTopOverlayScreen(
                    state = state,
                    capabilities = capabilities,
                    viewModel = saveDropViewModel,
                    backdropController = backdropController,
                )
            }
        }

        val bottomOverlayView = composeView(transparent = true) {
            val state by saveDropViewModel.uiState.collectAsStateWithLifecycle()
            val capabilities by visualCapabilities.state.collectAsStateWithLifecycle()
            SaveDropTheme(
                mode = state.themeMode,
                motionEnabled = capabilities.motionEnabled,
            ) {
                SaveDropBottomOverlayScreen(
                    state = state,
                    capabilities = capabilities,
                    viewModel = saveDropViewModel,
                    backdropController = backdropController,
                )
            }
        }

        root.addView(
            contentView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        root.addView(
            topOverlayView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP,
            ),
        )
        root.addView(
            bottomOverlayView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM,
            ),
        )

        setContentView(root)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(saveDropViewModel.uiState, visualCapabilities.state) { state, capabilities ->
                    state.themeMode to capabilities
                }.collect { (themeMode, capabilities) ->
                    backdropController.setMotionEnabled(
                        enabled = capabilities.sensorMotionEnabled,
                        highRate = capabilities.glassQuality == GlassQuality.REFRACTIVE_HIGH,
                    )
                    updateSystemBarAppearance(resolveDarkTheme(themeMode))
                }
            }
        }
    }

    private fun composeView(
        transparent: Boolean = false,
        content: @androidx.compose.runtime.Composable () -> Unit,
    ): ComposeView {
        return ComposeView(this).apply {
            if (transparent) setBackgroundColor(Color.TRANSPARENT)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent(content)
        }
    }

    private fun resolveDarkTheme(mode: ThemeMode): Boolean {
        return when (mode) {
            ThemeMode.DARK -> true
            ThemeMode.LIGHT -> false
            ThemeMode.SYSTEM -> {
                resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
                    Configuration.UI_MODE_NIGHT_YES
            }
        }
    }

    private fun updateSystemBarAppearance(isDark: Boolean) {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !isDark
            isAppearanceLightNavigationBars = !isDark
        }
    }
}
