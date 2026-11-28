package org.nsh07.pomodoro.data.ptilo

import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.ptilo.core.contracts.MediaKey
import org.ptilo.core.contracts.SourceIds
import org.ptilo.core.domain.KeepRepository
import org.ptilo.core.domain.source.MultiSourceKeepEntry
import org.ptilo.core.domain.source.MultiSourceKeepRepository

@Entity(
    tableName = "ptilo_multi_source_keeps",
    primaryKeys = ["sourceId", "nativeId"],
    indices = [
        Index(value = ["createdAt"]),
        Index(value = ["sourceId", "createdAt"])
    ]
)
data class PtiloMultiSourceKeepEntity(
    val sourceId: String,
    val nativeId: String,
    val title: String = "",
    val previewUrl: String = "",
    val createdAt: Long
)

val PTILO_MIGRATION_11_12 = object : Migration(11, 12) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            """CREATE TABLE IF NOT EXISTS `ptilo_multi_source_keeps` (
                `sourceId` TEXT NOT NULL,
                `nativeId` TEXT NOT NULL,
                `title` TEXT NOT NULL DEFAULT '',
                `previewUrl` TEXT NOT NULL DEFAULT '',
                `createdAt` INTEGER NOT NULL,
                PRIMARY KEY(`sourceId`, `nativeId`)
            )"""
        )
        connection.execSQL(
            """CREATE INDEX IF NOT EXISTS `index_ptilo_multi_source_keeps_createdAt` ON `ptilo_multi_source_keeps` (`createdAt`)"""
        )
        connection.execSQL(
            """CREATE INDEX IF NOT EXISTS `index_ptilo_multi_source_keeps_sourceId_createdAt` ON `ptilo_multi_source_keeps` (`sourceId`, `createdAt`)"""
        )
    }
}

@Dao
interface PtiloMultiSourceKeepDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: PtiloMultiSourceKeepEntity): Long

    @Query("DELETE FROM ptilo_multi_source_keeps WHERE sourceId = :sourceId AND nativeId = :nativeId")
    suspend fun delete(sourceId: String, nativeId: String): Int

    @Query("SELECT COUNT(*) FROM ptilo_multi_source_keeps WHERE sourceId = :sourceId AND nativeId = :nativeId")
    suspend fun count(sourceId: String, nativeId: String): Int

    @Query("SELECT * FROM ptilo_multi_source_keeps WHERE (:sourceId IS NULL OR sourceId = :sourceId) ORDER BY createdAt DESC, nativeId DESC LIMIT :limit OFFSET :offset")
    suspend fun listDesc(sourceId: String?, limit: Int, offset: Int): List<PtiloMultiSourceKeepEntity>

    @Query("SELECT * FROM ptilo_multi_source_keeps WHERE (:sourceId IS NULL OR sourceId = :sourceId) ORDER BY createdAt ASC, nativeId ASC LIMIT :limit OFFSET :offset")
    suspend fun listAsc(sourceId: String?, limit: Int, offset: Int): List<PtiloMultiSourceKeepEntity>

    @Query("SELECT COUNT(*) FROM ptilo_multi_source_keeps WHERE (:sourceId IS NULL OR sourceId = :sourceId)")
    suspend fun countAll(sourceId: String?): Int

    @Query("SELECT * FROM ptilo_multi_source_keeps WHERE (:sourceId IS NULL OR sourceId = :sourceId) ORDER BY createdAt DESC")
    fun observeAll(sourceId: String?): Flow<List<PtiloMultiSourceKeepEntity>>
}

/**
 * 跨图源留存 Room 实现：
 * - 非 Pixiv 图源写入 `ptilo_multi_source_keeps`；
 * - Pixiv 图源与历史 `ptilo_keeps` 表保持双向委托，避免旧留存数据迁移丢失或重复。
 */
