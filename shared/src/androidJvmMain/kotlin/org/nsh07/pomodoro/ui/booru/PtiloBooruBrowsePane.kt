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
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.material3.Button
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.PtiloAsyncImage
import org.ptilo.core.contracts.MediaKey
import org.ptilo.core.contracts.UnifiedArtwork
import org.ptilo.core.domain.DownloadTaskState
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.defaultPlatformFileSystem
import org.ptilo.core.domain.source.ArtworkPool
import org.ptilo.core.domain.source.ArtworkQuery
import org.ptilo.core.domain.source.BooruDownloadTaskRepository
import org.ptilo.core.domain.source.BooruSiteConfig
import org.ptilo.core.domain.source.BooruTagTranslator
import org.ptilo.core.domain.source.MultiSourceKeepRepository
import org.ptilo.core.domain.source.PopularPeriod
import org.ptilo.core.domain.source.TagSuggestion
import org.ptilo.core.domain.source.extractPixivIllustId
import org.ptilo.infrastructure.booru.BooruGlobalDownloadHub
import org.ptilo.infrastructure.booru.BooruHttpClientFactory
import org.ptilo.infrastructure.booru.BooruSourceRegistry
import org.ptilo.infrastructure.booru.GlobalProxyFallback
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.search

private enum class BooruFeedMode(val label: String) {
    SEARCH("标签搜索"),
    POPULAR("热门榜单"),
    POOLS("图集 Pool")
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloBooruBrowsePane(
    site: BooruSiteConfig,
    query: String,
    settings: PtiloSettings,
    bottomPadding: Dp,
    onQueryChange: (String) -> Unit,
    onUpdateSettings: ((PtiloSettings) -> Unit)? = null,
    onOpenPixivIllust: ((Long) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val localUpdateSettings = org.nsh07.pomodoro.ui.LocalPtiloUpdateSettings.current
    val actualUpdateSettings: (PtiloSettings) -> Unit = { updated ->
        onUpdateSettings?.invoke(updated) ?: localUpdateSettings?.invoke(updated)
    }
    val scope = rememberCoroutineScope()
    val customDict = settings.ptiloExtensions.booru.customTagTranslations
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

    val supportsPopular = remember(site.engineType) { registry.supportsPopular(site) }
    val supportsPools = remember(site.engineType) { registry.supportsPools(site) }
    val availableModes = remember(supportsPopular, supportsPools) {
        buildList {
            add(BooruFeedMode.SEARCH)
            if (supportsPopular) add(BooruFeedMode.POPULAR)
            if (supportsPools) add(BooruFeedMode.POOLS)
        }
    }
    var feedMode by remember(site.id) { mutableStateOf(BooruFeedMode.SEARCH) }
    var popularPeriod by remember(site.id) { mutableStateOf(PopularPeriod.DAY) }
    var popularPage by remember(site.id) { mutableIntStateOf(1) }

    var poolQuery by remember(site.id) { mutableStateOf("") }
    var pools by remember(site.id) { mutableStateOf<List<ArtworkPool>>(emptyList()) }
    var activePool by remember(site.id) { mutableStateOf<ArtworkPool?>(null) }
    var poolPage by remember(site.id) { mutableIntStateOf(1) }

    var inputText by remember(query) { mutableStateOf(query) }
    var items by remember(site.id) { mutableStateOf<List<UnifiedArtwork>>(emptyList()) }
    var nextCursor by remember(site.id) { mutableStateOf<String?>(null) }
    var loading by remember(site.id) { mutableStateOf(false) }
    var errorMessage by remember(site.id) { mutableStateOf<String?>(null) }
    var suggestions by remember(site.id) { mutableStateOf<List<TagSuggestion>>(emptyList()) }
    var selectedArtwork by remember { mutableStateOf<UnifiedArtwork?>(null) }

    var selectionMode by remember(site.id) { mutableStateOf(false) }
    var selectedKeys by remember(site.id) { mutableStateOf<Set<MediaKey>>(emptySet()) }
    var showQueueDialog by remember { mutableStateOf(false) }
    var showTagWorkspace by remember { mutableStateOf(false) }
    val downloadTasks by downloadManager.tasks.collectAsState()
    val activeDownloadCount = downloadTasks.count {
        it.state == DownloadTaskState.QUEUED || it.state == DownloadTaskState.RUNNING
    }

    fun loadPools(q: String) {
        scope.launch {
            loading = true
            errorMessage = null
            pools = registry.listPoolsSafely(site, query = q.trim(), page = 1)
            loading = false
        }
    }

    fun loadPoolPosts(pool: ArtworkPool, append: Boolean = false) {
        scope.launch {
            loading = true
            errorMessage = null
            val targetPage = if (append) poolPage + 1 else 1
            registry.getPoolPostsSafely(settings.ptiloExtensions.booru, site, pool.id, page = targetPage)
                .onSuccess { page ->
                    poolPage = targetPage
                    items = if (append) (items + page.items).distinctBy { it.key } else page.items
                    nextCursor = page.nextCursor
                }
                .onFailure { err -> errorMessage = err.message ?: "图集加载失败" }
            loading = false
        }
    }

    fun runLoad(raw: String, mode: BooruFeedMode = feedMode, period: PopularPeriod = popularPeriod, append: Boolean = false) {
        if (mode == BooruFeedMode.POOLS) {
            val pool = activePool
            if (pool != null) loadPoolPosts(pool, append = append) else loadPools(poolQuery)
            return
        }
        scope.launch {
            loading = true
            errorMessage = null
            val res = if (mode == BooruFeedMode.POPULAR && supportsPopular) {
                val targetPage = if (append) popularPage + 1 else 1
                registry.getPopularSafely(settings.ptiloExtensions.booru, site, period = period, page = targetPage, limit = 30)
                    .onSuccess { popularPage = targetPage }
            } else {
                val targetCursor = if (append) nextCursor else null
                registry.searchSafely(
                    settings = settings.ptiloExtensions.booru,
                    site = site,
                    query = ArtworkQuery(rawQuery = raw.trim(), cursor = targetCursor, limit = 30)
                )
            }
            res.onSuccess { page ->
                items = if (append) (items + page.items).distinctBy { it.key } else page.items
                nextCursor = page.nextCursor
            }.onFailure { err ->
                errorMessage = err.message ?: "加载失败"
            }
            loading = false
        }
    }

    LaunchedEffect(site.id, feedMode, popularPeriod, activePool?.id) {
        runLoad(inputText, mode = feedMode, period = popularPeriod, append = false)
    }

    LaunchedEffect(site.id, inputText, feedMode) {
        if (feedMode != BooruFeedMode.SEARCH) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        val lastToken = inputText.trim().substringAfterLast(' ').removePrefix("-")
        if (lastToken.length < 2) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        delay(260)
        suggestions = registry.autocompleteTagsSafely(site, lastToken, limit = 12)
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (availableModes.size > 1) {
                    items(availableModes, key = { it.name }) { mode ->
                        FilterChip(
                            selected = feedMode == mode,
                            onClick = {
                                feedMode = mode
                                if (mode != BooruFeedMode.POOLS) activePool = null
                            },
                            label = { Text(mode.label, maxLines = 1) }
                        )
                    }
                    if (feedMode == BooruFeedMode.POPULAR) {
                        items(PopularPeriod.entries, key = { it.name }) { period ->
                            FilterChip(
                                selected = popularPeriod == period,
                                onClick = { popularPeriod = period },
                                label = { Text(period.displayName, maxLines = 1) }
                            )
                        }
                    }
                }
                item(key = "batch-select") {
                    FilterChip(
                        selected = selectionMode,
                        onClick = {
                            selectionMode = !selectionMode
                            if (!selectionMode) selectedKeys = emptySet()
                        },
                        label = { Text(if (selectionMode) "退出批量 (${selectedKeys.size})" else "批量下载", maxLines = 1) }
                    )
                }
                item(key = "tag-workspace") {
                    AssistChip(
                        onClick = { showTagWorkspace = true },
                        label = { Text("标签工作台", maxLines = 1) }
                    )
                }
                item(key = "download-queue") {
                    AssistChip(
                        onClick = { showQueueDialog = true },
                        label = {
                            Text(
                                text = if (activeDownloadCount > 0) "下载队列 ($activeDownloadCount 进行中)" else "下载队列 (${downloadTasks.size})",
                                maxLines = 1
                            )
                        }
                    )
                }
            }

            if (feedMode == BooruFeedMode.POOLS && activePool == null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = poolQuery,
                        onValueChange = { poolQuery = it },
                        singleLine = true,
                        placeholder = { Text("搜索图集 Pool 名称…", maxLines = 1) },
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalButton(onClick = { loadPools(poolQuery) }, shape = CircleShape) {
                        Text("搜索")
                    }
                }
            } else if (feedMode == BooruFeedMode.POOLS && activePool != null) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            TextButton(onClick = { activePool = null }) { Text("← 返回图集") }
                            Text(
                                text = "${activePool!!.name} (${activePool!!.postCount} 张)",
                                style = typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (items.isNotEmpty()) {
                                FilledTonalButton(
                                    onClick = {
                                        downloadManager.enqueueBatch(items, site)
                                        showQueueDialog = true
                                    },
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Text("下载本页 (${items.size})", style = typography.labelMedium)
                                }
                            }
                        }
                        activePool!!.description.takeIf { it.isNotBlank() }?.let { desc ->
                            Text(
                                text = desc,
                                style = typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            } else if (feedMode == BooruFeedMode.SEARCH) {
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
                        placeholder = { Text("输入 Booru 标签（空格分隔，-tag 排除）", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalButton(
                        onClick = { runLoad(inputText, append = false) },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Icon(painterResource(Res.drawable.search), contentDescription = "搜索", modifier = Modifier.size(18.dp))
                    }
                }

                if (suggestions.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(suggestions, key = { it.name }) { tag ->
                            AssistChip(
                                onClick = {
                                    val prefix = inputText.trimEnd()
                                    val base = if (prefix.contains(' ')) prefix.substringBeforeLast(' ') + " " else ""
                                    val updated = "$base${tag.name} "
                                    inputText = updated
                                    onQueryChange(updated)
                                    suggestions = emptyList()
                                    runLoad(updated, append = false)
                                },
                                label = {
                                    val display = BooruTagTranslator.formatLabel(tag.name, tag.translatedName, customDict)
                                    Text(
                                        text = if (tag.postCount > 0) "$display (${tag.postCount})" else display,
                                        maxLines = 1
                                    )
                                },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = booruTagContainerColor(tag.category),
                                    labelColor = booruTagContentColor(tag.category)
                                )
                            )
                        }
                    }
                }
            }

            when {
                feedMode == BooruFeedMode.POOLS && activePool == null -> {
                    if (loading && pools.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { ContainedLoadingIndicator() }
                    } else if (pools.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("未找到图集 Pool", color = colorScheme.onSurfaceVariant)
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = bottomPadding + 24.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(pools, key = { it.id }) { pool ->
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable {
                                        activePool = pool
                                    }
                                ) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(14.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = pool.name,
                                                style = typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text("${pool.postCount} 张", style = typography.labelMedium, color = colorScheme.primary)
                                        }
                                        if (pool.description.isNotBlank()) {
                                            Text(
                                                text = pool.description,
                                                style = typography.bodySmall,
                                                color = colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                loading && items.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        ContainedLoadingIndicator()
                    }
                }
                errorMessage != null && items.isEmpty() -> {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Text(
                                text = "${site.displayName} 加载失败",
                                style = typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colorScheme.onErrorContainer
                            )
                            Text(
                                text = errorMessage.orEmpty(),
                                style = typography.bodySmall,
                                color = colorScheme.onErrorContainer
                            )
                            FilledTonalButton(onClick = { runLoad(inputText, append = false) }) {
                                Text("重试")
                            }
                        }
                    }
                }
                items.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("没有找到符合条件的 Booru 作品", color = colorScheme.onSurfaceVariant)
                    }
                }
                else -> {
                    LazyVerticalStaggeredGrid(
                        columns = StaggeredGridCells.Adaptive(minSize = 152.dp),
                        verticalItemSpacing = 10.dp,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = bottomPadding + if (selectionMode) 84.dp else 24.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(items, key = { it.key.toCanonicalString() }) { work ->
                            val isSelected = work.key in selectedKeys
                            BooruWaterfallCard(
                                artwork = work,
                                settings = settings,
                                selectionMode = selectionMode,
                                selected = isSelected,
                                onClick = {
                                    if (selectionMode) {
                                        selectedKeys = if (isSelected) selectedKeys - work.key else selectedKeys + work.key
                                    } else {
                                        selectedArtwork = work
                                    }
                                }
                            )
                        }
                        if (nextCursor != null) {
                            item(span = StaggeredGridItemSpan.FullLine) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                                ) {
                                    FilledTonalButton(
                                        enabled = !loading,
                                        onClick = { runLoad(inputText, append = true) }
                                    ) {
                                        Text(if (loading) "加载中..." else "加载更多")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (selectionMode && selectedKeys.isNotEmpty()) {
            Surface(
                shape = CircleShape,
                color = colorScheme.primaryContainer,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = bottomPadding + 14.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "已选 ${selectedKeys.size} 项",
                        style = typography.labelLarge,
                        color = colorScheme.onPrimaryContainer
                    )
                    Button(
                        onClick = {
                            val chosen = items.filter { it.key in selectedKeys }
                            downloadManager.enqueueBatch(chosen, site)
                            selectedKeys = emptySet()
                            selectionMode = false
                            showQueueDialog = true
                        },
                        shape = CircleShape
                    ) {
                        Text("立即批量下载")
                    }
                }
            }
        }
    }

    selectedArtwork?.let { artwork ->
        BooruArtworkDetailDialog(
            artwork = artwork,
            site = site,
            settings = settings,
            registry = registry,
            downloadManager = downloadManager,
            keepRepo = keepRepo,
            onDismiss = { selectedArtwork = null },
            onSelectRelated = { related -> selectedArtwork = related },
            onTagClick = { clickedTag ->
                selectedArtwork = null
                activePool = null
                feedMode = BooruFeedMode.SEARCH
                inputText = clickedTag
                onQueryChange(clickedTag)
                runLoad(clickedTag, mode = BooruFeedMode.SEARCH, append = false)
            },
            onOpenPixivIllust = onOpenPixivIllust
        )
    }

    if (showQueueDialog) {
        BooruDownloadQueueDialog(
            downloadManager = downloadManager,
            onDismiss = { showQueueDialog = false }
        )
    }

    if (showTagWorkspace) {
        PtiloTagWorkspaceDialog(
            settings = settings,
            currentQuery = inputText,
            loadedArtworks = items,
            onUpdateSettings = actualUpdateSettings,
            onApplyQuery = { composed ->
                feedMode = BooruFeedMode.SEARCH
                activePool = null
                inputText = composed
                onQueryChange(composed)
                runLoad(composed, mode = BooruFeedMode.SEARCH, append = false)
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
private fun BooruWaterfallCard(
    artwork: UnifiedArtwork,
    settings: PtiloSettings,
    selectionMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit
) {
    val hasPixivOrigin = remember(artwork.sourceUrl) { artwork.extractPixivIllustId() != null }
    val aspect = remember(artwork.width, artwork.height) {
        if (artwork.width > 0 && artwork.height > 0) {
            (artwork.width.toFloat() / artwork.height.toFloat()).coerceIn(0.58f, 1.75f)
        } else 0.82f
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colorScheme.surfaceContainerHigh,
        border = if (selected) BorderStroke(2.5.dp, colorScheme.primary) else null,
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
                if (selectionMode) {
                    Surface(
                        shape = CircleShape,
                        color = if (selected) colorScheme.primary else colorScheme.surface.copy(alpha = 0.85f),
                        modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                    ) {
                        Text(
                            text = if (selected) "✓" else "○",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) colorScheme.onPrimary else colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                ) {
                    if (hasPixivOrigin) {
                        Surface(shape = CircleShape, color = colorScheme.primaryContainer.copy(alpha = 0.92f)) {
                            Text(
                                text = "Pixiv",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Surface(shape = CircleShape, color = colorScheme.surface.copy(alpha = 0.86f)) {
                        Text(
                            text = artwork.rating.shortCode.uppercase(),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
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
