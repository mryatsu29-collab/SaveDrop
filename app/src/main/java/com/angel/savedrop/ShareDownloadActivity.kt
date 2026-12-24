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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.luminance
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.angel.savedrop.performance.DevicePerformance
import com.angel.savedrop.ui.QuickShareSheet
import com.angel.savedrop.ui.SaveDropViewModel
import com.angel.savedrop.ui.extractSharedText
import com.angel.savedrop.ui.theme.SaveDropTheme
import java.util.function.Consumer

/**
 * Lightweight translucent entry point shown from Android's Share sheet.
 * It keeps the source app visible behind a native SaveDrop panel and never needs overlay permission.
 */
class ShareDownloadActivity : ComponentActivity() {
    private val viewModel: SaveDropViewModel by viewModels()
    private var sharedText: String? = null
    private var shareRequestId by mutableIntStateOf(0)
    private var crossWindowBlurEnabled by mutableStateOf(false)
    private var crossWindowBlurListener: Consumer<Boolean>? = null
    private var appliedBlurRadiusPx = Int.MIN_VALUE

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        configureWindow()
        sharedText = savedInstanceState?.getString(STATE_SHARED_TEXT)
        if (savedInstanceState == null) {
            consumeShareIntent(intent)
        } else if (viewModel.uiState.value.url.isBlank()) {
            // On a normal rotation the ViewModel already owns the analysis. After process death,
            // restore it once from the bounded text saved by this Activity.
            val restoredText = sharedText ?: extractSharedText(intent)
            if (restoredText.isNullOrBlank()) {
                viewModel.showError("No se encontró un enlace válido en el contenido compartido.")
            } else {
                sharedText = restoredText
                viewModel.handleSharedText(restoredText)
            }
        }

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            SaveDropTheme(mode = state.themeMode) {
                val useDarkSystemIcons = MaterialTheme.colorScheme.surface.luminance() > 0.5f

                DisposableEffect(useDarkSystemIcons) {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = useDarkSystemIcons
                        isAppearanceLightNavigationBars = useDarkSystemIcons
                    }
                    onDispose { }
                }

                key(shareRequestId) {
                    QuickShareSheet(
                        state = state,
                        viewModel = viewModel,
                        backgroundBlurAvailable = crossWindowBlurEnabled,
                        onDismiss = ::finish,
                        onOpenFullApp = ::openFullApp,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeShareIntent(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(STATE_SHARED_TEXT, sharedText)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            crossWindowBlurListener?.let(windowManager::removeCrossWindowBlurEnabledListener)
        }
        crossWindowBlurListener = null
        super.onDestroy()
    }

    private fun configureWindow() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.setBackgroundDrawableResource(android.R.color.transparent)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        window.isNavigationBarContrastEnforced = false
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val listener = Consumer<Boolean> { enabled ->
                crossWindowBlurEnabled = enabled
                applyCrossWindowBlur(enabled)
            }
            crossWindowBlurListener = listener
            crossWindowBlurEnabled = windowManager.isCrossWindowBlurEnabled
            applyCrossWindowBlur(crossWindowBlurEnabled)
            windowManager.addCrossWindowBlurEnabledListener(mainExecutor, listener)
        }
    }

    private fun applyCrossWindowBlur(enabled: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val profile = DevicePerformance.current(this)
        val radiusDp = if (profile.isLowRam) 14f else 20f
        val radiusPx = if (enabled) {
            (radiusDp * resources.displayMetrics.density).toInt()
        } else {
            0
        }
        if (appliedBlurRadiusPx == radiusPx) return
        appliedBlurRadiusPx = radiusPx

        if (enabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        }
        window.attributes = window.attributes.apply {
            blurBehindRadius = radiusPx
        }
    }

    private fun consumeShareIntent(incoming: Intent?) {
        val text = extractSharedText(incoming)
        sharedText = text
        shareRequestId++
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
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        startActivity(intent)
        finish()
    }

    private companion object {
        const val STATE_SHARED_TEXT = "shared_text"
    }
}
