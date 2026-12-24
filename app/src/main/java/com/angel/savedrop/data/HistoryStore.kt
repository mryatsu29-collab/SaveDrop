package com.angel.savedrop.data

import android.content.Context
import androidx.core.content.edit

/**
 * Small preference store kept for the visual theme.
 *
 * Download history moved to [DownloadHistoryRepository]; this class deliberately contains no
 * media list or item limit.
 */
class HistoryStore(context: Context) {
    private val preferences = context.applicationContext
        .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun loadThemeMode(): ThemeMode = synchronized(cacheLock) {
        cachedThemeMode?.let { return@synchronized it }
        val value = runCatching {
            ThemeMode.valueOf(
                preferences.getString(KEY_THEME, ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name,
            )
        }.getOrDefault(ThemeMode.SYSTEM)
        cachedThemeMode = value
        value
    }

    fun saveThemeMode(mode: ThemeMode) = synchronized(cacheLock) {
        cachedThemeMode = mode
        preferences.edit { putString(KEY_THEME, mode.name) }
    }

    private companion object {
        const val PREFERENCES_NAME = "savedrop_preferences"
        const val KEY_THEME = "theme_mode"
        val cacheLock = Any()

        @Volatile
        var cachedThemeMode: ThemeMode? = null
    }
}
