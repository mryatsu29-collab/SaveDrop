package com.angel.savedrop

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.animation.PathInterpolator
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.luminance
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.angel.savedrop.performance.DevicePerformance
import com.angel.savedrop.ui.SaveDropRoot
import com.angel.savedrop.ui.extractSharedText
import com.angel.savedrop.ui.SaveDropViewModel
import com.angel.savedrop.ui.theme.SaveDropTheme

class MainActivity : ComponentActivity() {
    private val saveDropViewModel: SaveDropViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)

        val performance = DevicePerformance.current(this)
        splashScreen.setOnExitAnimationListener { provider ->
            val splashView = provider.view
            val iconView = provider.iconView
            val riseDistance = 8f * resources.displayMetrics.density
            val easing = PathInterpolator(0.22f, 1f, 0.36f, 1f)

            var removed = false
            fun removeSplash() {
                if (!removed) {
                    removed = true
                    provider.remove()
                }
            }

            val animation = AnimatorSet().apply {
                playTogether(
                    ObjectAnimator.ofFloat(splashView, View.ALPHA, 1f, 0f),
                    ObjectAnimator.ofFloat(iconView, View.SCALE_X, 1f, 1.025f),
                    ObjectAnimator.ofFloat(iconView, View.SCALE_Y, 1f, 1.025f),
                    ObjectAnimator.ofFloat(iconView, View.TRANSLATION_Y, 0f, -riseDistance),
                )
                duration = if (performance.isMediaTek || performance.isLowRam) {
                    SPLASH_EXIT_MEDIATEK_MS
                } else {
                    SPLASH_EXIT_DURATION_MS
                }
                interpolator = easing
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        removeSplash()
                    }

                    override fun onAnimationCancel(animation: Animator) {
                        removeSplash()
                    }
                })
            }
            animation.start()
        }

        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.isNavigationBarContrastEnforced = false

        setContent {
            val state by saveDropViewModel.uiState.collectAsStateWithLifecycle()
            SaveDropTheme(mode = state.themeMode) {
                val surfaceColor = MaterialTheme.colorScheme.surface
                val useDarkSystemIcons = surfaceColor.luminance() > 0.5f

                DisposableEffect(useDarkSystemIcons) {
                    window.statusBarColor = android.graphics.Color.TRANSPARENT
                    window.navigationBarColor = android.graphics.Color.TRANSPARENT
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = useDarkSystemIcons
                        isAppearanceLightNavigationBars = useDarkSystemIcons
                    }
                    onDispose { }
                }

                SaveDropRoot(
                    state = state,
                    viewModel = saveDropViewModel,
                )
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

    private companion object {
        const val SPLASH_EXIT_DURATION_MS = 260L
        const val SPLASH_EXIT_MEDIATEK_MS = 220L
    }
}
