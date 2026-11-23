package org.ptilo.core.application.recall

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import org.ptilo.core.domain.recall.RecallActivityStore
import org.ptilo.core.domain.recall.RecallCapability
import org.ptilo.core.domain.recall.RecallContentTypes
import org.ptilo.core.domain.recall.RecallCursor
import org.ptilo.core.domain.recall.RecallDataSource
import org.ptilo.core.domain.recall.RecallEvent
import org.ptilo.core.domain.recall.RecallItem
import org.ptilo.core.domain.recall.RecallItemKey
import org.ptilo.core.domain.recall.RecallItemSnapshot
import org.ptilo.core.domain.recall.RecallItemState
import org.ptilo.core.domain.recall.RecallPage
import org.ptilo.core.domain.recall.RecallReadScope
import org.ptilo.core.domain.recall.RecallReadState
import org.ptilo.core.domain.recall.RecallSession
import org.ptilo.core.domain.recall.RecallSessionRequest
import org.ptilo.core.domain.recall.RecallSessionStore
import org.ptilo.core.domain.recall.RecallSourceDescriptor
import org.ptilo.core.domain.recall.RecallTrackingContext
import org.ptilo.core.domain.recall.RecallUndoToken
import org.ptilo.core.domain.recall.RecallBatch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

private class InMemoryRecallActivityStore : RecallActivityStore {
    private val states = HashMap<String, RecallItemState>()
    private val events = ArrayList<RecallEvent>()

    private fun bucketKey(
        accountId: Long?,
        itemKey: RecallItemKey,
        scope: RecallReadScope,
        sourceId: String?,
        sessionId: String?
    ): String {
        val acc = accountId?.toString() ?: "guest"
        val scopePart = when (scope) {
            RecallReadScope.GLOBAL -> "global"
            RecallReadScope.SOURCE -> "source:${sourceId.orEmpty()}"
            RecallReadScope.SESSION -> "session:${sessionId.orEmpty()}"
        }
        return "$acc|$scopePart|${itemKey.compositeId}"
    }

    override suspend fun record(event: RecallEvent) {
        events.add(event)
    }

    override suspend fun getReadState(
        accountId: Long?,
        itemKey: RecallItemKey,
        scope: RecallReadScope,
        sourceId: String?,
        sessionId: String?
    ): RecallItemState = states[bucketKey(accountId, itemKey, scope, sourceId, sessionId)] ?: RecallItemState(itemKey)

    override suspend fun getReadStates(
        accountId: Long?,
        itemKeys: List<RecallItemKey>,
        scope: RecallReadScope,
        sourceId: String?,
        sessionId: String?
    ): Map<RecallItemKey, RecallItemState> =
        itemKeys.associateWith { getReadState(accountId, it, scope, sourceId, sessionId) }

    override suspend fun recordSeenPage(
        accountId: Long?,
        itemKey: RecallItemKey,
        page: Int,
        scope: RecallReadScope,
        sourceId: String?,
        sessionId: String?
    ): Boolean {
        val key = bucketKey(accountId, itemKey, scope, sourceId, sessionId)
        val old = states[key] ?: RecallItemState(itemKey)
        if (page in old.seenPages) return false
        states[key] = old.copy(
            seenPages = old.seenPages + page,
            status = if (old.status == RecallReadState.UNREAD) RecallReadState.VIEWED else old.status,
            revision = old.revision + 1
        )
        return true
    }

    override suspend fun markRead(
        accountId: Long?,
        itemKey: RecallItemKey,
        scope: RecallReadScope,
        sourceId: String?,
        sessionId: String?
    ): RecallUndoToken {
        val key = bucketKey(accountId, itemKey, scope, sourceId, sessionId)
        val old = states[key] ?: RecallItemState(itemKey)
        val next = old.copy(status = RecallReadState.READ, revision = old.revision + 1)
        states[key] = next
        return RecallUndoToken(accountId, itemKey, scope, sourceId, sessionId, old, next.revision)
    }

    override suspend fun markSkipped(
        accountId: Long?,
        itemKey: RecallItemKey,
        scope: RecallReadScope,
        sourceId: String?,
        sessionId: String?
    ): RecallItemState {
        val key = bucketKey(accountId, itemKey, scope, sourceId, sessionId)
        val old = states[key] ?: RecallItemState(itemKey)
        val next = old.copy(status = RecallReadState.SKIPPED, revision = old.revision + 1)
        states[key] = next
        return next
    }

    override suspend fun markUnread(
        accountId: Long?,
        itemKey: RecallItemKey,
        scope: RecallReadScope,
        sourceId: String?,
        sessionId: String?
    ) {
        states.remove(bucketKey(accountId, itemKey, scope, sourceId, sessionId))
    }

