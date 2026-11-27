package org.nsh07.pomodoro.ui.mirror

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.nsh07.pomodoro.ui.ExpressiveEmptyCard
import org.nsh07.pomodoro.ui.PtiloCenteredStatusBox
import org.nsh07.pomodoro.ui.PtiloScrollAwayHeader
import org.nsh07.pomodoro.ui.novelfeed.FeedSnapshot
import org.nsh07.pomodoro.ui.novelfeed.LocalNovelNavigation
import org.nsh07.pomodoro.ui.novelfeed.NovelFeedEntry
import org.nsh07.pomodoro.ui.novelfeed.PtiloMediaLens
import org.nsh07.pomodoro.ui.novelfeed.PtiloUnifiedFeedLayout
import org.ptilo.core.application.mirror.BookmarkMirrorMapper
import org.ptilo.core.application.mirror.BookmarkMirrorService
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.mirror.BookmarkFilter
import org.ptilo.core.domain.mirror.BookmarkMirrorItem
import org.ptilo.core.domain.mirror.BookmarkShelf
import org.ptilo.core.domain.mirror.BookmarkSort
import org.ptilo.core.domain.mirror.MirrorContentType
import org.ptilo.core.domain.mirror.MirrorRestrict

private const val MIRROR_PAGE_SIZE = 60

