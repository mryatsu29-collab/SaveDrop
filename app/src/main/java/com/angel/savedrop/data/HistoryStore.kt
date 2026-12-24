package com.angel.savedrop.data

import android.content.Context
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject

class HistoryStore(context: Context) {
    private val preferences = context.applicationContext
        .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun loadHistory(): List<RecentVideo> = synchronized(cacheLock) {
        cachedHistory?.let { return@synchronized it }
        parseHistory(preferences.getString(KEY_HISTORY, "[]").orEmpty())
            .also { cachedHistory = it }
    }

    fun saveVideo(video: VideoData): List<RecentVideo> = synchronized(cacheLock) {
        val newItem = RecentVideo(
            id = video.id,
            sourceUrl = video.sourceUrl,
            title = video.title,
            coverUrl = video.coverUrl,
            authorName = video.author.nickname,
            savedAt = System.currentTimeMillis(),
        )

        val current = cachedHistory ?: parseHistory(preferences.getString(KEY_HISTORY, "[]").orEmpty())
        val updated = (listOf(newItem) + current.filterNot { it.sourceUrl == newItem.sourceUrl })
            .take(MAX_HISTORY_ITEMS)
        writeHistory(updated)
        cachedHistory = updated
        updated
    }

    fun clearHistory() = synchronized(cacheLock) {
        cachedHistory = emptyList()
        preferences.edit { remove(KEY_HISTORY) }
    }

    fun loadThemeMode(): ThemeMode = synchronized(cacheLock) {
        cachedThemeMode?.let { return@synchronized it }
        val value = try {
            ThemeMode.valueOf(
                preferences.getString(KEY_THEME, ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name,
            )
        } catch (_: Exception) {
            ThemeMode.SYSTEM
        }
        cachedThemeMode = value
        value
    }

    fun saveThemeMode(mode: ThemeMode) = synchronized(cacheLock) {
        cachedThemeMode = mode
        preferences.edit { putString(KEY_THEME, mode.name) }
    }

    private fun parseHistory(raw: String): List<RecentVideo> {
        return try {
            val array = JSONArray(raw.ifBlank { "[]" })
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val sourceUrl = item.optString("sourceUrl").trim()
                    if (sourceUrl.isBlank()) continue
                    add(
                        RecentVideo(
                            id = item.optString("id"),
                            sourceUrl = sourceUrl,
                            title = item.optString("title").ifBlank { "Video guardado" },
                            coverUrl = item.optString("coverUrl"),
                            authorName = item.optString("authorName").ifBlank { "Creador" },
                            savedAt = item.optLong("savedAt", 0).coerceAtLeast(0),
                        ),
                    )
                }
            }.distinctBy { it.sourceUrl }.take(MAX_HISTORY_ITEMS)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun writeHistory(items: List<RecentVideo>) {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("sourceUrl", item.sourceUrl)
                    put("title", item.title)
                    put("coverUrl", item.coverUrl)
                    put("authorName", item.authorName)
                    put("savedAt", item.savedAt)
                },
            )
        }
        preferences.edit { putString(KEY_HISTORY, array.toString()) }
    }

    private companion object {
        const val PREFERENCES_NAME = "savedrop_preferences"
        const val KEY_HISTORY = "recent_videos"
        const val KEY_THEME = "theme_mode"
        const val MAX_HISTORY_ITEMS = 5

        val cacheLock = Any()

        @Volatile
        var cachedHistory: List<RecentVideo>? = null

        @Volatile
        var cachedThemeMode: ThemeMode? = null
    }
}
