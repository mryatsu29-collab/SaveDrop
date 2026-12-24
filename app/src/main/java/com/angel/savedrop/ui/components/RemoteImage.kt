package com.angel.savedrop.ui.components

import android.content.ComponentCallbacks2
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import com.angel.savedrop.data.NetworkDefaults
import com.angel.savedrop.performance.DevicePerformance
import com.angel.savedrop.ui.motion.motionTween
import com.angel.savedrop.ui.motion.rememberMotionFloatAsState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.ByteArrayOutputStream
import java.net.URI
import java.net.URL
import kotlin.math.max

private object BitmapMemoryCache {
    private val cache = object : LruCache<String, Bitmap>(DevicePerformance.current.imageCacheKb) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return max(1, value.allocationByteCount / 1024)
        }
    }

    fun get(key: String): Bitmap? = cache.get(key)

    fun put(key: String, bitmap: Bitmap) {
        if (bitmap.allocationByteCount / 1024 <= cache.maxSize()) {
            cache.put(key, bitmap)
        }
    }

    fun trimToHalf() {
        cache.trimToSize((cache.maxSize() / 2).coerceAtLeast(1))
    }

    fun clear() = cache.evictAll()
}

/** Public hook used by the Application when Android reports memory pressure. */
object RemoteImageCacheController {
    fun onTrimMemory(level: Int) {
        when (level) {
            ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL,
            ComponentCallbacks2.TRIM_MEMORY_COMPLETE,
            -> clear()

            ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW,
            ComponentCallbacks2.TRIM_MEMORY_BACKGROUND,
            ComponentCallbacks2.TRIM_MEMORY_MODERATE,
            -> BitmapMemoryCache.trimToHalf()
        }
    }

    fun clear() = BitmapMemoryCache.clear()
}

/** Coalesces equal network requests so the cover, history and player share one bitmap request. */
private object RemoteImageLoader {
    private val scope = CoroutineScope(SupervisorJob() + DevicePerformance.imageDispatcher)
    private val networkPermits = Semaphore(DevicePerformance.current.imageParallelism)
    private class Request(val task: Deferred<Bitmap?>, var consumers: Int = 0)
    private val inFlight = mutableMapOf<String, Request>()

    suspend fun load(key: String, url: String, requestedSize: IntSize): Bitmap? {
        BitmapMemoryCache.get(key)?.let { return it }

        val request = synchronized(inFlight) {
            inFlight.getOrPut(key) {
                Request(scope.async {
                    networkPermits.withPermit {
                        loadBitmap(url, requestedSize)?.also { BitmapMemoryCache.put(key, it) }
                    }
                })
            }.also { it.consumers++ }
        }
        return try {
            request.task.await()
        } finally {
            synchronized(inFlight) {
                request.consumers--
                if (request.consumers == 0) {
                    if (inFlight[key] === request) inFlight.remove(key)
                    request.task.cancel()
                }
            }
        }
    }
}

@Composable
fun RemoteImage(
    url: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    placeholder: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surfaceVariant),
        )
    },
) {
    val context = LocalContext.current
    // Store only a coarse bucket. Animated layout changes no longer write state every frame.
    var sizeBucket by remember(url) { mutableStateOf(IntSize.Zero) }
    val cacheKey = remember(url, sizeBucket) { "$url#${sizeBucket.width}x${sizeBucket.height}" }
    var bitmap by remember(cacheKey) { mutableStateOf(BitmapMemoryCache.get(cacheKey)) }

    // Ensures the device profile is initialized even in previews or isolated activities.
    remember(context) { DevicePerformance.current(context) }

    LaunchedEffect(url, cacheKey, sizeBucket) {
        if (url.isBlank() || sizeBucket == IntSize.Zero || bitmap != null) return@LaunchedEffect
        bitmap = RemoteImageLoader.load(cacheKey, url, sizeBucket)
    }

    val imageAlpha = rememberMotionFloatAsState(
        targetValue = if (bitmap == null) 0f else 1f,
        animationSpec = motionTween(durationMillis = 180),
        initialValue = if (bitmap == null) 0f else 1f,
        restartKey = cacheKey,
    )

    Box(
        modifier = modifier.onSizeChanged { size ->
            val bucket = size.toSizeBucket()
            if (bucket != sizeBucket) sizeBucket = bucket
        },
    ) {
        placeholder()
        bitmap?.let { current ->
            Image(
                bitmap = current.asImageBitmap(),
                contentDescription = contentDescription,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = imageAlpha.value },
                contentScale = contentScale,
            )
        }
    }
}

