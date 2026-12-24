package com.angel.savedrop

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.graphics.luminance
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.splashscreen.SplashScreenViewProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.angel.savedrop.performance.DevicePerformance
import com.angel.savedrop.ui.SaveDropRoot
import com.angel.savedrop.ui.OnboardingHost
import com.angel.savedrop.ui.extractSharedText
import com.angel.savedrop.ui.SaveDropViewModel
import com.angel.savedrop.ui.motion.MotionTokens
import com.angel.savedrop.ui.motion.motionTween
import com.angel.savedrop.ui.motion.runMotion
import com.angel.savedrop.ui.theme.SaveDropTheme

class MainActivity : ComponentActivity() {
    private val saveDropViewModel: SaveDropViewModel by viewModels()
    private var splashExitProvider by mutableStateOf<SplashScreenViewProvider?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)

        val performance = DevicePerformance.current(this)
        splashScreen.setOnExitAnimationListener { provider ->
            splashExitProvider = provider
        }

        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            @Suppress("DEPRECATION")
            window.isNavigationBarContrastEnforced = false
        }

        setContent {
            val state = saveDropViewModel.uiState.collectAsStateWithLifecycle()
            val themeMode by remember(state) {
                derivedStateOf(structuralEqualityPolicy()) { state.value.themeMode }
            }
            val bypassOnboarding by remember(state) {
                derivedStateOf(structuralEqualityPolicy()) {
                    val current = state.value
                    current.isLoading || current.video != null
                }
            }
            val activeSplashProvider = splashExitProvider

            LaunchedEffect(activeSplashProvider) {
                val provider = activeSplashProvider ?: return@LaunchedEffect
                val splashView = provider.view
                val iconView: View? = runCatching { provider.iconView }.getOrNull()
                val riseDistance = 8f * resources.displayMetrics.density
                val duration = if (performance.isMediaTek || performance.isLowRam) {
                    MotionTokens.Standard
                } else {
                    250
                }

                try {
                    runMotion(
                        context = this@MainActivity,
                        from = 0f,
                        to = 1f,
                        spec = motionTween(
                            durationMillis = duration,
                            easing = MotionTokens.EmphasizedEasing,
                        ),
                    ) { progress ->
                        val fraction = progress.coerceIn(0f, 1f)
                        splashView.alpha = 1f - fraction
                        val scale = 1f + (0.025f * fraction)
                        iconView?.scaleX = scale
                        iconView?.scaleY = scale
                        iconView?.translationY = -riseDistance * fraction
                    }
                } finally {
                    provider.remove()
                    if (splashExitProvider === provider) splashExitProvider = null
                }
            }

            SaveDropTheme(mode = themeMode) {
                val surfaceColor = MaterialTheme.colorScheme.surface
                val useDarkSystemIcons = surfaceColor.luminance() > 0.5f

                DisposableEffect(useDarkSystemIcons) {
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                        @Suppress("DEPRECATION")
                        window.statusBarColor = android.graphics.Color.TRANSPARENT
                        @Suppress("DEPRECATION")
                        window.navigationBarColor = android.graphics.Color.TRANSPARENT
                    }
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = useDarkSystemIcons
                        isAppearanceLightNavigationBars = useDarkSystemIcons
                    }
                    onDispose { }
                }

                com.angel.savedrop.environment.VariantHost(saveDropViewModel) {
                    OnboardingHost(bypass = bypassOnboarding) {
                        SaveDropRoot(
                            themeMode = themeMode,
                            state = state,
                            viewModel = saveDropViewModel,
                        )
                    }
                }
            }
        }

        consumeSharedIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeSharedIntent(intent)
    }

    private fun consumeSharedIntent(incoming: Intent?) {
        if (incoming?.action != Intent.ACTION_SEND &&
            incoming?.action != Intent.ACTION_SEND_MULTIPLE
        ) {
            return
        }

        val sharedText = extractSharedText(incoming)

        if (!sharedText.isNullOrBlank()) {
            saveDropViewModel.handleSharedText(sharedText)
        } else {
            saveDropViewModel.showError("La aplicación no compartió un enlace de texto válido.")
        }

        // Evita procesar el mismo enlace otra vez al recrear la Activity.
        incoming.action = Intent.ACTION_MAIN
        incoming.removeExtra(Intent.EXTRA_TEXT)
        incoming.removeExtra(Intent.EXTRA_HTML_TEXT)
        incoming.removeExtra(Intent.EXTRA_SUBJECT)
        incoming.clipData = null
        incoming.data = null
        setIntent(incoming)
    }

}