class RoomMultiSourceKeepRepository(
    private val dao: PtiloMultiSourceKeepDao,
    private val pixivKeepRepository: KeepRepository
) : MultiSourceKeepRepository {

    override fun addKeep(key: MediaKey, title: String, previewUrl: String, createdAt: Long): Boolean {
        val pixivId = key.pixivIdOrNull()
        if (pixivId != null) {
            return pixivKeepRepository.addKeep(pixivId, createdAt)
        }
        if (key.sourceId.isBlank() || key.nativeId.isBlank()) return false
        return runBlocking {
            dao.insertIgnore(
                PtiloMultiSourceKeepEntity(
                    sourceId = key.sourceId,
                    nativeId = key.nativeId,
                    title = title,
                    previewUrl = previewUrl,
                    createdAt = createdAt
                )
            ) != -1L
        }
    }

    override fun removeKeep(key: MediaKey): Boolean {
        val pixivId = key.pixivIdOrNull()
        if (pixivId != null) {
            return pixivKeepRepository.removeKeep(pixivId)
        }
        return runBlocking { dao.delete(key.sourceId, key.nativeId) > 0 }
    }

    override fun toggleKeep(key: MediaKey, title: String, previewUrl: String, createdAt: Long): Boolean {
        val pixivId = key.pixivIdOrNull()
        if (pixivId != null) {
            return pixivKeepRepository.toggleKeep(pixivId, createdAt)
        }
        if (key.sourceId.isBlank() || key.nativeId.isBlank()) return false
        return runBlocking {
            if (dao.count(key.sourceId, key.nativeId) > 0) {
                dao.delete(key.sourceId, key.nativeId)
                false
            } else {
                dao.insertIgnore(
                    PtiloMultiSourceKeepEntity(
                        sourceId = key.sourceId,
                        nativeId = key.nativeId,
                        title = title,
                        previewUrl = previewUrl,
                        createdAt = createdAt
                    )
                )
                true
            }
        }
    }

    override fun isKept(key: MediaKey): Boolean {
        val pixivId = key.pixivIdOrNull()
        if (pixivId != null) return pixivKeepRepository.isKept(pixivId)
        return runBlocking { dao.count(key.sourceId, key.nativeId) > 0 }
    }

    override fun getKeptKeys(keys: Collection<MediaKey>): Set<MediaKey> {
        if (keys.isEmpty()) return emptySet()
        val result = LinkedHashSet<MediaKey>()
        val pixivIds = keys.mapNotNull { it.pixivIdOrNull() }
        if (pixivIds.isNotEmpty()) {
            pixivKeepRepository.getKeptArtworkIds(pixivIds).forEach { result.add(MediaKey.pixiv(it)) }
        }
        val otherKeys = keys.filter { !it.isPixiv }
        if (otherKeys.isNotEmpty()) {
            runBlocking {
                for (k in otherKeys) {
                    if (dao.count(k.sourceId, k.nativeId) > 0) result.add(k)
                }
            }
        }
        return result
    }

    override fun listKeeps(
        sourceId: String?,
        limit: Int,
        offset: Int,
        ascending: Boolean
    ): List<MultiSourceKeepEntry> {
        if (sourceId == SourceIds.PIXIV) {
            return pixivKeepRepository.listKeeps(limit, offset, ascending).map {
                MultiSourceKeepEntry(key = MediaKey.pixiv(it.artworkId), createdAt = it.createdAt)
            }
        }
        val multiRows = runBlocking {
            if (ascending) dao.listAsc(sourceId, limit, offset) else dao.listDesc(sourceId, limit, offset)
        }.map {
            MultiSourceKeepEntry(
                key = MediaKey(it.sourceId, it.nativeId),
                title = it.title,
                previewUrl = it.previewUrl,
                createdAt = it.createdAt
            )
        }
        if (sourceId != null) return multiRows
        val pixivRows = pixivKeepRepository.listKeeps(limit = limit + offset, offset = 0, ascending = ascending).map {
            MultiSourceKeepEntry(key = MediaKey.pixiv(it.artworkId), createdAt = it.createdAt)
        }
        val merged = (multiRows + pixivRows).let { all ->
            if (ascending) all.sortedBy { it.createdAt } else all.sortedByDescending { it.createdAt }
        }
        return merged.drop(offset).take(limit)
    }

    override fun countKeeps(sourceId: String?): Int = when (sourceId) {
        SourceIds.PIXIV -> pixivKeepRepository.countKeeps()
        null -> pixivKeepRepository.countKeeps() + runBlocking { dao.countAll(null) }
        else -> runBlocking { dao.countAll(sourceId) }
    }

    override fun observeKeptKeys(sourceId: String?): Flow<Set<MediaKey>> = when (sourceId) {
        SourceIds.PIXIV -> pixivKeepRepository.observeKeptArtworkIds().map { ids ->
            ids.mapTo(LinkedHashSet()) { MediaKey.pixiv(it) }
        }
        null -> combine(
            pixivKeepRepository.observeKeptArtworkIds(),
            dao.observeAll(null)
        ) { pixivIds, multi ->
            buildSet {
                pixivIds.forEach { add(MediaKey.pixiv(it)) }
                multi.forEach { add(MediaKey(it.sourceId, it.nativeId)) }
            }
        }
        else -> dao.observeAll(sourceId).map { rows ->
            rows.mapTo(LinkedHashSet()) { MediaKey(it.sourceId, it.nativeId) }
        }
    }
}
