package com.angel.savedrop.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import androidx.core.content.edit
import androidx.core.database.sqlite.transaction
import androidx.core.net.toUri
import org.json.JSONArray
import java.io.FileNotFoundException
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

data class HistoryPage(
    val records: List<DownloadRecord>,
    val filteredCount: Int,
    val allCount: Int,
    val formats: List<String>,
    val resolutions: List<String>,
)

data class AvailabilityRefreshResult(
    val inspected: Int,
    val changed: Int,
)

/**
 * Persistent, unbounded history of completed downloads.
 *
 * SQLite is used directly to keep the project dependency-light. History pages are filtered,
 * ordered and limited inside SQLite so the UI never needs to materialize the complete table.
 * All public operations are intended for an IO dispatcher.
 */
class DownloadHistoryRepository private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val contentResolver = appContext.contentResolver
    private val database = DownloadHistoryDatabase(appContext)
    private val preferences = appContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE,
    )
    fun initialize() {
        migrateLegacyHistory()
    }

    /**
     * Runs the one-time MediaStore migration after the first history page is already visible.
     * Returning true asks the caller to reload the current page.
     */
    fun importExistingSaveDropMediaIfNeeded(): Boolean {
        if (preferences.getBoolean(KEY_MEDIASTORE_IMPORTED, false)) return false
        val importedVideo = importMediaCollection(
            collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL),
            mediaType = MediaType.VIDEO,
        )
        val importedAudio = importMediaCollection(
            collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL),
            mediaType = MediaType.AUDIO,
        )
        if (importedVideo && importedAudio) {
            preferences.edit { putBoolean(KEY_MEDIASTORE_IMPORTED, true) }
            return true
        }
        return false
    }

    fun loadPage(
        query: HistoryQuery,
        offset: Int,
        limit: Int,
        includeFilterOptions: Boolean,
    ): HistoryPage {
        val safeOffset = offset.coerceAtLeast(0)
        val safeLimit = limit.coerceIn(1, MAX_PAGE_SIZE)
        val spec = query.toSqlSpec()
        val readable = database.readableDatabase
        val records = readable.query(
            TABLE_DOWNLOADS,
            DOWNLOAD_COLUMNS,
            spec.selection,
            spec.arguments,
            null,
            null,
            query.orderBySql(),
            "$safeLimit OFFSET $safeOffset",
        ).use { cursor ->
            buildList(cursor.count.coerceAtLeast(0)) {
                while (cursor.moveToNext()) add(cursor.toDownloadRecord())
            }
        }
        return HistoryPage(
            records = records,
            // Counts are stable for the lifetime of a loaded query and are only needed by page 1.
            // Skipping them on later pages avoids two complete COUNT scans per prefetch.
            filteredCount = if (safeOffset == 0) {
                readable.countRows(spec.selection, spec.arguments)
            } else {
                COUNT_NOT_REQUESTED
            },
            allCount = if (safeOffset == 0) {
                readable.countRows(null, null)
            } else {
                COUNT_NOT_REQUESTED
            },
            formats = if (includeFilterOptions) readable.queryDistinct(COL_FORMAT) else emptyList(),
            resolutions = if (includeFilterOptions) {
                readable.queryDistinct(COL_RESOLUTION)
            } else {
                emptyList()
            },
        )
    }

    fun recordCompleted(
        workId: String,
        sourceUrl: String,
        file: DownloadedFile,
        title: String,
        authorName: String,
        coverUrl: String,
        requestedDurationMs: Long,
        mediaType: MediaType,
    ) {
        val metadata = readMetadata(file.uri, file.fileName, file.mimeType, requestedDurationMs)
        val values = ContentValues().apply {
            put(COL_WORK_ID, workId)
            put(COL_SOURCE_URL, sourceUrl)
            put(COL_MEDIA_URI, file.uri.toString())
            put(COL_DISPLAY_NAME, metadata.displayName)
            put(COL_MIME_TYPE, metadata.mimeType)
            put(COL_TITLE, title.ifBlank { metadata.displayName })
            put(COL_AUTHOR, authorName)
            put(COL_COVER_URL, coverUrl)
            put(COL_DOWNLOADED_AT, System.currentTimeMillis())
            put(COL_DURATION_MS, metadata.durationMs)
            put(COL_SIZE_BYTES, metadata.sizeBytes)
            put(COL_RESOLUTION, metadata.resolution)
            put(COL_FORMAT, metadata.format)
            put(COL_MEDIA_TYPE, mediaType.name)
            put(COL_RELATIVE_PATH, metadata.relativePath)
            put(COL_AVAILABILITY, FileAvailability.AVAILABLE.name)
            put(COL_LAST_CHECKED_AT, System.currentTimeMillis())
        }
        database.writableDatabase.insertWithOnConflict(
            TABLE_DOWNLOADS,
            null,
            values,
            SQLiteDatabase.CONFLICT_IGNORE,
        )
    }

    /**
     * Checks a small stale batch. Slow ContentResolver work happens before the short SQLite write
     * transaction, avoiding a database lock while the provider or storage is busy.
     */
    fun refreshAvailabilityBatch(
        staleBefore: Long,
        limit: Int,
        refreshMetadata: Boolean,
    ): AvailabilityRefreshResult {
        val current = queryAvailabilityBatch(
            staleBefore = staleBefore,
            limit = limit.coerceIn(1, MAX_AVAILABILITY_BATCH),
        )
        if (current.isEmpty()) return AvailabilityRefreshResult(0, 0)

        val checkedAt = System.currentTimeMillis()
        val updates = current.map { record ->
            val uri = record.mediaUri.toUri()
            val availability = checkAvailability(uri)
            val metadata = if (
                availability == FileAvailability.AVAILABLE &&
                (refreshMetadata || record.availability != FileAvailability.AVAILABLE)
            ) {
                readMetadata(
                    uri = uri,
                    fallbackName = record.displayName,
                    fallbackMime = record.mimeType,
                    fallbackDurationMs = record.durationMs,
                )
            } else {
                null
            }
            AvailabilityUpdate(record, availability, metadata, checkedAt)
        }

        var changed = 0
        val writable = database.writableDatabase
        writable.transaction {
            updates.forEach { update ->
                val values = ContentValues().apply {
                    put(COL_LAST_CHECKED_AT, update.checkedAt)
                    if (update.availability != update.record.availability) {
                        put(COL_AVAILABILITY, update.availability.name)
                    }
                    update.metadata?.let {
                        put(COL_DISPLAY_NAME, it.displayName)
                        put(COL_MIME_TYPE, it.mimeType)
                        put(COL_DURATION_MS, it.durationMs)
                        put(COL_SIZE_BYTES, it.sizeBytes)
                        put(COL_RESOLUTION, it.resolution)
                        put(COL_FORMAT, it.format)
                        put(COL_RELATIVE_PATH, it.relativePath)
                    }
                }
                if (update.hasVisibleChange()) changed++
                writable.update(
                    TABLE_DOWNLOADS,
                    values,
                    "$COL_ID = ?",
                    arrayOf(update.record.id.toString()),
                )
            }
        }
        return AvailabilityRefreshResult(updates.size, changed)
    }

    fun removeRecords(ids: Collection<Long>) {
        if (ids.isEmpty()) return
        val writable = database.writableDatabase
        writable.transaction {
            ids.chunked(SQLITE_BIND_CHUNK_SIZE).forEach { chunk ->
                val placeholders = chunk.joinToString(",") { "?" }
                writable.delete(
                    TABLE_DOWNLOADS,
                    "$COL_ID IN ($placeholders)",
                    chunk.map(Long::toString).toTypedArray(),
                )
            }
        }
    }

    fun clearHistory() {
        database.writableDatabase.delete(TABLE_DOWNLOADS, null, null)
    }

    fun deleteFiles(ids: Collection<Long>, removeRecords: Boolean): DeleteResult {
        val selected = queryByIds(ids)
        var deleted = 0
        var failed = 0
        val removedIds = mutableListOf<Long>()
        val missingIds = mutableListOf<Long>()
        selected.forEach { record ->
            if (record.mediaUri.isBlank()) {
                if (removeRecords) removedIds += record.id else failed++
                return@forEach
            }
            val uri = record.mediaUri.toUri()
            val removed = runCatching {
                contentResolver.delete(uri, null, null) > 0
            }.getOrDefault(false)
            if (removed) {
                deleted++
                removedIds += record.id
            } else if (checkAvailability(uri) == FileAvailability.MISSING) {
                if (removeRecords) {
                    deleted++
                    removedIds += record.id
                } else {
                    missingIds += record.id
                    failed++
                }
            } else {
                failed++
            }
        }
        if (removeRecords) {
            removeRecords(removedIds)
        } else {
            val toMarkMissing = (removedIds + missingIds).distinct()
            if (toMarkMissing.isNotEmpty()) markMissing(toMarkMissing)
        }
        return DeleteResult(deleted, failed)
    }

    fun updatePlaybackPosition(id: Long, positionMs: Long) {
        val values = ContentValues().apply {
            put(COL_LAST_POSITION_MS, positionMs.coerceAtLeast(0))
        }
        database.writableDatabase.update(
            TABLE_DOWNLOADS,
            values,
            "$COL_ID = ?",
            arrayOf(id.toString()),
        )
    }

    fun relinkRecord(id: Long, uri: Uri): Boolean {
        val record = queryById(id) ?: return false
        val availability = checkAvailability(uri)
        if (availability != FileAvailability.AVAILABLE) return false
        val metadata = readMetadata(
            uri = uri,
            fallbackName = record.displayName,
            fallbackMime = record.mimeType,
            fallbackDurationMs = record.durationMs,
        )
        val values = ContentValues().apply {
            put(COL_MEDIA_URI, uri.toString())
            put(COL_DISPLAY_NAME, metadata.displayName)
            put(COL_MIME_TYPE, metadata.mimeType)
            put(COL_DURATION_MS, metadata.durationMs)
            put(COL_SIZE_BYTES, metadata.sizeBytes)
            put(COL_RESOLUTION, metadata.resolution)
            put(COL_FORMAT, metadata.format)
            put(COL_RELATIVE_PATH, metadata.relativePath)
            put(COL_AVAILABILITY, FileAvailability.AVAILABLE.name)
            put(COL_LAST_CHECKED_AT, System.currentTimeMillis())
        }
        val updated = database.writableDatabase.update(
            TABLE_DOWNLOADS,
            values,
            "$COL_ID = ?",
            arrayOf(id.toString()),
        ) > 0
        return updated
    }

    private fun queryById(id: Long): DownloadRecord? {
        return database.readableDatabase.query(
            TABLE_DOWNLOADS,
            DOWNLOAD_COLUMNS,
            "$COL_ID = ?",
            arrayOf(id.toString()),
            null,
            null,
            null,
            "1",
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.toDownloadRecord() else null
        }
    }

    private fun queryByIds(ids: Collection<Long>): List<DownloadRecord> {
        if (ids.isEmpty()) return emptyList()
        return ids.chunked(SQLITE_BIND_CHUNK_SIZE).flatMap { chunk ->
            val placeholders = chunk.joinToString(",") { "?" }
            database.readableDatabase.query(
                TABLE_DOWNLOADS,
                DOWNLOAD_COLUMNS,
                "$COL_ID IN ($placeholders)",
                chunk.map(Long::toString).toTypedArray(),
                null,
                null,
                null,
            ).use { cursor ->
                buildList(cursor.count.coerceAtLeast(0)) {
                    while (cursor.moveToNext()) add(cursor.toDownloadRecord())
                }
            }
        }
    }

    private fun queryAvailabilityBatch(staleBefore: Long, limit: Int): List<DownloadRecord> {
        return database.readableDatabase.query(
            TABLE_DOWNLOADS,
            DOWNLOAD_COLUMNS,
            "$COL_MEDIA_URI != '' AND $COL_LAST_CHECKED_AT < ?",
            arrayOf(staleBefore.toString()),
            null,
            null,
            "$COL_LAST_CHECKED_AT ASC, $COL_ID ASC",
            limit.toString(),
        ).use { cursor ->
            buildList(cursor.count.coerceAtLeast(0)) {
                while (cursor.moveToNext()) add(cursor.toDownloadRecord())
            }
        }
    }

    private fun markMissing(ids: Collection<Long>) {
        if (ids.isEmpty()) return
        val writable = database.writableDatabase
        val values = ContentValues().apply {
            put(COL_AVAILABILITY, FileAvailability.MISSING.name)
            put(COL_LAST_CHECKED_AT, System.currentTimeMillis())
        }
        writable.transaction {
            ids.chunked(SQLITE_BIND_CHUNK_SIZE).forEach { chunk ->
                val placeholders = chunk.joinToString(",") { "?" }
                writable.update(
                    TABLE_DOWNLOADS,
                    values,
                    "$COL_ID IN ($placeholders)",
                    chunk.map(Long::toString).toTypedArray(),
                )
            }
        }
    }

    private fun migrateLegacyHistory() {
        if (preferences.getBoolean(KEY_LEGACY_MIGRATED, false)) return
        val raw = preferences.getString(KEY_LEGACY_HISTORY, "[]").orEmpty()
        val writable = database.writableDatabase
        writable.transaction {
            val array = runCatching { JSONArray(raw.ifBlank { "[]" }) }.getOrNull()
            if (array != null) {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val sourceUrl = item.optString("sourceUrl").trim()
                    if (sourceUrl.isBlank()) continue
                    val savedAt = item.optLong("savedAt", System.currentTimeMillis())
                    val values = ContentValues().apply {
                        put(COL_WORK_ID, "legacy-${sourceUrl.hashCode()}-$savedAt")
                        put(COL_SOURCE_URL, sourceUrl)
                        put(COL_MEDIA_URI, "")
                        put(COL_DISPLAY_NAME, item.optString("title").ifBlank { "Video guardado" })
                        put(COL_MIME_TYPE, "")
                        put(COL_TITLE, item.optString("title").ifBlank { "Video guardado" })
                        put(COL_AUTHOR, item.optString("authorName").ifBlank { "Creador" })
                        put(COL_COVER_URL, item.optString("coverUrl"))
                        put(COL_DOWNLOADED_AT, savedAt)
                        put(COL_DURATION_MS, 0)
                        put(COL_SIZE_BYTES, 0)
                        put(COL_RESOLUTION, "")
                        put(COL_FORMAT, "")
                        put(COL_MEDIA_TYPE, MediaType.VIDEO.name)
                        put(COL_RELATIVE_PATH, "")
                        put(COL_AVAILABILITY, FileAvailability.SOURCE_ONLY.name)
                        put(COL_LAST_CHECKED_AT, System.currentTimeMillis())
                    }
                    writable.insertWithOnConflict(
                        TABLE_DOWNLOADS,
                        null,
                        values,
                        SQLiteDatabase.CONFLICT_IGNORE,
                    )
                }
            }
        }
        preferences.edit {
            putBoolean(KEY_LEGACY_MIGRATED, true)
            remove(KEY_LEGACY_HISTORY)
        }
    }

    private fun importMediaCollection(collection: Uri, mediaType: MediaType): Boolean {
        val projection = buildList {
            add(MediaStore.MediaColumns._ID)
            add(MediaStore.MediaColumns.DISPLAY_NAME)
            add(MediaStore.MediaColumns.MIME_TYPE)
            add(MediaStore.MediaColumns.DATE_ADDED)
            add(MediaStore.MediaColumns.SIZE)
            add(MediaStore.MediaColumns.RELATIVE_PATH)
            add(MediaStore.Video.VideoColumns.DURATION)
            if (mediaType == MediaType.VIDEO) {
                add(MediaStore.MediaColumns.WIDTH)
                add(MediaStore.MediaColumns.HEIGHT)
            }
        }.toTypedArray()
        return runCatching {
            val existingUris = buildSet {
                database.readableDatabase.query(
                    TABLE_DOWNLOADS,
                    arrayOf(COL_MEDIA_URI),
                    "$COL_MEDIA_URI != ''",
                    null,
                    null,
                    null,
                    null,
                ).use { cursor ->
                    while (cursor.moveToNext()) add(cursor.string(COL_MEDIA_URI))
                }
            }
            val checkedAt = System.currentTimeMillis()
            val pending = mutableListOf<ContentValues>()
            val cursor = contentResolver.query(
                collection,
                projection,
                "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?",
                arrayOf(com.angel.savedrop.environment.VariantAccess.historyPathPattern),
                "${MediaStore.MediaColumns.DATE_ADDED} DESC",
            ) ?: return@runCatching false
            cursor.use {
                while (it.moveToNext()) {
                    val uri = ContentUris.withAppendedId(
                        collection,
                        it.long(MediaStore.MediaColumns._ID),
                    )
                    if (uri.toString() in existingUris) continue
                    val displayName = it.string(MediaStore.MediaColumns.DISPLAY_NAME)
                        .ifBlank { "Archivo de SaveDrop" }
                    val mimeType = it.string(MediaStore.MediaColumns.MIME_TYPE)
                    val dateAdded = it.long(MediaStore.MediaColumns.DATE_ADDED)
                        .coerceAtLeast(0) * 1_000L
                    val width = it.int(MediaStore.MediaColumns.WIDTH).coerceAtLeast(0)
                    val height = it.int(MediaStore.MediaColumns.HEIGHT).coerceAtLeast(0)
                    val extension = displayName.substringAfterLast('.', "")
                        .uppercase(Locale.ROOT)
                    pending += ContentValues().apply {
                        put(COL_WORK_ID, "mediastore-$uri")
                        put(COL_SOURCE_URL, "")
                        put(COL_MEDIA_URI, uri.toString())
                        put(COL_DISPLAY_NAME, displayName)
                        put(COL_MIME_TYPE, mimeType)
                        put(COL_TITLE, displayName.substringBeforeLast('.'))
                        put(COL_AUTHOR, "SaveDrop")
                        put(COL_COVER_URL, "")
                        put(COL_DOWNLOADED_AT, dateAdded.takeIf { value -> value > 0 } ?: checkedAt)
                        put(COL_DURATION_MS, it.long(MediaStore.Video.VideoColumns.DURATION))
                        put(COL_SIZE_BYTES, it.long(MediaStore.MediaColumns.SIZE).coerceAtLeast(0))
                        put(
                            COL_RESOLUTION,
                            if (width > 0 && height > 0) "${width}×${height}" else "",
                        )
                        put(
                            COL_FORMAT,
                            extension.ifBlank {
                                mimeType.substringAfter('/', "").uppercase(Locale.ROOT)
                            },
                        )
                        put(COL_MEDIA_TYPE, mediaType.name)
                        put(COL_RELATIVE_PATH, it.string(MediaStore.MediaColumns.RELATIVE_PATH))
                        put(COL_AVAILABILITY, FileAvailability.AVAILABLE.name)
                        put(COL_LAST_CHECKED_AT, checkedAt)
                    }
                }
            }
            if (pending.isNotEmpty()) {
                val writable = database.writableDatabase
                writable.transaction {
                    pending.forEach { values ->
                        writable.insertWithOnConflict(
                            TABLE_DOWNLOADS,
                            null,
                            values,
                            SQLiteDatabase.CONFLICT_IGNORE,
                        )
                    }
                }
            }
            true
        }.getOrDefault(false)
    }

    private fun checkAvailability(uri: Uri): FileAvailability {
        return try {
            val opened = contentResolver.openAssetFileDescriptor(uri, "r")
            if (opened == null) {
                FileAvailability.MISSING
            } else {
                opened.use { }
                FileAvailability.AVAILABLE
            }
        } catch (_: SecurityException) {
            FileAvailability.PERMISSION_REQUIRED
        } catch (_: FileNotFoundException) {
            FileAvailability.MISSING
        } catch (_: Exception) {
            FileAvailability.MISSING
        }
    }

    private fun readMetadata(
        uri: Uri,
        fallbackName: String,
        fallbackMime: String,
        fallbackDurationMs: Long,
    ): MediaMetadata {
        var displayName = fallbackName
        var mimeType = fallbackMime
        var duration = fallbackDurationMs
        var size = 0L
        var width = 0
        var height = 0
        var relativePath = ""
        val projection = arrayOf(
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.WIDTH,
            MediaStore.MediaColumns.HEIGHT,
            MediaStore.MediaColumns.RELATIVE_PATH,
            MediaStore.Video.VideoColumns.DURATION,
        )
        runCatching {
            contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    displayName = cursor.string(MediaStore.MediaColumns.DISPLAY_NAME).ifBlank { displayName }
                    mimeType = cursor.string(MediaStore.MediaColumns.MIME_TYPE).ifBlank { mimeType }
                    size = cursor.long(MediaStore.MediaColumns.SIZE).coerceAtLeast(0)
                    width = cursor.int(MediaStore.MediaColumns.WIDTH).coerceAtLeast(0)
                    height = cursor.int(MediaStore.MediaColumns.HEIGHT).coerceAtLeast(0)
                    relativePath = cursor.string(MediaStore.MediaColumns.RELATIVE_PATH)
                    duration = cursor.long(MediaStore.Video.VideoColumns.DURATION)
                        .takeIf { it > 0 } ?: duration
                }
            }
        }
        val needsRetriever = duration <= 0L ||
            (!mimeType.startsWith("audio/", ignoreCase = true) && (width <= 0 || height <= 0))
        if (needsRetriever) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(appContext, uri)
                if (duration <= 0L) {
                    duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull()
                        ?.takeIf { it > 0L }
                        ?: duration
                }
                if (!mimeType.startsWith("audio/", ignoreCase = true) && (width <= 0 || height <= 0)) {
                    width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                        ?.toIntOrNull()
                        ?.coerceAtLeast(0)
                        ?: width
                    height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                        ?.toIntOrNull()
                        ?.coerceAtLeast(0)
                        ?: height
                }
            } catch (_: Exception) {
                // Keep whatever MediaStore provided when metadata retriever cannot inspect the URI.
            } finally {
                runCatching { retriever.release() }
            }
        }
        val extension = displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val format = extension.ifBlank { mimeType.substringAfter('/', "").uppercase(Locale.ROOT) }
        return MediaMetadata(
            displayName = displayName,
            mimeType = mimeType,
            durationMs = duration,
            sizeBytes = size,
            resolution = if (width > 0 && height > 0) "${width}×${height}" else "",
            format = format.uppercase(Locale.ROOT),
            relativePath = relativePath,
        )
    }

    private fun Cursor.toDownloadRecord(): DownloadRecord {
        return DownloadRecord(
            id = long(COL_ID),
            workId = string(COL_WORK_ID),
            sourceUrl = string(COL_SOURCE_URL),
            mediaUri = string(COL_MEDIA_URI),
            displayName = string(COL_DISPLAY_NAME),
            mimeType = string(COL_MIME_TYPE),
            title = string(COL_TITLE),
            authorName = string(COL_AUTHOR),
            coverUrl = string(COL_COVER_URL),
            downloadedAt = long(COL_DOWNLOADED_AT),
            durationMs = long(COL_DURATION_MS),
            sizeBytes = long(COL_SIZE_BYTES),
            resolution = string(COL_RESOLUTION),
            format = string(COL_FORMAT),
            mediaType = runCatching { MediaType.valueOf(string(COL_MEDIA_TYPE)) }
                .getOrDefault(MediaType.VIDEO),
            relativePath = string(COL_RELATIVE_PATH),
            availability = runCatching { FileAvailability.valueOf(string(COL_AVAILABILITY)) }
                .getOrDefault(FileAvailability.MISSING),
            lastPositionMs = long(COL_LAST_POSITION_MS),
        )
    }

    private fun Cursor.string(column: String): String {
        val index = getColumnIndex(column)
        return if (index >= 0 && !isNull(index)) getString(index).orEmpty() else ""
    }

    private fun Cursor.long(column: String): Long {
        val index = getColumnIndex(column)
        return if (index >= 0 && !isNull(index)) getLong(index) else 0L
    }

    private fun Cursor.int(column: String): Int {
        val index = getColumnIndex(column)
        return if (index >= 0 && !isNull(index)) getInt(index) else 0
    }

    data class DeleteResult(val deletedFiles: Int, val failedFiles: Int)

    private data class MediaMetadata(
        val displayName: String,
        val mimeType: String,
        val durationMs: Long,
        val sizeBytes: Long,
        val resolution: String,
        val format: String,
        val relativePath: String,
    )

    private data class AvailabilityUpdate(
        val record: DownloadRecord,
        val availability: FileAvailability,
        val metadata: MediaMetadata?,
        val checkedAt: Long,
    ) {
        fun hasVisibleChange(): Boolean {
            if (availability != record.availability) return true
            val current = metadata ?: return false
            return current.displayName != record.displayName ||
                current.mimeType != record.mimeType ||
                current.durationMs != record.durationMs ||
                current.sizeBytes != record.sizeBytes ||
                current.resolution != record.resolution ||
                current.format != record.format ||
                current.relativePath != record.relativePath
        }
    }

    companion object {
        @Volatile
        private var instance: DownloadHistoryRepository? = null

        fun get(context: Context): DownloadHistoryRepository {
            return instance ?: synchronized(this) {
                instance ?: DownloadHistoryRepository(context.applicationContext).also { instance = it }
            }
        }

        private const val PREFERENCES_NAME = "savedrop_preferences"
        private const val KEY_LEGACY_HISTORY = "recent_videos"
        private const val KEY_LEGACY_MIGRATED = "download_history_sqlite_migrated"
        private const val KEY_MEDIASTORE_IMPORTED = "download_history_mediastore_imported"
        private const val MAX_PAGE_SIZE = 200
        private const val MAX_AVAILABILITY_BATCH = 100
        private const val SQLITE_BIND_CHUNK_SIZE = 800
        private const val COUNT_NOT_REQUESTED = -1
    }
}

