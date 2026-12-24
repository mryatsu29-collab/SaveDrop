package com.angel.savedrop.ui.components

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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import com.angel.savedrop.data.NetworkSupport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.net.URL
import kotlin.coroutines.coroutineContext
import kotlin.math.max

private object BitmapMemoryCache {
    private val maxSizeKb = (Runtime.getRuntime().maxMemory() / 1_024L / 8L)
        .coerceIn(8_192L, 64_000L)
        .toInt()

    private val cache = object : LruCache<String, Bitmap>(maxSizeKb) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            (value.allocationByteCount / 1_024).coerceAtLeast(1)
    }

    fun get(key: String): Bitmap? = cache.get(key)
    fun put(key: String, bitmap: Bitmap) = cache.put(key, bitmap)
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
    var measuredSize by remember { mutableStateOf(IntSize.Zero) }
    val requestEdge = remember(measuredSize) {
        imageRequestBucket(max(measuredSize.width, measuredSize.height))
    }
    val cacheKey = remember(url, requestEdge) { "$url@$requestEdge" }
    var bitmap by remember(cacheKey) { mutableStateOf(BitmapMemoryCache.get(cacheKey)) }

    LaunchedEffect(cacheKey, measuredSize) {
        if (url.isBlank() || measuredSize == IntSize.Zero || bitmap != null) return@LaunchedEffect
        bitmap = loadBitmap(url, requestEdge)?.also { BitmapMemoryCache.put(cacheKey, it) }
    }

    Box(
        modifier = modifier.onSizeChanged { size ->
            if (size.width > 0 && size.height > 0) measuredSize = size
        },
    ) {
        val current = bitmap
        if (current != null) {
            Image(
                bitmap = current.asImageBitmap(),
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale,
            )
        } else {
            placeholder()
        }
    }
}

private suspend fun loadBitmap(url: String, targetEdge: Int): Bitmap? = withContext(Dispatchers.IO) {
    try {
        val normalizedUrl = NetworkSupport.normalizeHttpsUrl(url)
        if (normalizedUrl.isBlank()) return@withContext null

        val connection = NetworkSupport.openConnection(
            url = URL(normalizedUrl),
            connectTimeoutMillis = 12_000,
            readTimeoutMillis = 20_000,
            accept = "image/*",
        )
        try {
            val status = connection.responseCode
            if (status !in 200..299) return@withContext null
            val contentType = connection.contentType.orEmpty().lowercase()
            if (contentType.isNotBlank() && !contentType.startsWith("image/")) return@withContext null
            val contentLength = connection.contentLengthLong
            if (contentLength > MAX_IMAGE_BYTES) return@withContext null

            val bytes = connection.inputStream.use {
                NetworkSupport.readBytesLimited(it, MAX_IMAGE_BYTES)
            }
            coroutineContext.ensureActive()

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

            val options = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(
                    width = bounds.outWidth,
                    height = bounds.outHeight,
                    targetEdge = targetEdge,
                )
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        } finally {
            connection.disconnect()
        }
    } catch (error: CancellationException) {
        throw error
    } catch (_: Throwable) {
        null
    }
}

private fun calculateInSampleSize(width: Int, height: Int, targetEdge: Int): Int {
    var sample = 1
    val longest = max(width, height)
    while (longest / (sample * 2) >= targetEdge) sample *= 2
    return sample.coerceAtLeast(1)
}

private fun imageRequestBucket(edge: Int): Int = when {
    edge <= 128 -> 128
    edge <= 256 -> 256
    edge <= 512 -> 512
    edge <= 1_024 -> 1_024
    else -> 1_600
}

private const val MAX_IMAGE_BYTES = 12 * 1024 * 1024