/**
 * 嵌入「我的收藏」页的本地镜像视图（支持插画/漫画与小说双书架、公开/悄悄双可见性）：
 * - 进入自动注册书架并启动低频断点续传回填
 * - 所有搜索、正倒序、标签/作者/年份/热度/画幅/字数筛选均纯本地 SQLite 即时响应
 * - 复用 `PtiloUnifiedFeedLayout` 保持瀑布流/社交信息流、卡片交互与阅读器完全一致
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloBookmarkMirrorView(
    accountId: Long,
    lens: PtiloMediaLens,
    settings: PtiloSettings,
    selectedIllustId: Long?,
    bottomPadding: Dp,
    minCardWidth: Dp,
    spacing: Dp,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    onSwitchToOnline: () -> Unit,
    modifier: Modifier = Modifier
) {
    val mirrorService: BookmarkMirrorService = koinInject()
    val novelNavigation = LocalNovelNavigation.current
    val scope = rememberCoroutineScope()

    val contentType = if (lens == PtiloMediaLens.NOVELS) MirrorContentType.NOVEL else MirrorContentType.ILLUST
    val profile = remember(contentType) { PtiloMirrorProfile.of(contentType) }
    var restrict by remember { mutableStateOf(MirrorRestrict.PUBLIC) }
    val shelf = remember(accountId, contentType, restrict) { BookmarkShelf(accountId, contentType, restrict) }

    var filter by remember(shelf.key) { mutableStateOf(BookmarkFilter(shelfKey = shelf.key)) }
    var showFilterSheet by remember { mutableStateOf(false) }

    val states by remember(accountId) { mirrorService.observeStates(accountId) }.collectAsState(emptyList())
    val ownerRowCount by remember(accountId) { mirrorService.observeOwnerCount(accountId) }.collectAsState(0)
    val activeShelfKey by mirrorService.activeShelfKey.collectAsState()
    val pruneVersions by mirrorService.reconcilePruneVersions.collectAsState()

    val shelfState = remember(states, shelf.key) { states.firstOrNull { it.shelfKey == shelf.key } }
    val isActiveSyncing = activeShelfKey == shelf.key
    val pruneVersion = pruneVersions[shelf.key] ?: 0L

    var rows by remember(shelf.key) { mutableStateOf<List<BookmarkMirrorItem>>(emptyList()) }
    var totalInShelf by remember(shelf.key) { mutableIntStateOf(0) }
    var matchedCount by remember(shelf.key) { mutableIntStateOf(0) }
    var isLoading by remember(shelf.key) { mutableStateOf(true) }
    var isLoadingMore by remember(shelf.key) { mutableStateOf(false) }

    LaunchedEffect(shelf) {
        mirrorService.ensureShelf(shelf)
    }

    LaunchedEffect(filter, ownerRowCount, pruneVersion, shelfState?.updatedAt) {
        if (rows.isEmpty()) isLoading = true
        totalInShelf = runCatching { mirrorService.countOf(shelf) }.getOrDefault(0)
        matchedCount = runCatching { mirrorService.queryCount(filter) }.getOrDefault(0)
        val keepSize = maxOf(rows.size, MIRROR_PAGE_SIZE)
        rows = runCatching { mirrorService.queryRows(filter, limit = keepSize, offset = 0) }.getOrDefault(emptyList())
        isLoading = false
    }

    fun loadMore() {
        if (isLoadingMore || rows.size >= matchedCount) return
        isLoadingMore = true
        scope.launch {
            val next = runCatching {
                mirrorService.queryRows(filter, limit = MIRROR_PAGE_SIZE, offset = rows.size)
            }.getOrDefault(emptyList())
            if (next.isNotEmpty()) {
                val existingIds = rows.mapTo(HashSet()) { it.targetId }
                rows = rows + next.filter { existingIds.add(it.targetId) }
            }
            isLoadingMore = false
        }
    }

    val illustItems = remember(rows, contentType) {
        if (contentType == MirrorContentType.ILLUST) rows.map(BookmarkMirrorMapper::toIllustSummary) else emptyList()
    }
    val novelSnapshot = remember(rows, contentType, matchedCount, isLoading, isLoadingMore) {
        if (contentType == MirrorContentType.NOVEL) {
            FeedSnapshot(
                items = rows.map { NovelFeedEntry(novel = BookmarkMirrorMapper.toNovelSummary(it)) },
                loading = isLoading || isLoadingMore,
                nextCursor = if (rows.size < matchedCount) "mirror-more" else null
            )
        } else {
            FeedSnapshot()
        }
    }

    PtiloScrollAwayHeader(
        enabled = rows.isNotEmpty() && !isLoading,
        resetKey = Triple(shelf.key, filter.hasAnyCondition, rows.isEmpty()),
        modifier = modifier.fillMaxSize(),
        header = {
            PtiloMirrorControlBar(
                profile = profile,
                restrict = restrict,
                filter = filter,
                shelfState = shelfState,
                isActiveSyncing = isActiveSyncing,
                totalInShelf = totalInShelf,
                matchedCount = matchedCount,
                onSelectRestrict = { restrict = it },
                onKeywordChange = { kw -> filter = filter.copy(keyword = kw) },
                onQuickToggleReverse = {
                    val nextSort = if (filter.sort == BookmarkSort.BOOKMARK_NEWEST) {
                        BookmarkSort.BOOKMARK_OLDEST
                    } else {
                        BookmarkSort.BOOKMARK_NEWEST
                    }
                    filter = filter.copy(sort = nextSort)
                },
                onOpenFilterSheet = { showFilterSheet = true },
                onClearFilter = { filter = BookmarkFilter(shelfKey = shelf.key, sort = filter.sort) },
                onSyncNow = { mirrorService.syncNow(shelf) },
                onRebuildShelf = { mirrorService.rebuildShelf(shelf) },
                onSwitchToOnline = onSwitchToOnline,
                modifier = Modifier.padding(bottom = 6.dp)
            )
        },
        content = {
            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    isLoading && rows.isEmpty() -> {
                        PtiloCenteredStatusBox(bottomPadding = bottomPadding) {
                            ContainedLoadingIndicator(
                                modifier = Modifier.semantics { contentDescription = "正在加载本地镜像" }
                            )
                        }
                    }
                    rows.isEmpty() -> {
                        ExpressiveEmptyCard(
                            title = if (filter.hasAnyCondition) profile.emptyFilteredTitle else profile.emptyTitle,
                            subtitle = when {
                                filter.hasAnyCondition -> "可以清空部分筛选条件或更换搜索关键词。"
                                isActiveSyncing -> "正在后台静默同步你的收藏，稍候即会自动刷新。"
                                else -> "点击「立即同步」开始将整份收藏列表镜像到本地 SQLite。"
                            },
                            actionLabel = if (filter.hasAnyCondition) "清空筛选" else "立即同步",
                            onAction = {
                                if (filter.hasAnyCondition) {
                                    filter = BookmarkFilter(shelfKey = shelf.key)
                                } else {
                                    mirrorService.syncNow(shelf)
                                }
                            },
                            bottomPadding = bottomPadding
                        )
                    }
                    else -> {
                        val effectiveLens = if (contentType == MirrorContentType.NOVEL) PtiloMediaLens.NOVELS else PtiloMediaLens.PICTURES
                        PtiloUnifiedFeedLayout(
                            lens = effectiveLens,
                            illustItems = illustItems,
                            novelSnapshot = novelSnapshot,
                            settings = settings,
                            layoutMode = settings.libraryFeedLayout,
                            selectedIllustId = selectedIllustId,
                            bottomPadding = bottomPadding,
                            minCardWidth = minCardWidth,
                            spacing = spacing,
                            illustHasMore = contentType == MirrorContentType.ILLUST && rows.size < matchedCount,
                            illustLoading = isLoadingMore,
                            onLoadMoreIllusts = ::loadMore,
                            onSelectIllust = onSelectIllust,
                            onQuickDownload = onQuickDownload,
                            onOpenNovel = { novel -> novelNavigation?.selectNovel?.invoke(novel) },
                            onOpenAuthor = novelNavigation?.author,
                            onSearchTag = novelNavigation?.search,
                            onRefreshNovels = { mirrorService.syncNow(shelf) },
                            onRetryNovels = { mirrorService.syncNow(shelf) },
                            onLoadMoreNovels = ::loadMore
                        )
                    }
                }
            }
        }
    )

    if (showFilterSheet) {
        PtiloMirrorFilterSheet(
            profile = profile,
            initialFilter = filter,
            loadCount = { mirrorService.queryCount(it) },
            loadTagFacets = { mirrorService.queryTagFacets(it, limit = 60) },
            loadAuthorFacets = { mirrorService.queryAuthorFacets(it, limit = 36) },
            loadYearFacets = { mirrorService.queryYearFacets(it) },
            onApply = { applied ->
                filter = applied
                showFilterSheet = false
            },
            onDismiss = { showFilterSheet = false }
        )
    }
}
