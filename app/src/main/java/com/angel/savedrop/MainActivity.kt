package com.angel.savedrop

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.SideEffect
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.angel.savedrop.ui.SaveDropApp
import com.angel.savedrop.ui.SaveDropViewModel
import com.angel.savedrop.ui.theme.SaveDropTheme
import com.angel.savedrop.ui.theme.isSaveDropDarkTheme

class MainActivity : ComponentActivity() {
    private val saveDropViewModel: SaveDropViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.isNavigationBarContrastEnforced = false

        setContent {
            val state = saveDropViewModel.uiState.collectAsStateWithLifecycle().value
            val isDark = isSaveDropDarkTheme(state.themeMode)

            SaveDropTheme(mode = state.themeMode) {
                val surfaceColor = MaterialTheme.colorScheme.surface.toArgb()
                val backgroundColor = MaterialTheme.colorScheme.background.toArgb()

                SideEffect {
                    window.statusBarColor = surfaceColor
                    window.navigationBarColor = backgroundColor
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !isDark
                        isAppearanceLightNavigationBars = !isDark
                    }
                }

                SaveDropApp(
                    state = state,
                    viewModel = saveDropViewModel,
                )
            }
        }
    }
}
