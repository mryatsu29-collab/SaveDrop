package com.angel.savedrop.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.PowerManager
import android.os.Process
import android.view.FrameMetrics
import android.view.Window
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.core.content.ContextCompat
import com.angel.savedrop.performance.DevicePerformance
import com.angel.savedrop.performance.DeviceTier

/** Stable public preference names retain compatibility with older installations. */
internal enum class LiquidGlassQuality { AUTO, POWER_SAVER, BALANCED, HIGH, ULTRA }

internal data class GlassBudget(
    val blurCap: Float, val lens: Float, val curve: Float, val rim: Float,
    val dispersion: Float, val detail: Float, val light: Float, val glowRings: Int,
)

internal fun glassBudget(quality: LiquidGlassQuality): GlassBudget = when (quality) {
    LiquidGlassQuality.POWER_SAVER -> GlassBudget(0f, 0f, 0f, 0.07f, 0f, 0f, 0.42f, 3)
    LiquidGlassQuality.BALANCED -> GlassBudget(8f, 0.28f, 0.32f, 0.18f, 0f, 1f, 0.70f, 5)
    LiquidGlassQuality.HIGH, LiquidGlassQuality.AUTO -> GlassBudget(12f, 0.42f, 0.46f, 0.24f, 0.12f, 2f, 0.88f, 7)
    LiquidGlassQuality.ULTRA -> GlassBudget(16f, 0.52f, 0.58f, 0.30f, 0.20f, 3f, 1f, 9)
}

internal fun qualityCeiling(api: Int, lowRam: Boolean, tier: DeviceTier): LiquidGlassQuality = when {
    api < 31 || lowRam -> LiquidGlassQuality.POWER_SAVER
    api < 33 || tier == DeviceTier.LOW -> LiquidGlassQuality.BALANCED
    tier == DeviceTier.HIGH -> LiquidGlassQuality.ULTRA
    else -> LiquidGlassQuality.HIGH
}

/** Manual profiles keep their fidelity; only platform limits and critical heat override them. */
internal fun resolveGlassQuality(
    requested: LiquidGlassQuality, adaptive: LiquidGlassQuality,
    api: Int, lowRam: Boolean, tier: DeviceTier,
    saving: Boolean, thermal: Int, reduceEffects: Boolean,
): LiquidGlassQuality {
    val capability = when {
        api < 31 -> LiquidGlassQuality.POWER_SAVER
        api < 33 || lowRam -> LiquidGlassQuality.BALANCED
        else -> LiquidGlassQuality.ULTRA
    }
    val automatic = requested == LiquidGlassQuality.AUTO
    val profile = if (automatic) adaptive else requested
    val cap = when {
        thermal >= PowerManager.THERMAL_STATUS_CRITICAL -> LiquidGlassQuality.BALANCED
        reduceEffects -> LiquidGlassQuality.BALANCED
        automatic && thermal >= PowerManager.THERMAL_STATUS_SEVERE -> LiquidGlassQuality.BALANCED
        automatic && (saving || thermal >= PowerManager.THERMAL_STATUS_MODERATE) -> LiquidGlassQuality.BALANCED
        automatic -> qualityCeiling(api, lowRam, tier)
        else -> capability
    }
    return LiquidGlassQuality.entries[minOf(profile.ordinal, cap.ordinal, capability.ordinal)]
}

/** Automatic only: two bad windows to downshift; eight clean windows to recover.
 * Actual window frame metrics, not an always-running synthetic frame loop.
 */
internal class GlassQualityGovernor(private val ceiling: LiquidGlassQuality) {
    var quality = if (ceiling == LiquidGlassQuality.ULTRA) LiquidGlassQuality.HIGH else ceiling
        private set
    private var frames = 0
    private var missed = 0
    private var badWindows = 0
    private var goodWindows = 0
    fun sample(durationNanos: Long, budgetNanos: Long): LiquidGlassQuality {
        if (durationNanos <= 0 || budgetNanos <= 0) return quality
        frames++
        if (durationNanos > budgetNanos * 1.20) missed++
        if (frames < 120) return quality
        val ratio = missed.toFloat() / frames
        frames = 0; missed = 0
        if (ratio > 0.12f) { badWindows++; goodWindows = 0 }
        else if (ratio < 0.025f) { goodWindows++; badWindows = 0 }
        else { goodWindows = 0; badWindows = 0 }
        if (badWindows >= 2) {
            quality = LiquidGlassQuality.entries[(quality.ordinal - 1).coerceAtLeast(1)]
            badWindows = 0
        } else if (goodWindows >= 8) {
            quality = LiquidGlassQuality.entries[(quality.ordinal + 1).coerceAtMost(ceiling.ordinal)]
            goodWindows = 0
        }
        return quality
    }
    fun resetWindow() { frames = 0; missed = 0; badWindows = 0; goodWindows = 0 }
}

