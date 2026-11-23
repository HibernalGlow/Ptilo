package org.nsh07.pomodoro.ui

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import org.nsh07.pomodoro.ui.quickreview.*
import org.nsh07.pomodoro.ui.recall.sources.IllustContentResolver
import org.nsh07.pomodoro.ui.recall.sources.NovelContentResolver
import org.nsh07.pomodoro.ui.recall.sources.RecallSourceIds
import org.nsh07.pomodoro.ui.recall.sources.createRecallRuntime
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.recall.RecallEngine
import org.ptilo.core.application.recall.RecallSessionPager
import org.ptilo.core.application.statistics.StatisticsUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.domain.recall.RecallItem
import org.ptilo.core.domain.recall.RecallContentTypes
import org.ptilo.core.domain.recall.RecallReadScope
import org.ptilo.core.domain.recall.RecallSessionRequest

internal suspend fun startReview(
    pixiv: PixivUseCases,
    statistics: StatisticsUseCases,
    accountId: Long?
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
    pixiv: PixivUseCases,
    statistics: StatisticsUseCases,
    accountId: Long?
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

    val engine = createRecallRuntime(pixiv, statistics).engine

    return withContext(Dispatchers.IO) {
        when (preferences.media) {
            QuickReviewMedia.NOVELS -> {
                val novels = loadNovelsViaRecall(engine, accountId, preferences, excludeNovelIds)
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
                val works = loadIllustsViaRecall(engine, accountId, preferences, excludeWorkIds)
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
                val works = loadIllustsViaRecall(engine, accountId, preferences, excludeWorkIds)
                val novels = loadNovelsViaRecall(engine, accountId, preferences, excludeNovelIds)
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

private suspend fun loadIllustsViaRecall(
    engine: RecallEngine,
    accountId: Long?,
    preferences: QuickReviewPreferences,
    excludeIds: Set<Long>
): List<IllustSummaryDto> {
    val marks = quickReviewTransaction { it.marks(accountId, QuickReviewMedia.ILLUSTRATIONS) }
    val excludeKeys = excludeIds.map { "${RecallContentTypes.ARTWORK}:$it" }.toSet()
    val acceptIllust: (IllustSummaryDto, Boolean) -> Boolean = { work, bookmarked ->
        work.id !in excludeIds && preferences.acceptsImage(work, marks[work.id], bookmarked = bookmarked || work.isBookmarked)
    }

    if (preferences.source == QuickReviewSource.FOLLOWING) {
        val batch = fetchSourceItems(engine, RecallSourceIds.FOLLOWING_WORKS, RecallContentTypes.ARTWORK, accountId, preferences.limit, excludeKeys) {
            IllustContentResolver.resolve(it)?.let { work -> acceptIllust(work, false) } == true
        }
        return batch.mapNotNull(IllustContentResolver::resolve)
    }

    val history = if (preferences.source != QuickReviewSource.BOOKMARKS) {
        val batch = fetchSourceItems(engine, RecallSourceIds.HISTORY_WORKS, RecallContentTypes.ARTWORK, accountId, Int.MAX_VALUE, excludeKeys)
        batch.mapNotNull(IllustContentResolver::resolve).filterNot { it.id in excludeIds }
    } else emptyList()

    val bookmarks = if (preferences.source != QuickReviewSource.HISTORY &&
        (!preferences.filterRead || preferences.includePartialImages || marks.values.any { it.ignoreBookmarkRead })
    ) {
        val batch = fetchSourceItems(engine, RecallSourceIds.BOOKMARKS_WORKS, RecallContentTypes.ARTWORK, accountId, preferences.limit, excludeKeys) {
            IllustContentResolver.resolve(it)?.let { work -> acceptIllust(work, true) } == true
        }
        batch.mapNotNull(IllustContentResolver::resolve)
            .map { it.copy(isBookmarked = true) }
            .filter { acceptIllust(it, true) }
    } else emptyList()

    return preferences.batchItems(bookmarks, history, marks).filterNot { it.id in excludeIds }
}

private suspend fun loadNovelsViaRecall(
    engine: RecallEngine,
    accountId: Long?,
    preferences: QuickReviewPreferences,
    excludeIds: Set<Long>
): List<NovelSummaryDto> {
    val marks = quickReviewTransaction { it.marks(accountId, QuickReviewMedia.NOVELS) }
    val excludeKeys = excludeIds.map { "${RecallContentTypes.NOVEL}:$it" }.toSet()
    val source = preferences.source

    if (source == QuickReviewSource.FOLLOWING) {
        val batch = fetchSourceItems(engine, RecallSourceIds.FOLLOWING_WORKS, RecallContentTypes.NOVEL, accountId, preferences.limit, excludeKeys) {
            NovelContentResolver.resolve(it)?.let { novel -> preferences.acceptsNovel(novel, marks[novel.id]) } == true
        }
        return batch.mapNotNull(NovelContentResolver::resolve)
    }

    val remote = if (source != QuickReviewSource.HISTORY && (!preferences.filterRead || marks.values.any { it.ignoreBookmarkRead })) {
        val batch = fetchSourceItems(engine, RecallSourceIds.BOOKMARKS_WORKS, RecallContentTypes.NOVEL, accountId, preferences.limit, excludeKeys) {
            NovelContentResolver.resolve(it)?.let { novel -> preferences.acceptsNovel(novel, marks[novel.id], bookmarked = true) } == true
        }
        batch.mapNotNull(NovelContentResolver::resolve)
            .map { it.copy(isBookmarked = true) }
    } else emptyList()

    val history = if (source != QuickReviewSource.BOOKMARKS) {
        val batch = fetchSourceItems(engine, RecallSourceIds.HISTORY_WORKS, RecallContentTypes.NOVEL, accountId, Int.MAX_VALUE, excludeKeys)
        batch.mapNotNull(NovelContentResolver::resolve).filterNot { it.id in excludeIds }
    } else emptyList()

    return preferences.candidates(remote, history, NovelSummaryDto::id)
        .filter { it.id !in excludeIds && preferences.acceptsNovel(it, marks[it.id]) }
        .take(preferences.limit)
        .toList()
}

private suspend fun fetchSourceItems(
    engine: RecallEngine,
    sourceId: String,
    contentType: String,
    accountId: Long?,
    limit: Int,
    excludeKeys: Set<String>,
    accepts: (RecallItem) -> Boolean = { true }
): List<RecallItem> {
    val pager = RecallSessionPager(
        RecallSessionRequest(
            sourceId = sourceId,
            accountId = accountId,
            parameters = buildJsonObject { put("contentType", JsonPrimitive(contentType)) },
            readScope = RecallReadScope.GLOBAL
        )
    )
    return pager.nextBatch(engine, limit, maxPages = 16) { items ->
        items.filter { it.key.compositeId !in excludeKeys && accepts(it) }.mapTo(mutableSetOf()) { it.key }
    }
}
