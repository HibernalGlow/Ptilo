package org.nsh07.pomodoro.data.ptilo

import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "local_collection_pools",
    indices = [
        Index(value = ["sourceId", "updatedAt"])
    ]
)
data class LocalCollectionPoolEntity(
    @PrimaryKey val poolId: String,
    val name: String,
    val sourceId: String,
    val seedQuery: String,
    val maxRating: String,
    val maxPagesPerRun: Int,
    val maxArtworks: Int,
    val autoIntervalMinutes: Int,
    val enabled: Boolean,
    val status: String,
    val watermarkId: String?,
    val watermarkTime: Long?,
    val backfillCursor: String?,
    val lastRunAt: Long?,
    val lastError: String?,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "local_collected_artworks",
    primaryKeys = ["sourceId", "nativeId"],
    indices = [
        Index(value = ["sourceId", "publishedAt"]),
        Index(value = ["sourceId", "score"]),
        Index(value = ["md5"])
    ]
)
data class LocalCollectedArtworkEntity(
    val sourceId: String,
    val nativeId: String,
    val title: String,
    val authorName: String,
    val rating: String,
    val ratingSeverity: Int,
    val mediaType: String,
    val score: Int,
    val favoriteCount: Int,
    val width: Int,
    val height: Int,
    val md5: String,
    val sourceUrl: String,
    val publishedAt: Long?,
    val collectedAt: Long,
    val updatedAt: Long,
    val payloadJson: String
)

@Entity(
    tableName = "local_collected_artwork_tags",
    primaryKeys = ["sourceId", "nativeId", "tagName"],
    indices = [
        Index(value = ["tagName", "sourceId"])
    ]
)
data class LocalCollectedArtworkTagEntity(
    val sourceId: String,
    val nativeId: String,
    val tagName: String,
    val category: String
)

@Entity(
    tableName = "local_pool_artwork_links",
    primaryKeys = ["poolId", "sourceId", "nativeId"],
    indices = [
        Index(value = ["poolId", "linkedAt"]),
        Index(value = ["sourceId", "nativeId"])
    ]
)
data class LocalPoolArtworkLinkEntity(
    val poolId: String,
    val sourceId: String,
    val nativeId: String,
    val linkedAt: Long
)

@Entity(
    tableName = "local_artwork_snapshots",
    primaryKeys = ["sourceId", "nativeId", "capturedAt"],
    indices = [
        Index(value = ["capturedAt"])
    ]
)
data class LocalArtworkSnapshotEntity(
    val sourceId: String,
    val nativeId: String,
    val capturedAt: Long,
    val score: Int,
    val favoriteCount: Int
)

