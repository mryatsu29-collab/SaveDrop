package com.angel.savedrop.ui

import com.angel.savedrop.i18n.tr
import com.angel.savedrop.i18n.AppLanguages
import com.angel.savedrop.i18n.localizedMessage

import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.angel.savedrop.ui.motion.motionPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FilterAlt
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.angel.savedrop.data.Author
import com.angel.savedrop.data.DownloadRecord
import com.angel.savedrop.data.DownloadedFile
import com.angel.savedrop.data.FileAvailability
import com.angel.savedrop.data.HistorySort
import com.angel.savedrop.data.HistoryDateRange
import com.angel.savedrop.data.HistoryOrganizer
import com.angel.savedrop.data.MediaType
import com.angel.savedrop.data.VideoData
import com.angel.savedrop.data.VideoStats
import com.angel.savedrop.ui.components.IntegratedVideoPlayer
import com.angel.savedrop.ui.components.MediaThumbnail
import com.angel.savedrop.ui.components.RemoteImage
import com.angel.savedrop.ui.theme.LocalBackdropBlurState
import com.angel.savedrop.ui.theme.backdropBlur
import com.angel.savedrop.ui.theme.backdropBlurSource
import com.angel.savedrop.ui.theme.rememberAppBackdropBlurState
import com.angel.savedrop.ui.convx.backdrop.backdrops.LayerBackdrop as LiquidState
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import ui.feice.mochi.anim.MochiMotions
import ui.feice.mochi.basic.MochiAlign
import ui.feice.mochi.basic.MochiConfirmationDialog
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiDropdownDefaults
import ui.feice.mochi.basic.MochiIconDropdown
import ui.feice.mochi.basic.MochiItem
import ui.feice.mochi.basic.MochiOpenMode
import java.text.DateFormat
import java.util.Date
import java.util.Locale

private enum class DateFilter(private val sourceLabel: String, val range: HistoryDateRange) {
    ALL("Todas", HistoryDateRange.ALL),
    TODAY("Hoy", HistoryDateRange.TODAY),
    WEEK("7 días", HistoryDateRange.WEEK),
    MONTH("Este mes", HistoryDateRange.MONTH);
    val label: String get() = tr(sourceLabel)
}

private enum class DeleteMode {
    RECORDS,
    FILES,
    FILES_AND_RECORDS,
    CLEAR,
}

