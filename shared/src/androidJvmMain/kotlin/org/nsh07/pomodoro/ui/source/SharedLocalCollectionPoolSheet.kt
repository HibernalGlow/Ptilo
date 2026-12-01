package org.nsh07.pomodoro.ui.source

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.util.UUID
import kotlinx.coroutines.launch
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.contracts.ContentRating
import org.ptilo.core.contracts.MediaKey
import org.ptilo.core.contracts.SourceIds
import org.ptilo.core.contracts.UnifiedArtwork
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.core.domain.source.BooruSiteConfig
import org.ptilo.core.domain.source.LocalCollectionPool
import org.ptilo.core.domain.source.LocalCollectionPoolRepository
import org.ptilo.core.domain.source.LocalPoolArtworkRecord
import org.ptilo.core.domain.source.LocalPoolQueryCompiler
import org.ptilo.core.domain.source.LocalPoolSort
import org.ptilo.core.domain.source.LocalPoolStatus
import org.ptilo.infrastructure.booru.LocalPoolCollectMode
import org.ptilo.infrastructure.booru.LocalPoolCollector
import org.ptilo.infrastructure.storage.PtiloStorageProvider

internal fun resolveLocalPoolRepositoryOrNull(): LocalCollectionPoolRepository? = runCatching {
    val koin = org.koin.mp.KoinPlatformTools.defaultContext().getOrNull() ?: return null
    koin.getOrNull<LocalCollectionPoolRepository>()
        ?: koin.getOrNull<PtiloStorageProvider>()?.localCollectionPoolRepository
}.getOrNull()

/**
 * 跨图源按需本地采集池对话框（阶段 3 UI 入口）：
 * - 一键将当前搜索保存为按需本地采集池（无需繁琐表单）；
 * - 支持增量追新 / 历史游标回溯 / 热度快照刷新与实时进度条；
 * - 支持本地倒排多 Tag 自由检索（突破 Danbooru 2~3 标签与 Moebooru 6 标签限制）及 MD5 跨源去重。
 */
