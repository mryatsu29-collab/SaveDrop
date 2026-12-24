package com.angel.savedrop.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.angel.savedrop.MainActivity
import com.angel.savedrop.R
import kotlinx.coroutines.CancellationException
import java.io.IOException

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

    const val UNKNOWN_PROGRESS = -1

    private val invalidDownloadKeyCharacters = Regex("[^a-zA-Z0-9_-]")

    fun downloadKey(platform: SourcePlatform, videoId: String, mediaType: MediaType): String {
        val safeId = videoId.replace(invalidDownloadKeyCharacters, "").take(72).ifBlank { "media" }
        return "${platform.name}:$safeId:${mediaType.name}"
    }

    fun mediaTag(mediaType: MediaType): String = "$TAG_MEDIA_PREFIX${mediaType.name}"

    fun keyTag(downloadKey: String): String = "$TAG_KEY_PREFIX$downloadKey"

    fun downloadKeyFrom(tags: Set<String>): String? {
        return tags.firstOrNull { it.startsWith(TAG_KEY_PREFIX) }?.removePrefix(TAG_KEY_PREFIX)
    }

    fun mediaTypeFrom(tags: Set<String>): MediaType? {
        val raw = tags.firstOrNull { it.startsWith(TAG_MEDIA_PREFIX) }
            ?.removePrefix(TAG_MEDIA_PREFIX)
        return raw?.let { runCatching { MediaType.valueOf(it) }.getOrNull() }
    }
}

/**
 * Persists a media transfer outside the Activity/ViewModel lifecycle.
 * WorkManager keeps the task alive, respects connectivity and exposes progress to the UI.
 */
class MediaDownloadWorker(
    appContext: Context,
    workerParameters: WorkerParameters,
) : CoroutineWorker(appContext, workerParameters) {

    override suspend fun doWork(): Result {
        val remoteUrl = inputData.getString(DownloadWorkContract.KEY_REMOTE_URL).orEmpty()
        val sourceUrl = inputData.getString(DownloadWorkContract.KEY_SOURCE_URL).orEmpty()
        val baseName = inputData.getString(DownloadWorkContract.KEY_BASE_NAME).orEmpty()
        val mediaType = runCatching {
            MediaType.valueOf(inputData.getString(DownloadWorkContract.KEY_MEDIA_TYPE).orEmpty())
        }.getOrNull()

        if (remoteUrl.isBlank() || baseName.isBlank() || mediaType == null) {
            return Result.failure(
                workDataOf(DownloadWorkContract.KEY_ERROR to "La descarga recibió datos incompletos."),
            )
        }

        createNotificationChannel()
        setProgress(workDataOf(DownloadWorkContract.KEY_PROGRESS to DownloadWorkContract.UNKNOWN_PROGRESS))
        setForeground(createForegroundInfo(mediaType, null))

        return try {
            val downloader = NativeDownloader(applicationContext)

            suspend fun transfer(url: String): DownloadedFile {
                return downloader.download(
                    remoteUrl = url,
                    baseName = baseName,
                    mediaType = mediaType,
                ) { progress ->
                    setProgress(
                        workDataOf(
                            DownloadWorkContract.KEY_PROGRESS to
                                (progress ?: DownloadWorkContract.UNKNOWN_PROGRESS),
                        ),
                    )
                    setForeground(createForegroundInfo(mediaType, progress))
                }
            }

            val file = try {
                transfer(remoteUrl)
            } catch (firstError: Throwable) {
                if (!shouldRefreshDirectUrl(firstError) || sourceUrl.isBlank()) throw firstError

                val refreshedVideo = SocialVideoApi().fetchVideo(sourceUrl)
                val refreshedUrl = when (mediaType) {
                    MediaType.VIDEO -> refreshedVideo.videoUrl
                    MediaType.AUDIO -> refreshedVideo.audioUrl
                }
                if (refreshedUrl.isBlank() || refreshedUrl == remoteUrl) throw firstError
                transfer(refreshedUrl)
            }

            showFinishedNotification(
                title = "Descarga completada",
                message = "${file.fileName} se guardó en Descargas/SaveDrop.",
                success = true,
            )

            Result.success(
                workDataOf(
                    DownloadWorkContract.KEY_URI to file.uri.toString(),
                    DownloadWorkContract.KEY_FILE_NAME to file.fileName,
                    DownloadWorkContract.KEY_MIME_TYPE to file.mimeType,
                    DownloadWorkContract.KEY_MEDIA_TYPE to mediaType.name,
                ),
            )
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            if (error is IOException && runAttemptCount < MAX_NETWORK_RETRIES) {
                Result.retry()
            } else {
                val message = error.message?.takeIf { it.isNotBlank() }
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


    private fun shouldRefreshDirectUrl(error: Throwable): Boolean {
        val message = error.message.orEmpty()
        return error is IllegalStateException && (
            message.contains("HTTP 401") ||
                message.contains("HTTP 403") ||
                message.contains("HTTP 404")
            )
    }

    private fun createForegroundInfo(mediaType: MediaType, progress: Int?): ForegroundInfo {
        val label = if (mediaType == MediaType.VIDEO) "video" else "audio"
        val cancelIntent = WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)
        val notification = NotificationCompat.Builder(applicationContext, DOWNLOAD_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_download)
            .setContentTitle("Descargando $label")
            .setContentText(
                progress?.let { "$it% · Puedes cerrar SaveDrop" }
                    ?: "Preparando descarga · Puedes cerrar SaveDrop",
            )
            .setContentIntent(openAppPendingIntent())
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(100, progress ?: 0, progress == null)
            .addAction(0, "Cancelar", cancelIntent)
            .build()

        return ForegroundInfo(
            foregroundNotificationId(),
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
    }

    private fun showFinishedNotification(title: String, message: String, success: Boolean) {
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

        runCatching {
            NotificationManagerCompat.from(applicationContext)
                .notify(completionNotificationId(), notification)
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

    private fun createNotificationChannel() {
        val manager = applicationContext.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            DOWNLOAD_CHANNEL_ID,
            "Descargas",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Progreso y resultado de las descargas de SaveDrop"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun foregroundNotificationId(): Int {
        return FOREGROUND_NOTIFICATION_BASE + (id.hashCode() and 0x0FFFFFFF) % 100_000
    }

    private fun completionNotificationId(): Int {
        return COMPLETION_NOTIFICATION_BASE + (id.hashCode() and 0x0FFFFFFF) % 100_000
    }

    private companion object {
        const val DOWNLOAD_CHANNEL_ID = "savedrop_downloads"
        const val FOREGROUND_NOTIFICATION_BASE = 2_200
        const val COMPLETION_NOTIFICATION_BASE = 102_200
        const val MAX_NETWORK_RETRIES = 2
    }
}
