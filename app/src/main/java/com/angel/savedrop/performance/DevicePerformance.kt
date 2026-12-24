@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.angel.savedrop.performance

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * Conservative runtime tuning for heterogeneous Android hardware.
 *
 * MediaTek devices commonly combine performance and efficiency cores, so SaveDrop limits
 * concurrent network/bitmap work and avoids large temporary buffers. The same safeguards are
 * also applied to any low-memory device; no feature is disabled based solely on the SoC brand.
 */
data class DevicePerformanceProfile(
    val isMediaTek: Boolean,
    val isLowRam: Boolean,
    val memoryClassMb: Int,
    val cpuCores: Int,
    val tier: DeviceTier,
    val networkParallelism: Int,
    val imageParallelism: Int,
    val maxParallelDownloads: Int,
    val imageCacheKb: Int,
    val preferRgb565Images: Boolean,
    val maxImageBytes: Int,
    val downloadBufferBytes: Int,
    val downloadProgressStep: Int,
    val downloadProgressIntervalMs: Long,
    val notificationProgressStep: Int,
    val notificationProgressIntervalMs: Long,
    val playerMinBufferMs: Int,
    val playerMaxBufferMs: Int,
    val playerStartBufferMs: Int,
    val playerRebufferMs: Int,
    val playerProgressIntervalMs: Long,
    val playerIdleProgressIntervalMs: Long,
    val motionDurationScale: Float,
    val pressSpringDamping: Float,
    val pressSpringStiffness: Float,
)

enum class DeviceTier {
    LOW,
    BALANCED,
    HIGH,
}

object DevicePerformance {
    @Volatile
    private var cachedProfile: DevicePerformanceProfile? = null

    fun initialize(context: Context): DevicePerformanceProfile {
        cachedProfile?.let { return it }
        return synchronized(this) {
            cachedProfile ?: detect(context.applicationContext).also { cachedProfile = it }
        }
    }

    fun current(context: Context): DevicePerformanceProfile = initialize(context)

    /** Safe fallback for objects initialized before Application.onCreate. */
    val current: DevicePerformanceProfile
        get() = cachedProfile ?: fallbackProfile()

    val networkDispatcher: CoroutineDispatcher by lazy {
        Dispatchers.IO.limitedParallelism(current.networkParallelism)
    }

    val imageDispatcher: CoroutineDispatcher by lazy {
        Dispatchers.IO.limitedParallelism(current.imageParallelism)
    }

    val downloadDispatcher: CoroutineDispatcher by lazy {
        Dispatchers.IO.limitedParallelism(current.maxParallelDownloads)
    }

    private fun detect(context: Context): DevicePerformanceProfile {
        val activityManager = context.getSystemService(ActivityManager::class.java)
        val isLowRam = activityManager?.isLowRamDevice == true
        val memoryClassMb = activityManager?.memoryClass?.coerceAtLeast(64)
            ?: fallbackMemoryClassMb()
        val cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val isMediaTek = detectMediaTek()

        val tier = when {
            isLowRam || memoryClassMb <= 192 || cpuCores <= 4 -> DeviceTier.LOW
            memoryClassMb >= 512 && cpuCores >= 8 -> DeviceTier.HIGH
            else -> DeviceTier.BALANCED
        }

        return buildProfile(
            isMediaTek = isMediaTek,
            isLowRam = isLowRam,
            memoryClassMb = memoryClassMb,
            cpuCores = cpuCores,
            tier = tier,
        )
    }

    private fun fallbackProfile(): DevicePerformanceProfile {
        val cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val memoryClassMb = fallbackMemoryClassMb()
        val tier = when {
            memoryClassMb <= 192 || cpuCores <= 4 -> DeviceTier.LOW
            memoryClassMb >= 512 && cpuCores >= 8 -> DeviceTier.HIGH
            else -> DeviceTier.BALANCED
        }
        return buildProfile(
            isMediaTek = detectMediaTek(),
            isLowRam = false,
            memoryClassMb = memoryClassMb,
            cpuCores = cpuCores,
            tier = tier,
        )
    }

