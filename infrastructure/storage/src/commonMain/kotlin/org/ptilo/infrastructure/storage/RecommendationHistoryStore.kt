package org.ptilo.infrastructure.storage

/** Small driver boundary: Room and JDBC execute the same SQL and transactional business rules. */
interface RecommendationHistoryConnection {
    suspend fun execute(sql: String, vararg args: String?)
    suspend fun query(sql: String, vararg args: String?): List<List<String?>>
}

interface RecommendationHistoryStore {
    suspend fun <T> read(block: suspend RecommendationHistoryConnection.() -> T): T
    suspend fun <T> write(block: suspend RecommendationHistoryConnection.() -> T): T
}

/** Additive v1 history schema; shared by Room's 1→2 migration and desktop's schema extension. */
object RecommendationHistorySchema {
    val statements = listOf(
        """CREATE TABLE IF NOT EXISTS recommendation_batches (
            id TEXT NOT NULL PRIMARY KEY, accountId INTEGER NOT NULL, recommendationType TEXT NOT NULL,
            createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, lastFetchedAt INTEGER,
            status TEXT NOT NULL, nextCursor TEXT, itemCount INTEGER NOT NULL, pageCount INTEGER NOT NULL,
            schemaVersion INTEGER NOT NULL, source TEXT NOT NULL)""".trimIndent(),
        "CREATE INDEX IF NOT EXISTS index_recommendation_batches_accountId_createdAt_id ON recommendation_batches(accountId, createdAt, id)",
        """CREATE TABLE IF NOT EXISTS recommendation_items (
            batchId TEXT NOT NULL, artworkId INTEGER NOT NULL, position INTEGER NOT NULL,
            pageIndex INTEGER NOT NULL, snapshot TEXT NOT NULL, savedAt INTEGER NOT NULL,
            schemaVersion INTEGER NOT NULL, PRIMARY KEY(batchId, artworkId),
            FOREIGN KEY(batchId) REFERENCES recommendation_batches(id) ON UPDATE NO ACTION ON DELETE CASCADE)""".trimIndent(),
        "CREATE UNIQUE INDEX IF NOT EXISTS index_recommendation_items_batchId_position ON recommendation_items(batchId, position)",
        """CREATE TABLE IF NOT EXISTS recommendation_pages (
            batchId TEXT NOT NULL, requestCursor TEXT NOT NULL, pageIndex INTEGER NOT NULL,
            PRIMARY KEY(batchId, requestCursor),
            FOREIGN KEY(batchId) REFERENCES recommendation_batches(id) ON UPDATE NO ACTION ON DELETE CASCADE)""".trimIndent(),
        // Independent of batch lifetime: clearing/pruning history must not re-import the same cache.
        """CREATE TABLE IF NOT EXISTS recommendation_imports (
            accountId INTEGER NOT NULL, importKey TEXT NOT NULL, PRIMARY KEY(accountId, importKey))""".trimIndent()
    )
}
