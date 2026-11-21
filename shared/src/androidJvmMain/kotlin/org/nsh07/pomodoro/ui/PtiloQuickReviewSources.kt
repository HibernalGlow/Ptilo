package org.nsh07.pomodoro.ui

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.nsh07.pomodoro.ui.quickreview.*
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.statistics.StatisticsUseCases
import org.ptilo.core.contracts.BrowseHistoryDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto

internal suspend fun startReview(
    pixiv: PixivUseCases, statistics: StatisticsUseCases, accountId: Long?
): QuickReviewPageState {
    val (saved, generation) = quickReviewTransaction { it.pageState(accountId) to it.batchGeneration(accountId) }
    if (saved.batch != null) return saved
    val preferences = if (accountId == null) saved.preferences.copy(source = QuickReviewSource.HISTORY) else saved.preferences
    if (accountId != null && preferences.media == QuickReviewMedia.ILLUSTRATIONS && preferences.filterRead) {
        importHistoricalReviewMarks(accountId, statistics)
    }
    val marks = quickReviewTransaction { it.marks(accountId, preferences.media) }
    return withContext(Dispatchers.IO) {
        if (preferences.media == QuickReviewMedia.NOVELS) {
            val novels = loadReviewNovels(pixiv, accountId, preferences, marks)
            quickReviewTransaction { store ->
                if (store.batchGeneration(accountId) == generation && store.currentBatch(accountId) == null) {
                    val currentMarks = store.marks(accountId, QuickReviewMedia.NOVELS)
                    val candidates = novels.filter { preferences.acceptsNovel(it, currentMarks[it.id]) }
                    if (candidates.isNotEmpty()) store.startNovelBatch(accountId, candidates)
                }
                store.pageState(accountId).withEmptySourceMessage()
            }
        } else {
            val works = loadReviewIllustrations(pixiv, accountId, preferences, marks)
            quickReviewTransaction { store ->
                if (store.batchGeneration(accountId) == generation && store.currentBatch(accountId) == null) {
                    val currentMarks = store.marks(accountId)
                    val pages = works.mapNotNull { work ->
                        preferences.startImagePage(work, currentMarks[work.id])?.let { work.id to it }
                    }.toMap()
                    if (pages.isNotEmpty()) store.startBatch(accountId, works.filter { it.id in pages }, firstPages = pages)
                }
                store.pageState(accountId).withEmptySourceMessage()
            }
        }
    }
}

private fun QuickReviewPageState.withEmptySourceMessage() = if (batch != null) this else
    copy(error = "所选来源没有符合设置的作品。可以更换来源或调整已读过滤。")

private suspend fun loadReviewIllustrations(
    pixiv: PixivUseCases, accountId: Long?, preferences: QuickReviewPreferences, marks: Map<Long, QuickReviewWorkState>
): List<IllustSummaryDto> = withContext(Dispatchers.IO) {
    if (preferences.source == QuickReviewSource.FOLLOWING) {
        collectUnseenFollowing(preferences.limit, marks, preferences) { cursor ->
            validateReviewCursor(cursor, "/v2/illust/follow")
            val response = pixiv.getFollowingFeed(restrict = "all", limit = Int.MAX_VALUE, cursor = cursor)
            ensureActive()
            val page = response.data ?: throw QuickReviewSourceException("无法读取关注动态，请检查网络或登录状态后重试。")
            pixiv.checkReviewAccount(accountId, response.meta?.activeUserId)
            page
        }
    } else {
        val history = if (preferences.source != QuickReviewSource.BOOKMARKS) {
            mapBrowseHistoryToIllustSummaries(pixiv.reviewHistory())
        } else emptyList()
        val bookmarks = if (preferences.source != QuickReviewSource.HISTORY &&
            (!preferences.filterRead || preferences.includePartialImages || marks.values.any { it.ignoreBookmarkRead })
        ) {
            collectReviewBookmarks(preferences.limit, { preferences.acceptsImage(it, marks[it.id], bookmarked = true) }) { cursor ->
                val response = pixiv.listBookmarks(Int.MAX_VALUE, maxBookmarkId = cursor)
                ensureActive()
                val page = response.data ?: throw QuickReviewSourceException("无法读取收藏，请检查网络或登录状态后重试。")
                pixiv.checkReviewAccount(accountId, response.meta?.activeUserId)
                page.copy(items = page.items.map { it.copy(isBookmarked = true) })
            }
        } else emptyList()
        preferences.batchItems(bookmarks, history, marks)
    }
}

private suspend fun loadReviewNovels(
    pixiv: PixivUseCases, accountId: Long?, preferences: QuickReviewPreferences, marks: Map<Long, QuickReviewWorkState>
): List<NovelSummaryDto> = withContext(Dispatchers.IO) {
    val source = preferences.source
    val remote = if (source != QuickReviewSource.HISTORY && (source == QuickReviewSource.FOLLOWING || !preferences.filterRead || marks.values.any { it.ignoreBookmarkRead })) {
        val following = source == QuickReviewSource.FOLLOWING
        val path = if (following) "/v1/novel/follow" else "/v1/user/bookmarks/novel"
        collectReviewWorks(preferences.limit, NovelSummaryDto::id, { preferences.acceptsNovel(it, marks[it.id]) }) { cursor ->
            validateReviewCursor(cursor, path)
            val response = if (following) pixiv.getFollowingNovels(limit = Int.MAX_VALUE, cursor = cursor)
                else pixiv.listNovelBookmarks(limit = Int.MAX_VALUE, cursor = cursor)
            ensureActive()
            val page = response.data ?: throw QuickReviewSourceException("无法读取小说列表，请检查网络或登录状态后重试。")
            pixiv.checkReviewAccount(accountId, response.meta?.activeUserId)
            if (following) page else page.copy(items = page.items.map { it.copy(isBookmarked = true) })
        }
    } else emptyList()
    if (source == QuickReviewSource.FOLLOWING) return@withContext remote
    val history = if (source != QuickReviewSource.BOOKMARKS) {
        pixiv.reviewHistory().filter { it.workType == "novel" }.map {
            NovelSummaryDto(
                id = it.workId, title = it.title, authorId = it.authorId, authorName = it.authorName,
                textLength = 0, totalBookmarks = 0, isBookmarked = false, tags = emptyList(), coverUrl = it.coverUrl
            )
        }
    } else emptyList()
    preferences.candidates(remote, history, NovelSummaryDto::id)
        .filter { preferences.acceptsNovel(it, marks[it.id]) }.take(preferences.limit).toList()
}

private fun PixivUseCases.reviewHistory(): List<BrowseHistoryDto> =
    getBrowseHistory(limit = Int.MAX_VALUE).data.orEmpty()

private fun validateReviewCursor(cursor: String?, path: String) {
    if (cursor == null) return
    val url = cursor.toHttpUrlOrNull()
    if (url == null || !url.isHttps || url.host != "app-api.pixiv.net" || url.port != 443 ||
        url.encodedPath != path || url.username.isNotEmpty() || url.password.isNotEmpty()) {
        throw QuickReviewSourceException("作品来源返回了无效的分页地址，请重试。")
    }
}

private fun PixivUseCases.checkReviewAccount(accountId: Long?, responseAccount: Long?) {
    if (responseAccount != accountId || accountRepository.getActiveAccount()?.userId != accountId) {
        throw QuickReviewSourceException("账号已变化，请重新进入快速回顾。")
    }
}