    private fun buildProfile(
        isMediaTek: Boolean,
        isLowRam: Boolean,
        memoryClassMb: Int,
        cpuCores: Int,
        tier: DeviceTier,
    ): DevicePerformanceProfile {
        val networkParallelism = when {
            tier == DeviceTier.LOW -> 2
            isMediaTek -> 3
            else -> 4
        }
        val imageParallelism = when {
            tier == DeviceTier.LOW -> 2
            isMediaTek -> 2
            else -> 3
        }
        val maxParallelDownloads = when {
            tier == DeviceTier.LOW -> 2
            isMediaTek -> 3
            else -> 4
        }

        val runtimeCacheKb = (Runtime.getRuntime().maxMemory() / 1024L / if (isMediaTek) 12L else 10L)
        val cacheCeilingKb = when (tier) {
            DeviceTier.LOW -> 12 * 1024
            DeviceTier.BALANCED -> if (isMediaTek) 18 * 1024 else 20 * 1024
            DeviceTier.HIGH -> 24 * 1024
        }
        val imageCacheKb = runtimeCacheKb.coerceIn(6 * 1024L, cacheCeilingKb.toLong()).toInt()

        val downloadBuffer = when {
            tier == DeviceTier.LOW -> 64 * 1024
            isMediaTek -> 96 * 1024
            else -> 128 * 1024
        }

        val playerMaxBuffer = when {
            tier == DeviceTier.LOW -> 12_000
            isMediaTek -> 16_000
            else -> 20_000
        }

        return DevicePerformanceProfile(
            isMediaTek = isMediaTek,
            isLowRam = isLowRam,
            memoryClassMb = memoryClassMb,
            cpuCores = cpuCores,
            tier = tier,
            networkParallelism = networkParallelism,
            imageParallelism = imageParallelism,
            maxParallelDownloads = maxParallelDownloads,
            imageCacheKb = imageCacheKb,
            preferRgb565Images = isLowRam,
            maxImageBytes = if (tier == DeviceTier.LOW) 8 * 1024 * 1024 else 12 * 1024 * 1024,
            downloadBufferBytes = downloadBuffer,
            downloadProgressStep = if (isMediaTek || tier == DeviceTier.LOW) 4 else 3,
            downloadProgressIntervalMs = if (isMediaTek || tier == DeviceTier.LOW) 750L else 500L,
            notificationProgressStep = if (isMediaTek || tier == DeviceTier.LOW) 5 else 4,
            notificationProgressIntervalMs = if (isMediaTek || tier == DeviceTier.LOW) 1_000L else 750L,
            playerMinBufferMs = if (tier == DeviceTier.LOW) 2_500 else 3_000,
            playerMaxBufferMs = playerMaxBuffer,
            playerStartBufferMs = if (isMediaTek) 850 else 700,
            playerRebufferMs = if (isMediaTek) 1_450 else 1_200,
            playerProgressIntervalMs = when {
                tier == DeviceTier.LOW -> 800L
                isMediaTek -> 700L
                else -> 600L
            },
            playerIdleProgressIntervalMs = if (tier == DeviceTier.LOW) 2_000L else 1_500L,
            motionDurationScale = when {
                tier == DeviceTier.LOW -> 0.90f
                isMediaTek -> 0.95f
                else -> 1f
            },
            pressSpringDamping = if (isMediaTek || tier == DeviceTier.LOW) 0.94f else 0.9f,
            pressSpringStiffness = if (isMediaTek || tier == DeviceTier.LOW) 560f else 500f,
        )
    }

    private fun detectMediaTek(): Boolean {
        val values = buildList {
            add(Build.HARDWARE)
            add(Build.BOARD)
            add(Build.DEVICE)
            add(Build.PRODUCT)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Build.SOC_MANUFACTURER)
                add(Build.SOC_MODEL)
            }
        }.joinToString(" ").lowercase()

        return values.contains("mediatek") ||
            values.contains("dimensity") ||
            MEDIA_TEK_HARDWARE_PATTERN.containsMatchIn(values)
    }

    private fun fallbackMemoryClassMb(): Int {
        return (Runtime.getRuntime().maxMemory() / (1024L * 1024L))
            .toInt()
            .coerceAtLeast(64)
    }

    private val MEDIA_TEK_HARDWARE_PATTERN = Regex("(?:^|[\\s_-])mt\\d{4,6}(?:$|[\\s_-])")
}