val PTILO_MIGRATION_13_14 = object : Migration(13, 14) {
    override suspend fun migrate(connection: SQLiteConnection) {
        listOf(
            """CREATE TABLE IF NOT EXISTS `local_collection_pools` (
                `poolId` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `sourceId` TEXT NOT NULL,
                `seedQuery` TEXT NOT NULL,
                `maxRating` TEXT NOT NULL,
                `maxPagesPerRun` INTEGER NOT NULL,
                `maxArtworks` INTEGER NOT NULL,
                `autoIntervalMinutes` INTEGER NOT NULL,
                `enabled` INTEGER NOT NULL,
                `status` TEXT NOT NULL,
                `watermarkId` TEXT,
                `watermarkTime` INTEGER,
                `backfillCursor` TEXT,
                `lastRunAt` INTEGER,
                `lastError` TEXT,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`poolId`)
            )""",
            """CREATE INDEX IF NOT EXISTS `index_local_collection_pools_sourceId_updatedAt`
                ON `local_collection_pools` (`sourceId`, `updatedAt`)""",
            """CREATE TABLE IF NOT EXISTS `local_collected_artworks` (
                `sourceId` TEXT NOT NULL,
                `nativeId` TEXT NOT NULL,
                `title` TEXT NOT NULL,
                `authorName` TEXT NOT NULL,
                `rating` TEXT NOT NULL,
                `ratingSeverity` INTEGER NOT NULL,
                `mediaType` TEXT NOT NULL,
                `score` INTEGER NOT NULL,
                `favoriteCount` INTEGER NOT NULL,
                `width` INTEGER NOT NULL,
                `height` INTEGER NOT NULL,
                `md5` TEXT NOT NULL,
                `sourceUrl` TEXT NOT NULL,
                `publishedAt` INTEGER,
                `collectedAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                `payloadJson` TEXT NOT NULL,
                PRIMARY KEY(`sourceId`, `nativeId`)
            )""",
            """CREATE INDEX IF NOT EXISTS `index_local_collected_artworks_sourceId_publishedAt`
                ON `local_collected_artworks` (`sourceId`, `publishedAt`)""",
            """CREATE INDEX IF NOT EXISTS `index_local_collected_artworks_sourceId_score`
                ON `local_collected_artworks` (`sourceId`, `score`)""",
            """CREATE INDEX IF NOT EXISTS `index_local_collected_artworks_md5`
                ON `local_collected_artworks` (`md5`)""",
            """CREATE TABLE IF NOT EXISTS `local_collected_artwork_tags` (
                `sourceId` TEXT NOT NULL,
                `nativeId` TEXT NOT NULL,
                `tagName` TEXT NOT NULL,
                `category` TEXT NOT NULL,
                PRIMARY KEY(`sourceId`, `nativeId`, `tagName`)
            )""",
            """CREATE INDEX IF NOT EXISTS `index_local_collected_artwork_tags_tagName_sourceId`
                ON `local_collected_artwork_tags` (`tagName`, `sourceId`)""",
            """CREATE TABLE IF NOT EXISTS `local_pool_artwork_links` (
                `poolId` TEXT NOT NULL,
                `sourceId` TEXT NOT NULL,
                `nativeId` TEXT NOT NULL,
                `linkedAt` INTEGER NOT NULL,
                PRIMARY KEY(`poolId`, `sourceId`, `nativeId`)
            )""",
            """CREATE INDEX IF NOT EXISTS `index_local_pool_artwork_links_poolId_linkedAt`
                ON `local_pool_artwork_links` (`poolId`, `linkedAt`)""",
            """CREATE INDEX IF NOT EXISTS `index_local_pool_artwork_links_sourceId_nativeId`
                ON `local_pool_artwork_links` (`sourceId`, `nativeId`)""",
            """CREATE TABLE IF NOT EXISTS `local_artwork_snapshots` (
                `sourceId` TEXT NOT NULL,
                `nativeId` TEXT NOT NULL,
                `capturedAt` INTEGER NOT NULL,
                `score` INTEGER NOT NULL,
                `favoriteCount` INTEGER NOT NULL,
                PRIMARY KEY(`sourceId`, `nativeId`, `capturedAt`)
            )""",
            """CREATE INDEX IF NOT EXISTS `index_local_artwork_snapshots_capturedAt`
                ON `local_artwork_snapshots` (`capturedAt`)"""
        ).forEach { connection.execSQL(it) }
    }
}

