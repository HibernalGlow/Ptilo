package org.nsh07.pomodoro.ui.recall.sources

import org.nsh07.pomodoro.ui.quickreview.QuickReviewSourceException
import org.nsh07.pomodoro.ui.toWatchLaterArtwork
import org.ptilo.core.application.PixivUseCases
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
        val offset = if (cursor == null) 0 else cursor.value.toIntOrNull()?.takeIf { it in 0..Int.MAX_VALUE - PAGE_SIZE }
            ?: throw QuickReviewSourceException("稍后再看返回了无效的分页位置。")
        val repository = pixiv.watchLaterRepository ?: throw QuickReviewSourceException("无法读取稍后再看。")
        val entries = repository.listWatchLater(limit = PAGE_SIZE, offset = offset)
        pixiv.ensureActiveRecallAccount(session.accountId)
        val next = if (entries.size == PAGE_SIZE) RecallCursor((offset + PAGE_SIZE).toString()) else null
        val works = entries.filter { it.workType == "illust" }.map { it.toWatchLaterArtwork().toRecallItem(descriptor.id) }
        return RecallPage(works, next, next != null)
    }

    private companion object {
        const val PAGE_SIZE = 60
    }
}

private fun librarySource(id: String, name: String, contentType: String) = RecallSourceDescriptor(
    id, name,
    supportedContentTypes = setOf(contentType),
    capabilities = setOf(RecallCapability.PAGINATION, RecallCapability.REFRESH, RecallCapability.READ_TRACKING)
)

private fun librarySession(request: RecallSessionRequest) = RecallSession(
    request.existingSessionId ?: randomUuidString(), request.sourceId, request.accountId, request.parameters,
    readScope = request.readScope
)
