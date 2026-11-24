package org.nsh07.pomodoro.ui.recall.sources

import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.nsh07.pomodoro.ui.quickreview.QuickReviewSourceException
import org.nsh07.pomodoro.ui.toIllustSummary
import org.ptilo.core.domain.PresetCollectionRepository
import org.ptilo.core.domain.PresetRankQuery
import org.ptilo.core.domain.PresetRankSort
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.core.domain.randomUuidString
import org.ptilo.core.domain.recall.RecallCapability
import org.ptilo.core.domain.recall.RecallContentTypes
import org.ptilo.core.domain.recall.RecallCursor
import org.ptilo.core.domain.recall.RecallDataSource
import org.ptilo.core.domain.recall.RecallPage
import org.ptilo.core.domain.recall.RecallSession
import org.ptilo.core.domain.recall.RecallSessionRequest
import org.ptilo.core.domain.recall.RecallSourceDescriptor

/**
 * 本地搜索预设热度榜的快速回顾数据源：
 * 支持按搜索预设在本地离线采集并排序的作品进行分页回顾浏览与标记过滤。
 */
internal class PresetRankingRecallSource(
    private val presetRepository: PresetCollectionRepository
) : RecallDataSource {
    override val descriptor: RecallSourceDescriptor = RecallSourceDescriptor(
        id = RecallSourceIds.PRESET_RANKING,
        name = "本地热度榜",
        description = "按搜索预设离线采集与快照排行的作品回顾",
        supportedContentTypes = setOf(RecallContentTypes.ARTWORK),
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
        val accountId = session.accountId ?: throw QuickReviewSourceException("查看本地热度榜需要登录。")
        val presetId = session.parameters["presetId"]?.jsonPrimitive?.contentOrNull
            ?: throw QuickReviewSourceException("请指定要回顾的预设。")
        val explicitRevisionId = session.parameters["revisionId"]?.jsonPrimitive?.contentOrNull
        val revisionId = explicitRevisionId ?: presetRepository.versions(accountId, presetId).firstOrNull()?.id

        if (revisionId == null) {
            return RecallPage(emptyList(), null, false)
        }

        val sortName = session.parameters["sort"]?.jsonPrimitive?.contentOrNull
        val sort = PresetRankSort.entries.find { it.name == sortName } ?: PresetRankSort.BOOKMARKS

        val offset = cursor?.value?.toIntOrNull() ?: 0
        val limit = 30
        val query = PresetRankQuery(
            sort = sort,
            limit = limit,
            offset = offset
        )
        val now = currentTimeMillis()
        val rows = presetRepository.rank(accountId, revisionId, query, now)
        val items = rows.map { it.work.toIllustSummary().toRecallItem(descriptor.id) }
        val hasMore = rows.size >= limit
        val nextCursor = if (hasMore) RecallCursor((offset + limit).toString()) else null
        return RecallPage(
            items = items,
            nextCursor = nextCursor,
            hasMore = hasMore
        )
    }
}
