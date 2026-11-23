package org.nsh07.pomodoro.ui.recall.sources

import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.nsh07.pomodoro.ui.PtiloKeepStore
import org.nsh07.pomodoro.ui.mapBrowseHistoryToIllustSummaries
import org.nsh07.pomodoro.ui.quickreview.QuickReviewSourceException
import org.nsh07.pomodoro.ui.toWatchLaterArtwork
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.RecommendationHistoryUseCase
import org.ptilo.core.application.getKeptArtworks
import org.ptilo.core.application.toNovelSummaryFromSnapshot
import org.ptilo.core.application.toUserSummaryFromSnapshot
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.application.getNovelMarkers
import org.ptilo.core.domain.randomUuidString
import org.ptilo.core.domain.recall.RecallCapability
import org.ptilo.core.domain.recall.RecallContentTypes
import org.ptilo.core.domain.recall.RecallCursor
import org.ptilo.core.domain.recall.RecallDataSource
import org.ptilo.core.domain.recall.RecallPage
import org.ptilo.core.domain.recall.RecallSession
import org.ptilo.core.domain.recall.RecallSessionRequest
import org.ptilo.core.domain.recall.RecallSourceDescriptor

internal class NovelMarkerRecallSource(private val pixiv: PixivUseCases) : RecallDataSource {
    override val descriptor = librarySource(RecallSourceIds.NOVEL_MARKERS, "阅读书签", RecallContentTypes.NOVEL)

    override suspend fun createSession(request: RecallSessionRequest): RecallSession = librarySession(request)

    override suspend fun loadPage(session: RecallSession, cursor: RecallCursor?): RecallPage {
        pixiv.ensureActiveRecallAccount(session.accountId)
        validateRecallCursor(cursor?.value, "/v2/novel/markers")
        val response = pixiv.getNovelMarkers(limit = Int.MAX_VALUE, cursor = cursor?.value)
        val page = response.data ?: throw QuickReviewSourceException(response.error?.message ?: "无法读取小说书签。")
        pixiv.checkRecallAccount(session.accountId, response.meta?.activeUserId)
        return RecallPage(
            page.items.filterNot { it.marker.isCancelled }.map { it.novel.toRecallItem(descriptor.id) },
            page.nextCursor?.let(::RecallCursor),
            page.nextCursor != null
        )
    }
}

internal class WatchLaterRecallSource(private val pixiv: PixivUseCases) : RecallDataSource {
    override val descriptor = librarySource(RecallSourceIds.WATCH_LATER_WORKS, "稍后再看", RecallContentTypes.ARTWORK)

    override suspend fun createSession(request: RecallSessionRequest): RecallSession = librarySession(request)

    override suspend fun loadPage(session: RecallSession, cursor: RecallCursor?): RecallPage {
        pixiv.ensureActiveRecallAccount(session.accountId)
        val offset = cursor.libraryOffset()
        val repository = pixiv.watchLaterRepository ?: throw QuickReviewSourceException("无法读取稍后再看。")
        val entries = repository.listWatchLater(limit = LIBRARY_PAGE_SIZE, offset = offset)
        pixiv.ensureActiveRecallAccount(session.accountId)
        val next = if (entries.size == LIBRARY_PAGE_SIZE) RecallCursor((offset + LIBRARY_PAGE_SIZE).toString()) else null
        val works = entries.filter { it.workType == "illust" }.map { it.toWatchLaterArtwork().toRecallItem(descriptor.id) }
        return RecallPage(works, next, next != null)
    }

}

internal class KeepRecallSource(private val pixiv: PixivUseCases) : RecallDataSource {
    override val descriptor = librarySource(RecallSourceIds.KEEP_WORKS, "本地留存", RecallContentTypes.ARTWORK)

    override suspend fun createSession(request: RecallSessionRequest): RecallSession = librarySession(request)

