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
    val saved = quickReviewTransaction { it.pageState(accountId) }
    if (saved.batch != null) return saved
    return loadFreshReviewBatch(
        pixiv = pixiv,
        statistics = statistics,
        accountId = accountId,
        excludeWorkIds = emptySet(),
        excludeNovelIds = emptySet(),
        emptyMessage = "所选来源没有符合设置的作品。可以更换来源或调整已读过滤。"
    )
}

internal suspend fun advanceToNextReviewBatch(
    pixiv: PixivUseCases, statistics: StatisticsUseCases, accountId: Long?
): QuickReviewPageState {
    val stepped = quickReviewTransaction { store ->
        if (store.nextSavedBatch(accountId) != null) store.pageState(accountId) else null
    }
    if (stepped != null) return stepped

    val current = quickReviewTransaction { it.currentBatch(accountId) }
    val excludeWorks = current?.works?.map { it.id }?.toSet().orEmpty()
    val excludeNovels = current?.novels?.map { it.id }?.toSet().orEmpty()
    return loadFreshReviewBatch(
        pixiv = pixiv,
        statistics = statistics,
        accountId = accountId,
        excludeWorkIds = excludeWorks,
        excludeNovelIds = excludeNovels,
        emptyMessage = "没有更多可回顾的新批次了，可调整来源或已读过滤。"
    )
}

private suspend fun loadFreshReviewBatch(
    pixiv: PixivUseCases,
    statistics: StatisticsUseCases,
    accountId: Long?,
    excludeWorkIds: Set<Long>,
    excludeNovelIds: Set<Long>,
    emptyMessage: String
): QuickReviewPageState {
    val (saved, generation) = quickReviewTransaction { it.pageState(accountId) to it.batchGeneration(accountId) }
    val preferences = if (accountId == null) saved.preferences.copy(source = QuickReviewSource.HISTORY) else saved.preferences
    if (accountId != null && preferences.media != QuickReviewMedia.NOVELS && preferences.filterRead) {
        importHistoricalReviewMarks(accountId, statistics)
    }
    val illustMarks = quickReviewTransaction { it.marks(accountId, QuickReviewMedia.ILLUSTRATIONS) }
    val novelMarks = quickReviewTransaction { it.marks(accountId, QuickReviewMedia.NOVELS) }
    return withContext(Dispatchers.IO) {
        when (preferences.media) {
            QuickReviewMedia.NOVELS -> {
                val novels = loadReviewNovels(pixiv, accountId, preferences, novelMarks, excludeNovelIds)
                quickReviewTransaction { store ->
                    if (store.batchGeneration(accountId) != generation) return@quickReviewTransaction store.pageState(accountId)
                    val currentMarks = store.marks(accountId, QuickReviewMedia.NOVELS)
                    val candidates = novels.filter { it.id !in excludeNovelIds && preferences.acceptsNovel(it, currentMarks[it.id]) }
                    if (candidates.isNotEmpty()) {
                        store.startNovelBatch(accountId, candidates)
                        store.pageState(accountId)
                    } else {
                        store.pageState(accountId).copy(error = emptyMessage)
                    }
                }
            }
            QuickReviewMedia.ILLUSTRATIONS -> {
                val works = loadReviewIllustrations(pixiv, accountId, preferences, illustMarks, excludeWorkIds)
                quickReviewTransaction { store ->
                    if (store.batchGeneration(accountId) != generation) return@quickReviewTransaction store.pageState(accountId)
                    val currentMarks = store.marks(accountId, QuickReviewMedia.ILLUSTRATIONS)
                    val pages = works.filter { it.id !in excludeWorkIds }.mapNotNull { work ->
                        preferences.startImagePage(work, currentMarks[work.id])?.let { work.id to it }
                    }.toMap()
                    if (pages.isNotEmpty()) {
                        store.startBatch(accountId, works.filter { it.id in pages }, firstPages = pages)
                        store.pageState(accountId)
                    } else {
                        store.pageState(accountId).copy(error = emptyMessage)
                    }
                }
            }
            QuickReviewMedia.BOTH -> {
                val works = loadReviewIllustrations(pixiv, accountId, preferences, illustMarks, excludeWorkIds)
                val novels = loadReviewNovels(pixiv, accountId, preferences, novelMarks, excludeNovelIds)
                quickReviewTransaction { store ->
                    if (store.batchGeneration(accountId) != generation) return@quickReviewTransaction store.pageState(accountId)
                    val currentIllustMarks = store.marks(accountId, QuickReviewMedia.ILLUSTRATIONS)
                    val currentNovelMarks = store.marks(accountId, QuickReviewMedia.NOVELS)
                    val pages = works.filter { it.id !in excludeWorkIds }.mapNotNull { work ->
                        preferences.startImagePage(work, currentIllustMarks[work.id])?.let { work.id to it }
                    }.toMap()
                    val filteredWorks = works.filter { it.id in pages }
                    val filteredNovels = novels.filter { it.id !in excludeNovelIds && preferences.acceptsNovel(it, currentNovelMarks[it.id]) }
                    if (filteredWorks.isNotEmpty() || filteredNovels.isNotEmpty()) {
                        store.startMixedBatch(accountId, filteredWorks, filteredNovels, firstPages = pages)
                        store.pageState(accountId)
                    } else {
                        store.pageState(accountId).copy(error = emptyMessage)
                    }
                }
            }
        }
    }
}