private data class HistorySqlSpec(
    val selection: String?,
    val arguments: Array<String>?,
)

private fun HistoryQuery.toSqlSpec(
    nowMillis: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault(),
): HistorySqlSpec {
    val conditions = mutableListOf<String>()
    val arguments = mutableListOf<String>()
    text.trim().take(MAX_SEARCH_CHARACTERS).takeIf { it.isNotBlank() }?.let { search ->
        val escaped = search
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")
        conditions += """
            (
                $COL_TITLE LIKE ? ESCAPE '\' OR
                $COL_DISPLAY_NAME LIKE ? ESCAPE '\' OR
                $COL_AUTHOR LIKE ? ESCAPE '\'
            )
        """.trimIndent()
        repeat(3) { arguments += "%$escaped%" }
    }

    if (dateRange != HistoryDateRange.ALL) {
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val startDate = when (dateRange) {
            HistoryDateRange.ALL -> today
            HistoryDateRange.TODAY -> today
            HistoryDateRange.WEEK -> today.minusDays(6)
            HistoryDateRange.MONTH -> today.withDayOfMonth(1)
        }
        val start = startDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val endExclusive = today.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        conditions += "$COL_DOWNLOADED_AT >= ? AND $COL_DOWNLOADED_AT < ?"
        arguments += start.toString()
        arguments += endExclusive.toString()
    }
    format.takeIf { it.isNotBlank() }?.let {
        conditions += "$COL_FORMAT = ?"
        arguments += it
    }
    resolution.takeIf { it.isNotBlank() }?.let {
        conditions += "$COL_RESOLUTION = ?"
        arguments += it
    }
    availability?.let {
        conditions += "$COL_AVAILABILITY = ?"
        arguments += it.name
    }
    return HistorySqlSpec(
        selection = conditions.takeIf { it.isNotEmpty() }?.joinToString(" AND "),
        arguments = arguments.takeIf { it.isNotEmpty() }?.toTypedArray(),
    )
}

