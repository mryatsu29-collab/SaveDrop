package com.angel.savedrop

import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.luminance
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.angel.savedrop.ui.QuickShareSheet
import com.angel.savedrop.ui.SaveDropViewModel
import com.angel.savedrop.ui.extractSharedText
import com.angel.savedrop.ui.theme.SaveDropTheme

/**
 * Lightweight translucent entry point shown from Android's Share sheet.
 * It keeps the source app visible behind a native SaveDrop panel and never needs overlay permission.
 */
class ShareDownloadActivity : ComponentActivity() {
    private val viewModel: SaveDropViewModel by viewModels()
    private var sharedText: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.setBackgroundDrawableResource(android.R.color.transparent)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        window.isNavigationBarContrastEnforced = false
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val density = resources.displayMetrics.density
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes = window.attributes.apply {
                blurBehindRadius = (26f * density).toInt()
            }
            window.setBackgroundBlurRadius((38f * density).toInt())
        }

        consumeShareIntent(intent)

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            SaveDropTheme(mode = state.themeMode) {
                val useDarkSystemIcons = MaterialTheme.colorScheme.surface.luminance() > 0.5f

                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = useDarkSystemIcons
                        isAppearanceLightNavigationBars = useDarkSystemIcons
                    }
                }

                QuickShareSheet(
                    state = state,
                    viewModel = viewModel,
                    onDismiss = ::finish,
                    onOpenFullApp = ::openFullApp,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeShareIntent(intent)
    }

    private fun consumeShareIntent(incoming: Intent?) {
        val text = extractSharedText(this, incoming)
        sharedText = text
        if (text.isNullOrBlank()) {
            viewModel.showError("No se encontró un enlace válido en el contenido compartido.")
        } else {
            viewModel.handleSharedText(text)
        }
    }

    private fun openFullApp() {
        val intent = Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_SEND
            type = "text/plain"
            sharedText?.let { putExtra(Intent.EXTRA_TEXT, it) }
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        startActivity(intent)
        finish()
    }
}