private data class DeleteRequest(
    val ids: Set<Long>,
    val mode: DeleteMode,
    val affectedCount: Int = ids.size,
)

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun HistoryScreen(
    viewModel: SaveDropViewModel,
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
    @Suppress("UNUSED_PARAMETER") menuBackdropState: LiquidState,
) {
    val context = LocalContext.current
    val historyState by viewModel.historyState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.ensureHistoryLoaded() }
    val records = historyState.records
    val query = historyState.query
    val dateFilter = remember(query.dateRange) {
        DateFilter.entries.firstOrNull { it.range == query.dateRange } ?: DateFilter.ALL
    }
    val selectedIds = remember { mutableStateMapOf<Long, Unit>() }
    var detailRecord by remember { mutableStateOf<DownloadRecord?>(null) }
    var playingRecord by remember { mutableStateOf<DownloadRecord?>(null) }
    var deleteRequest by remember { mutableStateOf<DeleteRequest?>(null) }
    var pendingRelink by remember { mutableStateOf<DownloadRecord?>(null) }
    var topMenuExpanded by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    var previousQuery by remember { mutableStateOf(query) }
    val relinkLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val record = pendingRelink
        if (uri != null && record != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            viewModel.relinkHistoryRecord(record.id, uri)
        }
        pendingRelink = null
    }

    val groupingReferenceTime = remember { System.currentTimeMillis() }
    val locale = AppLanguages.locale
    val historyBackdropState = rememberAppBackdropBlurState()
    val dateFormatter = remember(locale) {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale)
    }
    val groupLabelCache = remember(locale) { mutableMapOf<Long, Pair<Long, String>>() }
    val grouped = remember(records, locale) {
        // Searches/reloads must not retain labels for every previously viewed record.
        val currentIds = records.mapTo(HashSet(records.size)) { it.id }
        groupLabelCache.keys.retainAll(currentIds)
        records.groupBy { record ->
            val cached = groupLabelCache[record.id]
            if (cached?.first == record.downloadedAt) {
                cached.second
            } else {
                HistoryOrganizer.groupLabel(
                    timestamp = record.downloadedAt,
                    nowMillis = groupingReferenceTime,
                    locale = locale,
                ).let { localizedMessage(it) }.also { label ->
                    groupLabelCache[record.id] = record.downloadedAt to label
                }
            }
        }
    }
    val hasActiveQuery = query.text.isNotBlank() ||
        query.dateRange != HistoryDateRange.ALL ||
        query.format.isNotBlank() ||
        query.resolution.isNotBlank() ||
        query.availability != null
    val shouldLoadMore by remember(
        listState,
        records.size,
        historyState.canLoadMore,
        historyState.loadingMore,
        historyState.refreshing,
        historyState.initialLoading,
    ) {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            historyState.canLoadMore &&
                !historyState.loadingMore &&
                !historyState.refreshing &&
                !historyState.initialLoading &&
                layoutInfo.totalItemsCount > 0 &&
                lastVisible >= layoutInfo.totalItemsCount - HISTORY_PREFETCH_DISTANCE
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) viewModel.loadMoreHistory()
    }
    LaunchedEffect(query) {
        if (previousQuery != query && listState.firstVisibleItemIndex > 0) {
            listState.scrollToItem(0)
        }
        previousQuery = query
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CompositionLocalProvider(LocalBackdropBlurState provides historyBackdropState) {
                TopAppBar(
                    modifier = Modifier.backdropBlur(
                        shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
                        blurRadius = 12.dp,
                        showBorder = false,
                    ),
                    title = {
                        Column {
                            Text(
                                if (selectedIds.isEmpty()) tr("Historial") else tr("%1\$s seleccionados", selectedIds.size),
                                fontWeight = FontWeight.Bold,
                            )
                            if (selectedIds.isEmpty()) {
                                Text(
                                    if (hasActiveQuery) {
                                        tr("%1\$s de %2\$s registros", historyState.filteredCount, historyState.allCount)
                                    } else {
                                        tr("%1\$s registros persistentes", historyState.allCount)
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        if (selectedIds.isNotEmpty()) {
                            IconButton(onClick = selectedIds::clear) {
                                Icon(Icons.Rounded.Close, contentDescription = tr("Cancelar selección"))
                            }
                        }
                    },
                    actions = {
                        if (selectedIds.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    deleteRequest = DeleteRequest(
                                        selectedIds.keys.toSet(),
                                        DeleteMode.RECORDS,
                                    )
                                },
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = tr("Quitar registros seleccionados"))
                            }
                            IconButton(
                                onClick = {
                                    deleteRequest = DeleteRequest(
                                        selectedIds.keys.toSet(),
                                        DeleteMode.FILES_AND_RECORDS,
                                    )
                                },
                            ) {
                                Icon(Icons.Rounded.DeleteForever, contentDescription = tr("Eliminar archivos seleccionados"))
                            }
                        } else {
                            ThemeToggleButton(darkTheme, onToggleTheme)
                            val topMenuItems = remember(locale) {
                                persistentListOf(
                                    MochiItem(
                                        label = tr("Comprobar archivos"),
                                        icon = { tint -> Icon(Icons.Rounded.Refresh, contentDescription = null, tint = tint) },
                                    ),
                                    MochiItem(
                                        label = tr("Limpiar todo el historial"),
                                        destructive = true,
                                        icon = { tint -> Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = tint) },
                                    ),
                                )
                            }
                            MochiIconDropdown(
                                expanded = topMenuExpanded,
                                onExpandedChange = { topMenuExpanded = it },
                                items = topMenuItems,
                                onItemClick = { index ->
                                    topMenuExpanded = false
                                    when (index) {
                                        0 -> if (!historyState.checkingFiles) viewModel.refreshHistoryAvailability()
                                        1 -> deleteRequest = DeleteRequest(
                                            ids = emptySet(),
                                            mode = DeleteMode.CLEAR,
                                            affectedCount = historyState.allCount,
                                        )
                                    }
                                },
                                behavior = MochiDropdownDefaults.iconBehavior(MochiOpenMode.Cover, MochiAlign.End),
                                motion = MochiMotions.Ios26,
                                menuWidth = 240.dp,
                            ) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = tr("Más opciones del historial"))
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                    ),
                )
            }
        },
    ) { innerPadding ->
        val layoutDirection = LocalLayoutDirection.current
        Box(
            modifier = Modifier
                .fillMaxSize()
                .backdropBlurSource(historyBackdropState, enabled = true),
        ) {
            CompositionLocalProvider(LocalBackdropBlurState provides null) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = listState,
                    contentPadding = PaddingValues(
                        start = 16.dp + innerPadding.calculateStartPadding(layoutDirection),
                        end = 16.dp + innerPadding.calculateEndPadding(layoutDirection),
                        top = 12.dp + innerPadding.calculateTopPadding(),
                        bottom = 126.dp + innerPadding.calculateBottomPadding(),
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
            item(key = "tools", contentType = "tools") {
                HistoryTools(
                    query = query.text,
                    onQueryChange = {
                        viewModel.updateHistoryQuery(query.copy(text = it))
                    },
                    sort = query.sort,
                    onSortChange = {
                        viewModel.updateHistoryQuery(query.copy(sort = query.sort.next()))
                    },
                    dateFilter = dateFilter,
                    onDateChange = {
                        viewModel.updateHistoryQuery(
                            query.copy(dateRange = dateFilter.next().range),
                        )
                    },
                    formats = historyState.formats,
                    formatFilter = query.format,
                    onFormatChange = {
                        viewModel.updateHistoryQuery(
                            query.copy(format = historyState.formats.nextAfter(query.format)),
                        )
                    },
                    resolutions = historyState.resolutions,
                    resolutionFilter = query.resolution,
                    onResolutionChange = {
                        viewModel.updateHistoryQuery(
                            query.copy(
                                resolution = historyState.resolutions.nextAfter(query.resolution),
                            ),
                        )
                    },
                    availability = query.availability,
                    onAvailabilityChange = {
                        viewModel.updateHistoryQuery(
                            query.copy(availability = query.availability.next()),
                        )
                    },
                )
            }

            if (historyState.refreshing || historyState.checkingFiles) {
                item(key = "refresh-progress", contentType = "progress") {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(
                            if (historyState.checkingFiles) {
                                tr("Comprobando archivos sin bloquear la lista...")
                            } else {
                                tr("Actualizando resultados...")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            when {
                historyState.initialLoading -> item(key = "loading") {
                    LibraryState(
                        icon = { CircularProgressIndicator(modifier = Modifier.size(28.dp)) },
                        title = tr("Cargando historial"),
                        message = tr("Leyendo las descargas guardadas en este dispositivo."),
                    )
                }
                historyState.error.isNotBlank() && records.isEmpty() -> item(key = "error") {
                    LibraryState(
                        icon = { Icon(Icons.Rounded.ErrorOutline, contentDescription = null) },
                        title = tr("No se pudo cargar el historial"),
                        message = localizedMessage(historyState.error, unknownError = true),
                    )
                }
                historyState.allCount == 0 -> item(key = "empty") {
                    LibraryState(
                        icon = { Icon(Icons.Rounded.History, contentDescription = null) },
                        title = tr("Aún no hay descargas"),
                        message = tr("Los videos descargados correctamente con SaveDrop aparecerán aquí."),
                    )
                }
                historyState.filteredCount == 0 -> item(key = "no-results") {
                    LibraryState(
                        icon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        title = tr("Sin coincidencias"),
                        message = tr("Prueba otra búsqueda o quita alguno de los filtros."),
                    )
                }
                else -> grouped.forEach { (header, groupRecords) ->
                    stickyHeader(key = "header-$header", contentType = "date-header") {
                        DateHeader(header, groupRecords.size)
                    }
                    items(
                        items = groupRecords,
                        key = { it.id },
                        contentType = { "download-row" },
                    ) { record ->
                        val onRowClick = remember(record) {
                            {
                                if (selectedIds.isNotEmpty()) {
                                    selectedIds.toggle(record.id)
                                } else if (
                                    (record.mediaType == MediaType.VIDEO || record.mediaType == MediaType.AUDIO) &&
                                    record.availability == FileAvailability.AVAILABLE
                                ) {
                                    playingRecord = record
                                } else {
                                    detailRecord = record
                                }
                            }
                        }
                        val onRowLongClick = remember(record.id) { { selectedIds.toggle(record.id) } }
                        val onRowPlay = remember(record) { { playingRecord = record } }
                        val onRowShare = remember(record) { { shareRecord(context, record, viewModel) } }
                        val onRowOpen = remember(record) { { openRecord(context, record, viewModel) } }
                        val onRowDetails = remember(record) { { detailRecord = record } }
                        val onRowAnalyzeSource = remember(record) { { viewModel.analyzeSourceUrl(record.sourceUrl) } }
                        val onRowRelink = remember(record) {
                            {
                                pendingRelink = record
                                relinkLauncher.launch(
                                    arrayOf(record.mimeType.ifBlank { "video/*" }),
                                )
                            }
                        }
                        val onRowRemoveRecord = remember(record.id) {
                            { deleteRequest = DeleteRequest(setOf(record.id), DeleteMode.RECORDS) }
                        }
                        val onRowDeleteFile = remember(record.id) {
                            { deleteRequest = DeleteRequest(setOf(record.id), DeleteMode.FILES) }
                        }
                        val onRowDeleteBoth = remember(record.id) {
                            { deleteRequest = DeleteRequest(setOf(record.id), DeleteMode.FILES_AND_RECORDS) }
                        }
                        HistoryRow(
                            record = record,
                            dateFormatter = dateFormatter,
                            selected = record.id in selectedIds,
                            selectionMode = selectedIds.isNotEmpty(),
                            onClick = onRowClick,
                            onLongClick = onRowLongClick,
                            onPlay = onRowPlay,
                            onShare = onRowShare,
                            onOpen = onRowOpen,
                            onDetails = onRowDetails,
                            onAnalyzeSource = onRowAnalyzeSource,
                            onRelink = onRowRelink,
                            onRemoveRecord = onRowRemoveRecord,
                            onDeleteFile = onRowDeleteFile,
                            onDeleteBoth = onRowDeleteBoth,
                        )
                    }
                }
            }

            if (historyState.error.isNotBlank() && records.isNotEmpty()) {
                item(key = "inline-error", contentType = "error") {
                    Text(
                        localizedMessage(historyState.error, unknownError = true),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            if (historyState.loadingMore) {
                item(key = "loading-more", contentType = "progress") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 14.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            tr("Cargando más descargas…"),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
                }
            }
        }
    }

    var lastDetailRecord by remember { mutableStateOf<DownloadRecord?>(null) }
    if (detailRecord != null) {
        lastDetailRecord = detailRecord
    }
    lastDetailRecord?.let { record ->
        RecordDetailsDialog(
            record = record,
            visible = detailRecord != null,
            dateFormatter = dateFormatter,
            onDismiss = { detailRecord = null },
        )
    }
    playingRecord?.let { record ->
        LocalPlayerDialog(
            record = record,
            onDismiss = { playingRecord = null },
            onPositionChanged = { viewModel.savePlaybackPosition(record.id, it) },
        )
    }
    var lastDeleteRequest by remember { mutableStateOf<DeleteRequest?>(null) }
    if (deleteRequest != null) {
        lastDeleteRequest = deleteRequest
    }
    lastDeleteRequest?.let { request ->
        ConfirmDeleteDialog(
            request = request,
            visible = deleteRequest != null,
            onDismiss = { deleteRequest = null },
            onConfirm = {
                if (deleteRequest == null) return@ConfirmDeleteDialog
                when (request.mode) {
                    DeleteMode.RECORDS -> viewModel.removeHistoryRecords(request.ids)
                    DeleteMode.FILES -> viewModel.deleteHistoryFiles(request.ids, removeRecords = false)
                    DeleteMode.FILES_AND_RECORDS -> {
                        viewModel.deleteHistoryFiles(request.ids, removeRecords = true)
                    }
                    DeleteMode.CLEAR -> viewModel.clearHistory()
                }
                selectedIds.clear()
                deleteRequest = null
            },
        )
    }
}

@Composable
private fun HistoryTools(
    query: String,
    onQueryChange: (String) -> Unit,
    sort: HistorySort,
    onSortChange: () -> Unit,
    dateFilter: DateFilter,
    onDateChange: () -> Unit,
    formats: List<String>,
    formatFilter: String,
    onFormatChange: () -> Unit,
    resolutions: List<String>,
    resolutionFilter: String,
    onResolutionChange: () -> Unit,
    availability: FileAvailability?,
    onAvailabilityChange: () -> Unit,
) {
    val shape = RoundedCornerShape(26.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .backdropBlur(shape = shape, blurRadius = 12.dp)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotBlank()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Rounded.Clear, contentDescription = tr("Borrar búsqueda"))
                    }
                }
            },
            placeholder = { Text(tr("Buscar por título o archivo")) },
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AssistChip(
                onClick = onSortChange,
                label = { Text(sort.label()) },
                leadingIcon = {
                    Icon(
                        Icons.AutoMirrored.Rounded.Sort,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
            )
            FilterChip(
                selected = dateFilter != DateFilter.ALL,
                onClick = onDateChange,
                label = { Text(dateFilter.label) },
                leadingIcon = { Icon(Icons.Rounded.FilterAlt, contentDescription = null, modifier = Modifier.size(18.dp)) },
            )
            if (formats.isNotEmpty()) {
                FilterChip(
                    selected = formatFilter.isNotBlank(),
                    onClick = onFormatChange,
                    label = { Text(formatFilter.ifBlank { tr("Formato") }) },
                )
            }
            if (resolutions.isNotEmpty()) {
                FilterChip(
                    selected = resolutionFilter.isNotBlank(),
                    onClick = onResolutionChange,
                    label = { Text(resolutionFilter.ifBlank { tr("Resolución") }) },
                )
            }
            FilterChip(
                selected = availability != null,
                onClick = onAvailabilityChange,
                label = { Text(availability?.label() ?: tr("Estado")) },
            )
        }
    }
}

@Composable
private fun DateHeader(label: String, count: Int) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .backdropBlur(
                shape = RoundedCornerShape(12.dp),
                blurRadius = 14.dp,
                showBorder = false,
            )
            .semantics { heading() },
        color = Color.Transparent,
    ) {
        Row(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Text(
                count.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HistoryRow(
    record: DownloadRecord,
    dateFormatter: DateFormat,
    selected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onPlay: () -> Unit,
    onShare: () -> Unit,
    onOpen: () -> Unit,
    onDetails: () -> Unit,
    onAnalyzeSource: () -> Unit,
    onRelink: () -> Unit,
    onRemoveRecord: () -> Unit,
    onDeleteFile: () -> Unit,
    onDeleteBoth: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(22.dp)
    val rowInteraction = remember { MutableInteractionSource() }
    val availabilityLabel = record.availability.label()
    val metadataLine = remember(
        record.id,
        record.downloadedAt,
        record.durationMs,
        record.sizeBytes,
        record.resolution,
        record.format,
        dateFormatter,
    ) {
        record.metadataLine(dateFormatter)
    }
    val rowDescription = remember(record.title, record.displayName, availabilityLabel) {
        "${record.title.ifBlank { record.displayName }}, $availabilityLabel"
    }
    val rowColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.74f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
    }
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.50f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .motionPress(rowInteraction, pressedScale = 0.99f)
            .clip(shape)
            .background(rowColor)
            .border(width = 1.dp, color = borderColor, shape = shape)
            .semantics {
                role = Role.Button
                this.selected = selected
                contentDescription = rowDescription
            }
            .combinedClickable(
                interactionSource = rowInteraction,
                indication = LocalIndication.current,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box {
            Surface(
                modifier = Modifier
                    .size(width = 82.dp, height = 66.dp)
                    .clip(RoundedCornerShape(16.dp)),
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                when {
                    record.availability == FileAvailability.AVAILABLE &&
                        record.mediaUri.isNotBlank() -> MediaThumbnail(
                        uri = record.mediaUri,
                        contentDescription = tr("Miniatura de %1\$s", record.title),
                        modifier = Modifier.fillMaxSize(),
                    )
                    record.availability != FileAvailability.MISSING &&
                        record.coverUrl.isNotBlank() -> RemoteImage(
                        url = record.coverUrl,
                        contentDescription = tr("Portada de %1\$s", record.title),
                        modifier = Modifier.fillMaxSize(),
                    )
                    else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Movie, contentDescription = null)
                    }
                }
            }
            if (selected) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(5.dp)
                        .size(24.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = tr("Seleccionado"), modifier = Modifier.padding(4.dp))
                }
            }
        }

        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                record.title.ifBlank { record.displayName },
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                record.displayName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                metadataLine,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                AvailabilityDot(record.availability)
                Spacer(Modifier.width(5.dp))
                Text(
                    availabilityLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (record.availability == FileAvailability.AVAILABLE) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                )
            }
        }

        if (!selectionMode) {
            val locale = AppLanguages.locale
            val menuEntries = remember(
                locale,
                record.mediaType,
                record.availability,
                record.sourceUrl,
                record.mediaUri,
                onPlay,
                onShare,
                onOpen,
                onDetails,
                onAnalyzeSource,
                onRelink,
                onRemoveRecord,
                onDeleteFile,
                onDeleteBoth,
            ) {
                buildList {
                    if (
                        (record.mediaType == MediaType.VIDEO || record.mediaType == MediaType.AUDIO) &&
                        record.availability == FileAvailability.AVAILABLE
                    ) {
                        add(
                            MochiItem(
                                label = tr("Reproducir"),
                                icon = { tint -> Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = tint) },
                            ) to onPlay,
                        )
                    }
                    if (record.availability == FileAvailability.AVAILABLE) {
                        add(
                            MochiItem(
                                label = tr("Compartir"),
                                icon = { tint -> Icon(Icons.Rounded.Share, contentDescription = null, tint = tint) },
                            ) to onShare,
                        )
                        add(
                            MochiItem(
                                label = tr("Abrir ubicación/archivo"),
                                icon = { tint -> Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = tint) },
                            ) to onOpen,
                        )
                    }
                    add(
                        MochiItem(label = tr("Ver detalles")) to onDetails,
                    )
                    if (record.sourceUrl.isNotBlank()) {
                        add(
                            MochiItem(
                                label = tr("Volver a analizar el enlace"),
                                icon = { tint -> Icon(Icons.Rounded.Search, contentDescription = null, tint = tint) },
                            ) to onAnalyzeSource,
                        )
                    }
                    if (record.availability != FileAvailability.AVAILABLE) {
                        add(
                            MochiItem(
                                label = tr("Localizar archivo de nuevo"),
                                icon = { tint -> Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = tint) },
                            ) to onRelink,
                        )
                    }
                    add(
                        MochiItem(
                            label = tr("Quitar solo del historial"),
                            icon = { tint -> Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = tint) },
                        ) to onRemoveRecord,
                    )
                    if (record.mediaUri.isNotBlank()) {
                        add(
                            MochiItem(
                                label = tr("Eliminar solo el archivo"),
                                destructive = true,
                                icon = { tint -> Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = tint) },
                            ) to onDeleteFile,
                        )
                        add(
                            MochiItem(
                                label = tr("Eliminar archivo y registro"),
                                destructive = true,
                                icon = { tint -> Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = tint) },
                            ) to onDeleteBoth,
                        )
                    }
                }
            }
            MochiIconDropdown(
                expanded = menuExpanded,
                onExpandedChange = { menuExpanded = it },
                items = menuEntries.map { it.first }.toPersistentList(),
                onItemClick = { index ->
                    menuExpanded = false
                    menuEntries.getOrNull(index)?.second?.invoke()
                },
                behavior = MochiDropdownDefaults.iconBehavior(MochiOpenMode.Cover, MochiAlign.End),
                motion = MochiMotions.Ios26,
                menuWidth = 248.dp,
            ) {
                Icon(Icons.Rounded.MoreVert, contentDescription = tr("Acciones de %1\$s", record.title))
            }
        }
    }
}

