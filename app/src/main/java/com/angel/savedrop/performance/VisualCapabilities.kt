package com.angel.savedrop.performance

import android.animation.ValueAnimator
import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class GlassQuality {
    REFRACTIVE_HIGH,
    REFRACTIVE_BALANCED,
    LIVE_BLUR,
    STATIC,
}

data class VisualCapabilities(
    val glassQuality: GlassQuality,
    val motionEnabled: Boolean,
    val ambientMotionEnabled: Boolean,
    val sensorMotionEnabled: Boolean,
    val frameIntervalNanos: Long,
    val shaderSampleQuality: Float,
)

class VisualCapabilitiesMonitor(context: Context) : DefaultLifecycleObserver {
    private val appContext = context.applicationContext
    private val activityManager = appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    private val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as PowerManager
    private var receiverRegistered = false

    private val _state = MutableStateFlow(resolveCapabilities())
    val state: StateFlow<VisualCapabilities> = _state.asStateFlow()

    private val powerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refresh()
        }
    }

    override fun onStart(owner: LifecycleOwner) {
        if (!receiverRegistered) {
            ContextCompat.registerReceiver(
                appContext,
                powerReceiver,
                IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            receiverRegistered = true
        }
        refresh()
    }

    override fun onResume(owner: LifecycleOwner) {
        refresh()
    }

    override fun onStop(owner: LifecycleOwner) {
        if (receiverRegistered) {
            appContext.unregisterReceiver(powerReceiver)
            receiverRegistered = false
        }
    }

    override fun onDestroy(owner: LifecycleOwner) {
        if (receiverRegistered) {
            appContext.unregisterReceiver(powerReceiver)
            receiverRegistered = false
        }
    }

    private fun refresh() {
        _state.value = resolveCapabilities()
    }

    private fun resolveCapabilities(): VisualCapabilities {
        val lowRam = activityManager.isLowRamDevice
        val powerSave = powerManager.isPowerSaveMode
        val animationsAllowed = ValueAnimator.areAnimatorsEnabled()
        val motionEnabled = animationsAllowed && !powerSave

        val quality = when {
            powerSave -> GlassQuality.STATIC
            Build.VERSION.SDK_INT < 31 -> GlassQuality.STATIC
            lowRam -> GlassQuality.LIVE_BLUR
            Build.VERSION.SDK_INT < 33 -> GlassQuality.LIVE_BLUR
            !animationsAllowed -> GlassQuality.REFRACTIVE_BALANCED
            else -> GlassQuality.REFRACTIVE_HIGH
        }

        val frameInterval = when {
            !motionEnabled -> 50_000_000L
            quality == GlassQuality.REFRACTIVE_HIGH -> 16_666_667L
            quality == GlassQuality.REFRACTIVE_BALANCED -> 33_333_333L
            quality == GlassQuality.LIVE_BLUR -> 33_333_333L
            else -> 50_000_000L
        }

        return VisualCapabilities(
            glassQuality = quality,
            motionEnabled = motionEnabled,
            ambientMotionEnabled = motionEnabled && !lowRam,
            sensorMotionEnabled = motionEnabled && !lowRam && quality != GlassQuality.STATIC,
            frameIntervalNanos = frameInterval,
            shaderSampleQuality = if (quality == GlassQuality.REFRACTIVE_HIGH) 1f else 0f,
        )
    }
}
