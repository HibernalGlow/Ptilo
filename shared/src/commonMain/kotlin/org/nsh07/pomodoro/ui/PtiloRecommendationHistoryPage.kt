package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.readBytes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.settingsScreen.screens.backupRestore.rememberFilePickerLauncher
import org.nsh07.pomodoro.ui.novelfeed.LocalNovelNavigation
import org.nsh07.pomodoro.ui.novelfeed.NovelFeedEntry
import org.nsh07.pomodoro.ui.novelfeed.PtiloNovelCard
import org.nsh07.pomodoro.ui.recall.PtiloRecallEntryAction
import org.nsh07.pomodoro.ui.recall.PtiloRecallSourceIds
import org.nsh07.pomodoro.ui.recall.ptiloRecallRequest
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.RecommendationHistoryUseCase
import org.ptilo.core.application.clearBatchesByType
import org.ptilo.core.application.clearBatchesByTypes
import org.ptilo.core.application.getRecommendedArtistsPage
import org.ptilo.core.application.listBatchesByTypes
import org.ptilo.core.application.loadNovelRecommendations
import org.ptilo.core.application.toNovelSummaryFromSnapshot
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.RecommendationBatch
import org.ptilo.core.domain.RecommendationBatchLookup
import org.ptilo.core.domain.RecommendationHistoryItem
import org.ptilo.core.domain.RecommendationRetention
import org.ptilo.core.domain.RecommendationStatus
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.core.domain.recall.RecallContentTypes
import org.ptilo.core.domain.recall.RecallSessionRequest
import org.ptilo.infrastructure.storage.SYNCED_RECOMMENDATION_PLACEHOLDER
import org.nsh07.pomodoro.ui.quickreview.importedRecommendationsRevision
import org.ptilo.infrastructure.storage.ShaftCacheImportResult
import org.ptilo.infrastructure.storage.ShaftRecommendationCacheAdapter
import org.ptilo.infrastructure.storage.ShaftRecommendationCacheSource
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.backup
import tomato.shared.generated.resources.delete
import tomato.shared.generated.resources.query_stats
import tomato.shared.generated.resources.refresh
import tomato.shared.generated.resources.settings

