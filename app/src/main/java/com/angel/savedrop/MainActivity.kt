package com.angel.savedrop

import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.viewModels
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.runtime.SideEffect
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.angel.savedrop.ui.SaveDropBottomOverlayScreen
import com.angel.savedrop.ui.SaveDropContentScreen
import com.angel.savedrop.ui.SaveDropTopOverlayScreen
import com.angel.savedrop.ui.SaveDropViewModel
import com.angel.savedrop.ui.glass.LiveBackdropController
import com.angel.savedrop.ui.theme.SaveDropTheme
import com.angel.savedrop.ui.theme.isSaveDropDarkTheme

class MainActivity : ComponentActivity() {
    private val saveDropViewModel: SaveDropViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.isNavigationBarContrastEnforced = false

        val root = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }

        val contentView = ComposeView(this).apply {
            setViewCompositionStrategy(
                ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed,
            )
            setContent {
                val state = saveDropViewModel.uiState.collectAsStateWithLifecycle().value
                val isDark = isSaveDropDarkTheme(state.themeMode)
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !isDark
                        isAppearanceLightNavigationBars = !isDark
                    }
                }
                SaveDropTheme(mode = state.themeMode) {
                    SaveDropContentScreen(
                        state = state,
                        viewModel = saveDropViewModel,
                    )
                }
            }
        }

        val backdropController = LiveBackdropController(contentView, lifecycle)

        val topOverlayView = ComposeView(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            setViewCompositionStrategy(
                ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed,
            )
            setContent {
                val state = saveDropViewModel.uiState.collectAsStateWithLifecycle().value
                SaveDropTheme(mode = state.themeMode) {
                    SaveDropTopOverlayScreen(
                        state = state,
                        viewModel = saveDropViewModel,
                        backdropController = backdropController,
                    )
                }
            }
        }

        val bottomOverlayView = ComposeView(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            setViewCompositionStrategy(
                ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed,
            )
            setContent {
                val state = saveDropViewModel.uiState.collectAsStateWithLifecycle().value
                SaveDropTheme(mode = state.themeMode) {
                    SaveDropBottomOverlayScreen(
                        state = state,
                        viewModel = saveDropViewModel,
                        backdropController = backdropController,
                    )
                }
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
    }
}