private fun HistoryQuery.orderBySql(): String {
    return when (sort) {
        HistorySort.NEWEST -> "$COL_DOWNLOADED_AT DESC, $COL_ID DESC"
        HistorySort.OLDEST -> "$COL_DOWNLOADED_AT ASC, $COL_ID ASC"
        HistorySort.NAME -> "$COL_DISPLAY_NAME COLLATE NOCASE ASC, $COL_ID DESC"
        HistorySort.SIZE -> "$COL_SIZE_BYTES DESC, $COL_DOWNLOADED_AT DESC, $COL_ID DESC"
    }
}

private fun SQLiteDatabase.countRows(
    selection: String?,
    arguments: Array<String>?,
): Int {
    val where = selection?.let { " WHERE $it" }.orEmpty()
    return rawQuery(
        "SELECT COUNT(*) FROM $TABLE_DOWNLOADS$where",
        arguments,
    ).use { cursor ->
        if (cursor.moveToFirst()) cursor.getLong(0).coerceAtMost(Int.MAX_VALUE.toLong()).toInt() else 0
    }
}

private fun SQLiteDatabase.queryDistinct(column: String): List<String> {
    return query(
        true,
        TABLE_DOWNLOADS,
        arrayOf(column),
        "$column != ''",
        null,
        null,
        null,
        "$column COLLATE NOCASE ASC",
        null,
    ).use { cursor ->
        buildList(cursor.count.coerceAtLeast(0)) {
            while (cursor.moveToNext()) {
                cursor.getString(0)?.takeIf { it.isNotBlank() }?.let(::add)
            }
        }
    }
}

