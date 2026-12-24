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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toArgb
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.angel.savedrop.ui.SaveDropApp
import com.angel.savedrop.ui.SaveDropViewModel
import com.angel.savedrop.ui.theme.SaveDropTheme
import com.angel.savedrop.ui.theme.isSaveDropDarkTheme

class MainActivity : ComponentActivity() {
    private val saveDropViewModel: SaveDropViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)

        splashScreen.setOnExitAnimationListener { provider ->
            val splashView = provider.view
            val iconView = provider.iconView
            val riseDistance = 10f * resources.displayMetrics.density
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
                    ObjectAnimator.ofFloat(iconView, View.SCALE_X, 1f, 1.07f),
                    ObjectAnimator.ofFloat(iconView, View.SCALE_Y, 1f, 1.07f),
                    ObjectAnimator.ofFloat(iconView, View.TRANSLATION_Y, 0f, -riseDistance),
                )
                duration = SPLASH_EXIT_DURATION_MS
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

        consumeSharedIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeSharedIntent(intent)
    }

    private fun consumeSharedIntent(incoming: Intent?) {
        if (incoming?.action != Intent.ACTION_SEND) return
        val mimeType = incoming.type
        if (mimeType != null && !mimeType.startsWith("text/", ignoreCase = true)) return

        val sharedText = incoming.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
            ?: incoming.clipData
                ?.takeIf { it.itemCount > 0 }
                ?.getItemAt(0)
                ?.coerceToText(this)
                ?.toString()
            ?: incoming.dataString

        if (!sharedText.isNullOrBlank()) {
            saveDropViewModel.handleSharedText(sharedText)
        } else {
            saveDropViewModel.showError("La aplicación no compartió un enlace de texto válido.")
        }

        // Evita procesar el mismo enlace otra vez al recrear la Activity.
        incoming.action = Intent.ACTION_MAIN
        incoming.removeExtra(Intent.EXTRA_TEXT)
        setIntent(incoming)
    }

    private companion object {
        const val SPLASH_EXIT_DURATION_MS = 300L
    }
}
