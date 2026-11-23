package org.nsh07.pomodoro.data.ptilo

import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy.Companion.REPLACE
import androidx.room3.Query
import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import org.ptilo.core.domain.FeedProgressCheckpoint

@Entity(
    tableName = "ptilo_feed_progress",
    primaryKeys = ["accountId", "streamKey"],
    indices = [Index(value = ["accountId", "updatedAt"])]
)
data class PtiloFeedProgressEntity(
    val accountId: Long,
    val streamKey: String,
    val anchorWorkId: Long,
    val neighborWorkIds: String,
    val approxIndex: Int,
    val scrollOffsetRatio: Float,
    val batchId: String?,
    val nextCursor: String?,
    val updatedAt: Long,
    val deviceId: String,
    val deviceLabel: String
) {
    fun toDomain(): FeedProgressCheckpoint = FeedProgressCheckpoint(
        streamKey = streamKey,
        anchorWorkId = anchorWorkId,
        neighborWorkIds = decodeNeighborIds(neighborWorkIds),
        approxIndex = approxIndex,
        scrollOffsetRatio = scrollOffsetRatio,
        batchId = batchId,
        nextCursor = nextCursor,
        updatedAt = updatedAt,
        deviceId = deviceId,
        deviceLabel = deviceLabel
    )

    companion object {
        fun encodeNeighborIds(ids: List<Long>): String = ids.joinToString(",")

        fun decodeNeighborIds(raw: String): List<Long> {
            val clean = raw.trim().removeSurrounding("[", "]")
            if (clean.isBlank()) return emptyList()
            return clean.split(',').mapNotNull { it.trim().toLongOrNull() }
        }

        fun fromDomain(accountId: Long, checkpoint: FeedProgressCheckpoint): PtiloFeedProgressEntity =
            PtiloFeedProgressEntity(
                accountId = accountId,
                streamKey = checkpoint.streamKey,
                anchorWorkId = checkpoint.anchorWorkId,
                neighborWorkIds = encodeNeighborIds(checkpoint.neighborWorkIds),
                approxIndex = checkpoint.approxIndex,
                scrollOffsetRatio = checkpoint.scrollOffsetRatio,
                batchId = checkpoint.batchId,
                nextCursor = checkpoint.nextCursor,
                updatedAt = checkpoint.updatedAt,
                deviceId = checkpoint.deviceId,
                deviceLabel = checkpoint.deviceLabel
            )
    }
}

@Entity(
    tableName = "ptilo_feed_progress_tombstones",
    primaryKeys = ["accountId", "streamKey"],
    indices = [Index(value = ["accountId", "deletedAt"])]
)
data class PtiloFeedProgressTombstoneEntity(
    val accountId: Long,
    val streamKey: String,
    val deletedAt: Long
)

val PTILO_MIGRATION_8_9 = object : Migration(8, 9) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            """CREATE TABLE IF NOT EXISTS ptilo_feed_progress (
                accountId INTEGER NOT NULL,
                streamKey TEXT NOT NULL,
                anchorWorkId INTEGER NOT NULL,
                neighborWorkIds TEXT NOT NULL,
                approxIndex INTEGER NOT NULL,
                scrollOffsetRatio REAL NOT NULL,
                batchId TEXT,
                nextCursor TEXT,
                updatedAt INTEGER NOT NULL,
                deviceId TEXT NOT NULL,
                deviceLabel TEXT NOT NULL,
                PRIMARY KEY(accountId, streamKey)
            )"""
        )
        connection.execSQL(
            "CREATE INDEX IF NOT EXISTS index_ptilo_feed_progress_accountId_updatedAt ON ptilo_feed_progress(accountId, updatedAt)"
        )
        connection.execSQL(
            """CREATE TABLE IF NOT EXISTS ptilo_feed_progress_tombstones (
                accountId INTEGER NOT NULL,
                streamKey TEXT NOT NULL,
                deletedAt INTEGER NOT NULL,
                PRIMARY KEY(accountId, streamKey)
            )"""
        )
        connection.execSQL(
            "CREATE INDEX IF NOT EXISTS index_ptilo_feed_progress_tombstones_accountId_deletedAt ON ptilo_feed_progress_tombstones(accountId, deletedAt)"
        )
    }
}

@Dao
interface PtiloFeedProgressDao {
    @Insert(onConflict = REPLACE)
    suspend fun upsertProgress(entity: PtiloFeedProgressEntity)

    @Query("SELECT * FROM ptilo_feed_progress WHERE accountId = :accountId AND streamKey = :streamKey LIMIT 1")
    suspend fun getProgress(accountId: Long, streamKey: String): PtiloFeedProgressEntity?

    @Query("SELECT * FROM ptilo_feed_progress WHERE accountId = :accountId ORDER BY updatedAt DESC")
    suspend fun getAllProgress(accountId: Long): List<PtiloFeedProgressEntity>

    @Query("DELETE FROM ptilo_feed_progress WHERE accountId = :accountId AND streamKey = :streamKey")
    suspend fun deleteProgress(accountId: Long, streamKey: String): Int

    @Query("DELETE FROM ptilo_feed_progress WHERE accountId = :accountId")
    suspend fun clearAllProgress(accountId: Long): Int

    @Insert(onConflict = REPLACE)
    suspend fun upsertTombstone(entity: PtiloFeedProgressTombstoneEntity)

    @Query("SELECT deletedAt FROM ptilo_feed_progress_tombstones WHERE accountId = :accountId AND streamKey = :streamKey LIMIT 1")
    suspend fun getTombstoneDeletedAt(accountId: Long, streamKey: String): Long?

    @Query("SELECT * FROM ptilo_feed_progress_tombstones WHERE accountId = :accountId")
    suspend fun getAllTombstones(accountId: Long): List<PtiloFeedProgressTombstoneEntity>

    @Query("DELETE FROM ptilo_feed_progress_tombstones WHERE accountId = :accountId AND streamKey = :streamKey")
    suspend fun deleteTombstone(accountId: Long, streamKey: String): Int

    @Query("DELETE FROM ptilo_feed_progress_tombstones WHERE accountId = :accountId")
    suspend fun clearAllTombstones(accountId: Long): Int

    @Query("DELETE FROM ptilo_feed_progress WHERE accountId = :accountId AND updatedAt < :cutoff")
    suspend fun deleteProgressOlderThan(accountId: Long, cutoff: Long): Int

    @Query("DELETE FROM ptilo_feed_progress_tombstones WHERE accountId = :accountId AND deletedAt < :cutoff")
    suspend fun deleteTombstonesOlderThan(accountId: Long, cutoff: Long): Int

    @Query("""
        DELETE FROM ptilo_feed_progress
        WHERE accountId = :accountId AND streamKey IN (
            SELECT streamKey FROM ptilo_feed_progress
            WHERE accountId = :accountId
            ORDER BY updatedAt DESC
            LIMIT -1 OFFSET :maxItems
        )
    """)
    suspend fun pruneProgressExcess(accountId: Long, maxItems: Int = 200): Int

    @Query("""
        DELETE FROM ptilo_feed_progress_tombstones
        WHERE accountId = :accountId AND streamKey IN (
            SELECT streamKey FROM ptilo_feed_progress_tombstones
            WHERE accountId = :accountId
            ORDER BY deletedAt DESC
            LIMIT -1 OFFSET :maxItems
        )
    """)
    suspend fun pruneTombstonesExcess(accountId: Long, maxItems: Int = 200): Int
}
