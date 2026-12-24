package com.angel.savedrop.data

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class HistoryDateRange {
    ALL,
    TODAY,
    WEEK,
    MONTH,
}

data class HistoryQuery(
    val text: String = "",
    val sort: HistorySort = HistorySort.NEWEST,
    val dateRange: HistoryDateRange = HistoryDateRange.ALL,
    val format: String = "",
    val resolution: String = "",
    val availability: FileAvailability? = null,
)

/** Pure query/grouping logic shared by the UI and JVM stress tests. */
object HistoryOrganizer {
    fun filterAndSort(
        records: List<DownloadRecord>,
        query: HistoryQuery,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): List<DownloadRecord> {
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        return records.asSequence()
            .filter { record ->
                query.text.isBlank() ||
                    record.title.contains(query.text, ignoreCase = true) ||
                    record.displayName.contains(query.text, ignoreCase = true) ||
                    record.authorName.contains(query.text, ignoreCase = true)
            }
            .filter { record ->
                val date = record.localDate(zoneId)
                when (query.dateRange) {
                    HistoryDateRange.ALL -> true
                    HistoryDateRange.TODAY -> date == today
                    HistoryDateRange.WEEK -> !date.isBefore(today.minusDays(6)) && !date.isAfter(today)
                    HistoryDateRange.MONTH -> YearMonth.from(date) == YearMonth.from(today)
                }
            }
            .filter { query.format.isBlank() || it.format == query.format }
            .filter { query.resolution.isBlank() || it.resolution == query.resolution }
            .filter { query.availability == null || it.availability == query.availability }
            .sortedWith(
                when (query.sort) {
                    HistorySort.NEWEST -> compareByDescending<DownloadRecord> { it.downloadedAt }
                        .thenByDescending { it.id }
                    HistorySort.OLDEST -> compareBy<DownloadRecord> { it.downloadedAt }.thenBy { it.id }
                    HistorySort.NAME -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.displayName }
                    HistorySort.SIZE -> compareByDescending<DownloadRecord> { it.sizeBytes }
                        .thenByDescending { it.downloadedAt }
                },
            )
            .toList()
    }

    fun groupLabel(
        timestamp: Long,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.forLanguageTag("es-MX"),
    ): String {
        val date = Instant.ofEpochMilli(timestamp).atZone(zoneId).toLocalDate()
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        return when {
            date == today -> "Hoy"
            date == today.minusDays(1) -> "Ayer"
            !date.isBefore(today.minusDays(6)) && !date.isAfter(today) -> "Esta semana"
            YearMonth.from(date) == YearMonth.from(today) -> "Este mes"
            else -> date.format(DateTimeFormatter.ofPattern(if (locale.language == "es") "MMMM 'de' yyyy" else "LLLL yyyy", locale))
                .replaceFirstChar { it.titlecase(locale) }
        }
    }

    private fun DownloadRecord.localDate(zoneId: ZoneId): LocalDate {
        return Instant.ofEpochMilli(downloadedAt).atZone(zoneId).toLocalDate()
    }
}
