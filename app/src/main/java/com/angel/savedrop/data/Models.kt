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

@Immutable
data class Author(
    val nickname: String = "Creador de TikTok",
    val uniqueId: String = "usuario",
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
)

@Immutable
data class RecentVideo(
    val id: String,
    val sourceUrl: String,
    val title: String,
    val coverUrl: String,
    val authorName: String,
    val savedAt: Long,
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
    val downloading: MediaType? = null,
    val downloadProgress: Int? = null,
    val lastDownloadedFile: DownloadedFile? = null,
    val history: List<RecentVideo> = emptyList(),
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
)
