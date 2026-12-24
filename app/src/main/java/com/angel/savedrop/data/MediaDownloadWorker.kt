package com.angel.savedrop.data

import com.angel.savedrop.i18n.localizeNotification
import com.angel.savedrop.i18n.tr

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.angel.savedrop.MainActivity
import com.angel.savedrop.R
import com.angel.savedrop.performance.DevicePerformance
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.IOException
import kotlin.math.abs

/** Keys shared by the ViewModel and the persistent download worker. */
object DownloadWorkContract {
    const val TAG = "savedrop-media-download"
    const val TAG_MEDIA_PREFIX = "savedrop-media-"
    const val TAG_KEY_PREFIX = "savedrop-key-"

    const val KEY_REMOTE_URL = "remote_url"
    const val KEY_SOURCE_URL = "source_url"
    const val KEY_BASE_NAME = "base_name"
    const val KEY_MEDIA_TYPE = "media_type"
    const val KEY_PROGRESS = "progress"
    const val KEY_URI = "uri"
    const val KEY_FILE_NAME = "file_name"
    const val KEY_MIME_TYPE = "mime_type"
    const val KEY_ERROR = "error"
    const val KEY_DOWNLOAD_KEY = "download_key"
    const val KEY_QUICK_SHARE_ORIGIN = "quick_share_origin"
    const val KEY_TITLE = "title"
    const val KEY_AUTHOR_NAME = "author_name"
    const val KEY_COVER_URL = "cover_url"
    const val KEY_DURATION_MS = "duration_ms"
    const val KEY_PLATFORM = "platform"
    const val KEY_FORMAT_SELECTOR = "format_selector"

    const val UNKNOWN_PROGRESS = -1

    private val invalidDownloadKeyCharacters = Regex("[^a-zA-Z0-9_-]")

    fun downloadKey(platform: SourcePlatform, videoId: String, mediaType: MediaType): String {
        val safeId = videoId.replace(invalidDownloadKeyCharacters, "").take(72).ifBlank { "media" }
        return "${platform.name}:$safeId:${mediaType.name}"
    }

    fun uniqueName(downloadKey: String): String {
        val safe = downloadKey.replace(invalidDownloadKeyCharacters, "-").take(96)
        return "savedrop-download-$safe"
    }

    fun mediaTag(mediaType: MediaType): String = "$TAG_MEDIA_PREFIX${mediaType.name}"

    fun keyTag(downloadKey: String): String = "$TAG_KEY_PREFIX$downloadKey"

    fun downloadKeyFrom(tags: Set<String>): String? {
        return tags.firstOrNull { it.startsWith(TAG_KEY_PREFIX) }?.removePrefix(TAG_KEY_PREFIX)
    }

    fun mediaTypeFrom(tags: Set<String>): MediaType? {
        val raw = tags.firstOrNull { it.startsWith(TAG_MEDIA_PREFIX) }
            ?.removePrefix(TAG_MEDIA_PREFIX)
        return raw?.let { value ->
            try {
                MediaType.valueOf(value)
            } catch (_: Exception) {
                null
            }
        }
    }
}

/** Caps simultaneous file transfers without serializing independent WorkManager jobs. */
private object DownloadConcurrencyLimiter {
    private val semaphore by lazy {
        Semaphore(DevicePerformance.current.maxParallelDownloads)
    }

    suspend fun <T> run(block: suspend () -> T): T = semaphore.withPermit { block() }
}

/**
 * Persists a media transfer outside the Activity/ViewModel lifecycle.
 * WorkManager keeps the task alive, respects connectivity and exposes progress to the UI.
 */
