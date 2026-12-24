package com.angel.savedrop.i18n

import java.text.NumberFormat
import java.util.Locale

/** Shared, Android-independent formatting for app counters and JVM tests. */
internal fun formatCompactCount(value: Long, locale: Locale): String {
    if (value < 1_000) return NumberFormat.getIntegerInstance(locale).format(value)
    val scale = when { value >= 1_000_000_000 -> 2; value >= 1_000_000 -> 1; else -> 0 }
    val units = when (locale.language) {
        "es" -> listOf(" mil", " M", " mil M")
        "fr" -> listOf(" k", " M", " Md")
        "pt" -> listOf(" mil", " mi", " bi")
        "de" -> listOf(" Tsd.", " Mio.", " Mrd.")
        else -> listOf("K", "M", "B")
    }
    val divisor = listOf(1_000.0, 1_000_000.0, 1_000_000_000.0)[scale]
    val format = NumberFormat.getNumberInstance(locale).apply {
        maximumFractionDigits = 1; minimumFractionDigits = 0; isGroupingUsed = false
    }
    return format.format(value / divisor) + units[scale]
}