@Dao
interface PtiloLocalCollectionPoolDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPool(entity: LocalCollectionPoolEntity)

    @Query("SELECT * FROM local_collection_pools WHERE poolId = :poolId LIMIT 1")
    suspend fun getPool(poolId: String): LocalCollectionPoolEntity?

    @Query("SELECT * FROM local_collection_pools WHERE (:sourceId IS NULL OR sourceId = :sourceId) ORDER BY updatedAt DESC, createdAt DESC")
    suspend fun listPools(sourceId: String?): List<LocalCollectionPoolEntity>

    @Query("SELECT * FROM local_collection_pools ORDER BY updatedAt DESC, createdAt DESC")
    fun observePools(): Flow<List<LocalCollectionPoolEntity>>

    @Query("DELETE FROM local_collection_pools WHERE poolId = :poolId")
    suspend fun deletePool(poolId: String): Int

    @Query("DELETE FROM local_pool_artwork_links WHERE poolId = :poolId")
    suspend fun deletePoolLinks(poolId: String): Int

    @Query(
        """UPDATE local_collection_pools
           SET status = :status,
               watermarkId = COALESCE(:watermarkId, watermarkId),
               watermarkTime = COALESCE(:watermarkTime, watermarkTime),
               backfillCursor = :backfillCursor,
               lastRunAt = COALESCE(:lastRunAt, lastRunAt),
               lastError = :lastError,
               updatedAt = :updatedAt
           WHERE poolId = :poolId"""
    )
    suspend fun updatePoolCheckpoint(
        poolId: String,
        status: String,
        watermarkId: String?,
        watermarkTime: Long?,
        backfillCursor: String?,
        lastRunAt: Long?,
        lastError: String?,
        updatedAt: Long
    ): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertArtworks(entities: List<LocalCollectedArtworkEntity>)

    @Query("DELETE FROM local_collected_artwork_tags WHERE sourceId = :sourceId AND nativeId = :nativeId")
    suspend fun deleteArtworkTags(sourceId: String, nativeId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertArtworkTags(tags: List<LocalCollectedArtworkTagEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPoolLinks(links: List<LocalPoolArtworkLinkEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSnapshots(snapshots: List<LocalArtworkSnapshotEntity>)

    @Query("SELECT * FROM local_artwork_snapshots WHERE sourceId = :sourceId AND nativeId = :nativeId ORDER BY capturedAt ASC")
    suspend fun listSnapshots(sourceId: String, nativeId: String): List<LocalArtworkSnapshotEntity>

    @Query("SELECT COUNT(*) FROM local_pool_artwork_links WHERE poolId = :poolId")
    suspend fun countPoolArtworks(poolId: String): Int

    @Query("SELECT COUNT(*) FROM local_collected_artworks WHERE (:sourceId IS NULL OR sourceId = :sourceId)")
    suspend fun countAllArtworks(sourceId: String?): Int

    @Query("SELECT MAX(linkedAt) FROM local_pool_artwork_links WHERE poolId = :poolId")
    suspend fun lastCollectedAt(poolId: String): Long?

    @Query(
        """SELECT COUNT(DISTINCT t.tagName)
           FROM local_collected_artwork_tags t
           INNER JOIN local_pool_artwork_links l
             ON l.sourceId = t.sourceId AND l.nativeId = t.nativeId
           WHERE l.poolId = :poolId"""
    )
    suspend fun countUniqueTagsInPool(poolId: String): Int

    @Query(
        """SELECT COUNT(*)
           FROM local_artwork_snapshots s
           INNER JOIN local_pool_artwork_links l
             ON l.sourceId = s.sourceId AND l.nativeId = s.nativeId
           WHERE l.poolId = :poolId"""
    )
    suspend fun countSnapshotsInPool(poolId: String): Int

    @Query(
        """DELETE FROM local_collected_artworks
           WHERE NOT EXISTS (
               SELECT 1 FROM local_pool_artwork_links l
               WHERE l.sourceId = local_collected_artworks.sourceId
                 AND l.nativeId = local_collected_artworks.nativeId
           )"""
    )
    suspend fun pruneOrphanedArtworks(): Int

    @Query(
        """DELETE FROM local_collected_artwork_tags
           WHERE NOT EXISTS (
               SELECT 1 FROM local_collected_artworks a
               WHERE a.sourceId = local_collected_artwork_tags.sourceId
                 AND a.nativeId = local_collected_artwork_tags.nativeId
           )"""
    )
    suspend fun pruneOrphanedTags(): Int

    @Query(
        """DELETE FROM local_artwork_snapshots
           WHERE NOT EXISTS (
               SELECT 1 FROM local_collected_artworks a
               WHERE a.sourceId = local_artwork_snapshots.sourceId
                 AND a.nativeId = local_artwork_snapshots.nativeId
           )"""
    )
    suspend fun pruneOrphanedSnapshots(): Int
}