private suspend fun loadReviewIllustrations(
    pixiv: PixivUseCases,
    accountId: Long?,
    preferences: QuickReviewPreferences,
    marks: Map<Long, QuickReviewWorkState>,
    excludeIds: Set<Long>
): List<IllustSummaryDto> = withContext(Dispatchers.IO) {
    if (preferences.source == QuickReviewSource.FOLLOWING) {
        collectReviewWorks(
            preferences.limit,
            IllustSummaryDto::id,
            { it.id !in excludeIds && preferences.acceptsImage(it, marks[it.id]) }
        ) { cursor ->
            validateReviewCursor(cursor, "/v2/illust/follow")
            val response = pixiv.getFollowingFeed(restrict = "all", limit = Int.MAX_VALUE, cursor = cursor)
            ensureActive()
            val page = response.data ?: throw QuickReviewSourceException("无法读取关注动态，请检查网络或登录状态后重试。")
            pixiv.checkReviewAccount(accountId, response.meta?.activeUserId)
            page
        }
    } else {
        val history = if (preferences.source != QuickReviewSource.BOOKMARKS) {
            mapBrowseHistoryToIllustSummaries(pixiv.reviewHistory()).filterNot { it.id in excludeIds }
        } else emptyList()
        val bookmarks = if (preferences.source != QuickReviewSource.HISTORY &&
            (!preferences.filterRead || preferences.includePartialImages || marks.values.any { it.ignoreBookmarkRead })
        ) {
            collectReviewBookmarks(
                preferences.limit,
                { it.id !in excludeIds && preferences.acceptsImage(it, marks[it.id], bookmarked = true) }
            ) { cursor ->
                val response = pixiv.listBookmarks(Int.MAX_VALUE, maxBookmarkId = cursor)
                ensureActive()
                val page = response.data ?: throw QuickReviewSourceException("无法读取收藏，请检查网络或登录状态后重试。")
                pixiv.checkReviewAccount(accountId, response.meta?.activeUserId)
                page.copy(items = page.items.map { it.copy(isBookmarked = true) })
            }
        } else emptyList()
        preferences.batchItems(bookmarks, history, marks).filterNot { it.id in excludeIds }
    }
}

private suspend fun loadReviewNovels(
    pixiv: PixivUseCases,
    accountId: Long?,
    preferences: QuickReviewPreferences,
    marks: Map<Long, QuickReviewWorkState>,
    excludeIds: Set<Long>
): List<NovelSummaryDto> = withContext(Dispatchers.IO) {
    val source = preferences.source
    val remote = if (source != QuickReviewSource.HISTORY && (source == QuickReviewSource.FOLLOWING || !preferences.filterRead || marks.values.any { it.ignoreBookmarkRead })) {
        val following = source == QuickReviewSource.FOLLOWING
        val path = if (following) "/v1/novel/follow" else "/v1/user/bookmarks/novel"
        collectReviewWorks(
            preferences.limit,
            NovelSummaryDto::id,
            { it.id !in excludeIds && preferences.acceptsNovel(it, marks[it.id]) }
        ) { cursor ->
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
        pixiv.reviewHistory().filter { it.workType == "novel" && it.workId !in excludeIds }.map {
            NovelSummaryDto(
                id = it.workId, title = it.title, authorId = it.authorId, authorName = it.authorName,
                textLength = 0, totalBookmarks = 0, isBookmarked = false, tags = emptyList(), coverUrl = it.coverUrl
            )
        }
    } else emptyList()
    preferences.candidates(remote, history, NovelSummaryDto::id)
        .filter { it.id !in excludeIds && preferences.acceptsNovel(it, marks[it.id]) }
        .take(preferences.limit).toList()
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