@Composable
internal fun SharedLocalCollectionPoolDialog(
    settings: PtiloSettings,
    activeSourceId: String,
    currentQuery: String,
    enabledBooruSites: List<BooruSiteConfig>,
    onSelectArtwork: (PtiloArtworkItem) -> Unit,
    onDismiss: () -> Unit,
    repository: LocalCollectionPoolRepository? = remember { resolveLocalPoolRepositoryOrNull() }
) {
    val scope = rememberCoroutineScope()
    val collector = remember(repository) {
        repository?.let { LocalPoolCollector(SharedMultiSourceSearchAdapter.booruRegistry, it) }
    }

    var pools by remember { mutableStateOf<List<LocalCollectionPool>>(emptyList()) }
    var countsByPool by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var activeTab by remember { mutableStateOf(0) } // 0 = 采集池管理, 1 = 本地多 Tag 检索
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var runningPoolId by remember { mutableStateOf<String?>(null) }

    var localQueryText by remember { mutableStateOf(currentQuery) }
    var selectedPoolFilter by remember { mutableStateOf<String?>(null) }
    var selectedSort by remember { mutableStateOf(LocalPoolSort.LATEST) }
    var dedupeByMd5 by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<LocalPoolArtworkRecord>>(emptyList()) }

    suspend fun reloadPools() {
        val repo = repository ?: return
        val loaded = repo.listPools()
        pools = loaded
        countsByPool = loaded.associate { it.poolId to repo.countArtworks(poolId = it.poolId) }
    }

    suspend fun runLocalSearch() {
        val repo = repository ?: return
        val compiled = LocalPoolQueryCompiler.compile(
            rawQuery = localQueryText,
            poolId = selectedPoolFilter,
            deduplicateByMd5 = dedupeByMd5,
            sort = selectedSort,
            limit = 80
        )
        searchResults = repo.queryArtworks(compiled)
    }

    LaunchedEffect(repository) {
        reloadPools()
        runLocalSearch()
    }

    val siteById = remember(enabledBooruSites, settings.ptiloExtensions.booru.sites) {
        (settings.ptiloExtensions.booru.sites + enabledBooruSites).associateBy { it.id }
    }
    val canQuickSaveCurrent = activeSourceId != SourceIds.PIXIV &&
        activeSourceId != SHARED_UNIFIED_SOURCE_ID &&
        currentQuery.isNotBlank() &&
        siteById.containsKey(activeSourceId)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 20.dp),
            shape = shapes.extraLarge,
            color = colorScheme.surfaceContainerLow,
            tonalElevation = 3.dp
        ) {
            SharedLocalCollectionPoolContent(
                pools = pools,
                countsByPool = countsByPool,
                siteDisplayName = { sid -> siteById[sid]?.displayName ?: sid },
                activeTab = activeTab,
                onTabChange = { next ->
                    activeTab = next
                    if (next == 1) scope.launch { runLocalSearch() }
                },
                canQuickSaveCurrent = canQuickSaveCurrent,
                quickSaveSourceLabel = siteById[activeSourceId]?.displayName ?: activeSourceId,
                quickSaveSeedQuery = currentQuery.trim(),
                onQuickSaveCurrent = {
                    val repo = repository ?: return@SharedLocalCollectionPoolContent
                    scope.launch {
                        val now = currentTimeMillis()
                        val pool = LocalCollectionPool(
                            poolId = "pool_${UUID.randomUUID().toString().take(8)}",
                            name = currentQuery.trim(),
                            sourceId = activeSourceId,
                            seedQuery = currentQuery.trim(),
                            maxRating = siteById[activeSourceId]?.maxRating ?: ContentRating.SENSITIVE,
                            createdAt = now,
                            updatedAt = now
                        )
                        repo.upsertPool(pool)
                        statusMessage = "已创建采集池「${pool.name}」"
                        reloadPools()
                    }
                },
                runningPoolId = runningPoolId,
                statusMessage = statusMessage,
                onTriggerCollect = { pool, mode ->
                    val col = collector ?: return@SharedLocalCollectionPoolContent
                    if (runningPoolId != null) return@SharedLocalCollectionPoolContent
                    scope.launch {
                        runningPoolId = pool.poolId
                        statusMessage = "正在执行 ${pool.name} (${mode.name})…"
                        runCatching {
                            col.collect(pool.poolId, settings.ptiloExtensions.booru, mode)
                        }.onSuccess { report ->
                            statusMessage = "${pool.name} 完成：新增 ${report.newArtworks}，更新 ${report.updatedArtworks}（${report.stoppedReason}）"
                        }.onFailure { err ->
                            statusMessage = "采集失败：${err.message ?: err::class.simpleName}"
                        }
                        runningPoolId = null
                        reloadPools()
                        if (activeTab == 1) runLocalSearch()
                    }
                },
                onDeletePool = { pool ->
                    val repo = repository ?: return@SharedLocalCollectionPoolContent
                    scope.launch {
                        repo.deletePool(pool.poolId, pruneOrphans = true)
                        if (selectedPoolFilter == pool.poolId) selectedPoolFilter = null
                        statusMessage = "已删除采集池「${pool.name}」"
                        reloadPools()
                    }
                },
                localQueryText = localQueryText,
                onLocalQueryChange = { localQueryText = it },
                selectedPoolFilter = selectedPoolFilter,
                onSelectPoolFilter = { next ->
                    selectedPoolFilter = next
                    scope.launch { runLocalSearch() }
                },
                selectedSort = selectedSort,
                onSelectSort = { next ->
                    selectedSort = next
                    scope.launch { runLocalSearch() }
                },
                dedupeByMd5 = dedupeByMd5,
                onToggleDedupeMd5 = {
                    dedupeByMd5 = !dedupeByMd5
                    scope.launch { runLocalSearch() }
                },
                onExecuteLocalSearch = { scope.launch { runLocalSearch() } },
                searchResults = searchResults,
                onOpenRecord = { rec ->
                    val site = siteById[rec.artwork.key.sourceId]
                    val caps = site?.let { SharedMultiSourceSearchAdapter.booruRegistry.capabilitiesFor(it) }
                        ?: org.ptilo.core.domain.workspace.ProviderCapabilityRegistry.forProvider(rec.artwork.key.sourceId)
                    val headers = if (site != null) {
                        val u = rec.artwork.previewUrl().ifBlank { rec.artwork.originalUrl() }
                        SharedMultiSourceSearchAdapter.booruRegistry.resolveMediaHeaders(site, u)
                    } else {
                        emptyMap()
                    }
                    onSelectArtwork(
                        rec.artwork.toPtiloArtworkItem(
                            sourceDisplayName = site?.displayName ?: rec.artwork.key.sourceId,
                            siteConfig = site,
                            capabilities = caps,
                            mediaHeaders = headers
                        )
                    )
                },
                onDismiss = onDismiss
            )
        }
    }
}