@Composable
private fun AvailabilityDot(availability: FileAvailability) {
    Surface(
        modifier = Modifier.size(7.dp),
        shape = CircleShape,
        color = if (availability == FileAvailability.AVAILABLE) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.error
        },
    ) {}
}

@Composable
internal fun LibraryState(
    icon: @Composable () -> Unit,
    title: String,
    message: String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp, horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            modifier = Modifier.size(58.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ) {
            Box(contentAlignment = Alignment.Center) { icon() }
        }
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun RecordDetailsDialog(
    record: DownloadRecord,
    visible: Boolean,
    dateFormatter: DateFormat,
    onDismiss: () -> Unit,
) {
    val locale = AppLanguages.locale
    val rows = remember(record, locale, dateFormatter) {
        listOf(
            tr("Archivo") to record.displayName,
            tr("Descargado") to dateFormatter.format(Date(record.downloadedAt)),
            tr("Duración") to formatMillis(record.durationMs),
            tr("Tamaño") to formatBytes(record.sizeBytes),
            tr("Formato") to record.format.ifBlank { tr("No disponible") },
            tr("Resolución") to record.resolution.ifBlank { tr("No disponible") },
            tr("Estado") to record.availability.label(),
            tr("Ubicación") to record.relativePath.ifBlank { tr("URI administrada por Android") },
        )
    }
    val actions = remember(locale, onDismiss) {
        persistentListOf(
            MochiDialogAction(
                label = tr("Cerrar"),
                role = MochiDialogActionRole.Primary,
                onClick = onDismiss,
            ),
        )
    }
    MochiDialog(
        visible = visible,
        onDismissRequest = onDismiss,
        title = record.title.ifBlank { tr("Detalles") },
        actions = actions,
        content = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                rows.forEach { (label, value) ->
                    Column {
                        Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Text(value, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
    )
}

@Composable
private fun ConfirmDeleteDialog(
    request: DeleteRequest,
    visible: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val count = request.affectedCount
    val (title, message) = when (request.mode) {
        DeleteMode.RECORDS -> tr("Quitar del historial") to
            tr("Se quitarán %1\$s registros, pero los archivos permanecerán en el dispositivo.", count)
        DeleteMode.FILES -> tr("Eliminar archivos") to
            tr("Se eliminarán físicamente %1\$s archivos. Los registros permanecerán marcados como no disponibles.", count)
        DeleteMode.FILES_AND_RECORDS -> tr("Eliminar archivos y registros") to
            tr("Se eliminarán físicamente %1\$s archivos y también sus registros. Esta acción no se puede deshacer.", count)
        DeleteMode.CLEAR -> tr("Limpiar historial") to
            tr("Se quitarán todos los registros. Los archivos descargados no se eliminarán.")
    }
    val confirmLabel = if (request.mode == DeleteMode.RECORDS || request.mode == DeleteMode.CLEAR) {
        tr("Quitar")
    } else {
        tr("Eliminar")
    }
    val actions = persistentListOf(
        MochiDialogAction(
            label = tr("Cancelar"),
            role = MochiDialogActionRole.Cancel,
            onClick = onDismiss,
        ),
        MochiDialogAction(
            label = confirmLabel,
            role = MochiDialogActionRole.Destructive,
            onClick = onConfirm,
        ),
    )
    MochiConfirmationDialog(
        visible = visible,
        onDismissRequest = onDismiss,
        actions = actions,
        title = title,
        message = message,
    )
}

@Composable
internal fun LocalPlayerDialog(
    record: DownloadRecord,
    onDismiss: () -> Unit,
    onPositionChanged: (Long) -> Unit,
) {
    val video = remember(record) {
        VideoData(
            id = "local-${record.id}",
            sourceUrl = record.sourceUrl,
            title = record.title.ifBlank { record.displayName },
            coverUrl = record.coverUrl,
            videoUrl = record.mediaUri,
            audioUrl = "",
            durationSeconds = (record.durationMs / 1_000L).toInt(),
            region = "",
            author = Author(nickname = record.authorName),
            stats = VideoStats(),
        )
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Black,
        ) {
            IntegratedVideoPlayer(
                video = video,
                modifier = Modifier.fillMaxSize(),
                initialPositionMs = record.lastPositionMs,
                onPositionChanged = onPositionChanged,
                onDismiss = onDismiss,
                autoPlay = true,
                allowFullscreen = false,
                audioOnly = record.mediaType == com.angel.savedrop.data.MediaType.AUDIO,
            )
        }
    }
}

private fun shareRecord(context: Context, record: DownloadRecord, viewModel: SaveDropViewModel) {
    if (record.mediaUri.isBlank()) {
        viewModel.showError("Este registro no tiene un archivo disponible.")
        return
    }
    shareDownloadedFile(
        context,
        DownloadedFile(
            uri = record.mediaUri.toUri(),
            fileName = record.displayName,
            mimeType = record.mimeType.ifBlank { "video/*" },
        ),
        viewModel,
    )
}

private fun openRecord(context: Context, record: DownloadRecord, viewModel: SaveDropViewModel) {
    if (record.mediaUri.isBlank()) {
        viewModel.showError("Este registro no tiene un archivo disponible.")
        return
    }
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(record.mediaUri.toUri(), record.mimeType.ifBlank { "video/*" })
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            },
        )
    }.onFailure {
        viewModel.showError("Android no encontró una aplicación para abrir el archivo.")
    }
}

