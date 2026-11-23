package org.nsh07.pomodoro.ui.recall.sources

import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.nsh07.pomodoro.ui.quickreview.QuickReviewSourceException
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.domain.randomUuidString
import org.ptilo.core.domain.recall.RecallCapability
import org.ptilo.core.domain.recall.RecallContentTypes
import org.ptilo.core.domain.recall.RecallCursor
import org.ptilo.core.domain.recall.RecallDataSource
import org.ptilo.core.domain.recall.RecallPage
import org.ptilo.core.domain.recall.RecallSession
import org.ptilo.core.domain.recall.RecallSessionRequest
import org.ptilo.core.domain.recall.RecallSourceDescriptor

internal class BookmarkRecallSource(
    private val pixiv: PixivUseCases
) : RecallDataSource {
    override val descriptor: RecallSourceDescriptor = RecallSourceDescriptor(
        id = RecallSourceIds.BOOKMARKS_WORKS,
        name = "个人收藏",
        description = "当前账号收藏的插画与小说",
        supportedContentTypes = setOf(RecallContentTypes.ARTWORK, RecallContentTypes.NOVEL),
        capabilities = setOf(
            RecallCapability.PAGINATION,
            RecallCapability.REFRESH,
            RecallCapability.RESTORE_CONTEXT,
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
        val contentType = session.parameters["contentType"]?.jsonPrimitive?.contentOrNull ?: RecallContentTypes.ARTWORK
        return if (contentType == RecallContentTypes.NOVEL) {
            validateRecallCursor(cursor?.value, "/v1/user/bookmarks/novel")
            val response = pixiv.listNovelBookmarks(limit = Int.MAX_VALUE, cursor = cursor?.value)
            val page = response.data ?: throw QuickReviewSourceException("无法读取小说列表，请检查网络或登录状态后重试。")
            pixiv.checkRecallAccount(session.accountId, response.meta?.activeUserId)
            RecallPage(
                items = page.items.map { it.copy(isBookmarked = true).toRecallItem(descriptor.id) },
                nextCursor = page.nextCursor?.let { RecallCursor(it) },
                hasMore = page.nextCursor != null
            )
        } else {
            val maxBookmarkId = cursor?.value?.toLongOrNull()
            val response = pixiv.listBookmarks(Int.MAX_VALUE, maxBookmarkId = maxBookmarkId)
            val page = response.data ?: throw QuickReviewSourceException("无法读取收藏，请检查网络或登录状态后重试。")
            pixiv.checkRecallAccount(session.accountId, response.meta?.activeUserId)
            RecallPage(
                items = page.items.map { it.copy(isBookmarked = true).toRecallItem(descriptor.id) },
                nextCursor = page.nextCursor?.takeIf { it != cursor?.value }?.let { RecallCursor(it) },
                hasMore = page.nextCursor != null && page.nextCursor != cursor?.value
            )
        }
    }
}