    override suspend fun loadPage(session: RecallSession, cursor: RecallCursor?): RecallPage {
        pixiv.ensureActiveRecallAccount(session.accountId)
        val response = pixiv.getKeptArtworks(
            limit = LIBRARY_PAGE_SIZE, offset = cursor.libraryOffset(), ascending = session.parameter("ascending") == "true"
        )
        val page = response.data ?: throw QuickReviewSourceException(response.error?.message ?: "无法读取本地留存。")
        val cached = PtiloKeepStore.resolvedArtworks.value
        val history = mapBrowseHistoryToIllustSummaries(pixiv.getBrowseHistory(limit = 500).data.orEmpty()).associateBy { it.id }
        val works = page.items.map { kept ->
            val id = kept.artworkId
            (cached[id] ?: history[id] ?: IllustSummaryDto(
                id = id, title = "作品 #$id", authorId = 0L, authorName = "本地留存",
                width = 0, height = 0, pageCount = 1, totalBookmarks = 0, totalViews = 0,
                isBookmarked = false, isAi = false, isR18 = false, tags = emptyList(), previewUrl = ""
            )).toRecallItem(descriptor.id)
        }
        pixiv.ensureActiveRecallAccount(session.accountId)
        return RecallPage(works, page.nextCursor?.let(::RecallCursor), page.nextCursor != null)
    }
}

internal class RecommendationBatchRecallSource(private val pixiv: PixivUseCases) : RecallDataSource {
    override val descriptor = librarySource(RecallSourceIds.RECOMMENDATION_BATCH, "推荐历史", RecallContentTypes.ARTWORK).copy(
        supportedContentTypes = setOf(RecallContentTypes.ARTWORK, RecallContentTypes.NOVEL, RecallContentTypes.ARTIST)
    )

    override suspend fun createSession(request: RecallSessionRequest): RecallSession = librarySession(request)

    override suspend fun loadPage(session: RecallSession, cursor: RecallCursor?): RecallPage {
        pixiv.ensureActiveRecallAccount(session.accountId)
        val accountId = session.accountId ?: throw QuickReviewSourceException("查看推荐历史需要登录。")
        val repository = pixiv.recommendationHistory?.repository ?: throw QuickReviewSourceException("无法读取推荐历史。")
        val batchId = session.parameter("batchId") ?: throw QuickReviewSourceException("请选择一个推荐批次。")
        val batch = repository.getBatch(accountId, batchId) ?: throw QuickReviewSourceException("这个推荐批次已不存在。")
        val offset = cursor.libraryOffset()
        val entries = repository.listItems(accountId, batch.id, LIBRARY_PAGE_SIZE, offset)
        val items = entries.map { entry ->
            when (batch.recommendationType) {
                RecommendationHistoryUseCase.NOVEL -> entry.snapshot.toNovelSummaryFromSnapshot().toRecallItem(descriptor.id)
                RecommendationHistoryUseCase.ARTIST -> entry.snapshot.toUserSummaryFromSnapshot().toRecallItem(descriptor.id)
                else -> entry.snapshot.toRecallItem(descriptor.id)
            }
        }
        pixiv.ensureActiveRecallAccount(accountId)
        val next = if (entries.size == LIBRARY_PAGE_SIZE && offset + entries.size < batch.itemCount) {
            RecallCursor((offset + entries.size).toString())
        } else null
        return RecallPage(items, next, next != null)
    }
}

private const val LIBRARY_PAGE_SIZE = 60

private fun RecallCursor?.libraryOffset() = if (this == null) 0
else value.toIntOrNull()?.takeIf { it in 0..Int.MAX_VALUE - LIBRARY_PAGE_SIZE }
    ?: throw QuickReviewSourceException("无法读取当前列表的分页位置。")

private fun RecallSession.parameter(name: String) = parameters[name]?.jsonPrimitive?.contentOrNull

private fun librarySource(id: String, name: String, contentType: String) = RecallSourceDescriptor(
    id, name,
    supportedContentTypes = setOf(contentType),
    capabilities = setOf(RecallCapability.PAGINATION, RecallCapability.REFRESH, RecallCapability.READ_TRACKING)
)

private fun librarySession(request: RecallSessionRequest) = RecallSession(
    request.existingSessionId ?: randomUuidString(), request.sourceId, request.accountId, request.parameters,
    readScope = request.readScope
)
