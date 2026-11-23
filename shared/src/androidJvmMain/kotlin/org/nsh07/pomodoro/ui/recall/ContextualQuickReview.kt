package org.nsh07.pomodoro.ui.recall

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.nsh07.pomodoro.ui.pageState
import org.nsh07.pomodoro.ui.quickreview.*
import org.nsh07.pomodoro.ui.recall.sources.IllustContentResolver
import org.nsh07.pomodoro.ui.recall.sources.NovelContentResolver
import org.nsh07.pomodoro.ui.recall.sources.RecallRuntime
import org.ptilo.core.domain.recall.RecallContentTypes
import org.ptilo.core.domain.recall.RecallSessionRequest

internal fun RecallSessionRequest.parameter(key: String): String? = parameters[key]?.jsonPrimitive?.contentOrNull

internal val RecallSessionRequest.isArtistReview: Boolean get() =
    sourceId in setOf(PtiloRecallSourceIds.RANKING_ARTISTS, PtiloRecallSourceIds.RECOMMENDED_ARTISTS) || parameter("contentType") == RecallContentTypes.ARTIST

internal val RecallSessionRequest.reviewMedia: QuickReviewMedia get() = when (parameter("contentType")) {
    RecallContentTypes.NOVEL -> QuickReviewMedia.NOVELS
    else -> QuickReviewMedia.ILLUSTRATIONS
}

internal suspend fun loadContextualWorkBatch(
    runtime: RecallRuntime,
    workspace: QuickReviewWorkspaceSession,
    accountId: Long?,
    next: Boolean = false
): QuickReviewPageState = withContext(Dispatchers.IO) {
    val pager = checkNotNull(workspace.pager)
    val request = checkNotNull(workspace.request)
    check(request.accountId == accountId)
    val (current, stepped) = quickReviewTransaction { store ->
        val stepped = next && store.nextSavedBatch(accountId) != null
        store.pageState(accountId) to stepped
    }
    val saved = current.copy(preferences = current.preferences.copy(media = request.reviewMedia))
    if (stepped || (!next && saved.batch != null)) return@withContext saved
    val preferences = saved.preferences
    val marks = quickReviewTransaction { it.marks(accountId, request.reviewMedia) }
    val explicitBookmarks = request.sourceId == PtiloRecallSourceIds.BOOKMARKS_WORKS
    val firstPages = mutableMapOf<Long, Int>()
    val items = pager.nextBatch(runtime.engine, preferences.limit) { page ->
        page.mapNotNullTo(mutableSetOf()) { item ->
            val novel = NovelContentResolver.resolve(item)
            if (novel != null) {
                item.key.takeIf { preferences.acceptsNovel(novel, marks[novel.id], bookmarked = explicitBookmarks || novel.isBookmarked) }
            } else {
                val work = IllustContentResolver.resolve(item) ?: return@mapNotNullTo null
                val start = preferences.startImagePage(work, marks[work.id], bookmarked = explicitBookmarks || work.isBookmarked)
                    ?: return@mapNotNullTo null
                firstPages[work.id] = start
                item.key
            }
        }
    }
    if (items.isEmpty()) return@withContext saved.copy(error = if (pager.hasMore) {
        "这一段没有符合设置的作品，可继续查找或调整已读过滤。"
    } else {
        "此来源没有更多符合设置的作品。可调整已读过滤。"
    })
    quickReviewTransaction { store ->
        val works = items.mapNotNull(IllustContentResolver::resolve)
        val novels = items.mapNotNull(NovelContentResolver::resolve)
        when {
            works.isNotEmpty() && novels.isNotEmpty() -> store.startMixedBatch(accountId, works, novels, firstPages)
            novels.isNotEmpty() -> store.startNovelBatch(accountId, novels)
            else -> store.startBatch(accountId, works, firstPages = firstPages)
        }
        store.pageState(accountId).copy(preferences = preferences)
    }
}
