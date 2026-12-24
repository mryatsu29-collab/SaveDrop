package com.angel.savedrop.ui.components

import com.angel.savedrop.i18n.tr

import android.content.ComponentCallbacks2
import android.content.ContentResolver
import android.graphics.Bitmap
import android.os.CancellationSignal
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import com.angel.savedrop.performance.DevicePerformance
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.util.LinkedHashMap
import kotlin.math.max

private sealed interface ThumbnailState {
    data object Loading : ThumbnailState
    data object Unavailable : ThumbnailState
    data class Ready(val bitmap: Bitmap) : ThumbnailState
}

private object ThumbnailCache {
    private val maxCacheKb = (DevicePerformance.current.imageCacheKb / 3)
        .coerceIn(MIN_CACHE_KB, MAX_CACHE_KB)
    private val cache = object : LruCache<String, Bitmap>(maxCacheKb) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return max(1, value.allocationByteCount / 1024)
        }
    }
    private val recentFailures = object : LinkedHashMap<String, Long>(
        MAX_FAILURE_ENTRIES + 1,
        0.75f,
        true,
    ) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean {
            return size > MAX_FAILURE_ENTRIES
        }
    }

    fun get(key: String): Bitmap? {
        return cache.get(key)?.takeUnless(Bitmap::isRecycled)
    }

    fun put(key: String, bitmap: Bitmap) {
        if (!bitmap.isRecycled && bitmap.allocationByteCount / 1024 <= cache.maxSize()) {
            cache.put(key, bitmap)
        }
        synchronized(recentFailures) {
            recentFailures.remove(key)
        }
    }

    fun markUnavailable(key: String) {
        synchronized(recentFailures) {
            recentFailures[key] = System.currentTimeMillis()
        }
    }

    fun isRecentlyUnavailable(key: String): Boolean {
        synchronized(recentFailures) {
            val failedAt = recentFailures[key] ?: return false
            if (System.currentTimeMillis() - failedAt <= FAILURE_CACHE_MS) return true
            recentFailures.remove(key)
            return false
        }
    }

    fun trimToHalf() {
        cache.trimToSize((cache.maxSize() / 2).coerceAtLeast(1))
    }

    fun clear() {
        cache.evictAll()
        synchronized(recentFailures) {
            recentFailures.clear()
        }
    }

    private const val MIN_CACHE_KB = 4 * 1024
    private const val MAX_CACHE_KB = 8 * 1024
    private const val MAX_FAILURE_ENTRIES = 384
    private const val FAILURE_CACHE_MS = 5 * 60 * 1_000L
}

/** Releases local thumbnails alongside the remote image cache under Android memory pressure. */
object MediaThumbnailCacheController {
    fun onTrimMemory(level: Int) {
        when (level) {
            ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL,
            ComponentCallbacks2.TRIM_MEMORY_COMPLETE,
            -> clear()

            ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW,
            ComponentCallbacks2.TRIM_MEMORY_BACKGROUND,
            ComponentCallbacks2.TRIM_MEMORY_MODERATE,
            -> ThumbnailCache.trimToHalf()
        }
    }

    fun clear() = ThumbnailCache.clear()
}

private object ThumbnailLoader {
    suspend fun load(
        key: String,
        contentResolver: ContentResolver,
        uri: String,
        targetSizePx: Int,
    ): Bitmap? {
        ThumbnailCache.get(key)?.let { return it }
        if (ThumbnailCache.isRecentlyUnavailable(key)) return null

        val bitmap = try {
            loadCancellable(
                contentResolver = contentResolver,
                uri = uri,
                targetSizePx = targetSizePx,
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }

        if (bitmap == null) {
            ThumbnailCache.markUnavailable(key)
        } else {
            ThumbnailCache.put(key, bitmap)
        }
        return bitmap
    }

    /**
     * CancellationSignal stops provider-side decoding when a lazy-list row leaves composition.
     * The bounded image dispatcher prevents fast flings from launching an unbounded set of
     * binder/decode operations.
     */
    private suspend fun loadCancellable(
        contentResolver: ContentResolver,
        uri: String,
        targetSizePx: Int,
    ): Bitmap = coroutineScope {
        val cancellationSignal = CancellationSignal()
        val request = async(DevicePerformance.imageDispatcher) {
            contentResolver.loadThumbnail(
                uri.toUri(),
                Size(targetSizePx, targetSizePx),
                cancellationSignal,
            )
        }
        try {
            request.await()
        } catch (cancelled: CancellationException) {
            cancellationSignal.cancel()
            request.cancel()
            throw cancelled
        }
    }
}

@Composable
internal fun MediaThumbnail(
    uri: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    targetSizePx: Int = 320,
) {
    val context = LocalContext.current
    val contentResolver = remember(context) { context.applicationContext.contentResolver }
    val normalizedSize = remember(targetSizePx) { targetSizePx.toThumbnailBucket() }
    val cacheKey = remember(uri, normalizedSize) { "$uri#$normalizedSize" }
    val initialState = remember(cacheKey) {
        when {
            uri.isBlank() || ThumbnailCache.isRecentlyUnavailable(cacheKey) -> {
                ThumbnailState.Unavailable
            }
            else -> ThumbnailCache.get(cacheKey)
                ?.let(ThumbnailState::Ready)
                ?: ThumbnailState.Loading
        }
    }
    val state by produceState<ThumbnailState>(
        initialValue = initialState,
        cacheKey,
    ) {
        if (uri.isBlank()) {
            value = ThumbnailState.Unavailable
            return@produceState
        }
        ThumbnailCache.get(cacheKey)?.let {
            value = ThumbnailState.Ready(it)
            return@produceState
        }
        if (ThumbnailCache.isRecentlyUnavailable(cacheKey)) {
            value = ThumbnailState.Unavailable
            return@produceState
        }

        value = ThumbnailLoader.load(
            key = cacheKey,
            contentResolver = contentResolver,
            uri = uri,
            targetSizePx = normalizedSize,
        )?.let(ThumbnailState::Ready) ?: ThumbnailState.Unavailable
    }

    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        when (val thumbnail = state) {
            ThumbnailState.Loading -> Icon(
                Icons.Rounded.Movie,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline,
            )
            ThumbnailState.Unavailable -> Icon(
                Icons.Rounded.BrokenImage,
                contentDescription = tr("Miniatura no disponible"),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            is ThumbnailState.Ready -> {
                val imageBitmap = remember(thumbnail.bitmap) { thumbnail.bitmap.asImageBitmap() }
                Image(
                    bitmap = imageBitmap,
                    contentDescription = contentDescription,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
        }
    }
}

private fun Int.toThumbnailBucket(): Int {
    val bounded = coerceIn(MIN_THUMBNAIL_SIZE_PX, MAX_THUMBNAIL_SIZE_PX)
    return ((bounded + THUMBNAIL_BUCKET_STEP - 1) / THUMBNAIL_BUCKET_STEP) *
        THUMBNAIL_BUCKET_STEP
}

private const val MIN_THUMBNAIL_SIZE_PX = 96
private const val MAX_THUMBNAIL_SIZE_PX = 512
private const val THUMBNAIL_BUCKET_STEP = 64
