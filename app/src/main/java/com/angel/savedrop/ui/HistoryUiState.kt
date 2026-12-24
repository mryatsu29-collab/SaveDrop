package com.angel.savedrop.ui

import androidx.compose.runtime.Immutable
import com.angel.savedrop.data.DownloadRecord
import com.angel.savedrop.data.HistoryQuery

/**
 * A single immutable snapshot for the paged history screen.
 *
 * Keeping query, paging and loading flags together prevents the UI from briefly combining values
 * that belong to different database requests.
 */
@Immutable
data class HistoryUiState(
    val query: HistoryQuery = HistoryQuery(),
    val records: List<DownloadRecord> = emptyList(),
    val allCount: Int = 0,
    val filteredCount: Int = 0,
    val formats: List<String> = emptyList(),
    val resolutions: List<String> = emptyList(),
    val initialLoading: Boolean = true,
    val refreshing: Boolean = false,
    val loadingMore: Boolean = false,
    val checkingFiles: Boolean = false,
    val error: String = "",
) {
    val canLoadMore: Boolean
        get() = records.size < filteredCount

    val hasActiveQuery: Boolean
        get() = query.text.isNotBlank() ||
            query.format.isNotBlank() ||
            query.resolution.isNotBlank() ||
            query.availability != null ||
            query.dateRange != com.angel.savedrop.data.HistoryDateRange.ALL
}