private class DownloadHistoryDatabase(context: Context) :
    SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    init {
        setWriteAheadLoggingEnabled(true)
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_DOWNLOADS (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_WORK_ID TEXT NOT NULL UNIQUE,
                $COL_SOURCE_URL TEXT NOT NULL DEFAULT '',
                $COL_MEDIA_URI TEXT NOT NULL DEFAULT '',
                $COL_DISPLAY_NAME TEXT NOT NULL DEFAULT '',
                $COL_MIME_TYPE TEXT NOT NULL DEFAULT '',
                $COL_TITLE TEXT NOT NULL DEFAULT '',
                $COL_AUTHOR TEXT NOT NULL DEFAULT '',
                $COL_COVER_URL TEXT NOT NULL DEFAULT '',
                $COL_DOWNLOADED_AT INTEGER NOT NULL,
                $COL_DURATION_MS INTEGER NOT NULL DEFAULT 0,
                $COL_SIZE_BYTES INTEGER NOT NULL DEFAULT 0,
                $COL_RESOLUTION TEXT NOT NULL DEFAULT '',
                $COL_FORMAT TEXT NOT NULL DEFAULT '',
                $COL_MEDIA_TYPE TEXT NOT NULL DEFAULT 'VIDEO',
                $COL_RELATIVE_PATH TEXT NOT NULL DEFAULT '',
                $COL_AVAILABILITY TEXT NOT NULL DEFAULT 'AVAILABLE',
                $COL_LAST_POSITION_MS INTEGER NOT NULL DEFAULT 0,
                $COL_LAST_CHECKED_AT INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
        db.execSQL(
            "CREATE INDEX index_downloads_date ON $TABLE_DOWNLOADS($COL_DOWNLOADED_AT DESC)",
        )
        db.execSQL(
            "CREATE INDEX index_downloads_name ON $TABLE_DOWNLOADS($COL_DISPLAY_NAME COLLATE NOCASE)",
        )
        db.execSQL(
            "CREATE INDEX index_downloads_format ON $TABLE_DOWNLOADS($COL_FORMAT, $COL_RESOLUTION)",
        )
        db.execSQL(
            "CREATE INDEX index_downloads_availability ON $TABLE_DOWNLOADS($COL_AVAILABILITY)",
        )
        createPerformanceIndexes(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            createPerformanceIndexes(db)
        }
    }

    private fun createPerformanceIndexes(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_downloads_date_id " +
                "ON $TABLE_DOWNLOADS($COL_DOWNLOADED_AT DESC, $COL_ID DESC)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_downloads_name_id " +
                "ON $TABLE_DOWNLOADS($COL_DISPLAY_NAME COLLATE NOCASE, $COL_ID)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_downloads_size_date " +
                "ON $TABLE_DOWNLOADS($COL_SIZE_BYTES DESC, $COL_DOWNLOADED_AT DESC, $COL_ID DESC)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_downloads_availability_date " +
                "ON $TABLE_DOWNLOADS($COL_AVAILABILITY, $COL_DOWNLOADED_AT DESC, $COL_ID DESC)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_downloads_format_resolution_date " +
                "ON $TABLE_DOWNLOADS(" +
                "$COL_FORMAT, $COL_RESOLUTION, $COL_DOWNLOADED_AT DESC, $COL_ID DESC)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_downloads_last_checked " +
                "ON $TABLE_DOWNLOADS($COL_LAST_CHECKED_AT, $COL_ID)",
        )
    }
}