private suspend fun loadBitmap(url: String, requestedSize: IntSize): Bitmap? {
    val profile = DevicePerformance.current
    return try {
        val uri = URI(url)
        require(uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank())

        NetworkDefaults.withHttpsConnection(
            endpoint = URL(uri.toASCIIString()),
            connectTimeoutMs = 10_000,
            readTimeoutMs = 15_000,
            headers = mapOf("Accept" to "image/avif,image/webp,image/*,*/*;q=0.8"),
            dispatcher = DevicePerformance.imageDispatcher,
        ) { connection ->
            if (connection.responseCode !in 200..299) return@withHttpsConnection null
            val contentType = connection.contentType.orEmpty().lowercase()
            if (contentType.isNotBlank() && !contentType.startsWith("image/")) return@withHttpsConnection null

            val declaredBytes = connection.contentLengthLong
            if (declaredBytes > profile.maxImageBytes) return@withHttpsConnection null

            val bytes = connection.inputStream.use { input ->
                val output = ByteArrayOutputStream(
                    declaredBytes
                        .takeIf { it in 1L..profile.maxImageBytes.toLong() }
                        ?.toInt()
                        ?: 32 * 1024,
                )
                val buffer = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > profile.maxImageBytes) return@withHttpsConnection null
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withHttpsConnection null

            val options = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds, requestedSize)
                inPreferredConfig = if (profile.preferRgb565Images) {
                    Bitmap.Config.RGB_565
                } else {
                    Bitmap.Config.ARGB_8888
                }
                inDither = profile.preferRgb565Images
                inMutable = false
                inScaled = false
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                ?.let { decoded -> scaleDownToCover(decoded, requestedSize) }
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }
}

private fun scaleDownToCover(bitmap: Bitmap, requestedSize: IntSize): Bitmap {
    if (requestedSize == IntSize.Zero || bitmap.width <= 0 || bitmap.height <= 0) return bitmap

    val widthScale = requestedSize.width.toFloat() / bitmap.width.toFloat()
    val heightScale = requestedSize.height.toFloat() / bitmap.height.toFloat()
    val scale = maxOf(widthScale, heightScale).coerceAtMost(1f)
    if (scale >= 0.995f) return bitmap

    val targetWidth = (bitmap.width * scale).toInt().coerceAtLeast(1)
    val targetHeight = (bitmap.height * scale).toInt().coerceAtLeast(1)
    val scaled = Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
    if (scaled !== bitmap) bitmap.recycle()
    return scaled
}

private fun calculateInSampleSize(bounds: BitmapFactory.Options, requestedSize: IntSize): Int {
    return safeImageSampleSize(bounds.outWidth, bounds.outHeight, requestedSize.width, requestedSize.height)
}

/** Bound decoded memory even for tiny compressed images with extreme aspect ratios. */
internal fun safeImageSampleSize(width: Int, height: Int, targetWidth: Int, targetHeight: Int): Int {
    var sample = 1
    while (
        (width / (sample * 2) >= targetWidth.coerceAtLeast(1) &&
            height / (sample * 2) >= targetHeight.coerceAtLeast(1)) ||
        width.toLong() / sample * (height.toLong() / sample) > 4_194_304L ||
        maxOf(width, height) / sample > 4096
    ) {
        sample *= 2
    }
    return sample
}

private fun IntSize.toSizeBucket(): IntSize {
    if (width <= 0 || height <= 0) return IntSize.Zero

    fun bucket(value: Int): Int = when {
        value <= 128 -> 128
        value <= 256 -> 256
        value <= 512 -> 512
        value <= 768 -> 768
        else -> 1024
    }

    return IntSize(bucket(width), bucket(height))
}