private fun DownloadRecord.metadataLine(dateFormatter: DateFormat): String {
    return listOf(
        dateFormatter.format(Date(downloadedAt)),
        formatMillis(durationMs).takeIf { durationMs > 0 },
        formatBytes(sizeBytes).takeIf { sizeBytes > 0 },
        resolution.takeIf(String::isNotBlank),
        format.takeIf(String::isNotBlank),
    ).filterNotNull().joinToString(" · ")
}

internal fun formatMillis(value: Long): String {
    if (value <= 0) return tr("Duración no disponible")
    val totalSeconds = value / 1_000L
    val hours = totalSeconds / 3_600
    val minutes = (totalSeconds % 3_600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds)
    else "%d:%02d".format(minutes, seconds)
}

internal fun formatBytes(value: Long): String {
    if (value <= 0) return tr("Tamaño no disponible")
    var number = value.toDouble()
    var index = 0
    while (number >= 1_024 && index < FILE_SIZE_UNITS.lastIndex) {
        number /= 1_024
        index++
    }
    return if (index == 0) "${number.toLong()} ${FILE_SIZE_UNITS[index]}"
    else String.format(AppLanguages.locale, "%.1f %s", number, FILE_SIZE_UNITS[index])
}

private fun MutableMap<Long, Unit>.toggle(id: Long) {
    if (remove(id) == null) put(id, Unit)
}

