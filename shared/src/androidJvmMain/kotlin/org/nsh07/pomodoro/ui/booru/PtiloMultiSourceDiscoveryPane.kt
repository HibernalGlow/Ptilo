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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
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
import org.nsh07.pomodoro.ui.PtiloAsyncImage
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.SourceIds
import org.ptilo.core.contracts.UnifiedArtwork
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.core.domain.defaultPlatformFileSystem
import org.ptilo.core.domain.source.ArtworkPage
import org.ptilo.core.domain.source.BooruDownloadTaskRepository
import org.ptilo.core.domain.source.BooruSiteConfig
import org.ptilo.core.domain.source.DiscoveryFeedSnapshot
import org.ptilo.core.domain.source.DiscoveryRecommendationItem
import org.ptilo.core.domain.source.DiscoveryStreamKind
import org.ptilo.core.domain.source.InterestFeedbackAction
import org.ptilo.core.domain.source.LocalDiscoveryRanker
import org.ptilo.core.domain.source.MultiSourceKeepRepository
import org.ptilo.core.domain.source.SmartDiscoveryTask
import org.ptilo.core.domain.source.SubscriptionPolicyEngine
import org.ptilo.core.domain.source.extractPixivIllustId
import org.ptilo.core.domain.source.toUnifiedArtwork
import org.ptilo.infrastructure.booru.BooruGlobalDownloadHub
import org.ptilo.infrastructure.booru.BooruHttpClientFactory
import org.ptilo.infrastructure.booru.BooruSourceRegistry
import org.ptilo.infrastructure.booru.GlobalProxyFallback
import org.ptilo.infrastructure.booru.MultiSourceDiscoveryEngine
import org.ptilo.infrastructure.booru.MultiSourceSubscriptionEngine
import org.ptilo.infrastructure.booru.UnifiedMultiSourceSearchEngine

internal const val MULTI_SOURCE_DISCOVERY_SOURCE_ID = "ptilo.multi_source_discovery"

