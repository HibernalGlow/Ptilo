package org.ptilo.infrastructure.storage

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.sql.Connection

class JdbcRecommendationHistoryStore(
    private val connection: () -> Connection = PtiloDatabase::getConnection
) : RecommendationHistoryStore {
    override suspend fun <T> read(block: suspend RecommendationHistoryConnection.() -> T): T = withContext(Dispatchers.IO) {
        connection().use { block(JdbcHistoryConnection(it)) }
    }

    override suspend fun <T> write(block: suspend RecommendationHistoryConnection.() -> T): T = withContext(Dispatchers.IO) {
        connection().use { conn ->
            conn.createStatement().use { it.execute("BEGIN IMMEDIATE") }
            try {
                val result = block(JdbcHistoryConnection(conn))
                conn.createStatement().use { it.execute("COMMIT") }
                result
            } catch (error: Throwable) {
                conn.createStatement().use { it.execute("ROLLBACK") }
                throw error
            }
        }
    }
}

private class JdbcHistoryConnection(private val connection: Connection) : RecommendationHistoryConnection {
    override suspend fun execute(sql: String, vararg args: String?) {
        connection.prepareStatement(sql).use { statement ->
            args.forEachIndexed { index, value -> statement.setString(index + 1, value) }
            statement.executeUpdate()
        }
    }

    override suspend fun query(sql: String, vararg args: String?): List<List<String?>> = connection.prepareStatement(sql).use { statement ->
        args.forEachIndexed { index, value -> statement.setString(index + 1, value) }
        statement.executeQuery().use { rows ->
            buildList {
                while (rows.next()) add((1..rows.metaData.columnCount).map { rows.getString(it) })
            }
        }
    }
}
