package com.angel.savedrop.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.unit.IntSize
import com.angel.savedrop.ui.theme.MotionMedium
import com.angel.savedrop.ui.theme.MotionEasingStandard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import kotlin.math.max

private object BitmapMemoryCache {
    private const val MIN_CACHE_KB = 8 * 1024L
    private const val MAX_CACHE_KB = 24 * 1024L

    private val maxSizeKb = (
        Runtime.getRuntime().maxMemory() / 8L / 1024L
    ).coerceIn(MIN_CACHE_KB, MAX_CACHE_KB).toInt()

    private val cache = object : LruCache<String, Bitmap>(maxSizeKb) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return max(1, value.allocationByteCount / 1024)
        }
    }

    fun get(key: String): Bitmap? = cache.get(key)

    fun put(key: String, bitmap: Bitmap) {
        if (bitmap.byteCount / 1024 <= maxSizeKb) cache.put(key, bitmap)
    }

}

/** Coalesces equal network requests so the cover, history and player never download the same bitmap twice. */
private object RemoteImageLoader {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val networkPermits = Semaphore(MAX_PARALLEL_IMAGE_REQUESTS)
    private val inFlight = mutableMapOf<String, Deferred<Bitmap?>>()

    suspend fun load(key: String, url: String, requestedSize: IntSize): Bitmap? {
        BitmapMemoryCache.get(key)?.let { return it }

        val task = synchronized(inFlight) {
            inFlight[key] ?: scope.async {
                networkPermits.withPermit { loadBitmap(url, requestedSize) }
            }
                .also { created ->
                    inFlight[key] = created
                    created.invokeOnCompletion {
                        synchronized(inFlight) {
                            if (inFlight[key] === created) inFlight.remove(key)
                        }
                    }
                }
        }

        return task.await()?.also { BitmapMemoryCache.put(key, it) }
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
    var requestedSize by remember(url) { mutableStateOf(IntSize.Zero) }
    val sizeBucket = remember(requestedSize) { requestedSize.toSizeBucket() }
    val cacheKey = remember(url, sizeBucket) { "$url#${sizeBucket.width}x${sizeBucket.height}" }
    var bitmap by remember(cacheKey) { mutableStateOf(BitmapMemoryCache.get(cacheKey)) }

    LaunchedEffect(url, cacheKey, sizeBucket) {
        if (url.isBlank() || sizeBucket == IntSize.Zero || bitmap != null) return@LaunchedEffect
        bitmap = RemoteImageLoader.load(cacheKey, url, sizeBucket)
    }

    val imageAlpha by animateFloatAsState(
        targetValue = if (bitmap == null) 0f else 1f,
        animationSpec = tween(MotionMedium, easing = MotionEasingStandard),
        label = "remoteImageFade",
    )

    Box(
        modifier = modifier.onSizeChanged { size ->
            if (size.width > 0 && size.height > 0 && size != requestedSize) requestedSize = size
        },
    ) {
        placeholder()
        bitmap?.let { current ->
            Image(
                bitmap = current.asImageBitmap(),
                contentDescription = contentDescription,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = imageAlpha },
                contentScale = contentScale,
            )
        }
    }
}

private fun loadBitmap(url: String, requestedSize: IntSize): Bitmap? {
    return runCatching {
        val uri = URI(url)
        require(uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank())

        val connection = URL(uri.toASCIIString()).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 12_000
            connection.readTimeout = 18_000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 SaveDrop/2.6",
            )
            connection.setRequestProperty("Accept", "image/*")

            if (connection.responseCode !in 200..299) return@runCatching null
            if (!connection.url.protocol.equals("https", ignoreCase = true)) return@runCatching null
            val declaredBytes = connection.contentLengthLong
            if (declaredBytes > MAX_IMAGE_BYTES) return@runCatching null

            val bytes = connection.inputStream.use { input ->
                val output = ByteArrayOutputStream(
                    declaredBytes.takeIf { it in 1L..MAX_IMAGE_BYTES.toLong() }?.toInt() ?: 32 * 1024,
                )
                val buffer = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > MAX_IMAGE_BYTES) return@runCatching null
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

            val options = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds, requestedSize)
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inMutable = false
                inScaled = false
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                ?.let { decoded -> scaleDownToCover(decoded, requestedSize) }
        } finally {
            connection.disconnect()
        }
    }.getOrNull()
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
    var sample = 1
    while (
        bounds.outWidth / (sample * 2) >= requestedSize.width &&
        bounds.outHeight / (sample * 2) >= requestedSize.height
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
        else -> 1024
    }
    return IntSize(bucket(width), bucket(height))
}

private const val MAX_IMAGE_BYTES = 12 * 1024 * 1024
private const val MAX_PARALLEL_IMAGE_REQUESTS = 3
