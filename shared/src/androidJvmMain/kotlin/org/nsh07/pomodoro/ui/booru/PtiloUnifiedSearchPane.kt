package org.nsh07.pomodoro.ui.booru

import java.io.File
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.PtiloAsyncImage
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.ContentRating
import org.ptilo.core.contracts.SourceIds
import org.ptilo.core.contracts.UnifiedArtwork
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.defaultPlatformFileSystem
import org.ptilo.core.domain.source.ArtworkPage
import org.ptilo.core.domain.source.BooruDownloadTaskRepository
import org.ptilo.core.domain.source.BooruSiteConfig
import org.ptilo.core.domain.source.MultiSourceKeepRepository
import org.ptilo.core.domain.source.TagCrossSourceMapper
import org.ptilo.core.domain.source.TagMappingStatus
import org.ptilo.core.domain.source.TagWorkspaceEngine
import org.ptilo.core.domain.source.UnifiedSearchFilter
import org.ptilo.core.domain.source.UnifiedSearchFilterEvaluator
import org.ptilo.core.domain.source.UnifiedSearchSnapshot
import org.ptilo.core.domain.source.UnifiedSearchSort
import org.ptilo.core.domain.source.extractPixivIllustId
import org.ptilo.core.domain.source.toUnifiedArtwork
import org.ptilo.infrastructure.booru.BooruGlobalDownloadHub
import org.ptilo.infrastructure.booru.BooruHttpClientFactory
import org.ptilo.infrastructure.booru.BooruSourceRegistry
import org.ptilo.infrastructure.booru.GlobalProxyFallback
import org.ptilo.infrastructure.booru.UnifiedMultiSourceSearchEngine
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.search

internal const val UNIFIED_SEARCH_SOURCE_ID = "ptilo.unified_search"

/**
 * 搜索页顶部图源切换胶囊栏（抽离自 PtiloSearchPage 以控制单文件行数）。
 */
@Composable
internal fun PtiloSearchSourceBar(
    activeSourceId: String,
    workspaceHasPixiv: Boolean,
    enabledBooruSites: List<BooruSiteConfig>,
    onSelectSource: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        item(key = MULTI_SOURCE_DISCOVERY_SOURCE_ID) {
            FilterChip(
                selected = activeSourceId == MULTI_SOURCE_DISCOVERY_SOURCE_ID,
                onClick = { onSelectSource(MULTI_SOURCE_DISCOVERY_SOURCE_ID) },
                label = { Text("主动发现", maxLines = 1) }
            )
        }
        item(key = UNIFIED_SEARCH_SOURCE_ID) {
            FilterChip(
                selected = activeSourceId == UNIFIED_SEARCH_SOURCE_ID,
                onClick = { onSelectSource(UNIFIED_SEARCH_SOURCE_ID) },
                label = { Text("跨源混搜", maxLines = 1) }
            )
        }
        if (workspaceHasPixiv) {
            item(key = SourceIds.PIXIV) {
                FilterChip(
                    selected = activeSourceId == SourceIds.PIXIV,
                    onClick = { onSelectSource(SourceIds.PIXIV) },
                    label = { Text("Pixiv", maxLines = 1) }
                )
            }
        }
        items(enabledBooruSites, key = { it.id }) { site ->
            FilterChip(
                selected = activeSourceId == site.id,
                onClick = { onSelectSource(site.id) },
                label = { Text(site.displayName, maxLines = 1) }
            )
        }
    }
}

