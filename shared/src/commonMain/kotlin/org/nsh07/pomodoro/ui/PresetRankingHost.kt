package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import org.ptilo.core.application.PresetCollectorUseCases
import org.ptilo.core.application.exportPresetRankingCsv
import org.ptilo.core.application.exportPresetRankingJson
import org.ptilo.core.application.pixivPublicationDay
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.*

@Composable
internal fun PresetRankingHost(
    preset: SearchPreset,
    accountId: Long?,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    selectedId: Long?,
    bottomPadding: Dp,
    conditions: PresetCollectionConditions,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    onConfigure: (PresetCollectionConfig, PresetCollectionConditions) -> Unit,
    enableProgressRestore: Boolean = true,
    collector: PresetCollectorUseCases = koinInject()
) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val repo = collector.repository
    val feedProgressRepository: FeedProgressRepository = koinInject()
    var versions by remember(preset.id, accountId) { mutableStateOf(emptyList<PresetCollectionRevision>()) }
    var versionId by remember(preset.id, accountId) { mutableStateOf<String?>(null) }
    var query by remember(preset.id) { mutableStateOf(PresetRankQuery()) }
    var secondaryFilter by remember(preset.id) { mutableStateOf(LocalRankingSecondaryFilter()) }
    var rows by remember(preset.id, accountId) { mutableStateOf(emptyList<PresetRankRow>()) }
    var totals by remember(preset.id, accountId) { mutableStateOf<PresetRankTotals?>(null) }
    var run by remember(preset.id, accountId) { mutableStateOf<PresetCollectionRun?>(null) }
    var inspectedRow by remember { mutableStateOf<PresetRankRow?>(null) }
    var samples by remember { mutableStateOf(emptyList<PresetWorkSample>()) }
    var error by remember { mutableStateOf<String?>(null) }
    var exportNotice by remember { mutableStateOf<String?>(null) }
    var dialog by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var shownLimit by remember(preset.id, versionId, query, secondaryFilter) { mutableIntStateOf(50) }
    var refreshTick by remember { mutableIntStateOf(0) }
    val syncedRevision by importedCollectionsRevision.collectAsState()
    val observedVersion = versions.firstOrNull { it.id == versionId } ?: versions.firstOrNull()

    val gridMinDp = when (windowTier) {
        PtiloWindowTier.PHONE -> settings.cardMinWidthDp.coerceIn(135, 165).dp
        PtiloWindowTier.TABLET -> settings.cardMinWidthDp.coerceIn(150, 200).dp
        PtiloWindowTier.DESKTOP -> settings.cardMinWidthDp.coerceIn(140, 320).dp
    }
    val spacing = when (windowTier) {
        PtiloWindowTier.PHONE -> 8.dp
        PtiloWindowTier.TABLET -> 10.dp
        PtiloWindowTier.DESKTOP -> 12.dp
    }

    val scanAllForFilter = secondaryFilter.isActive
    LaunchedEffect(preset, accountId, versionId, query, shownLimit, scanAllForFilter, refreshTick, syncedRevision) {
        val id = accountId ?: return@LaunchedEffect
        try {
            val active = withContext(Dispatchers.IO) { collector.activeRevision(preset) } ?: return@LaunchedEffect
            val selected = versionId ?: active.id
            if (selected == active.id) repo.markSeen(id, selected, currentTimeMillis())
            var lastRead: Long? = null
            while (true) {
                versions = repo.versions(id, preset.id)
                run = repo.lastRun(id, selected)
                val now = currentTimeMillis()
                if (selected == active.id) repo.markSeen(id, selected, now)
                val summary = repo.totals(id, selected, query)
                if (summary.lastObservedAt != lastRead || totals != summary || rows.isEmpty() || lastRead == null) {
                    rows = if (scanAllForFilter) {
                        val targetCount = summary.count.coerceAtMost(4_000L).toInt()
                        val loaded = mutableListOf<PresetRankRow>()
                        var offset = 0
                        while (offset < targetCount) {
                            val batch = repo.rank(id, selected, query.copy(limit = 200, offset = offset), now)
                            if (batch.isEmpty()) break
                            loaded += batch
                            if (batch.size < 200) break
                            offset += batch.size
                        }
                        loaded
                    } else {
                        (0 until shownLimit step 50).flatMap { offset ->
                            repo.rank(id, selected, query.copy(limit = 50, offset = offset), now)
                        }
                    }
                    totals = summary
                    lastRead = summary.lastObservedAt
                }
                delay(2_000)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (ex: Exception) {
            error = ex.message ?: "无法读取本地热度榜"
        }
    }

    fun collect(mode: PresetCollectionMode, days: PresetDateWindow? = null, resume: Boolean = false) {
        if (busy) return
        scope.launch {
            busy = true
            error = null
            try {
                run = withContext(Dispatchers.IO) { collector.collect(preset, mode, PresetCollectionTrigger.MANUAL, days, resume) }
                refreshTick++
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (ex: Exception) {
                error = ex.message ?: "采集失败"
            } finally {
                busy = false
            }
        }
    }

    fun control(status: PresetRunStatus) {
        val task = run ?: return
        scope.launch {
            repo.control(task.accountId, task.id, status, currentTimeMillis())
            refreshTick++
        }
    }

    if (accountId == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("登录后可查看此账号的本地热度榜") }
        return
    }

    val archived = observedVersion?.archivedAt != null
    val filter = filterFromSearchPreset(preset)
    val ignorePresetDates = preset.collectionConfig.unrestrictedTimeRange
    val historical = !ignorePresetDates && filter.durationBucket == null && filter.endDate?.let { it < pixivPublicationDay(currentTimeMillis()).toString() } == true
    val primary = if (historical) {
        if (totals?.count == 0L) PresetCollectionMode.BACKFILL else PresetCollectionMode.SNAPSHOT_REFRESH
    } else PresetCollectionMode.INCREMENTAL
    val canControl = run?.status in setOf(
        PresetRunStatus.QUEUED, PresetRunStatus.DISCOVERING, PresetRunStatus.UPDATING, PresetRunStatus.PAUSED, PresetRunStatus.PARTIAL
    )
    val primaryLabel = when {
        canControl && run?.reason != "coverage_incomplete" -> "继续采集"
        primary == PresetCollectionMode.BACKFILL -> "首次补采"
        else -> "立即更新"
    }

    val filteredRows = remember(rows, secondaryFilter, settings) {
        if (!secondaryFilter.isActive) rows else rows.filter { secondaryFilter.matches(it.work, settings) }
    }
    val visibleRows = remember(filteredRows, shownLimit, secondaryFilter.isActive) {
        if (secondaryFilter.isActive) filteredRows.take(shownLimit) else filteredRows
    }
    val illustItems = remember(visibleRows) { visibleRows.map { it.work.toIllustSummary() } }
    val rankLookup = remember(visibleRows) {
        visibleRows.mapIndexed { index, row -> row.work.id to (index + 1 to row) }.toMap()
    }
    val hasMore = if (secondaryFilter.isActive) {
        filteredRows.size > visibleRows.size
    } else {
        rows.isNotEmpty() && rows.size >= shownLimit && (totals?.count ?: 0L) > rows.size
    }

    val dateWindowHash = remember(query.fromDay, query.toDay, query.fromEpochMs, query.toEpochMs) {
        "${query.fromDay}_${query.toDay}_${query.fromEpochMs}_${query.toEpochMs}".hashCode().toString(16)
    }
    val isWorkspaceActive = org.nsh07.pomodoro.ui.workspace.LocalWorkspaceActive.current
    val streamKey = remember(preset.id, observedVersion?.id, query.sort.name, dateWindowHash) {
        FeedProgressStreamKey.presetRank(
            presetId = preset.id,
            revisionId = observedVersion?.id.orEmpty(),
            sort = query.sort.name,
            dateWindowHash = dateWindowHash
        )
    }
    val progressController = if (enableProgressRestore) {
        rememberPtiloFeedProgressController(
            streamKey = streamKey,
            items = illustItems,
            onRequestMore = { shownLimit += 50 },
            repository = feedProgressRepository,
            accountId = accountId,
            settings = settings,
            active = isWorkspaceActive && observedVersion != null
        )
    } else null
    LaunchedEffect(progressController?.targetCheckpoint) {
        val cp = progressController?.targetCheckpoint ?: return@LaunchedEffect
        val needed = maxOf(50, cp.approxIndex + 25)
        if (shownLimit < needed) {
            shownLimit = needed
        }
    }

    val headerBlock: @Composable () -> Unit = {
        Column(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PresetRankingSummary(
                title = preset.name,
                archived = archived,
                totals = totals,
                run = run,
                busy = busy,
                error = error ?: exportNotice,
                primaryLabel = primaryLabel,
                canControl = canControl,
                hasVersions = versions.size > 1,
                hasRows = filteredRows.isNotEmpty(),
                onPrimaryAction = {
                    exportNotice = null
                    val task = run
                    if (canControl && task != null && task.reason != "coverage_incomplete") collect(task.mode, resume = true)
                    else if (primary == PresetCollectionMode.BACKFILL && filter.startDate == null && !ignorePresetDates) dialog = "backfill"
                    else collect(primary)
                },
                onPause = { control(PresetRunStatus.PAUSED) },
                onCancel = { control(PresetRunStatus.CANCELLED) },
                onOpenBackfill = { dialog = "backfill" },
                onOpenSettings = { dialog = "settings" },
                onOpenVersions = { dialog = "versions" },
                onExportCsv = {
                    clipboard.setText(AnnotatedString(exportPresetRankingCsv(filteredRows)))
                    exportNotice = "已复制 ${filteredRows.size} 条排行数据为 CSV"
                },
                onExportJson = {
                    clipboard.setText(AnnotatedString(exportPresetRankingJson(filteredRows)))
                    exportNotice = "已复制 ${filteredRows.size} 条排行数据为 JSON"
                }
            )
            PresetRankingFilters(
                query = query,
                change = { query = it; exportNotice = null },
                dates = { dialog = "filter" },
                formula = { dialog = "formula" },
                secondaryFilterCount = secondaryFilter.activeCount,
                onOpenSecondaryFilter = { dialog = "secondary_filter" },
                layoutSwitcher = { PtiloFeedLayoutSwitch(FeedLayoutDestination.SEARCH, settings) }
            )
            LocalRankingActiveFilterRibbon(
                filter = secondaryFilter,
                matchedCount = filteredRows.size,
                scannedCount = rows.size,
                onChange = { secondaryFilter = it; exportNotice = null },
                onOpenSheet = { dialog = "secondary_filter" }
            )
        }
    }

    if (illustItems.isEmpty()) {
        Column(Modifier.fillMaxSize().padding(bottom = bottomPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            headerBlock()
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if ((totals?.count ?: 0L) == 0L) "尚未采集作品" else "当前时间或筛选条件下暂无符合作品",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!archived && (totals?.count ?: 0L) == 0L) {
                        Button(
                            enabled = !busy,
                            shape = CircleShape,
                            onClick = {
                                if (primary == PresetCollectionMode.BACKFILL && filter.startDate == null && !ignorePresetDates) dialog = "backfill"
                                else collect(primary)
                            }
                        ) { Text("立即开始采集") }
                    }
                }
            }
        }
    } else {
        PtiloIllustFeedLayout(
            items = illustItems,
            settings = settings,
            layoutMode = settings.searchFeedLayout,
            selectedId = selectedId,
            bottomPadding = bottomPadding,
            minCardWidth = gridMinDp,
            spacing = spacing,
            hasMore = hasMore,
            isLoading = false,
            onLoadMore = { shownLimit += 50 },
            loadMoreLabel = "加载更多排行作品",
            onSelectIllust = onSelectIllust,
            onQuickDownload = onQuickDownload,
            progressController = progressController,
            header = headerBlock,
            muteContext = MuteFilterContext.LOCAL_RANKING,
            itemContent = { illust, card ->
                val rankEntry = rankLookup[illust.id]
                Box(modifier = Modifier.fillMaxWidth()) {
                    card()
                    if (rankEntry != null) {
                        val (rank, row) = rankEntry
                        PresetRankBadgeOverlay(
                            rank = rank,
                            row = row,
                            sort = query.sort,
                            onInspectMetrics = {
                                inspectedRow = row
                                samples = emptyList()
                                scope.launch { observedVersion?.id?.let { samples = repo.samples(accountId, it, row.work.id) } }
                            },
                            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
                        )
                    }
                }
            }
        )
    }

    when (dialog) {
        "backfill" -> {
            val today = remember { pixivPublicationDay(currentTimeMillis()) }
            PtiloExpressiveDateTimeRangeDialog(
                title = "补采发布日期",
                subtitle = "支持开始留空至今天、两端留空或选「不限时间」全量补采",
                includeTime = false,
                allowUnrestricted = true,
                initialUnrestricted = ignorePresetDates,
                initialStart = null,
                initialEnd = if (ignorePresetDates) null else ExpressiveDateTime.fromLocalDate(today, 23, 59),
                confirmLabel = "开始补采",
                onDismiss = { dialog = null },
                onConfirm = { result ->
                    dialog = null
                    val window = if (result.unrestricted) {
                        PresetDateWindow(from = null, to = null)
                    } else {
                        PresetDateWindow(
                            from = result.start?.toIsoDate(),
                            to = result.end?.toIsoDate()
                        )
                    }
                    collect(PresetCollectionMode.BACKFILL, window)
                }
            )
        }
        "filter" -> PtiloExpressiveDateTimeRangeDialog(
            title = "筛选发布时间范围",
            subtitle = "支持年/月/日/时/分精确筛选或选「不限时间」查看全部",
            includeTime = true,
            allowUnrestricted = true,
            initialUnrestricted = query.fromDay == null && query.toDay == null && query.fromEpochMs == null && query.toEpochMs == null,
            initialStart = query.fromEpochMs?.let { ExpressiveDateTime.fromEpochMillis(it) }
                ?: query.fromDay?.let { ExpressiveDateTime.parseFlexible(it) },
            initialEnd = query.toEpochMs?.let { ExpressiveDateTime.fromEpochMillis(it) }
                ?: query.toDay?.let { ExpressiveDateTime.parseFlexible(it, 23, 59) },
            confirmLabel = "应用筛选",
            onDismiss = { dialog = null },
            onConfirm = { result ->
                dialog = null
                query = if (result.unrestricted) {
                    query.copy(fromDay = null, toDay = null, fromEpochMs = null, toEpochMs = null)
                } else {
                    query.copy(
                        fromDay = null,
                        toDay = null,
                        fromEpochMs = result.start?.toEpochMillis(endOfMinute = false),
                        toEpochMs = result.end?.toEpochMillis(endOfMinute = true)
                    )
                }
            }
        )
        "secondary_filter" -> LocalRankingSecondaryFilterSheet(
            windowTier = windowTier,
            filter = secondaryFilter,
            onChange = { secondaryFilter = it; exportNotice = null },
            onDismiss = { dialog = null }
        )
        "formula" -> PresetRankingFormulaDialog(query.weights, { dialog = null }) {
            query = query.copy(sort = PresetRankSort.FORMULA, weights = it)
            dialog = null
        }
        "settings" -> PresetRankingSettingsDialog(preset.collectionConfig, conditions, { dialog = null }) { config, global ->
            onConfigure(config, global)
            dialog = null
        }
        "versions" -> AlertDialog(
            onDismissRequest = { dialog = null },
            shape = MaterialTheme.shapes.extraLargeIncreased,
            title = { Text("采集历史版本") },
            text = {
                Column(Modifier.heightIn(max = 300.dp)) {
                    versions.take(12).forEach { version ->
                        TextButton(onClick = { versionId = version.id.takeIf { version.archivedAt != null }; dialog = null }) {
                            Text(if (version.archivedAt == null) "当前版本" else "归档 · ${rankDate(version.archivedAt)}")
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text("关闭") } }
        )
    }

    inspectedRow?.let { selected ->
        PresetWorkHistoryDialog(
            row = selected,
            samples = samples,
            onOpenDetail = { onSelectIllust(selected.work.toIllustSummary()) }
        ) { inspectedRow = null }
    }
}