class MediaDownloadWorker(
    appContext: Context,
    workerParameters: WorkerParameters,
) : CoroutineWorker(appContext, workerParameters) {

    override suspend fun getForegroundInfo(): ForegroundInfo {
        createNotificationChannels()
        val mediaType = try {
            MediaType.valueOf(inputData.getString(DownloadWorkContract.KEY_MEDIA_TYPE).orEmpty())
        } catch (_: Exception) {
            MediaType.VIDEO
        }
        val sourceUrl = inputData.getString(DownloadWorkContract.KEY_SOURCE_URL).orEmpty()
        val fromQuickShare = inputData.getBoolean(DownloadWorkContract.KEY_QUICK_SHARE_ORIGIN, false)
        return createForegroundInfo(mediaType, null, fromQuickShare, sourceUrl)
    }

    override suspend fun doWork(): Result {
        val remoteUrl = inputData.getString(DownloadWorkContract.KEY_REMOTE_URL).orEmpty()
        val sourceUrl = inputData.getString(DownloadWorkContract.KEY_SOURCE_URL).orEmpty()
        val baseName = inputData.getString(DownloadWorkContract.KEY_BASE_NAME).orEmpty()
        val platformName = inputData.getString(DownloadWorkContract.KEY_PLATFORM).orEmpty()
        val formatSelector = inputData.getString(DownloadWorkContract.KEY_FORMAT_SELECTOR)
        val fromQuickShare = inputData.getBoolean(DownloadWorkContract.KEY_QUICK_SHARE_ORIGIN, false)
        val mediaType = try {
            MediaType.valueOf(inputData.getString(DownloadWorkContract.KEY_MEDIA_TYPE).orEmpty())
        } catch (_: Exception) {
            null
        }

        if ((remoteUrl.isBlank() && sourceUrl.isBlank()) || baseName.isBlank() || mediaType == null) {
            return Result.failure(
                workDataOf(DownloadWorkContract.KEY_ERROR to "La descarga recibió datos incompletos."),
            )
        }

        return try {
            createNotificationChannels()
            setProgress(workDataOf(DownloadWorkContract.KEY_PROGRESS to DownloadWorkContract.UNKNOWN_PROGRESS))
            safeSetForeground(createForegroundInfo(mediaType, null, fromQuickShare, sourceUrl))
            DownloadConcurrencyLimiter.run {
                executeTransfer(
                    remoteUrl = remoteUrl,
                    sourceUrl = sourceUrl,
                    baseName = baseName,
                    mediaType = mediaType,
                    platformName = platformName,
                    formatSelector = formatSelector,
                    fromQuickShare = fromQuickShare,
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            android.util.Log.e("SaveDropDownload", "Download failed: $id", error)
            if (shouldRetryDownload(error) && runAttemptCount < MAX_NETWORK_RETRIES) {
                Result.retry()
            } else {
                val message = error.message?.takeIf(String::isNotBlank)
                    ?: "No se pudo guardar el archivo."
                showFinishedNotification(
                    title = "No se pudo descargar",
                    message = message,
                    success = false,
                )
                Result.failure(workDataOf(DownloadWorkContract.KEY_ERROR to message))
            }
        }
    }

    private suspend fun executeTransfer(
        remoteUrl: String,
        sourceUrl: String,
        baseName: String,
        mediaType: MediaType,
        platformName: String,
        formatSelector: String?,
        fromQuickShare: Boolean,
    ): Result {
        val profile = DevicePerformance.current(applicationContext)
        var lastWorkProgress = DownloadWorkContract.UNKNOWN_PROGRESS
        var lastNotificationProgress = DownloadWorkContract.UNKNOWN_PROGRESS
        var lastNotificationAt = SystemClock.elapsedRealtime()

        val reportProgress: suspend (Int?) -> Unit = { progress ->
            val progressCode = progress ?: DownloadWorkContract.UNKNOWN_PROGRESS
            if (progressCode != lastWorkProgress) {
                lastWorkProgress = progressCode
                setProgress(workDataOf(DownloadWorkContract.KEY_PROGRESS to progressCode))
            }

            val now = SystemClock.elapsedRealtime()
            val difference = if (lastNotificationProgress < 0 || progressCode < 0) {
                Int.MAX_VALUE
            } else {
                abs(progressCode - lastNotificationProgress)
            }
            val notificationDue = progressCode == 100 ||
                (progressCode != lastNotificationProgress &&
                    (difference >= profile.notificationProgressStep ||
                        now - lastNotificationAt >= profile.notificationProgressIntervalMs))

            if (notificationDue) {
                lastNotificationProgress = progressCode
                lastNotificationAt = now
                safeSetForeground(createForegroundInfo(mediaType, progress, fromQuickShare, sourceUrl))
            }
        }

        val isYouTube = platformName == SourcePlatform.YOUTUBE.name ||
            YouTubeVideoApi.isYouTubeUrl(sourceUrl)
        val file = if (isYouTube) {
            val ytUrl = sourceUrl.ifBlank { remoteUrl }
            val ytDownloader = YouTubeDownloader(applicationContext)
            try {
                ytDownloader.download(
                    sourceUrl = ytUrl,
                    baseName = baseName,
                    mediaType = mediaType,
                    formatSelector = formatSelector,
                    processId = id.toString(),
                    onProgress = reportProgress,
                )
            } catch (cancelled: CancellationException) {
                YouTubeEngine.destroyProcess(id.toString())
                throw cancelled
            }
        } else {
            val downloader = NativeDownloader(applicationContext)
            try {
                downloader.download(
                    remoteUrl = remoteUrl,
                    baseName = baseName,
                    mediaType = mediaType,
                    onProgress = reportProgress,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (firstError: Exception) {
                if (!shouldRefreshDirectUrl(firstError) || sourceUrl.isBlank()) throw firstError

                val refreshedVideo = SocialVideoApi(applicationContext).fetchVideo(sourceUrl, forceRefresh = true)
                val refreshedUrl = when (mediaType) {
                    MediaType.VIDEO -> refreshedVideo.videoUrl
                    MediaType.AUDIO -> refreshedVideo.audioUrl
                }
                if (refreshedUrl.isBlank() || refreshedUrl == remoteUrl) throw firstError
                downloader.download(
                    remoteUrl = refreshedUrl,
                    baseName = baseName,
                    mediaType = mediaType,
                    onProgress = reportProgress,
                )
            }
        }

        withContext(Dispatchers.IO) {
          DownloadHistoryRepository.get(applicationContext).recordCompleted(
            workId = id.toString(),
            sourceUrl = sourceUrl,
            file = file,
            title = inputData.getString(DownloadWorkContract.KEY_TITLE).orEmpty(),
            authorName = inputData.getString(DownloadWorkContract.KEY_AUTHOR_NAME).orEmpty(),
            coverUrl = inputData.getString(DownloadWorkContract.KEY_COVER_URL).orEmpty(),
            requestedDurationMs = inputData.getLong(DownloadWorkContract.KEY_DURATION_MS, 0L),
            mediaType = mediaType,
          )
        }
        val folderName = com.angel.savedrop.environment.VariantAccess.downloadDirectory
        val savedMessage = if (folderName == "SaveDrop") {
            "${file.fileName} se guardó en Descargas/SaveDrop."
        } else {
            "${file.fileName} se guardó en Descargas/$folderName."
        }
        showFinishedNotification(
            title = "Descarga completada",
            message = savedMessage,
            success = true,
        )

        return Result.success(
            workDataOf(
                DownloadWorkContract.KEY_URI to file.uri.toString(),
                DownloadWorkContract.KEY_FILE_NAME to file.fileName,
                DownloadWorkContract.KEY_MIME_TYPE to file.mimeType,
                DownloadWorkContract.KEY_MEDIA_TYPE to mediaType.name,
            ),
        )
    }

    private fun shouldRefreshDirectUrl(error: Exception): Boolean {
        if (error is DownloadHttpException) return error.status in setOf(401, 403, 404, 410)
        val message = error.message.orEmpty()
        return error is IllegalStateException && (
            message.contains("HTTP 401") ||
                message.contains("HTTP 403") ||
                message.contains("HTTP 404") ||
                message.contains("HTTP 410") ||
                message.contains("página en lugar", ignoreCase = true)
            )
    }

    private fun createForegroundInfo(
        mediaType: MediaType,
        progress: Int?,
        fromQuickShare: Boolean,
        sourceUrl: String,
    ): ForegroundInfo {
        val mediaLabel = mediaLabel(mediaType, sourceUrl)
        val cancelIntent = WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)
        val channelId = if (fromQuickShare) QUICK_SHARE_CHANNEL_ID else DOWNLOAD_CHANNEL_ID

        val notification = NotificationCompat.Builder(applicationContext, channelId)
            .setSmallIcon(R.drawable.ic_notification_download)
            .setColor(BRAND_BLUE)
            .setContentTitle("Descargando $mediaLabel")
            .setContentText(
                progress?.let { "$it% · Descarga en segundo plano" }
                    ?: "Preparando descarga en segundo plano",
            )
            .setContentIntent(openAppPendingIntent())
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(100, progress ?: 0, progress == null)
            .addAction(0, "Cancelar", cancelIntent)
            .build()
            .let { localizeNotification(applicationContext, it) }

        return ForegroundInfo(
            foregroundNotificationId(),
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
    }

    private suspend fun safeSetForeground(info: ForegroundInfo) {
        try {
            setForeground(info)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (blocked: IllegalStateException) {
            android.util.Log.w("SaveDropDownload", "Foreground service start skipped for $id", blocked)
        }
    }

    private fun mediaLabel(mediaType: MediaType, sourceUrl: String): String {
        val kind = if (mediaType == MediaType.VIDEO) "video" else "audio"
        val platform = when {
            sourceUrl.contains("youtube.com", ignoreCase = true) ||
                sourceUrl.contains("youtu.be", ignoreCase = true) -> " de YouTube"
            sourceUrl.contains("tiktok.com", ignoreCase = true) -> " de TikTok"
            sourceUrl.contains("x.com", ignoreCase = true) ||
                sourceUrl.contains("twitter.com", ignoreCase = true) ||
                sourceUrl.contains("t.co", ignoreCase = true) -> " de X"
            else -> ""
        }
        return kind + platform
    }

    private fun showFinishedNotification(title: String, message: String, success: Boolean) {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val notification = NotificationCompat.Builder(applicationContext, DOWNLOAD_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_download)
            .setContentTitle(title)
            .setContentText(message)
            .setContentIntent(openAppPendingIntent())
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setColorized(false)
            .setSilent(!success)
            .build()
            .let { localizeNotification(applicationContext, it) }

        try {
            NotificationManagerCompat.from(applicationContext)
                .notify(completionNotificationId(), notification)
        } catch (_: Exception) {
            // Notifications may be disabled; the file result is still returned to the UI.
        }
    }

    private fun openAppPendingIntent(): PendingIntent {
        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            applicationContext,
            foregroundNotificationId(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun createNotificationChannels() {
        val manager = applicationContext.getSystemService(NotificationManager::class.java) ?: return

        val regularChannel = NotificationChannel(
            DOWNLOAD_CHANNEL_ID,
            tr("Descargas"),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = tr("Progreso y resultado de las descargas iniciadas dentro de SaveDrop")
            setShowBadge(false)
        }

        val quickShareChannel = NotificationChannel(
            QUICK_SHARE_CHANNEL_ID,
            tr("Descargas rápidas"),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = tr("Progreso silencioso de descargas iniciadas desde Compartir en TikTok o X")
            enableVibration(false)
            setSound(null, null)
            setShowBadge(false)
        }

        manager.createNotificationChannels(listOf(regularChannel, quickShareChannel))
    }

    private fun foregroundNotificationId(): Int {
        return FOREGROUND_NOTIFICATION_BASE + (id.hashCode() and 0x0FFFFFFF) % 100_000
    }

    private fun completionNotificationId(): Int {
        return COMPLETION_NOTIFICATION_BASE + (id.hashCode() and 0x0FFFFFFF) % 100_000
    }

    private companion object {
        const val DOWNLOAD_CHANNEL_ID = "savedrop_downloads"
        const val BRAND_BLUE = 0xFF1683FF.toInt()
        const val QUICK_SHARE_CHANNEL_ID = "savedrop_quick_downloads_v2"
        const val FOREGROUND_NOTIFICATION_BASE = 2_200
        const val COMPLETION_NOTIFICATION_BASE = 102_200
        const val MAX_NETWORK_RETRIES = 2
    }
}