    override suspend fun undo(token: RecallUndoToken): Boolean {
        val key = bucketKey(token.accountId, token.key, token.scope, token.sourceId, token.sessionId)
        val current = states[key] ?: RecallItemState(token.key)
        if (current.revision != token.expectedRevision) return false
        states[key] = token.previous.copy(revision = current.revision + 1)
        return true
    }

    override suspend fun getHistory(
        accountId: Long?,
        sourceId: String?,
        sessionId: String?,
        limit: Int
    ): List<RecallEvent> = events.filter {
        it.accountId == accountId &&
            (sourceId == null || it.sourceId == sourceId) &&
            (sessionId == null || it.sessionId == sessionId)
    }.takeLast(limit)
}

private class InMemoryRecallSessionStore : RecallSessionStore {
    private val sessions = LinkedHashMap<String, RecallSession>()
    private val batches = ArrayList<RecallBatch>()
    private var idx = -1

    override suspend fun saveSession(session: RecallSession) {
        sessions[session.sessionId] = session
    }

    override suspend fun getSession(sessionId: String): RecallSession? = sessions[sessionId]

    override suspend fun listSessions(accountId: Long?, sourceId: String?, limit: Int): List<RecallSession> =
        sessions.values.filter { it.accountId == accountId && (sourceId == null || it.sourceId == sourceId) }.takeLast(limit)

    override suspend fun saveBatch(batch: RecallBatch) {
        batches.add(batch)
        idx = batches.lastIndex
    }

    override suspend fun currentBatch(accountId: Long?, sessionId: String?): RecallBatch? =
        batches.getOrNull(idx)?.takeIf { it.accountId == accountId && (sessionId == null || it.sessionId == sessionId) }

    override suspend fun previousBatch(accountId: Long?, sessionId: String?): RecallBatch? {
        if (idx <= 0) return null
        idx--
        return currentBatch(accountId, sessionId)
    }

    override suspend fun nextSavedBatch(accountId: Long?, sessionId: String?): RecallBatch? {
        if (idx >= batches.lastIndex) return null
        idx++
        return currentBatch(accountId, sessionId)
    }

    override suspend fun clearCurrentBatch(accountId: Long?, sessionId: String?) {
        idx = -1
    }
}

private class FakePagedSource(
    override val descriptor: RecallSourceDescriptor,
    private val pages: Map<String?, RecallPage>
) : RecallDataSource {
    private var seq = 0

    override suspend fun createSession(request: RecallSessionRequest): RecallSession {
        seq++
        return RecallSession(
            sessionId = "${descriptor.id}_$seq",
            sourceId = descriptor.id,
            accountId = request.accountId,
            parameters = request.parameters,
            readScope = request.readScope
        )
    }

    override suspend fun loadPage(session: RecallSession, cursor: RecallCursor?): RecallPage =
        pages[cursor?.value] ?: RecallPage(emptyList())
}

class RecallEngineTest {
    @Test
    fun `pager preserves page tails and typed identities across batches`() = runBlocking {
        val registry = RecallRegistry()
        val engine = RecallEngine(registry, InMemoryRecallSessionStore(), RecallActivityUseCases(InMemoryRecallActivityStore()))
        val artwork = RecallItem("artwork-7", RecallItemKey.artwork(7L), RecallItemSnapshot("Artwork"))
        val novel = RecallItem("novel-7", RecallItemKey.novel(7L), RecallItemSnapshot("Novel"))
        val artist = RecallItem("artist-7", RecallItemKey.artist(7L), RecallItemSnapshot("Artist"))
        registry.register(FakePagedSource(
            RecallSourceDescriptor("search", "Search", supportedContentTypes = setOf(RecallContentTypes.ARTWORK), capabilities = emptySet()),
            mapOf(
                null to RecallPage(listOf(artwork, novel), RecallCursor("next"), true),
                "next" to RecallPage(listOf(artwork, artist))
            )
        ))
        val pager = RecallSessionPager(RecallSessionRequest("search", accountId = 1L))
        suspend fun next() = pager.nextBatch(engine, 1) { candidates -> candidates.mapTo(mutableSetOf()) { it.key } }
        assertEquals(listOf(artwork), next())
        val id = pager.session?.sessionId
        assertEquals(listOf(novel), next())
        assertEquals(listOf(artist), next())
        assertEquals(emptyList(), next())
        assertEquals(id, pager.session?.sessionId)
        assertTrue(!pager.hasMore)
    }

