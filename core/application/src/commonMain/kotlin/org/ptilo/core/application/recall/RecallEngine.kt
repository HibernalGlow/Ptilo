package org.ptilo.core.application.recall

import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.core.domain.randomUuidString
import org.ptilo.core.domain.recall.RecallBatch
import org.ptilo.core.domain.recall.RecallCursor
import org.ptilo.core.domain.recall.RecallItem
import org.ptilo.core.domain.recall.RecallPage
import org.ptilo.core.domain.recall.RecallReadState
import org.ptilo.core.domain.recall.RecallSession
import org.ptilo.core.domain.recall.RecallSessionRequest
import org.ptilo.core.domain.recall.RecallSessionStore
import org.ptilo.core.domain.recall.RecallTrackingContext
import org.ptilo.core.domain.statistics.DiscoverySource

class RecallException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

class RecallEngine(
    private val registry: RecallRegistry,
    private val sessionStore: RecallSessionStore,
    private val activityUseCases: RecallActivityUseCases
) {
    suspend fun createOrRestoreSession(request: RecallSessionRequest): RecallSession {
        val existingId = request.existingSessionId
        if (!existingId.isNullOrBlank()) {
            sessionStore.getSession(existingId)
                ?.takeIf { it.accountId == request.accountId && it.sourceId == request.sourceId }
                ?.let { return it }
            registry.get(request.sourceId)?.restoreSession(existingId)
                ?.takeIf { it.accountId == request.accountId && it.sourceId == request.sourceId }?.let { restored ->
                sessionStore.saveSession(restored)
                return restored
            }
        }
        val source = registry.require(request.sourceId)
        val created = source.createSession(request.copy(existingSessionId = null))
        sessionStore.saveSession(created)
        return created
    }

    suspend fun loadNextPage(session: RecallSession): Pair<RecallSession, RecallPage> {
        val source = registry.require(session.sourceId)
        val page = source.loadPage(session, session.cursor)
        val updatedSession = session.copy(cursor = page.nextCursor, updatedAt = currentTimeMillis())
        sessionStore.saveSession(updatedSession)
        return updatedSession to page
    }

    suspend fun refreshSession(session: RecallSession): Pair<RecallSession, RecallPage> {
        val source = registry.require(session.sourceId)
        val page = source.refresh(session)
        val updatedSession = session.copy(cursor = page.nextCursor, updatedAt = currentTimeMillis())
        sessionStore.saveSession(updatedSession)
        return updatedSession to page
    }

    suspend fun buildFilteredBatch(
        session: RecallSession,
        limit: Int,
        filterRead: Boolean = true,
        excludeKeys: Set<String> = emptySet(),
        maxPages: Int = 6
    ): Pair<RecallSession, RecallBatch> {
        var activeSession = session
        val collected = ArrayList<RecallItem>()
        val seenKeys = HashSet<String>(excludeKeys)
        var pagesRead = 0
        var hasMore = true

        while (collected.size < limit && hasMore && pagesRead < maxPages) {
            val (nextSession, page) = loadNextPage(activeSession)
            activeSession = nextSession
            pagesRead++
            if (page.items.isEmpty()) break

            val states = if (filterRead) {
                activityUseCases.getReadStates(
                    accountId = activeSession.accountId,
                    itemKeys = page.items.map { it.key },
                    scope = activeSession.readScope,
                    sourceId = activeSession.sourceId,
                    sessionId = activeSession.sessionId
                )
            } else emptyMap()

            for (item in page.items) {
                if (item.key.compositeId in seenKeys) continue
                val state = states[item.key]
                val blocked = state?.status == RecallReadState.SKIPPED ||
                    (filterRead && state?.hasSeenCover == true)
                if (!blocked) {
                    seenKeys.add(item.key.compositeId)
                    collected.add(item)
                    if (collected.size >= limit) break
                }
            }
            hasMore = page.hasMore && page.nextCursor != null
        }

        val batch = RecallBatch(
            batchId = randomUuidString(),
            sessionId = activeSession.sessionId,
            sourceId = activeSession.sourceId,
            accountId = activeSession.accountId,
            items = collected,
            createdAt = currentTimeMillis()
        )
        if (collected.isNotEmpty()) {
            sessionStore.saveBatch(batch)
        }
        return activeSession to batch
    }

    suspend fun currentBatch(accountId: Long?, sessionId: String? = null): RecallBatch? =
        sessionStore.currentBatch(accountId, sessionId)

    suspend fun previousBatch(accountId: Long?, sessionId: String? = null): RecallBatch? =
        sessionStore.previousBatch(accountId, sessionId)

    suspend fun nextSavedBatch(accountId: Long?, sessionId: String? = null): RecallBatch? =
        sessionStore.nextSavedBatch(accountId, sessionId)

    fun trackingContext(
        session: RecallSession,
        discoverySource: DiscoverySource = DiscoverySource.QUICK_REVIEW,
        queryText: String = ""
    ): RecallTrackingContext = RecallTrackingContext(
        discoverySource = discoverySource,
        sourceId = session.sourceId,
        recallSessionId = session.sessionId,
        queryText = queryText
    )
}
