package com.angel.savedrop.data

import android.net.Uri
import androidx.compose.runtime.Immutable

enum class ThemeMode {
    SYSTEM,
    DARK,
    LIGHT,
}

enum class MediaType {
    VIDEO,
    AUDIO,
}

enum class FileAvailability {
    AVAILABLE,
    MISSING,
    PERMISSION_REQUIRED,
    SOURCE_ONLY,
}

enum class HistorySort {
    NEWEST,
    OLDEST,
    NAME,
    SIZE,
}

enum class SourcePlatform(val displayName: String) {
    TIKTOK("TikTok"),
    X("X / Twitter"),
    YOUTUBE("YouTube"),
}

@Immutable
data class MediaQualityOption(
    val id: String,
    val label: String,
    val detail: String = "",
    val formatSelector: String,
    val maxHeight: Int = 0,
)

@Immutable
data class Author(
    val nickname: String = "",
    val uniqueId: String = "",
    val avatarUrl: String = "",
)

@Immutable
data class VideoStats(
    val plays: Long = 0,
    val likes: Long = 0,
    val comments: Long = 0,
    val shares: Long = 0,
)

@Immutable
data class VideoData(
    val id: String,
    val sourceUrl: String,
    val title: String,
    val coverUrl: String,
    val videoUrl: String,
    val audioUrl: String,
    val durationSeconds: Int,
    val region: String,
    val author: Author,
    val stats: VideoStats,
    val platform: SourcePlatform = SourcePlatform.TIKTOK,
    val qualityOptions: List<MediaQualityOption> = emptyList(),
)

@Immutable
data class DownloadRecord(
    val id: Long,
    val workId: String,
    val sourceUrl: String,
    val mediaUri: String,
    val displayName: String,
    val mimeType: String,
    val title: String,
    val authorName: String,
    val coverUrl: String,
    val downloadedAt: Long,
    val durationMs: Long,
    val sizeBytes: Long,
    val resolution: String,
    val format: String,
    val mediaType: MediaType,
    val relativePath: String,
    val availability: FileAvailability,
    val lastPositionMs: Long = 0,
)

@Immutable
data class DownloadedFile(
    val uri: Uri,
    val fileName: String,
    val mimeType: String,
)

@Immutable
data class AppUiState(
    val url: String = "",
    val isLoading: Boolean = false,
    val error: String = "",
    val notice: String = "",
    val video: VideoData? = null,
    val selectedQualityId: String = "",
    val lastDownloadedFile: DownloadedFile? = null,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
)