private fun HistorySort.next(): HistorySort =
    HistorySort.entries[(ordinal + 1) % HistorySort.entries.size]
private fun HistorySort.label(): String = when (this) {
    HistorySort.NEWEST -> tr("Más recientes")
    HistorySort.OLDEST -> tr("Más antiguos")
    HistorySort.NAME -> tr("Alfabético")
    HistorySort.SIZE -> tr("Por tamaño")
}

private fun DateFilter.next(): DateFilter =
    DateFilter.entries[(ordinal + 1) % DateFilter.entries.size]

private fun List<String>.nextAfter(current: String): String {
    if (isEmpty()) return ""
    if (current.isBlank()) return first()
    val index = indexOf(current)
    return if (index < 0 || index == lastIndex) "" else get(index + 1)
}

private fun FileAvailability?.next(): FileAvailability? {
    if (this == null) return FileAvailability.AVAILABLE
    val index = FileAvailability.entries.indexOf(this)
    return if (index == FileAvailability.entries.lastIndex) null else FileAvailability.entries[index + 1]
}

private fun FileAvailability.label(): String = when (this) {
    FileAvailability.AVAILABLE -> tr("Disponible")
    FileAvailability.MISSING -> tr("Archivo no encontrado")
    FileAvailability.PERMISSION_REQUIRED -> tr("Permiso requerido")
    FileAvailability.SOURCE_ONLY -> tr("Referencia heredada")
}

private const val HISTORY_PREFETCH_DISTANCE = 7
private val FILE_SIZE_UNITS = arrayOf("B", "KB", "MB", "GB")
