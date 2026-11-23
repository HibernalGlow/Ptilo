package org.ptilo.core.domain.recall

interface RecallDataSource {
    val descriptor: RecallSourceDescriptor

    suspend fun createSession(request: RecallSessionRequest): RecallSession

    suspend fun loadPage(session: RecallSession, cursor: RecallCursor?): RecallPage

    suspend fun refresh(session: RecallSession): RecallPage = loadPage(session, null)

    suspend fun restoreSession(sessionId: String): RecallSession? = null
}

interface RecallActivityStore {
    suspend fun record(event: RecallEvent)

    suspend fun getReadState(
        accountId: Long?,
        itemKey: RecallItemKey,
        scope: RecallReadScope = RecallReadScope.GLOBAL,
        sourceId: String? = null,
        sessionId: String? = null
    ): RecallItemState

    suspend fun getReadStates(
        accountId: Long?,
        itemKeys: List<RecallItemKey>,
        scope: RecallReadScope = RecallReadScope.GLOBAL,
        sourceId: String? = null,
        sessionId: String? = null
    ): Map<RecallItemKey, RecallItemState>

    suspend fun recordSeenPage(
        accountId: Long?,
        itemKey: RecallItemKey,
        page: Int,
        scope: RecallReadScope = RecallReadScope.GLOBAL,
        sourceId: String? = null,
        sessionId: String? = null
    ): Boolean

    suspend fun markRead(
        accountId: Long?,
        itemKey: RecallItemKey,
        scope: RecallReadScope = RecallReadScope.GLOBAL,
        sourceId: String? = null,
        sessionId: String? = null
    ): RecallUndoToken

    suspend fun markSkipped(
        accountId: Long?,
        itemKey: RecallItemKey,
        scope: RecallReadScope = RecallReadScope.GLOBAL,
        sourceId: String? = null,
        sessionId: String? = null
    ): RecallItemState

    suspend fun markUnread(
        accountId: Long?,
        itemKey: RecallItemKey,
        scope: RecallReadScope = RecallReadScope.GLOBAL,
        sourceId: String? = null,
        sessionId: String? = null
    )

    suspend fun undo(token: RecallUndoToken): Boolean

    suspend fun getHistory(
        accountId: Long?,
        sourceId: String? = null,
        sessionId: String? = null,
        limit: Int = 100
    ): List<RecallEvent>
}

interface RecallSessionStore {
    suspend fun saveSession(session: RecallSession)

    suspend fun getSession(sessionId: String): RecallSession?

    suspend fun listSessions(
        accountId: Long?,
        sourceId: String? = null,
        limit: Int = 50
    ): List<RecallSession>

    suspend fun saveBatch(batch: RecallBatch)

    suspend fun currentBatch(accountId: Long?, sessionId: String? = null): RecallBatch?

    suspend fun previousBatch(accountId: Long?, sessionId: String? = null): RecallBatch?

    suspend fun nextSavedBatch(accountId: Long?, sessionId: String? = null): RecallBatch?

    suspend fun clearCurrentBatch(accountId: Long?, sessionId: String? = null)
}

interface RecallContentResolver<T> {
    val contentType: String

    fun resolve(item: RecallItem): T?
}
