package com.angel.savedrop.data

import android.content.Context

internal interface SaveDropRepository {
    fun normalizeTikTokUrl(rawValue: String): String
    suspend fun fetchVideo(sourceUrl: String): VideoData
    suspend fun download(
        remoteUrl: String,
        baseName: String,
        mediaType: MediaType,
        onProgress: (Int?) -> Unit,
    ): DownloadedFile

    fun loadHistory(): List<RecentVideo>
    fun saveVideo(video: VideoData): List<RecentVideo>
    fun clearHistory()
    fun loadThemeMode(): ThemeMode
    fun saveThemeMode(mode: ThemeMode)
}

internal class DefaultSaveDropRepository(context: Context) : SaveDropRepository {
    private val appContext = context.applicationContext
    private val api = TikWmApi()
    private val historyStore = HistoryStore(appContext)
    private val downloader = NativeDownloader(appContext)

    override fun normalizeTikTokUrl(rawValue: String): String = api.normalizeTikTokUrl(rawValue)

    override suspend fun fetchVideo(sourceUrl: String): VideoData = api.fetchVideo(sourceUrl)

    override suspend fun download(
        remoteUrl: String,
        baseName: String,
        mediaType: MediaType,
        onProgress: (Int?) -> Unit,
    ): DownloadedFile = downloader.download(remoteUrl, baseName, mediaType, onProgress)

    override fun loadHistory(): List<RecentVideo> = historyStore.loadHistory()

    override fun saveVideo(video: VideoData): List<RecentVideo> = historyStore.saveVideo(video)

    override fun clearHistory() = historyStore.clearHistory()

    override fun loadThemeMode(): ThemeMode = historyStore.loadThemeMode()

    override fun saveThemeMode(mode: ThemeMode) = historyStore.saveThemeMode(mode)
}
