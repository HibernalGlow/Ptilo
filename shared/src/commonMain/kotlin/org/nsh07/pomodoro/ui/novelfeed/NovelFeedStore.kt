package org.nsh07.pomodoro.ui.novelfeed

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.RecommendationHistoryUseCase
import org.ptilo.core.application.loadNovelRecommendations
import org.ptilo.core.application.toNovelSummaryFromSnapshot
import org.ptilo.core.contracts.TrendingTagDto

/**
 * 账号级小说列表缓存池：
 * - 在「插画 / 小说」之间来回切换或跨 Tab 返回时，所有已加载的小说流、推荐历史批次与热门标签均保持内存态不重载；
 * - 推荐小说首次加载优先从本地 SQLite 推荐历史恢复最新批次，刷新时拉取远程新批次并持久化。
 */
internal class NovelFeedStore(
    private val scope: CoroutineScope,
    private val pixiv: PixivUseCases,
    private val accountId: Long?
) {
    private val feeds = mutableMapOf<NovelFeedSource, CursorFeedState<NovelFeedSource, NovelFeedEntry>>()
    private var recommendedBatchId: String? = null
    private var recommendedLocalOffset: Int = 0
    private var recommendedLocalCount: Int = 0
    private var recommendedRemoteCursor: String? = null
    private var forceNextRecommendedRemote: Boolean = false

    var trendingTags by mutableStateOf<List<TrendingTagDto>>(emptyList())
        private set
    var trendingTagsLoading by mutableStateOf(false)
        private set
    var trendingTagsLoaded by mutableStateOf(false)
        private set
    var trendingTagsError by mutableStateOf<String?>(null)
        private set

    fun feedFor(source: NovelFeedSource): CursorFeedState<NovelFeedSource, NovelFeedEntry> {
        return feeds.getOrPut(source) {
            CursorFeedState(
                scope = scope,
                currentAccount = { pixiv.accountRepository.getActiveAccount()?.userId },
                identity = { it.novel.id }
            ) { src, cursor ->
                if (src == NovelFeedSource.Recommended) {
                    fetchRecommendedWithHistory(cursor)
                } else {
                    pixiv.fetchNovelFeed(src, cursor)
                }
            }
        }
    }

    fun refreshRecommended() {
        forceNextRecommendedRemote = true
        feedFor(NovelFeedSource.Recommended).load(NovelFeedSource.Recommended)
    }

    fun loadTrendingTags(force: Boolean = false) {
        if (!force && (trendingTagsLoaded || trendingTagsLoading)) return
        trendingTagsLoading = true
        trendingTagsError = null
        scope.launch {
            try {
                val response = pixiv.getTrendingNovelTags()
                coroutineContext.ensureActive()
                if (pixiv.accountRepository.getActiveAccount()?.userId != accountId) return@launch
                if (response.ok) {
                    trendingTags = response.data.orEmpty().distinctBy { it.tag }
                    trendingTagsLoaded = true
                } else {
                    trendingTagsError = response.error?.message ?: "小说热门标签加载失败"
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                trendingTagsError = failure.message ?: "小说热门标签加载失败"
            } finally {
                trendingTagsLoading = false
            }
        }
    }

    fun updateBookmark(novelId: Long, isBookmarked: Boolean) {
        feeds.values.forEach { state ->
            state.updateItems { entry ->
                if (entry.novel.id == novelId) {
                    entry.copy(novel = entry.novel.copy(isBookmarked = isBookmarked))
                } else {
                    entry
                }
            }
        }
    }

    private suspend fun fetchRecommendedWithHistory(cursor: String?): FeedPage<NovelFeedEntry> {
        val history = pixiv.recommendationHistory
        val currentAccount = pixiv.accountRepository.getActiveAccount()?.userId
        if (currentAccount != accountId) throw CancellationException("账号已切换")
        val forceRemote = forceNextRecommendedRemote

        // 冷启动优先从本地推荐历史恢复最新小说批次，避免无意义重载
        if (cursor == null && !forceRemote && currentAccount != null && history != null) {
            val latest = try {
                history.prune(currentAccount)
                history.repository.latestBatch(currentAccount, RecommendationHistoryUseCase.NOVEL)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            if (latest != null && latest.itemCount > 0) {
                val restored = history.listItems(currentAccount, latest.id).map { item ->
                    NovelFeedEntry(item.snapshot.toNovelSummaryFromSnapshot())
                }
                if (restored.isNotEmpty()) {
                    recommendedBatchId = latest.id
                    recommendedLocalOffset = restored.size
                    recommendedLocalCount = latest.itemCount
                    recommendedRemoteCursor = latest.nextCursor
                    val next = if (restored.size < latest.itemCount) localCursor() else latest.nextCursor
                    // 排行榜预览仅首屏附带，异步尽量补齐或留空（不影响主列表瞬时恢复）
                    return FeedPage(items = restored, nextCursor = next)
                }
            }
        }

        // 已恢复批次的本地分页尚未读完时先读本地
        if (cursor?.startsWith(LOCAL_CURSOR) == true && currentAccount != null && history != null && recommendedBatchId != null) {
            val more = history.listItems(currentAccount, recommendedBatchId!!, recommendedLocalOffset).map { item ->
                NovelFeedEntry(item.snapshot.toNovelSummaryFromSnapshot())
            }
            recommendedLocalOffset += more.size
            val next = if (more.isNotEmpty() && recommendedLocalOffset < recommendedLocalCount) localCursor() else recommendedRemoteCursor
            return FeedPage(items = more, nextCursor = next)
        }

        val remoteCursor = if (cursor?.startsWith(LOCAL_CURSOR) == true) recommendedRemoteCursor else cursor
        val result = pixiv.loadNovelRecommendations(
            cursor = remoteCursor,
            recommendationBatchId = recommendedBatchId.takeIf { remoteCursor != null }
        )
        if (cursor == null) forceNextRecommendedRemote = false
        recommendedBatchId = result.page.recommendationBatchId
        recommendedLocalOffset = 0
        recommendedLocalCount = 0
        recommendedRemoteCursor = result.page.nextCursor
        return FeedPage(
            items = result.page.items.map { NovelFeedEntry(it) },
            nextCursor = result.page.nextCursor,
            rankingPreview = result.rankingPreview.map { NovelFeedEntry(it) },
            persistenceWarning = result.page.persistenceWarning
        )
    }

    private fun localCursor() = "$LOCAL_CURSOR$recommendedBatchId:$recommendedLocalOffset"

    companion object {
        private const val LOCAL_CURSOR = "ptilo:novel-local-history:"
    }
}
