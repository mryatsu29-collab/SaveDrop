package com.angel.savedrop.i18n

import com.angel.savedrop.data.Author
import com.angel.savedrop.data.VideoData

/** Translate only missing-metadata placeholders, never the creator's actual text. */
val VideoData.displayTitle: String get() = title.ifBlank { tr("Video sin título") }
val Author.displayName: String get() = nickname.ifBlank { tr("Creador") }
val Author.displayHandle: String get() = uniqueId.takeIf(String::isNotBlank)?.let { "@$it" } ?: tr("Creador")
