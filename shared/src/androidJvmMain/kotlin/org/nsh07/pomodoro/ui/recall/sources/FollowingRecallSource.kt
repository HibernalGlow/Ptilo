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

internal class FollowingRecallSource(
    private val pixiv: PixivUseCases
) : RecallDataSource {
    override val descriptor: RecallSourceDescriptor = RecallSourceDescriptor(
        id = RecallSourceIds.FOLLOWING_WORKS,
        name = "关注动态",
        description = "来自已关注画师的最新插画与小说",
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
        val restrict = session.parameters["restrict"]?.jsonPrimitive?.contentOrNull ?: "all"
        return if (contentType == RecallContentTypes.NOVEL) {
            validateRecallCursor(cursor?.value, "/v1/novel/follow")
            val response = pixiv.getFollowingNovels(restrict = restrict, limit = Int.MAX_VALUE, cursor = cursor?.value)
            val page = response.data ?: throw QuickReviewSourceException("无法读取小说列表，请检查网络或登录状态后重试。")
            pixiv.checkRecallAccount(session.accountId, response.meta?.activeUserId)
            RecallPage(
                items = page.items.map { it.toRecallItem(descriptor.id) },
                nextCursor = page.nextCursor?.let { RecallCursor(it) },
                hasMore = page.nextCursor != null
            )
        } else {
            validateRecallCursor(cursor?.value, "/v2/illust/follow")
            val response = pixiv.getFollowingFeed(restrict = restrict, limit = Int.MAX_VALUE, cursor = cursor?.value)
            val page = response.data ?: throw QuickReviewSourceException("无法读取关注动态，请检查网络或登录状态后重试。")
            pixiv.checkRecallAccount(session.accountId, response.meta?.activeUserId)
            RecallPage(
                items = page.items.map { it.toRecallItem(descriptor.id) },
                nextCursor = page.nextCursor?.let { RecallCursor(it) },
                hasMore = page.nextCursor != null
            )
        }
    }
}