@Composable
internal fun SharedLocalCollectionPoolContent(
    pools: List<LocalCollectionPool>,
    countsByPool: Map<String, Int>,
    siteDisplayName: (String) -> String,
    activeTab: Int,
    onTabChange: (Int) -> Unit,
    canQuickSaveCurrent: Boolean,
    quickSaveSourceLabel: String,
    quickSaveSeedQuery: String,
    onQuickSaveCurrent: () -> Unit,
    runningPoolId: String?,
    statusMessage: String?,
    onTriggerCollect: (LocalCollectionPool, LocalPoolCollectMode) -> Unit,
    onDeletePool: (LocalCollectionPool) -> Unit,
    localQueryText: String,
    onLocalQueryChange: (String) -> Unit,
    selectedPoolFilter: String?,
    onSelectPoolFilter: (String?) -> Unit,
    selectedSort: LocalPoolSort,
    onSelectSort: (LocalPoolSort) -> Unit,
    dedupeByMd5: Boolean,
    onToggleDedupeMd5: () -> Unit,
    onExecuteLocalSearch: () -> Unit,
    searchResults: List<LocalPoolArtworkRecord>,
    onOpenRecord: (LocalPoolArtworkRecord) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "按需本地采集池",
                    style = typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "只采关注标签，本地倒排自由多 Tag 检索",
                    style = typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(onClick = onDismiss) {
                Text("关闭", maxLines = 1)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = activeTab == 0,
                onClick = { onTabChange(0) },
                label = { Text("采集池 (${pools.size})", maxLines = 1) },
                shape = CircleShape
            )
            FilterChip(
                selected = activeTab == 1,
                onClick = { onTabChange(1) },
                label = { Text("本地多 Tag 检索", maxLines = 1) },
                shape = CircleShape
            )
        }

        if (runningPoolId != null) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        if (!statusMessage.isNullOrBlank()) {
            Surface(
                shape = shapes.small,
                color = colorScheme.secondaryContainer.copy(alpha = 0.72f),
                contentColor = colorScheme.onSecondaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = statusMessage,
                    style = typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        if (activeTab == 0) {
            if (canQuickSaveCurrent) {
                Surface(
                    shape = shapes.medium,
                    color = colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "当前搜索：$quickSaveSeedQuery",
                                style = typography.labelLarge,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "图源：$quickSaveSourceLabel",
                                style = typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(
                            onClick = onQuickSaveCurrent,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("存为采集池", maxLines = 1)
                        }
                    }
                }
            }

            if (pools.isEmpty()) {
                Surface(
                    shape = shapes.medium,
                    color = colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "暂无本地采集池。在 Booru 图源输入 1~2 个核心标签后，可一键保存为按需采集池。",
                        style = typography.bodyMedium,
                        color = colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(pools, key = { it.poolId }) { pool ->
                        val count = countsByPool[pool.poolId] ?: 0
                        val busy = runningPoolId == pool.poolId
                        Surface(
                            shape = shapes.medium,
                            color = colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = pool.name,
                                            style = typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${siteDisplayName(pool.sourceId)} · ${pool.seedQuery} · $count 条",
                                            style = typography.bodySmall,
                                            color = colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = if (pool.status == LocalPoolStatus.FAILED) {
                                            colorScheme.errorContainer
                                        } else {
                                            colorScheme.secondaryContainer
                                        }
                                    ) {
                                        Text(
                                            text = pool.status.name,
                                            style = typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            maxLines = 1
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    FilledTonalButton(
                                        onClick = { onTriggerCollect(pool, LocalPoolCollectMode.INCREMENTAL) },
                                        enabled = runningPoolId == null,
                                        shape = CircleShape,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.height(32.dp)
                                    ) {
                                        Text(if (busy) "采集中…" else "增量追新", style = typography.labelMedium, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = { onTriggerCollect(pool, LocalPoolCollectMode.BACKFILL) },
                                        enabled = runningPoolId == null,
                                        shape = CircleShape,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.height(32.dp)
                                    ) {
                                        Text("历史回溯", style = typography.labelMedium, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = { onTriggerCollect(pool, LocalPoolCollectMode.SNAPSHOT_REFRESH) },
                                        enabled = runningPoolId == null,
                                        shape = CircleShape,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.height(32.dp)
                                    ) {
                                        Text("刷新热度", style = typography.labelMedium, maxLines = 1)
                                    }
                                    TextButton(
                                        onClick = { onDeletePool(pool) },
                                        enabled = runningPoolId == null,
                                        colors = ButtonDefaults.textButtonColors(contentColor = colorScheme.error),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        modifier = Modifier.height(32.dp)
                                    ) {
                                        Text("删除", style = typography.labelMedium, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = localQueryText,
                    onValueChange = onLocalQueryChange,
                    placeholder = { Text("多 Tag 组合：tag1 tag2 -exclude score:>=50", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = onExecuteLocalSearch,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text("检索", maxLines = 1)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    LocalPoolSort.LATEST to "最新",
                    LocalPoolSort.SCORE_DESC to "高分",
                    LocalPoolSort.SCORE_GROWTH_DESC to "热度增长",
                    LocalPoolSort.FAVORITES_DESC to "收藏"
                ).forEach { (sortOpt, label) ->
                    FilterChip(
                        selected = selectedSort == sortOpt,
                        onClick = { onSelectSort(sortOpt) },
                        label = { Text(label, maxLines = 1) },
                        shape = CircleShape
                    )
                }
                FilterChip(
                    selected = dedupeByMd5,
                    onClick = onToggleDedupeMd5,
                    label = { Text("MD5 去重", maxLines = 1) },
                    shape = CircleShape
                )
            }

            if (pools.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AssistChip(
                        onClick = { onSelectPoolFilter(null) },
                        label = { Text(if (selectedPoolFilter == null) "✓ 全部池" else "全部池", maxLines = 1) },
                        shape = CircleShape
                    )
                    pools.forEach { pool ->
                        AssistChip(
                            onClick = { onSelectPoolFilter(pool.poolId) },
                            label = {
                                Text(
                                    text = if (selectedPoolFilter == pool.poolId) "✓ ${pool.name}" else pool.name,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            shape = CircleShape
                        )
                    }
                }
            }

            HorizontalDivider()

            if (searchResults.isEmpty()) {
                Text(
                    text = "本地采集库暂无匹配结果，可调整标签表达式或先执行一次增量采集。",
                    style = typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(searchResults, key = { it.artwork.key.toCanonicalString() }) { rec ->
                        Surface(
                            shape = shapes.small,
                            color = colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenRecord(rec) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = rec.artwork.displayTitle(),
                                        style = typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${siteDisplayName(rec.artwork.key.sourceId)} · #${rec.artwork.key.nativeId}",
                                        style = typography.labelSmall,
                                        color = colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                val deltaSuffix = rec.scoreDelta?.takeIf { it != 0 }?.let { " (Δ$it)" }.orEmpty()
                                Text(
                                    text = "★ ${rec.artwork.score}$deltaSuffix",
                                    style = typography.labelMedium,
                                    color = colorScheme.primary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview(name = "本地采集池 · 360dp 窄屏亮色", widthDp = 360, heightDp = 640, showBackground = true)
@Composable
private fun SharedLocalCollectionPoolPreviewNarrowLight() {
    TomatoTheme(darkTheme = false) {
        Surface(color = colorScheme.surfaceContainerLow) {
            SharedLocalCollectionPoolContent(
                pools = samplePreviewPools(),
                countsByPool = mapOf("pool_1" to 1240, "pool_2" to 680),
                siteDisplayName = { if (it == SourceIds.BOORU_DANBOORU) "Danbooru" else "Gelbooru" },
                activeTab = 0,
                onTabChange = {},
                canQuickSaveCurrent = true,
                quickSaveSourceLabel = "Danbooru",
                quickSaveSeedQuery = "ptilopsis_(arknights) scenery",
                onQuickSaveCurrent = {},
                runningPoolId = null,
                statusMessage = "已同步 1240 条本地元数据（仅占 ~1.8 MB）",
                onTriggerCollect = { _, _ -> },
                onDeletePool = {},
                localQueryText = "",
                onLocalQueryChange = {},
                selectedPoolFilter = null,
                onSelectPoolFilter = {},
                selectedSort = LocalPoolSort.LATEST,
                onSelectSort = {},
                dedupeByMd5 = false,
                onToggleDedupeMd5 = {},
                onExecuteLocalSearch = {},
                searchResults = emptyList(),
                onOpenRecord = {},
                onDismiss = {}
            )
        }
    }
}

@Preview(name = "本地多 Tag 检索 · 360dp 窄屏暗色", widthDp = 360, heightDp = 640, showBackground = true)
@Composable
private fun SharedLocalCollectionPoolPreviewQueryDark() {
    TomatoTheme(darkTheme = true) {
        Surface(color = colorScheme.surfaceContainerLow) {
            SharedLocalCollectionPoolContent(
                pools = samplePreviewPools(),
                countsByPool = mapOf("pool_1" to 1240, "pool_2" to 680),
                siteDisplayName = { if (it == SourceIds.BOORU_DANBOORU) "Danbooru" else "Gelbooru" },
                activeTab = 1,
                onTabChange = {},
                canQuickSaveCurrent = false,
                quickSaveSourceLabel = "Danbooru",
                quickSaveSeedQuery = "",
                onQuickSaveCurrent = {},
                runningPoolId = null,
                statusMessage = null,
                onTriggerCollect = { _, _ -> },
                onDeletePool = {},
                localQueryText = "ptilopsis_(arknights) 1girl clouds -ai_generated score:>=80",
                onLocalQueryChange = {},
                selectedPoolFilter = "pool_1",
                onSelectPoolFilter = {},
                selectedSort = LocalPoolSort.SCORE_GROWTH_DESC,
                onSelectSort = {},
                dedupeByMd5 = true,
                onToggleDedupeMd5 = {},
                onExecuteLocalSearch = {},
                searchResults = listOf(
                    LocalPoolArtworkRecord(
                        artwork = UnifiedArtwork(
                            key = MediaKey(SourceIds.BOORU_DANBOORU, "901234"),
                            title = "Ptilopsis in Clouds",
                            score = 192,
                            favoriteCount = 140
                        ),
                        collectedAt = 1_760_000_000_000L,
                        updatedAt = 1_760_000_000_000L,
                        scoreDelta = 48
                    )
                ),
                onOpenRecord = {},
                onDismiss = {}
            )
        }
    }
}

private fun samplePreviewPools(): List<LocalCollectionPool> = listOf(
    LocalCollectionPool(
        poolId = "pool_1",
        name = "白面鸮精选",
        sourceId = SourceIds.BOORU_DANBOORU,
        seedQuery = "ptilopsis_(arknights)",
        status = LocalPoolStatus.COMPLETED,
        createdAt = 1_760_000_000_000L,
        updatedAt = 1_760_000_000_000L
    ),
    LocalCollectionPool(
        poolId = "pool_2",
        name = "Gelbooru 明日方舟热度",
        sourceId = SourceIds.BOORU_GELBOORU,
        seedQuery = "arknights",
        status = LocalPoolStatus.PARTIAL,
        createdAt = 1_760_000_000_000L,
        updatedAt = 1_760_000_000_000L
    )
)
