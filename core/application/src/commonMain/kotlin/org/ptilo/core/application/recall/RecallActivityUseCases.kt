package org.ptilo.core.application.recall

import org.ptilo.core.application.statistics.StatisticsUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.recall.RecallActivityStore
import org.ptilo.core.domain.recall.RecallContentTypes
import org.ptilo.core.domain.recall.RecallEvent
import org.ptilo.core.domain.recall.RecallEventType
import org.ptilo.core.domain.recall.RecallItemKey
import org.ptilo.core.domain.recall.RecallItemState
import org.ptilo.core.domain.recall.RecallReadScope
import org.ptilo.core.domain.recall.RecallTrackingContext
import org.ptilo.core.domain.recall.RecallUndoToken

class RecallActivityUseCases(
    private val activityStore: RecallActivityStore,
    private val statisticsUseCases: StatisticsUseCases? = null
) {
    suspend fun getReadState(
        accountId: Long?,
        itemKey: RecallItemKey,
        scope: RecallReadScope = RecallReadScope.GLOBAL,
        sourceId: String? = null,
        sessionId: String? = null
    ): RecallItemState = activityStore.getReadState(accountId, itemKey, scope, sourceId, sessionId)

    suspend fun getReadStates(
        accountId: Long?,
        itemKeys: List<RecallItemKey>,
        scope: RecallReadScope = RecallReadScope.GLOBAL,
        sourceId: String? = null,
        sessionId: String? = null
    ): Map<RecallItemKey, RecallItemState> = activityStore.getReadStates(accountId, itemKeys, scope, sourceId, sessionId)

    suspend fun recordSeenPage(
        accountId: Long?,
        itemKey: RecallItemKey,
        page: Int,
        scope: RecallReadScope = RecallReadScope.GLOBAL,
        tracking: RecallTrackingContext? = null
    ): Boolean {
        val changed = activityStore.recordSeenPage(
            accountId = accountId,
            itemKey = itemKey,
            page = page,
            scope = scope,
            sourceId = tracking?.sourceId?.takeIf { it.isNotBlank() },
            sessionId = tracking?.recallSessionId?.takeIf { it.isNotBlank() }
        )
        if (changed && tracking != null) {
            activityStore.record(
                RecallEvent(
                    accountId = accountId,
                    sourceId = tracking.sourceId,
                    sessionId = tracking.recallSessionId,
                    itemKey = itemKey,
                    eventType = RecallEventType.VIEW,
                    page = page,
                    scope = scope
                )
            )
        }
        return changed
    }

    suspend fun markRead(
        accountId: Long?,
        itemKey: RecallItemKey,
        scope: RecallReadScope = RecallReadScope.GLOBAL,
        tracking: RecallTrackingContext? = null
    ): RecallUndoToken {
        val sourceId = tracking?.sourceId?.takeIf { it.isNotBlank() }
        val sessionId = tracking?.recallSessionId?.takeIf { it.isNotBlank() }
        val token = activityStore.markRead(accountId, itemKey, scope, sourceId, sessionId)
        recordCommittedDecision(accountId, itemKey, tracking, scope, skipped = false)
        return token
    }

    suspend fun markSkipped(
        accountId: Long?,
        itemKey: RecallItemKey,
        scope: RecallReadScope = RecallReadScope.GLOBAL,
        tracking: RecallTrackingContext? = null
    ): RecallItemState {
        val sourceId = tracking?.sourceId?.takeIf { it.isNotBlank() }
        val sessionId = tracking?.recallSessionId?.takeIf { it.isNotBlank() }
        val state = activityStore.markSkipped(accountId, itemKey, scope, sourceId, sessionId)
        recordCommittedDecision(accountId, itemKey, tracking, scope, skipped = true)
        return state
    }

    /** Also serves the legacy UI after its existing atomic edit and undo-token creation. */
    suspend fun recordCommittedDecision(
        accountId: Long?,
        itemKey: RecallItemKey,
        tracking: RecallTrackingContext?,
        scope: RecallReadScope = RecallReadScope.GLOBAL,
        skipped: Boolean
    ) {
        activityStore.record(
            RecallEvent(
                accountId = accountId,
                sourceId = tracking?.sourceId.orEmpty(),
                sessionId = tracking?.recallSessionId.orEmpty(),
                itemKey = itemKey,
                eventType = if (skipped) RecallEventType.SKIP else RecallEventType.READ,
                scope = scope
            )
        )
        if (tracking != null) statisticsUseCases?.recordRecallDecision(accountId, itemKey, tracking, skipped)
    }

    suspend fun undo(token: RecallUndoToken): Boolean {
        val restored = activityStore.undo(token)
        if (restored) {
            activityStore.record(
                RecallEvent(
                    accountId = token.accountId,
                    sourceId = token.sourceId.orEmpty(),
                    sessionId = token.sessionId.orEmpty(),
                    itemKey = token.key,
                    eventType = RecallEventType.UNDO,
                    scope = token.scope
                )
            )
        }
        return restored
    }

    suspend fun recordArtworkOpen(
        accountId: Long?,
        illust: IllustSummaryDto,
        scope: RecallReadScope = RecallReadScope.GLOBAL,
        tracking: RecallTrackingContext
    ) {
        val key = RecallItemKey.artwork(illust.id)
        recordSeenPage(accountId, key, page = 0, scope = scope, tracking = tracking)
        statisticsUseCases?.recordWorkView(
            work = illust,
            source = tracking.discoverySource,
            queryText = tracking.queryText,
            sourceId = tracking.sourceId,
            recallSessionId = tracking.recallSessionId
        )
    }

    suspend fun recordArtistVisit(
        accountId: Long?,
        artistId: Long,
        artistName: String,
        scope: RecallReadScope = RecallReadScope.GLOBAL,
        tracking: RecallTrackingContext
    ) {
        if (artistId <= 0L) return
        val key = RecallItemKey.artist(artistId)
        recordSeenPage(accountId, key, page = 0, scope = scope, tracking = tracking)
        activityStore.record(
            RecallEvent(
                accountId = accountId,
                sourceId = tracking.sourceId,
                sessionId = tracking.recallSessionId,
                itemKey = key,
                eventType = RecallEventType.ARTIST_VISIT,
                scope = scope,
                metadata = mapOf("artistName" to artistName)
            )
        )
        statisticsUseCases?.recordArtistProfileVisit(
            authorId = artistId,
            authorName = artistName,
            source = tracking.discoverySource,
            sourceId = tracking.sourceId,
            recallSessionId = tracking.recallSessionId
        )
    }

    suspend fun getHistory(
        accountId: Long?,
        sourceId: String? = null,
        sessionId: String? = null,
        limit: Int = 100
    ): List<RecallEvent> = activityStore.getHistory(accountId, sourceId, sessionId, limit)

    fun isReadableContentType(contentType: String): Boolean =
        contentType == RecallContentTypes.ARTWORK ||
            contentType == RecallContentTypes.NOVEL ||
            contentType == RecallContentTypes.ARTIST
}
