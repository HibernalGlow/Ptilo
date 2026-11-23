package org.nsh07.pomodoro.ui.recall.sources

import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.nsh07.pomodoro.ui.mapBrowseHistoryToIllustSummaries
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.domain.randomUuidString
import org.ptilo.core.domain.recall.RecallCapability
import org.ptilo.core.domain.recall.RecallContentTypes
import org.ptilo.core.domain.recall.RecallCursor
import org.ptilo.core.domain.recall.RecallDataSource
import org.ptilo.core.domain.recall.RecallPage
import org.ptilo.core.domain.recall.RecallSession
import org.ptilo.core.domain.recall.RecallSessionRequest
import org.ptilo.core.domain.recall.RecallSourceDescriptor

internal class HistoryRecallSource(
    private val pixiv: PixivUseCases
) : RecallDataSource {
    override val descriptor: RecallSourceDescriptor = RecallSourceDescriptor(
        id = RecallSourceIds.HISTORY_WORKS,
        name = "浏览历史",
        description = "本地记录的插画与小说浏览历史",
        supportedContentTypes = setOf(RecallContentTypes.ARTWORK, RecallContentTypes.NOVEL),
        capabilities = setOf(
            RecallCapability.REFRESH,
            RecallCapability.READ_TRACKING,
            RecallCapability.FILTER_READ,
            RecallCapability.STATISTICS
        )
    )

    override suspend fun createSession(request: RecallSessionRequest): RecallSession = RecallSession(
        sessionId = request.existingSessionId ?: randomUuidString(),
        sourceId = descriptor.id,
        accountId = request.accountId,
        parameters = request.parameters,
        readScope = request.readScope
    )

    override suspend fun loadPage(session: RecallSession, cursor: RecallCursor?): RecallPage {
        pixiv.ensureActiveRecallAccount(session.accountId)
        val contentType = session.parameters["contentType"]?.jsonPrimitive?.contentOrNull ?: RecallContentTypes.ARTWORK
        val history = pixiv.getBrowseHistory(limit = Int.MAX_VALUE).data.orEmpty()
        pixiv.ensureActiveRecallAccount(session.accountId)
        val items = if (contentType == RecallContentTypes.NOVEL) {
            history.filter { it.workType == "novel" }.map {
                NovelSummaryDto(
                    id = it.workId,
                    title = it.title,
                    authorId = it.authorId,
                    authorName = it.authorName,
                    textLength = 0,
                    totalBookmarks = 0,
                    isBookmarked = false,
                    tags = emptyList(),
                    coverUrl = it.coverUrl
                ).toRecallItem(descriptor.id)
            }
        } else {
            mapBrowseHistoryToIllustSummaries(history).map { it.toRecallItem(descriptor.id) }
        }
        return RecallPage(items = items, nextCursor = null, hasMore = false, totalCount = items.size)
    }
}
