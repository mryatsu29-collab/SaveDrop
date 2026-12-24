package com.angel.savedrop.data

import android.content.Context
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
                    add(
                        RecentVideo(
                            id = item.optString("id"),
                            sourceUrl = item.optString("sourceUrl"),
                            title = item.optString("title").ifBlank { "Video de TikTok" },
                            coverUrl = item.optString("coverUrl"),
                            authorName = item.optString("authorName").ifBlank { "TikTok" },
                            savedAt = item.optLong("savedAt", 0),
                        ),
                    )
                }
            }.take(5)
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
        val limited = updated.take(5)
        writeHistory(limited)
        return limited
    }

    fun clearHistory() {
        preferences.edit().remove(KEY_HISTORY).apply()
    }

    fun loadThemeMode(): ThemeMode {
        return runCatching {
            ThemeMode.valueOf(preferences.getString(KEY_THEME, ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name)
        }.getOrDefault(ThemeMode.SYSTEM)
    }

    fun saveThemeMode(mode: ThemeMode) {
        preferences.edit().putString(KEY_THEME, mode.name).apply()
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
        preferences.edit().putString(KEY_HISTORY, array.toString()).apply()
    }

    private companion object {
        const val KEY_HISTORY = "recent_videos"
        const val KEY_THEME = "theme_mode"
    }
}
