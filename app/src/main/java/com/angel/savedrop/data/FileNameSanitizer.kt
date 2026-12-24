package com.angel.savedrop.data

internal object FileNameSanitizer {
    fun sanitize(value: String, fallback: String = "media"): String {
        return value
            .trim()
            .replace(Regex("[^a-zA-Z0-9_-]"), "")
            .take(64)
            .ifBlank { fallback }
    }
}