private data class HistoryBatchKey(val batch: RecommendationBatch?)

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun RecommendationHistoryPage(
    accountId: Long?,
    settings: PtiloSettings,
    pixiv: PixivUseCases,
    shaftSource: ShaftRecommendationCacheSource? = null,
    bottomPadding: Dp,
    detailOpen: Boolean,
    embedded: Boolean = false,
    windowTier: PtiloWindowTier = PtiloWindowTier.DESKTOP,
    onBack: () -> Unit,
    onOpenLogin: (() -> Unit)? = null,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit,
    recommendationType: String? = null,
    includeArtistHistory: Boolean = false
) {
    val history = pixiv.recommendationHistory
    val novelOnly = recommendationType == RecommendationHistoryUseCase.NOVEL
    val artistOnly = recommendationType == RecommendationHistoryUseCase.ARTIST
    // 图片推荐历史同时展示插画、漫画与画师批次，小说历史保持单独过滤。
    val historyTypes: Set<String>? = when {
        recommendationType == null -> null
        includeArtistHistory && recommendationType == RecommendationHistoryUseCase.ILLUST ->
            setOf(
                RecommendationHistoryUseCase.ILLUST,
                RecommendationHistoryUseCase.MANGA,
                RecommendationHistoryUseCase.ARTIST
            )
        else -> setOf(recommendationType)
    }
    val isPhone = windowTier == PtiloWindowTier.PHONE
    val horizontalPad = if (embedded) 0.dp else when (windowTier) {
        PtiloWindowTier.PHONE -> 12.dp
        PtiloWindowTier.TABLET -> 18.dp
        PtiloWindowTier.DESKTOP -> 24.dp
    }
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

    if (accountId == null || history == null) {
        Box(Modifier.fillMaxSize().padding(horizontal = horizontalPad)) {
            ExpressiveEmptyCard(
                title = "登录后查看推荐历史",
                subtitle = "每个账号的推荐批次会按时间独立保存在本机 SQLite 中，方便随时回看。",
                actionLabel = if (onOpenLogin != null) "立即登录" else if (!embedded) "返回" else null,
                onAction = {
                    if (onOpenLogin != null) {
                        onOpenLogin()
                    } else if (!embedded) {
                        onBack()
                    }
                }
            )
        }
        PtiloPlatformBackHandler(enabled = !embedded && !detailOpen, onBack = onBack)
        return
    }

    val scope = rememberCoroutineScope()
    val motion = motionScheme
    var batches by remember(accountId, recommendationType) { mutableStateOf<List<RecommendationBatch>>(emptyList()) }
    var batchPreviews by remember(accountId, recommendationType) { mutableStateOf<Map<String, List<IllustSummaryDto>>>(emptyMap()) }
    var selected by remember(accountId, recommendationType) { mutableStateOf<RecommendationBatch?>(null) }
    var items by remember(accountId, recommendationType) { mutableStateOf<List<RecommendationHistoryItem>>(emptyList()) }
    var moreBatches by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var confirmation by remember { mutableStateOf<String?>(null) }
    var showPolicy by remember { mutableStateOf(false) }
    var showLocator by remember { mutableStateOf(false) }
    var lookup by remember { mutableStateOf<RecommendationBatchLookup?>(null) }
    var lookupText by remember { mutableStateOf("") }
    val adapter = remember(history) { ShaftRecommendationCacheAdapter(history.repository) }

    fun runAction(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = null
        scope.launch {
            try {
                check(history.accountId() == accountId) { "账号已切换" }
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                message = error.message ?: "推荐历史操作失败"
            } finally {
                busy = false
            }
        }
    }

    suspend fun loadBatches(append: Boolean = false, filter: RecommendationBatchLookup? = lookup) {
        val page = if (historyTypes == null) {
            history.listBatches(accountId, if (append) batches.size else 0, filter)
        } else {
            history.listBatchesByTypes(accountId, historyTypes, if (append) batches.size else 0, filter)
        }
        check(history.accountId() == accountId) { "账号已切换" }
        batches = if (append) (batches + page).distinctBy { it.id } else page
        moreBatches = page.size == 30
    }

    suspend fun openBatch(entry: RecommendationBatch) {
        val current = history.repository.getBatch(accountId, entry.id) ?: error("此批次已被删除或自动清理")
        val saved = history.listItems(accountId, current.id)
        check(history.accountId() == accountId) { "账号已切换" }
        items = saved
        selected = current
    }

    fun clearLookup() {
        runAction {
            loadBatches(filter = null)
            lookup = null
            lookupText = ""
            selected = null
            items = emptyList()
        }
    }

    fun back() {
        if (selected != null) {
            selected = null
            items = emptyList()
        } else if (!embedded) {
            onBack()
        }
    }

    val launchPicker = rememberFilePickerLauncher("*/*") { file ->
        runAction {
            val record = withContext(Dispatchers.Default) {
                adapter.decode(file.name, file.readBytes().decodeToString())
            }
            val result = if (record == null) ShaftCacheImportResult.IGNORED else adapter.import(record, accountId)
            history.prune(accountId)
            loadBatches()
            message = when (result) {
                ShaftCacheImportResult.IMPORTED -> "已导入 Shaft 首屏快照（不是完整推荐历史）"
                ShaftCacheImportResult.ALREADY_IMPORTED -> "此快照已经导入过"
                ShaftCacheImportResult.IGNORED -> "未导入：缓存损坏、过期、账号不符或格式不受支持"
            }
        }
    }

    LaunchedEffect(accountId, recommendationType) {
        busy = true
        try {
            shaftSource?.read(accountId).orEmpty().forEach { (name, text) ->
                adapter.decode(name, text)?.let { adapter.import(it, accountId) }
            }
            history.prune(accountId)
            loadBatches()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            message = "读取历史失败：${error.message}"
            try {
                loadBatches()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                /* Display the original actionable error. */
            }
        } finally {
            busy = false
        }
    }

    val imported by importedRecommendationsRevision.collectAsState()
    var appliedImport by remember(accountId, recommendationType) { mutableStateOf(imported) }
    LaunchedEffect(accountId, recommendationType, imported, busy) {
        if (imported == appliedImport || busy) return@LaunchedEffect
        try {
            val selectedId = selected?.id
            loadBatches()
            if (selectedId != null) {
                val batch = history.repository.getBatch(accountId, selectedId)
                if (batch == null) { selected = null; items = emptyList() }
                else openBatch(batch)
            }
            appliedImport = imported
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            message = "同步后的推荐历史暂未能刷新"
        }
    }

    // 异步为批次列表加载前 4 张作品缩略图预览
    LaunchedEffect(accountId, batches) {
        val missing = batches.filter { it.id !in batchPreviews && it.itemCount > 0 }
        if (missing.isEmpty()) return@LaunchedEffect
        val loaded = mutableMapOf<String, List<IllustSummaryDto>>()
        for (entry in missing) {
            try {
                val previews = history.repository.listItems(accountId, entry.id, limit = 4, offset = 0).map { it.snapshot }
                loaded[entry.id] = previews
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                loaded[entry.id] = emptyList()
            }
        }
        if (history.accountId() == accountId && loaded.isNotEmpty()) {
            batchPreviews = batchPreviews + loaded
        }
    }

    PtiloPlatformBackHandler(
        enabled = !embedded && selected == null && !detailOpen && !showPolicy && !showLocator && confirmation == null,
        predictiveEnabled = settings.predictiveBackEnabled,
        onBack = onBack
    )

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = horizontalPad),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Expressive 顶部操作栏
        Surface(
            shape = shapes.extraLarge,
            color = colorScheme.surfaceContainerLow,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                if (!embedded || selected != null) {
                    FilledTonalIconButton(
                        onClick = ::back,
                        enabled = !busy,
                        shapes = IconButtonDefaults.shapes()
                    ) {
                        Icon(
                            painterResource(Res.drawable.arrow_back),
                            contentDescription = if (selected == null) "返回" else "返回批次列表"
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Text(
                        text = when {
                            selected != null -> "批次详情"
                            artistOnly -> "画师推荐历史"
                            novelOnly && !isPhone -> "小说推荐历史"
                            else -> "推荐历史"
                        },
                        style = typography.titleLargeEmphasized,
                        color = colorScheme.onSurface
                    )
                    Surface(
                        shape = CircleShape,
                        color = colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = if (selected == null) {
                                "${batches.size} 批"
                            } else if (selected?.recommendationType == RecommendationHistoryUseCase.ARTIST) {
                                "${items.size}/${selected!!.itemCount} 位"
                            } else {
                                "${items.size}/${selected!!.itemCount} 件"
                            },
                            style = typography.labelMedium,
                            color = colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                FilledTonalButton(
                    onClick = { showLocator = true },
                    enabled = !busy,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Icon(painterResource(Res.drawable.query_stats), contentDescription = null, modifier = Modifier.size(16.dp))
                    if (!isPhone) {
                        Spacer(Modifier.width(6.dp))
                        Text("定位批次")
                    }
                }
                if (selected == null) {
                    FilledTonalButton(
                        onClick = { showPolicy = true },
                        enabled = !busy,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(painterResource(Res.drawable.settings), contentDescription = null, modifier = Modifier.size(16.dp))
                        if (!isPhone) {
                            Spacer(Modifier.width(6.dp))
                            Text("保留策略")
                        }
                    }
                    if (!novelOnly && !artistOnly) {
                        FilledTonalButton(
                            onClick = { scope.launch { launchPicker() } },
                            enabled = !busy,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Icon(painterResource(Res.drawable.backup), contentDescription = null, modifier = Modifier.size(16.dp))
                            if (!isPhone) {
                                Spacer(Modifier.width(6.dp))
                                Text("导入 Shaft")
                            }
                        }
                    }
                    if (batches.isNotEmpty()) {
                        FilledTonalIconButton(
                            onClick = { confirmation = "clear" },
                            enabled = !busy,
                            shapes = IconButtonDefaults.shapes(),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = colorScheme.errorContainer,
                                contentColor = colorScheme.onErrorContainer
                            )
                        ) {
                            Icon(
                                painterResource(Res.drawable.delete),
                                contentDescription = when {
                                    artistOnly -> "清空画师推荐历史"
                                    novelOnly -> "清空小说推荐历史"
                                    else -> "清空全部"
                                }
                            )
                        }
                    }
                } else {
                    FilledTonalButton(
                        onClick = { confirmation = selected!!.id },
                        enabled = !busy,
                        shape = CircleShape,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = colorScheme.errorContainer,
                            contentColor = colorScheme.onErrorContainer
                        )
                    ) {
                        Icon(painterResource(Res.drawable.delete), contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("删除批次")
                    }
                }
            }
        }

        message?.let { err ->
            Surface(
                shape = shapes.large,
                color = colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = err,
                    style = typography.bodyMedium,
                    color = colorScheme.onErrorContainer,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }

        if (busy && batches.isNotEmpty()) {
            LinearWavyProgressIndicator(Modifier.fillMaxWidth())
        }

        PtiloPredictiveNavDisplay(
            backStack = if (selected != null) listOf(HistoryBatchKey(null), HistoryBatchKey(selected)) else listOf(HistoryBatchKey(null)),
            predictiveEnabled = settings.predictiveBackEnabled,
            backHandlerEnabled = !detailOpen && !showPolicy && !showLocator && confirmation == null,
            onBack = ::back,
            contentKey = { it.batch?.id ?: "BATCH_LIST" },
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) { keyEntry ->
            val batch = keyEntry.batch
            if (batch == null) {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (lookup != null) {
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.tertiaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "筛选条件：$lookupText",
                                    style = typography.labelLarge,
                                    color = colorScheme.onTertiaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = ::clearLookup, enabled = !busy) {
                                    Text("查看全部")
                                }
                            }
                        }
                    }

                    when {
                        busy && batches.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            ContainedLoadingIndicator(
                                modifier = Modifier.semantics { contentDescription = "正在加载推荐历史" }
                            )
                        }
                        batches.isEmpty() -> {
                            if (lookup != null) {
                                ExpressiveEmptyCard(
                                    title = "未找到匹配批次",
                                    subtitle = "仅查找当前账号尚未清理的本地历史。可修改 ID 或时间，或返回全部批次。",
                                    actionLabel = "查看全部批次",
                                    onAction = ::clearLookup
                                )
                            } else {
                                ExpressiveEmptyCard(
                                    title = when {
                                        artistOnly -> "还没有画师推荐历史"
                                        novelOnly -> "还没有小说推荐历史"
                                        else -> "还没有推荐历史"
                                    },
                                    subtitle = "成功加载的推荐会按批次保存在本机；收藏、阅读书签和浏览历史不受影响。",
                                    actionLabel = if (!embedded) "返回推荐" else null,
                                    onAction = onBack
                                )
                            }
                        }
                        else -> LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = bottomPadding),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(batches, key = { it.id }) { entry ->
                                val previews = batchPreviews[entry.id].orEmpty()
                                ExpressiveRecommendationBatchCard(
                                    batch = entry,
                                    previews = previews,
                                    settings = settings,
                                    isPhone = isPhone,
                                    enabled = !busy,
                                    onClick = { runAction { openBatch(entry) } }
                                )
                            }
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
                                ) {
                                    FilledTonalButton(
                                        onClick = { runAction { loadBatches() } },
                                        enabled = !busy,
                                        shape = CircleShape
                                    ) {
                                        Icon(painterResource(Res.drawable.refresh), contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("重新读取")
                                    }
                                    if (moreBatches) {
                                        Button(
                                            onClick = { runAction { loadBatches(true) } },
                                            enabled = !busy,
                                            shape = CircleShape
                                        ) {
                                            Text("加载更多批次")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = shapes.extraLarge,
                        color = colorScheme.surfaceContainerLow,
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val navigation = LocalNovelNavigation.current
                            RecommendationRecallHeader(
                                batch, settings, navigation?.let { it::openRecall }
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                BatchMetaPill(
                                    text = recommendationType(batch),
                                    containerColor = colorScheme.secondaryContainer,
                                    contentColor = colorScheme.onSecondaryContainer
                                )
                                BatchMetaPill(
                                    text = if (batch.recommendationType == RecommendationHistoryUseCase.ARTIST) {
                                        "${batch.itemCount} 位画师"
                                    } else {
                                        "${batch.itemCount} 件作品"
                                    },
                                    containerColor = colorScheme.primaryContainer,
                                    contentColor = colorScheme.onPrimaryContainer
                                )
                                BatchMetaPill(
                                    text = recommendationStatus(batch),
                                    containerColor = if (batch.status == RecommendationStatus.COMPLETE) {
                                        colorScheme.tertiaryContainer
                                    } else {
                                        colorScheme.surfaceContainerHigh
                                    },
                                    contentColor = if (batch.status == RecommendationStatus.COMPLETE) {
                                        colorScheme.onTertiaryContainer
                                    } else {
                                        colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                            Text(
                                text = "本地快照按原顺序显示；作品或图片失效不会删除历史。",
                                style = typography.bodySmall,
                                color = colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    val novelNav = LocalNovelNavigation.current
                    val loader = remember(accountId, batch.id) { SyncedRecommendationLoader() }
                    if (batch.recommendationType == RecommendationHistoryUseCase.NOVEL) {
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(bottom = bottomPadding),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(items, key = { it.id }) { item ->
                                val novel = if (item.snapshot.type == SYNCED_RECOMMENDATION_PLACEHOLDER) {
                                    val (loaded, loading) = rememberSyncedRecommendation(item.artworkId, loader) { pixiv.getNovelDetail(item.artworkId).data }
                                    if (loaded == null) {
                                        SyncedRecommendationPlaceholder(item.artworkId, loading)
                                        return@items
                                    }
                                    loaded
                                } else item.snapshot.toNovelSummaryFromSnapshot()
                                PtiloNovelCard(
                                    entry = NovelFeedEntry(novel),
                                    onOpen = { novelNav?.selectNovel?.invoke(novel) },
                                    onOpenAuthor = novelNav?.author,
                                    onSearchTag = novelNav?.search,
                                    settings = settings
                                )
                            }
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    if (items.size < batch.itemCount) {
                                        FilledTonalButton(
                                            onClick = { runAction { items = items + history.listItems(accountId, batch.id, items.size) } },
                                            enabled = !busy,
                                            shape = CircleShape
                                        ) { Text("读取更多已保存小说") }
                                    } else if (batch.nextCursor != null) {
                                        OutlinedButton(
                                            onClick = {
                                                runAction {
                                                    val res = pixiv.loadNovelRecommendations(
                                                        cursor = batch.nextCursor,
                                                        recommendationBatchId = batch.id
                                                    )
                                                    res.page.persistenceWarning?.let { error(it) }
                                                    val refreshed = history.repository.getBatch(accountId, batch.id) ?: error("此批次已被删除")
                                                    val more = history.listItems(accountId, batch.id, items.size)
                                                    items = items + more
                                                    selected = refreshed
                                                }
                                            },
                                            enabled = !busy,
                                            shape = CircleShape
                                        ) { Text("尝试联网继续此批次") }
                                    }
                                }
                            }
                        }
                    } else if (batch.recommendationType == RecommendationHistoryUseCase.ARTIST) {
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(bottom = bottomPadding),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(items, key = { it.id }) { item ->
                                ArtistRecommendationHistoryRow(
                                    snapshot = item.snapshot,
                                    settings = settings,
                                    onClick = {
                                        val name = item.snapshot.authorName.ifBlank { item.snapshot.title }
                                        novelNav?.author?.invoke(item.snapshot.authorId, name)
                                    }
                                )
                            }
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    if (items.size < batch.itemCount) {
                                        FilledTonalButton(
                                            onClick = { runAction { items = items + history.listItems(accountId, batch.id, items.size) } },
                                            enabled = !busy,
                                            shape = CircleShape
                                        ) { Text("读取更多已保存画师") }
                                    } else if (batch.nextCursor != null) {
                                        OutlinedButton(
                                            onClick = {
                                                runAction {
                                                    val response = pixiv.getRecommendedArtistsPage(
                                                        cursor = batch.nextCursor,
                                                        batchId = batch.id
                                                    )
                                                    if (!response.ok) error(response.error?.message ?: "继续加载失败，已保存的内容不受影响")
                                                    response.data?.persistenceWarning?.let { error(it) }
                                                    val refreshed = history.repository.getBatch(accountId, batch.id) ?: error("此批次已被删除")
                                                    items = items + history.listItems(accountId, batch.id, items.size)
                                                    selected = refreshed
                                                }
                                            },
                                            enabled = !busy,
                                            shape = CircleShape
                                        ) { Text("尝试联网继续此批次") }
                                    }
                                }
                            }
                        }
                    } else {
                        key(batch.id) {
                            val hydrated = remember(accountId, batch.id) { mutableStateMapOf<Long, IllustSummaryDto>() }
                            val snapshots = items.map { hydrated[it.artworkId] ?: it.snapshot }
                            PtiloIllustFeedLayout(
                                items = snapshots,
                                settings = settings,
                                layoutMode = settings.recommendationHistoryFeedLayout,
                                selectedId = null,
                                bottomPadding = bottomPadding,
                                minCardWidth = gridMinDp,
                                spacing = spacing,
                                onSelectIllust = onSelectIllust,
                                onQuickDownload = onQuickDownload,
                                modifier = Modifier.weight(1f),
                                itemKey = { index, _ -> items[index].id },
                                itemContent = { snapshot, card ->
                                    if (snapshot.type != SYNCED_RECOMMENDATION_PLACEHOLDER) card()
                                    else {
                                        val (loaded, loading) = rememberSyncedRecommendation(snapshot.id, loader) { pixiv.getIllustrationInfo(snapshot.id).data }
                                        LaunchedEffect(loaded) { if (loaded != null) hydrated[snapshot.id] = loaded }
                                        SyncedRecommendationPlaceholder(snapshot.id, loading || loaded != null)
                                    }
                                },
                                footer = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        if (items.size < batch.itemCount) {
                                            FilledTonalButton(
                                                onClick = { runAction { items = items + history.listItems(accountId, batch.id, items.size) } },
                                                enabled = !busy,
                                                shape = CircleShape
                                            ) { Text("读取更多已保存作品") }
                                        } else if (batch.nextCursor != null && batch.recommendationType == "illust") {
                                            OutlinedButton(
                                                onClick = {
                                                    runAction {
                                                        val response = pixiv.getHomeFeed(
                                                            mode = "recommended",
                                                            limit = 40,
                                                            cursor = batch.nextCursor,
                                                            recommendationBatchId = batch.id
                                                        )
                                                        if (!response.ok) error(response.error?.message ?: "继续加载失败，已保存的内容不受影响")
                                                        response.data?.persistenceWarning?.let { error(it) }
                                                        val refreshed = history.repository.getBatch(accountId, batch.id) ?: error("此批次已被删除")
                                                        val more = history.listItems(accountId, batch.id, items.size)
                                                        items = items + more
                                                        selected = refreshed
                                                    }
                                                },
                                                enabled = !busy,
                                                shape = CircleShape
                                            ) { Text("尝试联网继续此批次") }
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showLocator) RecommendationBatchLocatorDialog(initialValue = lookupText, onDismiss = { showLocator = false }) { filter, text ->
        showLocator = false
        runAction {
            loadBatches(filter = filter)
            lookup = filter
            lookupText = text
            selected = null
            items = emptyList()
            if (batches.size == 1) openBatch(batches.single())
        }
    }

    confirmation?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmation = null },
            title = {
                Text(when {
                    target != "clear" -> "删除此批次？"
                    artistOnly -> "清空画师推荐历史？"
                    novelOnly -> "清空小说推荐历史？"
                    else -> "清空推荐历史？"
                })
            },
            text = {
                Text(when {
                    artistOnly -> "仅删除当前账号的画师推荐历史，不影响插画、漫画、小说推荐历史与收藏。"
                    novelOnly -> "仅删除当前账号的小说推荐历史，不影响插画、漫画推荐历史、收藏、阅读书签和浏览历史。"
                    includeArtistHistory -> "仅删除当前账号的插画、漫画与画师推荐历史，不影响小说推荐历史、收藏、稍后再看和浏览历史。"
                    else -> "仅删除当前账号的推荐历史，不影响收藏、稍后再看和浏览历史。"
                })
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmation = null
                        runAction {
                            if (target == "clear") {
                                if (historyTypes == null) history.clearBatchesByType(accountId, null)
                                else history.clearBatchesByTypes(accountId, historyTypes)
                            } else {
                                history.repository.deleteBatch(accountId, target)
                            }
                            selected = null
                            items = emptyList()
                            loadBatches()
                        }
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = colorScheme.error)
                ) {
                    Text("确认删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmation = null }) { Text("取消") }
            }
        )
    }

    if (showPolicy) RecommendationRetentionDialog(settings, onDismiss = { showPolicy = false }) { updated ->
        onUpdateSettings(updated)
        showPolicy = false
        runAction {
            history.repository.prune(
                accountId,
                RecommendationRetention(updated.recommendationHistoryMaxBatches, updated.recommendationHistoryMaxAgeDays),
                currentTimeMillis()
            )
            loadBatches()
        }
    }
}

@Composable
private fun RecommendationRecallHeader(
    batch: RecommendationBatch,
    settings: PtiloSettings,
    onRecall: ((RecallSessionRequest) -> Unit)?
) {
    val type = when (batch.recommendationType) {
        RecommendationHistoryUseCase.NOVEL -> RecallContentTypes.NOVEL
        RecommendationHistoryUseCase.ARTIST -> RecallContentTypes.ARTIST
        else -> RecallContentTypes.ARTWORK
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { RecommendationBatchIdentity(batch, expanded = true) }
        if (onRecall != null && batch.itemCount > 0) {
            PtiloRecallEntryAction(
                ptiloRecallRequest(
                    PtiloRecallSourceIds.RECOMMENDATION_BATCH, batch.accountId,
                    "batchId" to batch.id, "contentType" to type
                ),
                onOpen = onRecall,
                contentDescription = "回顾这个推荐批次"
            )
        }
        if (type == RecallContentTypes.ARTWORK) {
            PtiloFeedLayoutSwitch(FeedLayoutDestination.RECOMMENDATION_HISTORY, settings)
        }
    }
}

@Preview(name = "推荐历史批次 · 回顾入口 · 360dp", widthDp = 360, heightDp = 112)
@Composable
private fun RecommendationRecallHeaderPreview() {
    TomatoTheme {
        Surface {
            CompositionLocalProvider(LocalPtiloUpdateFeedLayout provides { _, _ -> }) {
                RecommendationRecallHeader(
                    RecommendationBatch("preview", 1L, RecommendationHistoryUseCase.ILLUST, 0L, 0L, null,
                        RecommendationStatus.COMPLETE, null, itemCount = 15),
                    PtiloSettings(),
                    onRecall = {}
                )
            }
        }
    }
}
