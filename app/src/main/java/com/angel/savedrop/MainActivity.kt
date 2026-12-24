package com.angel.savedrop

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.angel.savedrop.ui.SaveDropScreen
import com.angel.savedrop.ui.SaveDropViewModel
import com.angel.savedrop.ui.theme.SaveDropTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        setContent {
            val saveDropViewModel: SaveDropViewModel = viewModel()
            val state = saveDropViewModel.uiState.collectAsStateWithLifecycle().value

            SaveDropTheme(mode = state.themeMode) {
                SaveDropScreen(
                    state = state,
                    viewModel = saveDropViewModel,
                )
            }
        }
    }
}