/**
 * 跨图源主动发现面板（Phase 2）：
 * - 6 大推荐流：For You / Following / Trending / Fresh / Underexplored / Smart Discovery；
 * - 每张作品卡片显式展示推荐理由，并提供「喜欢 (+权重)」与「不感兴趣 (-权重并立即隐藏)」即时反馈；
 * - 内置统一订阅中心弹窗入口与可复用的 Smart Discovery 探索任务构建器。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloMultiSourceDiscoveryPane(
    settings: PtiloSettings,
    workspaceHasPixiv: Boolean,
    enabledBooruSites: List<BooruSiteConfig>,
    pixivUseCases: PixivUseCases?,
    bottomPadding: Dp,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onOpenUnifiedQuery: (String) -> Unit,
    onOpenPixivIllust: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val booruSettings = settings.ptiloExtensions.booru
    val tagWorkspace = settings.ptiloExtensions.tagWorkspace
    val subSettings = settings.ptiloExtensions.subscriptions
    val discoverySettings = settings.ptiloExtensions.discovery

    val availableSourceIds = remember(workspaceHasPixiv, enabledBooruSites) {
        buildList {
            if (workspaceHasPixiv) add(SourceIds.PIXIV)
            enabledBooruSites.forEach { add(it.id) }
        }
    }
    val siteById = remember(enabledBooruSites) { enabledBooruSites.associateBy { it.id } }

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

    val unifiedEngine = remember(registry, pixivUseCases) {
        UnifiedMultiSourceSearchEngine(
            booruRegistry = registry,
            pixivSearchProvider = pixivUseCases?.let { uc ->
                { mappedQuery, cursor, limit ->
                    val resp = uc.searchIllustrations(query = mappedQuery, limit = limit, cursor = cursor)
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
    val discoveryEngine = remember(registry, unifiedEngine) {
        MultiSourceDiscoveryEngine(registry, unifiedEngine)
    }
    val subscriptionEngine = remember(unifiedEngine) {
        MultiSourceSubscriptionEngine(unifiedEngine)
    }

    var activeStream by remember { mutableStateOf(DiscoveryStreamKind.FOR_YOU) }
    var activeSmartTaskId by remember { mutableStateOf(discoverySettings.smartTasks.firstOrNull()?.id) }
    var snapshot by remember { mutableStateOf<DiscoveryFeedSnapshot?>(null) }
    var loading by remember { mutableStateOf(false) }
    var showSubscriptionDialog by remember { mutableStateOf(false) }
    var showCreateSmartTask by remember { mutableStateOf(false) }
    var newTaskName by remember { mutableStateOf("") }
    var newTaskQuery by remember { mutableStateOf("") }
    var newTaskExcludeAi by remember { mutableStateOf(true) }
    var selectedBooruArtwork by remember { mutableStateOf<Pair<UnifiedArtwork, BooruSiteConfig>?>(null) }
    var feedbackToast by remember { mutableStateOf<String?>(null) }

    val totalUnreadSubs = remember(subSettings.subscriptions) {
        subSettings.subscriptions.sumOf { it.unreadNewCount }
    }

    fun applyFeedback(work: UnifiedArtwork, action: InterestFeedbackAction) {
        val nextProfile = LocalDiscoveryRanker.recordFeedback(
            profile = settings.ptiloExtensions.discovery.interestProfile,
            artwork = work,
            action = action
        )
        val nextSubs = if (action == InterestFeedbackAction.KEEP_OR_FAVORITE) {
            SubscriptionPolicyEngine.recordPositiveEngagement(
                settings.ptiloExtensions.subscriptions.subscriptions,
                work.key.toCanonicalString()
            )
        } else {
            settings.ptiloExtensions.subscriptions.subscriptions
        }
        onUpdateSettings(
            settings.copy(
                ptiloExtensions = settings.ptiloExtensions.copy(
                    discovery = settings.ptiloExtensions.discovery.copy(interestProfile = nextProfile),
                    subscriptions = settings.ptiloExtensions.subscriptions.copy(subscriptions = nextSubs)
                )
            )
        )
        if (action == InterestFeedbackAction.NOT_INTERESTED) {
            snapshot = snapshot?.copy(
                items = snapshot?.items.orEmpty().filterNot { it.artwork.key == work.key }
            )
            feedbackToast = "已记录负反馈并隐藏该作品"
        } else if (action == InterestFeedbackAction.KEEP_OR_FAVORITE) {
            feedbackToast = "已提升相关标签与画师的推荐权重"
        }
    }

    fun loadCurrentStream(stream: DiscoveryStreamKind = activeStream, taskId: String? = activeSmartTaskId) {
        if (availableSourceIds.isEmpty()) return
        scope.launch {
            loading = true
            feedbackToast = null
            val keptKeys: Set<String> = runCatching {
                keepRepo?.listKeeps(limit = 500)?.map { it.key.toCanonicalString() }?.toSet().orEmpty()
            }.getOrDefault(emptySet())
            val selectedTask = discoverySettings.smartTasks.firstOrNull { it.id == taskId }
                ?: discoverySettings.smartTasks.firstOrNull()
            snapshot = discoveryEngine.loadStream(
                stream = stream,
                availableSourceIds = availableSourceIds,
                booruSettings = booruSettings,
                tagWorkspaceSettings = tagWorkspace,
                subscriptionSettings = subSettings,
                discoverySettings = discoverySettings,
                keptCanonicalKeys = keptKeys,
                smartTask = selectedTask
            )
            loading = false
        }
    }

    LaunchedEffect(activeStream, activeSmartTaskId) {
        loadCurrentStream(activeStream, activeSmartTaskId)
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxSize()
    ) {
        // 1. 推荐流切换胶囊 + 订阅中心入口
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            items(DiscoveryStreamKind.entries, key = { it.name }) { stream ->
                FilterChip(
                    selected = activeStream == stream,
                    onClick = { activeStream = stream },
                    label = { Text(stream.displayName, maxLines = 1) }
                )
            }
            item(key = "open-sub-center") {
                AssistChip(
                    onClick = { showSubscriptionDialog = true },
                    label = {
                        Text(
                            text = if (totalUnreadSubs > 0) "订阅中心 (+$totalUnreadSubs)" else "订阅中心 (${subSettings.subscriptions.size})",
                            maxLines = 1
                        )
                    }
                )
            }
            item(key = "refresh-discovery") {
                AssistChip(
                    onClick = { loadCurrentStream() },
                    label = { Text(if (loading) "刷新中…" else "刷新", maxLines = 1) }
                )
            }
        }

        // 2. 当前推荐流说明 / 种子标签提示
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "${activeStream.displayName} · ${activeStream.subtitle}",
                        style = typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val seeds = snapshot?.seedTagsUsed.orEmpty()
                    if (seeds.isNotEmpty()) {
                        Text(
                            text = "当前线索：${seeds.joinToString(" · ")}",
                            style = typography.labelSmall,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                feedbackToast?.let { toast ->
                    Text(
                        text = toast,
                        style = typography.labelSmall,
                        color = colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // 3. Smart Discovery 任务切换与新建面板
        if (activeStream == DiscoveryStreamKind.SMART_DISCOVERY) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                items(discoverySettings.smartTasks, key = { it.id }) { task ->
                    FilterChip(
                        selected = activeSmartTaskId == task.id,
                        onClick = { activeSmartTaskId = task.id },
                        label = { Text(task.name, maxLines = 1) }
                    )
                }
                item(key = "new-smart-task") {
                    FilledTonalButton(
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        onClick = { showCreateSmartTask = !showCreateSmartTask }
                    ) { Text(if (showCreateSmartTask) "收起" else "+ 新建智能探索", style = typography.labelMedium) }
                }
            }

            if (showCreateSmartTask) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(12.dp)
                    ) {
                        OutlinedTextField(
                            value = newTaskName,
                            onValueChange = { newTaskName = it },
                            singleLine = true,
                            label = { Text("探索目标名称（如：白面鸮无 AI 精选）") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = newTaskQuery,
                            onValueChange = { newTaskQuery = it },
                            singleLine = true,
                            label = { Text("标签 / 查询条件（如：ptilopsis_(arknights) -sketch）") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            FilterChip(
                                selected = newTaskExcludeAi,
                                onClick = { newTaskExcludeAi = !newTaskExcludeAi },
                                label = { Text("自动排除 AI 作品", maxLines = 1) }
                            )
                            Button(
                                shape = CircleShape,
                                enabled = newTaskName.isNotBlank() && newTaskQuery.isNotBlank(),
                                onClick = {
                                    val created = SmartDiscoveryTask(
                                        id = "smart_${currentTimeMillis()}",
                                        name = newTaskName.trim(),
                                        query = newTaskQuery.trim(),
                                        preferredSourceIds = availableSourceIds,
                                        excludeAi = newTaskExcludeAi,
                                        excludeAlreadyKept = true
                                    )
                                    val nextTasks = listOf(created) + discoverySettings.smartTasks
                                    onUpdateSettings(
                                        settings.copy(
                                            ptiloExtensions = settings.ptiloExtensions.copy(
                                                discovery = discoverySettings.copy(smartTasks = nextTasks)
                                            )
                                        )
                                    )
                                    activeSmartTaskId = created.id
                                    newTaskName = ""
                                    newTaskQuery = ""
                                    showCreateSmartTask = false
                                }
                            ) { Text("保存并运行") }
                        }
                    }
                }
            }
        }

        // 4. 结果瀑布流
        val items = snapshot?.items.orEmpty()
        when {
            loading && items.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ContainedLoadingIndicator()
                }
            }
            items.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(20.dp)
                    ) {
                        Text(
                            text = if (activeStream == DiscoveryStreamKind.SMART_DISCOVERY) {
                                "暂无智能探索任务或当前目标暂无未留存新作"
                            } else {
                                "当前推荐流暂无候选作品，可添加订阅或常用标签后刷新"
                            },
                            style = typography.bodyMedium,
                            color = colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(onClick = { showSubscriptionDialog = true }, shape = CircleShape) {
                                Text("管理订阅中心")
                            }
                            FilledTonalButton(onClick = { loadCurrentStream() }, shape = CircleShape) {
                                Text("重新加载")
                            }
                        }
                    }
                }
            }
            else -> {
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Adaptive(minSize = 160.dp),
                    verticalItemSpacing = 10.dp,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = bottomPadding + 24.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(items, key = { it.artwork.key.toCanonicalString() }) { rec ->
                        val sourceLabel = if (rec.artwork.key.sourceId == SourceIds.PIXIV) {
                            "Pixiv"
                        } else {
                            siteById[rec.artwork.key.sourceId]?.displayName ?: rec.artwork.key.sourceId
                        }
                        DiscoveryRecommendationCard(
                            item = rec,
                            sourceLabel = sourceLabel,
                            settings = settings,
                            onClick = {
                                applyFeedback(rec.artwork, InterestFeedbackAction.DETAIL_VIEW)
                                if (rec.artwork.key.sourceId == SourceIds.PIXIV) {
                                    rec.artwork.extractPixivIllustId()?.let(onOpenPixivIllust)
                                } else {
                                    siteById[rec.artwork.key.sourceId]?.let { targetSite ->
                                        selectedBooruArtwork = rec.artwork to targetSite
                                    }
                                }
                            },
                            onLike = { applyFeedback(rec.artwork, InterestFeedbackAction.KEEP_OR_FAVORITE) },
                            onNotInterested = { applyFeedback(rec.artwork, InterestFeedbackAction.NOT_INTERESTED) }
                        )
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
                onOpenUnifiedQuery(clickedTag)
            },
            onOpenPixivIllust = { illustId ->
                selectedBooruArtwork = null
                onOpenPixivIllust(illustId)
            }
        )
    }

    if (showSubscriptionDialog) {
        PtiloSubscriptionCenterDialog(
            settings = settings,
            availableSourceIds = availableSourceIds,
            siteById = siteById,
            subscriptionEngine = subscriptionEngine,
            onUpdateSettings = onUpdateSettings,
            onOpenSubscriptionQuery = onOpenUnifiedQuery,
            onDismiss = { showSubscriptionDialog = false }
        )
    }
}

@Composable
private fun DiscoveryRecommendationCard(
    item: DiscoveryRecommendationItem,
    sourceLabel: String,
    settings: PtiloSettings,
    onClick: () -> Unit,
    onLike: () -> Unit,
    onNotInterested: () -> Unit
) {
    val artwork = item.artwork
    val aspect = remember(artwork.width, artwork.height) {
        if (artwork.width > 0 && artwork.height > 0) {
            (artwork.width.toFloat() / artwork.height.toFloat()).coerceIn(0.60f, 1.70f)
        } else 0.84f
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
                    color = colorScheme.secondaryContainer.copy(alpha = 0.94f),
                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                ) {
                    Text(
                        text = sourceLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onSecondaryContainer,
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
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Text(
                    text = artwork.displayTitle(),
                    style = typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                item.reasons.firstOrNull()?.let { reason ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = colorScheme.primaryContainer.copy(alpha = 0.65f)
                    ) {
                        Text(
                            text = reason,
                            fontSize = 10.sp,
                            color = colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(
                        onClick = onLike,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                    ) { Text("喜欢 +", style = typography.labelSmall) }
                    TextButton(
                        onClick = onNotInterested,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                    ) { Text("不感兴趣", style = typography.labelSmall, color = colorScheme.onSurfaceVariant) }
                }
            }
        }
    }
}