/**
 * 跨图源统一搜索面板（Phase 1）：
 * - 单一搜索框同时检索 Pixiv + 多个独立可控的 Booru 图源；
 * - 实时展示标签跨图源映射预览、智能纠错提示与条件降级说明；
 * - 混合结果带来源徽章与本地二次筛选（来源 / 分级 / 作者与标签 / 排序），并支持打开标签工作台。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloUnifiedSearchPane(
    query: String,
    settings: PtiloSettings,
    workspaceHasPixiv: Boolean,
    enabledBooruSites: List<BooruSiteConfig>,
    pixivUseCases: PixivUseCases?,
    bottomPadding: Dp,
    onQueryChange: (String) -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onOpenPixivIllust: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val booruSettings = settings.ptiloExtensions.booru
    val tagWorkspace = settings.ptiloExtensions.tagWorkspace
    val unifiedPrefs = settings.ptiloExtensions.unifiedSearch

    val availableSourceIds = remember(workspaceHasPixiv, enabledBooruSites) {
        buildList {
            if (workspaceHasPixiv) add(SourceIds.PIXIV)
            enabledBooruSites.forEach { add(it.id) }
        }
    }
    val siteById = remember(enabledBooruSites) { enabledBooruSites.associateBy { it.id } }

    var activeSourceIds by remember(availableSourceIds, unifiedPrefs.enabledSourceIds) {
        val saved = unifiedPrefs.enabledSourceIds.filter { it in availableSourceIds }
        mutableStateOf(saved.ifEmpty { availableSourceIds })
    }
    var inputText by remember(query) { mutableStateOf(query) }
    var snapshot by remember { mutableStateOf<UnifiedSearchSnapshot?>(null) }
    var loading by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(UnifiedSearchFilter(maxRating = unifiedPrefs.lastMaxRating)) }
    var showTagWorkspace by remember { mutableStateOf(false) }
    var selectedBooruArtwork by remember { mutableStateOf<Pair<UnifiedArtwork, BooruSiteConfig>?>(null) }

    val globalProxy = remember(settings.desktopProxyType, settings.desktopProxyHost, settings.desktopProxyPort) {
        GlobalProxyFallback(
            type = settings.desktopProxyType,
            host = settings.desktopProxyHost,
            port = settings.desktopProxyPort
        )
    }
    val registry = remember(globalProxy) {
        BooruSourceRegistry(globalProxyProvider = { globalProxy })
    }
    val downloadPersistence: BooruDownloadTaskRepository? = remember {
        runCatching {
            org.koin.mp.KoinPlatformTools.defaultContext().getOrNull()?.getOrNull<BooruDownloadTaskRepository>()
        }.getOrNull()
    }
    val downloadManager = remember(settings.desktopDownloadDir, globalProxy, downloadPersistence) {
        val baseDir = settings.desktopDownloadDir.takeIf { it.isNotBlank() }
            ?: defaultPlatformFileSystem().defaultDownloadsDir()
        BooruGlobalDownloadHub.getOrCreate(
            rootDir = File(baseDir, "Booru"),
            persistence = downloadPersistence,
            clientFactory = { targetSite ->
                if (targetSite != null) BooruHttpClientFactory.buildClient(targetSite, globalProxy)
                else okhttp3.OkHttpClient()
            }
        )
    }
    val keepRepo: MultiSourceKeepRepository? = remember {
        runCatching {
            org.koin.mp.KoinPlatformTools.defaultContext().getOrNull()?.getOrNull<MultiSourceKeepRepository>()
        }.getOrNull()
    }

    val engine = remember(registry, pixivUseCases) {
        UnifiedMultiSourceSearchEngine(
            booruRegistry = registry,
            pixivSearchProvider = pixivUseCases?.let { uc ->
                { mappedQuery, cursor, limit ->
                    val resp = uc.searchIllustrations(
                        query = mappedQuery,
                        limit = limit,
                        cursor = cursor
                    )
                    val data = resp.data ?: throw IllegalStateException(resp.error?.message ?: "Pixiv 搜索失败")
                    ArtworkPage(
                        sourceId = SourceIds.PIXIV,
                        items = data.items.map { it.toUnifiedArtwork() },
                        nextCursor = data.nextCursor,
                        hasMore = !data.nextCursor.isNullOrBlank()
                    )
                }
            }
        )
    }

    val mappingPreviews = remember(inputText, activeSourceIds, siteById, tagWorkspace, booruSettings.customTagTranslations) {
        if (inputText.isBlank()) emptyList()
        else activeSourceIds.map { sid ->
            val site = siteById[sid]
            TagCrossSourceMapper.mapQueryForSource(
                rawQuery = inputText,
                sourceId = sid,
                sourceDisplayName = site?.displayName ?: "Pixiv",
                engineType = site?.engineType,
                workspaceSettings = tagWorkspace,
                customTranslations = booruSettings.customTagTranslations
            )
        }
    }

    val correctionHints = remember(inputText, tagWorkspace) {
        TagWorkspaceEngine.analyzeTagHints(inputText, tagWorkspace)
    }

    fun persistUnifiedPrefs(nextSources: List<String> = activeSourceIds, executedQuery: String? = null) {
        val nextHistory = if (!executedQuery.isNullOrBlank()) {
            (listOf(executedQuery.trim()) + unifiedPrefs.recentQueries).distinct().take(30)
        } else unifiedPrefs.recentQueries
        val nextTagHistory = if (!executedQuery.isNullOrBlank()) {
            TagWorkspaceEngine.recordTagUsage(tagWorkspace.recentTagHistory, executedQuery, nextSources)
        } else tagWorkspace.recentTagHistory

        onUpdateSettings(
            settings.copy(
                ptiloExtensions = settings.ptiloExtensions.copy(
                    unifiedSearch = unifiedPrefs.copy(
                        enabledSourceIds = nextSources,
                        recentQueries = nextHistory,
                        lastMaxRating = filter.maxRating
                    ),
                    tagWorkspace = tagWorkspace.copy(recentTagHistory = nextTagHistory)
                )
            )
        )
    }

    fun executeSearch(raw: String, append: Boolean = false) {
        val clean = raw.trim()
        if (activeSourceIds.isEmpty()) return
        scope.launch {
            loading = true
            val cursors = if (append) snapshot?.nextCursorsBySource.orEmpty() else emptyMap()
            val result = engine.search(
                rawQuery = clean,
                targetSourceIds = activeSourceIds,
                booruSettings = booruSettings,
                tagWorkspaceSettings = tagWorkspace,
                maxRating = filter.maxRating,
                cursorsBySource = cursors,
                limitPerSource = 20
            )
            snapshot = if (append && snapshot != null) {
                val prev = snapshot!!
                result.copy(
                    items = (prev.items + result.items).distinctBy { it.key.toCanonicalString() }
                )
            } else {
                result
            }
            if (!append && clean.isNotEmpty()) {
                persistUnifiedPrefs(executedQuery = clean)
            }
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        if (inputText.isNotBlank() && snapshot == null) {
            executeSearch(inputText, append = false)
        }
    }

    val visibleItems = remember(snapshot?.items, filter) {
        UnifiedSearchFilterEvaluator.apply(snapshot?.items.orEmpty(), filter)
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxSize()
    ) {
        // 1. 统一搜索输入条 + 标签工作台入口
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = {
                    inputText = it
                    onQueryChange(it)
                },
                singleLine = true,
                placeholder = { Text("跨源搜索（支持中/英/日标签自动映射，-tag 排除）", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.weight(1f)
            )
            FilledTonalButton(
                onClick = { showTagWorkspace = true },
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
            ) {
                Text("标签台", maxLines = 1)
            }
            FilledTonalButton(
                onClick = { executeSearch(inputText, append = false) },
                shape = CircleShape,
                enabled = activeSourceIds.isNotEmpty() && !loading,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Icon(painterResource(Res.drawable.search), contentDescription = "跨源搜索", modifier = Modifier.size(18.dp))
            }
        }

        // 2. 各图源独立开关胶囊
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            items(availableSourceIds, key = { "toggle:$it" }) { sid ->
                val enabled = sid in activeSourceIds
                val label = siteById[sid]?.displayName ?: "Pixiv"
                FilterChip(
                    selected = enabled,
                    onClick = {
                        val next = if (enabled) activeSourceIds - sid else activeSourceIds + sid
                        activeSourceIds = next
                        persistUnifiedPrefs(nextSources = next)
                    },
                    label = { Text(label, maxLines = 1) }
                )
            }
        }

        // 3. 标签智能纠错建议条
        if (correctionHints.isNotEmpty()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(correctionHints, key = { "${it.originalTag}:${it.kind.name}" }) { hint ->
                    AssistChip(
                        onClick = {
                            val replacement = hint.suggestedTag ?: return@AssistChip
                            val updated = inputText.replace(hint.originalTag, replacement, ignoreCase = true)
                            inputText = updated
                            onQueryChange(updated)
                        },
                        label = {
                            Text(
                                text = "${hint.kind.displayName}: ${hint.originalTag} → ${hint.suggestedTag.orEmpty()}",
                                maxLines = 1
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = colorScheme.tertiaryContainer,
                            labelColor = colorScheme.onTertiaryContainer
                        )
                    )
                }
            }
        }

        // 4. 跨图源标签映射预览条
        if (mappingPreviews.isNotEmpty()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(mappingPreviews, key = { "map:${it.sourceId}" }) { mapped ->
                    val statusTag = when (mapped.status) {
                        TagMappingStatus.EXACT_MATCH -> "精确"
                        TagMappingStatus.TRANSLATED_MAPPING -> "映射"
                        TagMappingStatus.PARTIAL_DEGRADED -> "降级"
                        TagMappingStatus.UNSUPPORTED -> "跳过"
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = when (mapped.status) {
                            TagMappingStatus.PARTIAL_DEGRADED, TagMappingStatus.UNSUPPORTED -> colorScheme.errorContainer.copy(alpha = 0.7f)
                            TagMappingStatus.TRANSLATED_MAPPING -> colorScheme.secondaryContainer
                            TagMappingStatus.EXACT_MATCH -> colorScheme.surfaceContainerHigh
                        }
                    ) {
                        Text(
                            text = "${mapped.sourceDisplayName}: ${mapped.effectiveQuery.ifBlank { "(空)" }} [$statusTag]",
                            style = typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        // 5. 本地二次筛选与排序条
        if (snapshot != null && snapshot!!.items.isNotEmpty()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                items(UnifiedSearchSort.entries, key = { "sort:${it.name}" }) { sortMode ->
                    FilterChip(
                        selected = filter.sort == sortMode,
                        onClick = { filter = filter.copy(sort = sortMode) },
                        label = { Text(sortMode.displayName, maxLines = 1) }
                    )
                }
                item(key = "filter-rating") {
                    val nextRating = when (filter.maxRating) {
                        null -> ContentRating.GENERAL
                        ContentRating.GENERAL -> ContentRating.SENSITIVE
                        else -> null
                    }
                    FilterChip(
                        selected = filter.maxRating != null,
                        onClick = { filter = filter.copy(maxRating = nextRating) },
                        label = {
                            Text(
                                text = when (filter.maxRating) {
                                    ContentRating.GENERAL -> "仅全年龄"
                                    ContentRating.SENSITIVE -> "敏感及以下"
                                    else -> "全部分级"
                                },
                                maxLines = 1
                            )
                        }
                    )
                }
                if (filter.isActive) {
                    item(key = "filter-reset") {
                        TextButton(onClick = { filter = UnifiedSearchFilter() }) { Text("重置筛选") }
                    }
                }
            }
        }

        // 6. 单源故障隔离告警条（不阻塞其余健康图源）
        val warnings = snapshot?.warningsBySource.orEmpty()
        if (warnings.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colorScheme.errorContainer.copy(alpha = 0.85f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "${warnings.size} 个图源请求受限（已自动隔离，其余 ${snapshot?.succeededCount ?: 0} 个图源正常）",
                        style = typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onErrorContainer
                    )
                    warnings.entries.take(3).forEach { (sid, msg) ->
                        val name = siteById[sid]?.displayName ?: sid
                        Text(
                            text = "• $name: $msg",
                            style = typography.labelSmall,
                            color = colorScheme.onErrorContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 7. 混合搜索结果瀑布流
        when {
            loading && visibleItems.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ContainedLoadingIndicator()
                }
            }
            snapshot == null -> {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text("跨图源统一搜索", style = typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = "在上方输入标签（如 blue_eyes、白面鸮 或 风景），系统会并行向已勾选的 Pixiv 与 Booru 图源发起映射查询并交错展示结果。",
                            style = typography.bodySmall,
                            color = colorScheme.onSurfaceVariant
                        )
                        if (unifiedPrefs.recentQueries.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(unifiedPrefs.recentQueries.take(8), key = { "recent:$it" }) { recent ->
                                    AssistChip(
                                        onClick = {
                                            inputText = recent
                                            onQueryChange(recent)
                                            executeSearch(recent, append = false)
                                        },
                                        label = { Text(recent, maxLines = 1) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
            visibleItems.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("没有符合当前条件的跨源作品", color = colorScheme.onSurfaceVariant)
                }
            }
            else -> {
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Adaptive(minSize = 152.dp),
                    verticalItemSpacing = 10.dp,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = bottomPadding + 24.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(visibleItems, key = { it.key.toCanonicalString() }) { work ->
                        val sourceLabel = if (work.key.sourceId == SourceIds.PIXIV) {
                            "Pixiv"
                        } else {
                            siteById[work.key.sourceId]?.displayName ?: work.key.sourceId
                        }
                        UnifiedArtworkCard(
                            artwork = work,
                            sourceLabel = sourceLabel,
                            settings = settings,
                            onClick = {
                                if (work.key.sourceId == SourceIds.PIXIV) {
                                    work.extractPixivIllustId()?.let(onOpenPixivIllust)
                                } else {
                                    siteById[work.key.sourceId]?.let { targetSite ->
                                        selectedBooruArtwork = work to targetSite
                                    }
                                }
                            }
                        )
                    }
                    if (snapshot?.hasMore == true) {
                        item(span = StaggeredGridItemSpan.FullLine) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                            ) {
                                FilledTonalButton(
                                    enabled = !loading,
                                    onClick = { executeSearch(inputText, append = true) }
                                ) {
                                    Text(if (loading) "加载中..." else "加载更多跨源结果")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    selectedBooruArtwork?.let { (artwork, targetSite) ->
        BooruArtworkDetailDialog(
            artwork = artwork,
            site = targetSite,
            settings = settings,
            registry = registry,
            downloadManager = downloadManager,
            keepRepo = keepRepo,
            onDismiss = { selectedBooruArtwork = null },
            onSelectRelated = { related -> selectedBooruArtwork = related to targetSite },
            onTagClick = { clickedTag ->
                selectedBooruArtwork = null
                inputText = clickedTag
                onQueryChange(clickedTag)
                executeSearch(clickedTag, append = false)
            },
            onOpenPixivIllust = { illustId ->
                selectedBooruArtwork = null
                onOpenPixivIllust(illustId)
            }
        )
    }

    if (showTagWorkspace) {
        PtiloTagWorkspaceDialog(
            settings = settings,
            currentQuery = inputText,
            loadedArtworks = snapshot?.items.orEmpty(),
            onUpdateSettings = onUpdateSettings,
            onApplyQuery = { composed ->
                inputText = composed
                onQueryChange(composed)
                executeSearch(composed, append = false)
            },
            onAppendTag = { tag ->
                val updated = if (inputText.isBlank()) tag else "${inputText.trimEnd()} $tag"
                inputText = updated
                onQueryChange(updated)
            },
            onDismiss = { showTagWorkspace = false }
        )
    }
}

@Composable
private fun UnifiedArtworkCard(
    artwork: UnifiedArtwork,
    sourceLabel: String,
    settings: PtiloSettings,
    onClick: () -> Unit
) {
    val aspect = remember(artwork.width, artwork.height) {
        if (artwork.width > 0 && artwork.height > 0) {
            (artwork.width.toFloat() / artwork.height.toFloat()).coerceIn(0.58f, 1.75f)
        } else 0.82f
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colorScheme.surfaceContainerHigh,
        border = BorderStroke(0.5.dp, colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(aspect)
                    .background(colorScheme.surfaceContainerHighest)
            ) {
                PtiloAsyncImage(
                    url = artwork.previewUrl(),
                    settings = settings,
                    contentDescription = artwork.displayTitle(),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Surface(
                    shape = CircleShape,
                    color = if (artwork.key.sourceId == SourceIds.PIXIV) {
                        colorScheme.primaryContainer.copy(alpha = 0.94f)
                    } else {
                        colorScheme.secondaryContainer.copy(alpha = 0.94f)
                    },
                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                ) {
                    Text(
                        text = sourceLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (artwork.key.sourceId == SourceIds.PIXIV) {
                            colorScheme.onPrimaryContainer
                        } else {
                            colorScheme.onSecondaryContainer
                        },
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = colorScheme.surface.copy(alpha = 0.86f),
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                ) {
                    Text(
                        text = artwork.rating.shortCode.uppercase(),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Text(
                    text = artwork.displayTitle(),
                    style = typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "★ ${artwork.score} · ${artwork.width}×${artwork.height}",
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