private const val DATABASE_NAME = "savedrop-downloads.db"
private const val DATABASE_VERSION = 2
private const val MAX_SEARCH_CHARACTERS = 200
private const val TABLE_DOWNLOADS = "downloads"
private const val COL_ID = "id"
private const val COL_WORK_ID = "work_id"
private const val COL_SOURCE_URL = "source_url"
private const val COL_MEDIA_URI = "media_uri"
private const val COL_DISPLAY_NAME = "display_name"
private const val COL_MIME_TYPE = "mime_type"
private const val COL_TITLE = "title"
private const val COL_AUTHOR = "author_name"
private const val COL_COVER_URL = "cover_url"
private const val COL_DOWNLOADED_AT = "downloaded_at"
private const val COL_DURATION_MS = "duration_ms"
private const val COL_SIZE_BYTES = "size_bytes"
private const val COL_RESOLUTION = "resolution"
private const val COL_FORMAT = "format"
private const val COL_MEDIA_TYPE = "media_type"
private const val COL_RELATIVE_PATH = "relative_path"
private const val COL_AVAILABILITY = "availability"
private const val COL_LAST_POSITION_MS = "last_position_ms"
private const val COL_LAST_CHECKED_AT = "last_checked_at"

private val DOWNLOAD_COLUMNS = arrayOf(
    COL_ID,
    COL_WORK_ID,
    COL_SOURCE_URL,
    COL_MEDIA_URI,
    COL_DISPLAY_NAME,
    COL_MIME_TYPE,
    COL_TITLE,
    COL_AUTHOR,
    COL_COVER_URL,
    COL_DOWNLOADED_AT,
    COL_DURATION_MS,
    COL_SIZE_BYTES,
    COL_RESOLUTION,
    COL_FORMAT,
    COL_MEDIA_TYPE,
    COL_RELATIVE_PATH,
    COL_AVAILABILITY,
    COL_LAST_POSITION_MS,
)
