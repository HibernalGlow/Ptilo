package org.nsh07.pomodoro.data.ptilo

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import org.ptilo.infrastructure.storage.RecommendationHistorySchema

@Entity(tableName = "recommendation_batches", indices = [Index(value = ["accountId", "createdAt", "id"])])
data class RecommendationBatchEntity(
    @PrimaryKey val id: String,
    val accountId: Long,
    val recommendationType: String,
    val createdAt: Long,
    val updatedAt: Long,
    val lastFetchedAt: Long?,
    val status: String,
    val nextCursor: String?,
    val itemCount: Int,
    val pageCount: Int,
    val schemaVersion: Int,
    val source: String
)

@Entity(
    tableName = "recommendation_items",
    primaryKeys = ["batchId", "artworkId"],
    indices = [Index(value = ["batchId", "position"], unique = true)],
    foreignKeys = [ForeignKey(
        entity = RecommendationBatchEntity::class, parentColumns = ["id"], childColumns = ["batchId"],
        onDelete = ForeignKey.CASCADE
    )]
)
data class RecommendationHistoryItemEntity(
    val batchId: String,
    val artworkId: Long,
    val position: Int,
    val pageIndex: Int,
    val snapshot: String,
    val savedAt: Long,
    val schemaVersion: Int
)

@Entity(
    tableName = "recommendation_pages", primaryKeys = ["batchId", "requestCursor"],
    foreignKeys = [ForeignKey(
        entity = RecommendationBatchEntity::class, parentColumns = ["id"], childColumns = ["batchId"],
        onDelete = ForeignKey.CASCADE
    )]
)
data class RecommendationPageEntity(val batchId: String, val requestCursor: String, val pageIndex: Int)

@Entity(tableName = "recommendation_imports", primaryKeys = ["accountId", "importKey"])
data class RecommendationImportEntity(val accountId: Long, val importKey: String)

val PTILO_MIGRATION_1_2 = object : Migration(1, 2) {
    override suspend fun migrate(connection: SQLiteConnection) {
        RecommendationHistorySchema.statements.forEach { connection.execSQL(it) }
    }
}

val PTILO_MIGRATION_2_3 = object : Migration(2, 3) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `ptilo_bookmark_states` (" +
                "`accountId` INTEGER NOT NULL, `illustId` INTEGER NOT NULL, " +
                "`bookmarked` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                "PRIMARY KEY(`accountId`, `illustId`))"
        )
    }
}