    @Test
    fun `a restored session id cannot load another account or source`() = runBlocking {
        val registry = RecallRegistry()
        val engine = RecallEngine(registry, InMemoryRecallSessionStore(), RecallActivityUseCases(InMemoryRecallActivityStore()))
        registry.register(FakePagedSource(RecallSourceDescriptor("search", "Search", supportedContentTypes = emptySet(), capabilities = emptySet()), emptyMap()))
        val original = engine.createOrRestoreSession(RecallSessionRequest("search", accountId = 1L))
        val isolated = engine.createOrRestoreSession(RecallSessionRequest("search", accountId = 2L, existingSessionId = original.sessionId))
        assertEquals(2L, isolated.accountId)
        assertNotEquals(original.sessionId, isolated.sessionId)
    }

    @Test
    fun `same numeric id across artwork novel and artist never collides`() = runBlocking {
        val activityStore = InMemoryRecallActivityStore()
        val activity = RecallActivityUseCases(activityStore)
        val artwork = RecallItemKey.artwork(123L)
        val novel = RecallItemKey.novel(123L)
        val artist = RecallItemKey.artist(123L)

        activity.markRead(accountId = 1L, itemKey = artwork)
        activity.recordSeenPage(accountId = 1L, itemKey = novel, page = 0)

        assertEquals(RecallReadState.READ, activity.getReadState(1L, artwork).status)
        assertEquals(RecallReadState.VIEWED, activity.getReadState(1L, novel).status)
        assertEquals(RecallReadState.UNREAD, activity.getReadState(1L, artist).status)
    }

    @Test
    fun `read scopes and account isolation remain strictly separated`() = runBlocking {
        val activityStore = InMemoryRecallActivityStore()
        val activity = RecallActivityUseCases(activityStore)
        val key = RecallItemKey.artwork(42L)

        activity.markRead(1L, key, scope = RecallReadScope.SESSION, tracking = RecallTrackingContext(sourceId = "search.artworks", recallSessionId = "sA"))
        assertEquals(RecallReadState.READ, activity.getReadState(1L, key, RecallReadScope.SESSION, "search.artworks", "sA").status)
        assertEquals(RecallReadState.UNREAD, activity.getReadState(1L, key, RecallReadScope.SESSION, "search.artworks", "sB").status)
        assertEquals(RecallReadState.UNREAD, activity.getReadState(1L, key, RecallReadScope.GLOBAL).status)
        assertEquals(RecallReadState.UNREAD, activity.getReadState(2L, key, RecallReadScope.SESSION, "search.artworks", "sA").status)
    }

    @Test
    fun `engine registers new heterogeneous sources and restores sessions without modification`() = runBlocking {
        val registry = RecallRegistry()
        val activityStore = InMemoryRecallActivityStore()
        val sessionStore = InMemoryRecallSessionStore()
        val activity = RecallActivityUseCases(activityStore)
        val engine = RecallEngine(registry, sessionStore, activity)

        val artistDescriptor = RecallSourceDescriptor(
            id = "ranking.artists",
            name = "画师排行榜",
            supportedContentTypes = setOf(RecallContentTypes.ARTIST),
            capabilities = setOf(RecallCapability.PAGINATION, RecallCapability.READ_TRACKING)
        )
        val artistSource = FakePagedSource(
            descriptor = artistDescriptor,
            pages = mapOf(
                null to RecallPage(
                    items = listOf(RecallItem("e1", RecallItemKey.artist(77L), RecallItemSnapshot("Artist 77"))),
                    nextCursor = RecallCursor("page2"),
                    hasMore = true
                ),
                "page2" to RecallPage(
                    items = listOf(RecallItem("e2", RecallItemKey.artist(88L), RecallItemSnapshot("Artist 88"))),
                    nextCursor = null,
                    hasMore = false
                )
            )
        )
        registry.register(artistSource)

        val session = engine.createOrRestoreSession(
            RecallSessionRequest(
                sourceId = "ranking.artists",
                accountId = 10L,
                parameters = buildJsonObject { put("period", JsonPrimitive("weekly")) }
            )
        )
        val (s1, batch1) = engine.buildFilteredBatch(session, limit = 1)
        assertEquals(listOf(RecallItemKey.artist(77L)), batch1.items.map { it.key })

        val restored = engine.createOrRestoreSession(
            RecallSessionRequest(sourceId = "ranking.artists", accountId = 10L, existingSessionId = s1.sessionId)
        )
        assertEquals(s1.sessionId, restored.sessionId)
        assertEquals("page2", restored.cursor?.value)

        val (_, batch2) = engine.buildFilteredBatch(restored, limit = 1)
        assertEquals(listOf(RecallItemKey.artist(88L)), batch2.items.map { it.key })
        assertNotEquals(batch1.batchId, batch2.batchId)
        assertTrue(registry.findByContentType(RecallContentTypes.ARTIST).any { it.id == "ranking.artists" })
    }
}