internal val LocalGlassQuality = compositionLocalOf { LiquidGlassQuality.BALANCED }

private fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.takeUnless { it === this }?.activity()
    else -> null
}

@Composable
internal fun rememberEffectiveGlassQuality(settings: VisualSettings): LiquidGlassQuality {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val window = context.activity()?.window
    val device = remember { DevicePerformance.current(context) }
    val ceiling = qualityCeiling(Build.VERSION.SDK_INT, device.isLowRam, device.tier)
    val governor = remember(ceiling) { GlassQualityGovernor(ceiling) }
    var adaptive by remember(governor) { mutableStateOf(governor.quality) }
    val power = remember(context) { context.getSystemService(PowerManager::class.java) }
    var saving by remember { mutableStateOf(power?.isPowerSaveMode == true) }
    var thermal by remember { mutableIntStateOf(power?.currentThermalStatus ?: PowerManager.THERMAL_STATUS_NONE) }
    val refreshHz = remember(window) {
        window?.decorView?.display?.refreshRate?.coerceAtLeast(30f) ?: 60f
    }
    DisposableEffect(lifecycle, window, settings.quality, refreshHz) {
        var attached = false
        var metricsThread: HandlerThread? = null
        val listener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
            if (metrics.getMetric(FrameMetrics.FIRST_DRAW_FRAME) == 0L) {
                val deadline = if (Build.VERSION.SDK_INT >= 31) metrics.getMetric(FrameMetrics.DEADLINE) else 0L
                val budget = deadline.takeIf { it > 0L } ?: (1_000_000_000.0 / refreshHz).toLong()
                val previous = governor.quality
                val next = governor.sample(metrics.getMetric(FrameMetrics.TOTAL_DURATION), budget)
                if (next != previous) {
                    context.mainExecutor.execute { adaptive = next }
                }
            }
        }
        fun sync() {
            val active = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                settings.quality == LiquidGlassQuality.AUTO &&
                ceiling != LiquidGlassQuality.POWER_SAVER && window != null
            if (active && !attached) {
                governor.resetWindow()
                val thread = metricsThread ?: HandlerThread(
                    "savedrop-frame-metrics",
                    Process.THREAD_PRIORITY_BACKGROUND,
                ).apply { start() }.also { metricsThread = it }
                val attachedOk = runCatching {
                    window?.addOnFrameMetricsAvailableListener(listener, Handler(thread.looper))
                }.isSuccess
                if (attachedOk) attached = true
            } else if (!active && attached) {
                runCatching { window?.removeOnFrameMetricsAvailableListener(listener) }
                attached = false
            }
        }
        val observer = LifecycleEventObserver { _, _ -> sync() }
        lifecycle.addObserver(observer); sync()
        onDispose {
            lifecycle.removeObserver(observer)
            if (attached) runCatching { window?.removeOnFrameMetricsAvailableListener(listener) }
            metricsThread?.quitSafely()
        }
    }
    DisposableEffect(power, context) {
        if (power == null) return@DisposableEffect onDispose { }
        val thermalListener = PowerManager.OnThermalStatusChangedListener { thermal = it }
        power.addThermalStatusListener(context.mainExecutor, thermalListener)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) { saving = power.isPowerSaveMode }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { power.removeThermalStatusListener(thermalListener); context.unregisterReceiver(receiver) }
    }
    return resolveGlassQuality(settings.quality, adaptive, Build.VERSION.SDK_INT, device.isLowRam,
        device.tier, saving, thermal, settings.reduceEffects)
}
