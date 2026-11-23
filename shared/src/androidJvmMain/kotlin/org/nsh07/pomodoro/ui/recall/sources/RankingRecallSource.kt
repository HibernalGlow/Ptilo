package org.nsh07.pomodoro.ui.recall.sources

import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.nsh07.pomodoro.ui.quickreview.QuickReviewSourceException
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.domain.randomUuidString
import org.ptilo.core.domain.recall.RecallCapability
import org.ptilo.core.domain.recall.RecallContentTypes
import org.ptilo.core.domain.recall.RecallCursor
import org.ptilo.core.domain.recall.RecallDataSource
import org.ptilo.core.domain.recall.RecallPage
import org.ptilo.core.domain.recall.RecallSession
import org.ptilo.core.domain.recall.RecallSessionRequest
import org.ptilo.core.domain.recall.RecallSourceDescriptor

internal class RankingRecallSource(
    private val pixiv: PixivUseCases
) : RecallDataSource {
    override val descriptor: RecallSourceDescriptor = RecallSourceDescriptor(
        id = RecallSourceIds.RANKING_ILLUSTRATIONS,
        name = "作品排行榜",
        description = "支持日榜、周榜、月榜与指定日期回溯的作品排行榜",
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
        pixiv.ensureActiveRecallAccount(session.accountId)
        val mode = session.parameters["period"]?.jsonPrimitive?.contentOrNull ?: "day"
        val date = session.parameters["date"]?.jsonPrimitive?.contentOrNull
        if (session.parameters["contentType"]?.jsonPrimitive?.contentOrNull == RecallContentTypes.NOVEL) {
            validateRecallCursor(cursor?.value, "/v1/novel/ranking")
            val response = pixiv.getNovelRanking(mode = mode, date = date, limit = Int.MAX_VALUE, cursor = cursor?.value)
            pixiv.checkRecallAccount(session.accountId, response.meta?.activeUserId)
            val page = response.data ?: throw QuickReviewSourceException(response.error?.message ?: "无法读取小说排行榜")
            return RecallPage(page.items.map { it.toRecallItem(descriptor.id) }, page.nextCursor?.let(::RecallCursor), page.nextCursor != null)
        }
        validateRecallCursor(cursor?.value, "/v1/illust/ranking")
        val response = pixiv.getRankingFeed(mode = mode, date = date, limit = Int.MAX_VALUE, cursor = cursor?.value)
        pixiv.ensureActiveRecallAccount(session.accountId)
        val page = response.data ?: throw QuickReviewSourceException(response.error?.message ?: "无法读取排行榜")
        return RecallPage(
            items = page.items.map { it.toRecallItem(descriptor.id) },
            nextCursor = page.nextCursor?.let { RecallCursor(it) },
            hasMore = page.nextCursor != null
        )
    }
}

internal class ArtistRankingRecallSource(
    private val pixiv: PixivUseCases,
    private val fetchRankings: suspend (String) -> List<UserSummaryDto>,
    private val recommendation: Boolean = false
) : RecallDataSource {
    override val descriptor: RecallSourceDescriptor = RecallSourceDescriptor(
        id = if (recommendation) RecallSourceIds.RECOMMENDED_ARTISTS else RecallSourceIds.RANKING_ARTISTS,
        name = if (recommendation) "推荐画师" else "画师排行榜",
        description = "按推荐/排行聚合画师主页入口，支持异构 Artist 卡片渲染",
        supportedContentTypes = setOf(RecallContentTypes.ARTIST),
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
        pixiv.ensureActiveRecallAccount(session.accountId)
        if (!recommendation) {
            val sort = if (session.parameters["sort"]?.jsonPrimitive?.contentOrNull == "avg") "avg" else "total"
            val users = fetchRankings(sort)
            pixiv.ensureActiveRecallAccount(session.accountId)
            return RecallPage(users.map { it.toRecallItem(descriptor.id) })
        }
        validateRecallCursor(cursor?.value, "/v1/user/recommended")
        val response = pixiv.getRecommendedUsers(limit = Int.MAX_VALUE, cursor = cursor?.value)
        pixiv.ensureActiveRecallAccount(session.accountId)
        val page = response.data ?: throw QuickReviewSourceException(response.error?.message ?: "无法读取画师列表")
        return RecallPage(
            items = page.items.map { it.toRecallItem(descriptor.id) },
            nextCursor = page.nextCursor?.let { RecallCursor(it) },
            hasMore = page.nextCursor != null
        )
    }
}
