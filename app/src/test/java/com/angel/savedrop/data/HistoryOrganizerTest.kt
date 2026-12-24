package com.angel.savedrop.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class HistoryOrganizerTest {
    private val zone = ZoneId.of("America/Mexico_City")
    private val now = LocalDateTime.of(2026, 7, 27, 15, 0)
        .atZone(zone)
        .toInstant()
        .toEpochMilli()

    @Test
    fun groupsRecentDatesInSpanish() {
        assertEquals("Hoy", HistoryOrganizer.groupLabel(now, now, zone))
        assertEquals(
            "Ayer",
            HistoryOrganizer.groupLabel(now - DAY_MS, now, zone),
        )
        assertEquals(
            "Esta semana",
            HistoryOrganizer.groupLabel(now - 4 * DAY_MS, now, zone),
        )
        assertEquals(
            "Este mes",
            HistoryOrganizer.groupLabel(now - 12 * DAY_MS, now, zone),
        )
    }

    @Test
    fun filtersAndSortsFiveThousandRecordsWithoutDroppingOldItems() {
        val records = (0 until 5_000).map { index ->
            record(
                id = index.toLong(),
                timestamp = now - index * 1_000L,
                title = if (index % 2 == 0) "Viaje $index" else "Receta $index",
                size = index.toLong(),
            )
        }

        val all = HistoryOrganizer.filterAndSort(records, HistoryQuery(), now, zone)
        assertEquals(5_000, all.size)
        assertEquals(0L, all.first().id)
        assertEquals(4_999L, all.last().id)

        val filtered = HistoryOrganizer.filterAndSort(
            records,
            HistoryQuery(text = "viaje", sort = HistorySort.SIZE),
            now,
            zone,
        )
        assertEquals(2_500, filtered.size)
        assertTrue(filtered.all { it.title.startsWith("Viaje") })
        assertEquals(4_998L, filtered.first().id)
    }

    @Test
    fun statusFormatAndResolutionFiltersCompose() {
        val records = listOf(
            record(1, now, "Disponible", 20, "MP4", "1080×1920", FileAvailability.AVAILABLE),
            record(2, now, "Falta", 10, "MP4", "720×1280", FileAvailability.MISSING),
            record(3, now, "Otro", 30, "WEBM", "1080×1920", FileAvailability.AVAILABLE),
        )
        val result = HistoryOrganizer.filterAndSort(
            records,
            HistoryQuery(
                format = "MP4",
                resolution = "1080×1920",
                availability = FileAvailability.AVAILABLE,
            ),
            now,
            zone,
        )
        assertEquals(listOf(1L), result.map { it.id })
    }

    private fun record(
        id: Long,
        timestamp: Long,
        title: String,
        size: Long,
        format: String = "MP4",
        resolution: String = "1080×1920",
        availability: FileAvailability = FileAvailability.AVAILABLE,
    ) = DownloadRecord(
        id = id,
        workId = "work-$id",
        sourceUrl = "https://example.com/$id",
        mediaUri = "content://media/$id",
        displayName = "$title.mp4",
        mimeType = "video/mp4",
        title = title,
        authorName = "Autor",
        coverUrl = "",
        downloadedAt = timestamp,
        durationMs = 1_000,
        sizeBytes = size,
        resolution = resolution,
        format = format,
        mediaType = MediaType.VIDEO,
        relativePath = "Download/SaveDrop",
        availability = availability,
    )

    private companion object {
        const val DAY_MS = 86_400_000L
    }
}
