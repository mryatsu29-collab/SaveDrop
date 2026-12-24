package com.angel.savedrop.data

import android.content.Context
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject

class HistoryStore(context: Context) {
    private val preferences = context.getSharedPreferences("savedrop_preferences", Context.MODE_PRIVATE)

    fun loadHistory(): List<RecentVideo> {
        return runCatching {
            val array = JSONArray(preferences.getString(KEY_HISTORY, "[]") ?: "[]")
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val sourceUrl = item.optString("sourceUrl").trim()
                    if (sourceUrl.isBlank()) continue
                    add(
                        RecentVideo(
                            id = item.optString("id"),
                            sourceUrl = sourceUrl,
                            title = item.optString("title").ifBlank { "Video de TikTok" },
                            coverUrl = item.optString("coverUrl"),
                            authorName = item.optString("authorName").ifBlank { "TikTok" },
                            savedAt = item.optLong("savedAt", 0).coerceAtLeast(0),
                        ),
                    )
                }
            }.distinctBy { it.sourceUrl }.take(MAX_HISTORY_ITEMS)
        }.getOrDefault(emptyList())
    }

    fun saveVideo(video: VideoData): List<RecentVideo> {
        val newItem = RecentVideo(
            id = video.id,
            sourceUrl = video.sourceUrl,
            title = video.title,
            coverUrl = video.coverUrl,
            authorName = video.author.nickname,
            savedAt = System.currentTimeMillis(),
        )

        val updated = listOf(newItem) + loadHistory().filterNot { it.sourceUrl == newItem.sourceUrl }
        val limited = updated.take(MAX_HISTORY_ITEMS)
        writeHistory(limited)
        return limited
    }

    fun clearHistory() {
        preferences.edit { remove(KEY_HISTORY) }
    }

    fun loadThemeMode(): ThemeMode {
        return runCatching {
            ThemeMode.valueOf(preferences.getString(KEY_THEME, ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name)
        }.getOrDefault(ThemeMode.SYSTEM)
    }

    fun saveThemeMode(mode: ThemeMode) {
        preferences.edit { putString(KEY_THEME, mode.name) }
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
        const val KEY_HISTORY = "recent_videos"
        const val KEY_THEME = "theme_mode"
        const val MAX_HISTORY_ITEMS = 5
    }
}
