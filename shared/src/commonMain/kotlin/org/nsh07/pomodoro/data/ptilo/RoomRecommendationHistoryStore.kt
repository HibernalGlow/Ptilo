package org.nsh07.pomodoro.data.ptilo

import androidx.room3.PooledConnection
import androidx.room3.Transactor
import androidx.room3.useReaderConnection
import androidx.room3.useWriterConnection
import org.ptilo.infrastructure.storage.RecommendationHistoryConnection
import org.ptilo.infrastructure.storage.RecommendationHistoryStore

class RoomRecommendationHistoryStore(private val database: PtiloRoomDatabase) : RecommendationHistoryStore {
    override suspend fun <T> read(block: suspend RecommendationHistoryConnection.() -> T): T =
        database.useReaderConnection { block(RoomHistoryConnection(it)) }

    override suspend fun <T> write(block: suspend RecommendationHistoryConnection.() -> T): T =
        database.useWriterConnection { writer ->
            writer.withTransaction(Transactor.SQLiteTransactionType.IMMEDIATE) {
                block(RoomHistoryConnection(this))
            }
        }
}

private class RoomHistoryConnection(private val connection: PooledConnection) : RecommendationHistoryConnection {
    override suspend fun execute(sql: String, vararg args: String?) {
        connection.usePrepared(sql) { statement ->
            args.forEachIndexed { index, value ->
                if (value == null) statement.bindNull(index + 1) else statement.bindText(index + 1, value)
            }
            statement.step()
        }
    }

    override suspend fun query(sql: String, vararg args: String?): List<List<String?>> = connection.usePrepared(sql) { statement ->
        args.forEachIndexed { index, value ->
            if (value == null) statement.bindNull(index + 1) else statement.bindText(index + 1, value)
        }
        buildList {
            while (statement.step()) add(List(statement.getColumnCount()) { index ->
                if (statement.isNull(index)) null else statement.getText(index)
            })
        }
    }
}
