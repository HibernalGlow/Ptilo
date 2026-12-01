package org.nsh07.pomodoro.data.ptilo

import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Entity
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy.Companion.REPLACE
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.RoomDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.AccountSession
import org.ptilo.core.domain.BookmarkStateRepository
import org.ptilo.core.domain.BrowseHistoryEntry
import org.ptilo.infrastructure.storage.IllustPreviewPagesJson
import org.ptilo.core.domain.DownloadTask
import org.ptilo.core.domain.DownloadTaskState
import org.ptilo.core.domain.HistoryRepository
import org.ptilo.core.domain.KeepEntry
import org.ptilo.core.domain.KeepRepository
import org.ptilo.core.domain.MuteRepository
import org.ptilo.core.domain.MutedTag
import org.ptilo.core.domain.MutedUser
import org.ptilo.core.domain.MutedWork
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SettingsRepository
import org.ptilo.core.domain.TaskRepository
import org.ptilo.core.domain.WatchLaterEntry
import org.ptilo.core.domain.WatchLaterRepository
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.core.domain.statistics.BehaviorEvent
import org.ptilo.core.domain.statistics.StatisticsRepository
import org.ptilo.infrastructure.config.ShaftSettingsCompat
import org.ptilo.infrastructure.storage.PtiloStorageProvider

@Entity(tableName = "ptilo_accounts")
data class PtiloAccountEntity(
    @PrimaryKey val userId: Long,
    val userName: String,
    val userAccount: String,
    val avatarUrl: String,
    val accessToken: String,
    val refreshToken: String,
    val expiresAt: Long,
    val isPremium: Boolean,
    val isActive: Boolean,
    val updatedAt: Long
)

@Entity(tableName = "ptilo_download_tasks")
data class PtiloDownloadTaskEntity(
    @PrimaryKey val taskId: String,
    val workId: Long,
    val title: String,
    val authorName: String,
    val workType: String,
    val sourceUrl: String,
    val destFilePath: String,
    val format: String,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val state: String,
    val errorMessage: String?,
    val createdAt: Long,
    val completedAt: Long?
)

@Entity(tableName = "ptilo_preferences")
data class PtiloPreferenceEntity(
    @PrimaryKey val prefKey: String,
    val prefValue: String,
    val updatedAt: Long
)

@Entity(tableName = "ptilo_browse_history", primaryKeys = ["workId", "workType"])
data class PtiloBrowseHistoryEntity(
    val workId: Long,
    val title: String,
    val authorId: Long,
    val authorName: String,
    val coverUrl: String,
    val workType: String,
    val visitedAt: Long,
    @ColumnInfo(defaultValue = "'{}'") val previewPagesJson: String = "{}"
)

@Entity(tableName = "ptilo_muted_tags")
data class PtiloMutedTagEntity(
    @PrimaryKey val tagName: String,
    val createdAt: Long
)

@Entity(tableName = "ptilo_muted_users")
data class PtiloMutedUserEntity(
    @PrimaryKey val userId: Long,
    val userName: String,
    val createdAt: Long
)

@Entity(tableName = "ptilo_muted_works", primaryKeys = ["workId", "workType"])
data class PtiloMutedWorkEntity(
    val workId: Long,
    val workType: String,
    val title: String,
    val createdAt: Long
)

@Entity(tableName = "ptilo_watch_later", primaryKeys = ["workId", "workType"])
data class PtiloWatchLaterEntity(
    val workId: Long,
    val workType: String,
    val title: String,
    val authorName: String,
    val coverUrl: String,
    val addedAt: Long,
    @ColumnInfo(defaultValue = "'{}'") val previewPagesJson: String = "{}"
)

@Entity(tableName = "ptilo_bookmark_states", primaryKeys = ["accountId", "illustId"])
data class PtiloBookmarkStateEntity(
    val accountId: Long,
    val illustId: Long,
    val bookmarked: Boolean,
    val updatedAt: Long
)

@Dao
interface PtiloRoomDao {
    // Accounts
    @Query("SELECT * FROM ptilo_accounts WHERE isActive = 1 LIMIT 1")
    suspend fun getActiveAccount(): PtiloAccountEntity?

    @Query("SELECT * FROM ptilo_accounts ORDER BY isActive DESC, updatedAt DESC")
    suspend fun getAllAccounts(): List<PtiloAccountEntity>

    @Query("UPDATE ptilo_accounts SET isActive = 0")
    suspend fun deactivateAllAccounts()

    @Insert(onConflict = REPLACE)
    suspend fun upsertAccount(entity: PtiloAccountEntity)

    @Query("UPDATE ptilo_accounts SET isActive = 1, updatedAt = :updatedAt WHERE userId = :userId")
    suspend fun activateAccount(userId: Long, updatedAt: Long): Int

    @Query("UPDATE ptilo_accounts SET accessToken = :accessToken, refreshToken = :refreshToken, expiresAt = :expiresAt, updatedAt = :updatedAt WHERE userId = :userId")
    suspend fun updateAccountTokens(userId: Long, accessToken: String, refreshToken: String, expiresAt: Long, updatedAt: Long)

    @Query("DELETE FROM ptilo_accounts WHERE userId = :userId")
    suspend fun deleteAccount(userId: Long): Int

    // Download tasks
    @Insert(onConflict = REPLACE)
    suspend fun upsertTask(entity: PtiloDownloadTaskEntity)

    @Query("SELECT * FROM ptilo_download_tasks WHERE taskId = :taskId LIMIT 1")
    suspend fun getTask(taskId: String): PtiloDownloadTaskEntity?

    @Query("SELECT * FROM ptilo_download_tasks ORDER BY createdAt DESC LIMIT :limit OFFSET :offset")
    suspend fun listTasks(limit: Int, offset: Int): List<PtiloDownloadTaskEntity>

    @Query("DELETE FROM ptilo_download_tasks WHERE taskId = :taskId")
    suspend fun deleteTask(taskId: String): Int

    // Preferences
    @Query("SELECT prefValue FROM ptilo_preferences WHERE prefKey = :key LIMIT 1")
    suspend fun getPreference(key: String): String?

    @Insert(onConflict = REPLACE)
    suspend fun upsertPreference(entity: PtiloPreferenceEntity)

    // History
    @Insert(onConflict = REPLACE)
    suspend fun upsertHistory(entity: PtiloBrowseHistoryEntity)

    @Query("SELECT * FROM ptilo_browse_history ORDER BY visitedAt DESC LIMIT :limit")
    suspend fun listHistory(limit: Int): List<PtiloBrowseHistoryEntity>

    @Query("DELETE FROM ptilo_browse_history")
    suspend fun clearHistory()

    // Mutes
    @Insert(onConflict = REPLACE)
    suspend fun upsertMutedTag(entity: PtiloMutedTagEntity)

    @Query("DELETE FROM ptilo_muted_tags WHERE tagName = :tag")
    suspend fun deleteMutedTag(tag: String): Int

    @Query("SELECT * FROM ptilo_muted_tags ORDER BY createdAt DESC")
    suspend fun getMutedTags(): List<PtiloMutedTagEntity>

    @Query("SELECT COUNT(*) FROM ptilo_muted_tags WHERE tagName = :tag")
    suspend fun countMutedTag(tag: String): Int

    @Insert(onConflict = REPLACE)
    suspend fun upsertMutedUser(entity: PtiloMutedUserEntity)

    @Query("DELETE FROM ptilo_muted_users WHERE userId = :userId")
    suspend fun deleteMutedUser(userId: Long): Int

    @Query("SELECT * FROM ptilo_muted_users ORDER BY createdAt DESC")
    suspend fun getMutedUsers(): List<PtiloMutedUserEntity>

    @Query("SELECT COUNT(*) FROM ptilo_muted_users WHERE userId = :userId")
    suspend fun countMutedUser(userId: Long): Int

    @Insert(onConflict = REPLACE)
    suspend fun upsertMutedWork(entity: PtiloMutedWorkEntity)

    @Query("DELETE FROM ptilo_muted_works WHERE workId = :workId AND workType = :workType")
    suspend fun deleteMutedWork(workId: Long, workType: String): Int

    @Query("SELECT * FROM ptilo_muted_works ORDER BY createdAt DESC")
    suspend fun getAllMutedWorks(): List<PtiloMutedWorkEntity>

    @Query("SELECT * FROM ptilo_muted_works WHERE workType = :workType ORDER BY createdAt DESC")
    suspend fun getMutedWorksByType(workType: String): List<PtiloMutedWorkEntity>

    @Query("SELECT COUNT(*) FROM ptilo_muted_works WHERE workId = :workId AND workType = :workType")
    suspend fun countMutedWork(workId: Long, workType: String): Int

    // Watch Later
    @Insert(onConflict = REPLACE)
    suspend fun upsertWatchLater(entity: PtiloWatchLaterEntity)

    @Query("DELETE FROM ptilo_watch_later WHERE workId = :workId AND workType = :workType")
    suspend fun deleteWatchLater(workId: Long, workType: String): Int

    @Query("SELECT * FROM ptilo_watch_later ORDER BY addedAt DESC, rowid DESC LIMIT :limit OFFSET :offset")
    suspend fun listWatchLater(limit: Int, offset: Int): List<PtiloWatchLaterEntity>

    @Query("SELECT COUNT(*) FROM ptilo_watch_later WHERE workId = :workId AND workType = :workType")
    suspend fun countWatchLater(workId: Long, workType: String): Int

    @Query("DELETE FROM ptilo_watch_later")
    suspend fun clearWatchLater()

    // Keep
    @Insert(onConflict = androidx.room3.OnConflictStrategy.IGNORE)
    suspend fun insertKeepIgnore(entity: PtiloKeepEntity): Long

    @Query("DELETE FROM ptilo_keeps WHERE artworkId = :artworkId")
    suspend fun deleteKeep(artworkId: Long): Int

    @Query("SELECT COUNT(*) FROM ptilo_keeps WHERE artworkId = :artworkId")
    suspend fun countKeep(artworkId: Long): Int

    @Query("SELECT artworkId FROM ptilo_keeps WHERE artworkId IN (:artworkIds)")
    suspend fun findKeptIds(artworkIds: List<Long>): List<Long>

    @Query("SELECT * FROM ptilo_keeps ORDER BY createdAt DESC, artworkId DESC LIMIT :limit OFFSET :offset")
    suspend fun listKeepsDesc(limit: Int, offset: Int): List<PtiloKeepEntity>

    @Query("SELECT * FROM ptilo_keeps ORDER BY createdAt ASC, artworkId ASC LIMIT :limit OFFSET :offset")
    suspend fun listKeepsAsc(limit: Int, offset: Int): List<PtiloKeepEntity>

    @Query("SELECT COUNT(*) FROM ptilo_keeps")
    suspend fun countAllKeeps(): Int

    @Query("SELECT artworkId FROM ptilo_keeps ORDER BY createdAt DESC, artworkId DESC")
    fun observeKeptArtworkIds(): Flow<List<Long>>

    // Bookmark states
    @Query("SELECT * FROM ptilo_bookmark_states WHERE accountId = :accountId")
    suspend fun listBookmarkStates(accountId: Long): List<PtiloBookmarkStateEntity>

    @Query("SELECT bookmarked FROM ptilo_bookmark_states WHERE accountId = :accountId AND illustId = :illustId LIMIT 1")
    suspend fun getBookmarkState(accountId: Long, illustId: Long): Boolean?

    @Insert(onConflict = REPLACE)
    suspend fun upsertBookmarkState(entity: PtiloBookmarkStateEntity)

    @Query("DELETE FROM ptilo_bookmark_states WHERE accountId = :accountId AND illustId = :illustId")
    suspend fun deleteBookmarkState(accountId: Long, illustId: Long): Int

    @Query("DELETE FROM ptilo_bookmark_states WHERE accountId = :accountId")
    suspend fun clearBookmarkStates(accountId: Long): Int

    // Behavior events
    @Insert(onConflict = androidx.room3.OnConflictStrategy.IGNORE)
    suspend fun insertBehaviorEvents(events: List<PtiloBehaviorEventEntity>)

    @Query("SELECT * FROM ptilo_behavior_events WHERE accountId = :accountId AND (:fromMs IS NULL OR occurredAt >= :fromMs) AND (:toMs IS NULL OR occurredAt <= :toMs) ORDER BY occurredAt DESC LIMIT :limit OFFSET :offset")
    suspend fun listBehaviorEvents(accountId: Long, fromMs: Long?, toMs: Long?, limit: Int, offset: Int): List<PtiloBehaviorEventEntity>

    @Query("SELECT COUNT(*) FROM ptilo_behavior_events WHERE accountId = :accountId")
    suspend fun countBehaviorEvents(accountId: Long): Int

    @Query("DELETE FROM ptilo_behavior_events WHERE accountId = :accountId AND occurredAt < :cutoffMs")
    suspend fun deleteBehaviorEventsOlderThan(accountId: Long, cutoffMs: Long): Int

    @Query("DELETE FROM ptilo_behavior_events WHERE accountId = :accountId")
    suspend fun clearBehaviorEvents(accountId: Long): Int
}

/**
 * 复用 Tomato 已配置的 Room 3 KMP 基础设施，但保持 Ptilo 独立数据库与数据访问边界（不侵入 Tomato `AppDatabase`）。
 */
@Database(
    entities = [
        PtiloAccountEntity::class,
        PtiloDownloadTaskEntity::class,
        PtiloPreferenceEntity::class,
        PtiloBrowseHistoryEntity::class,
        PtiloMutedTagEntity::class,
        PtiloMutedUserEntity::class,
        PtiloMutedWorkEntity::class,
        PtiloWatchLaterEntity::class,
        PtiloKeepEntity::class,
        PtiloMultiSourceKeepEntity::class,
        PtiloBooruDownloadTaskEntity::class,
        PtiloBookmarkStateEntity::class,
        PtiloBehaviorEventEntity::class,
        RecommendationBatchEntity::class,
        RecommendationHistoryItemEntity::class,
        RecommendationPageEntity::class,
        RecommendationImportEntity::class,
        PresetVersionEntity::class,
        CollectedWorkEntity::class,
        PresetWorkLinkEntity::class,
        PresetSnapshotEntity::class,
        PresetRunEntity::class,
        PresetLeaseEntity::class,
        PresetRemovalEntity::class,
        PtiloFeedProgressEntity::class,
        PtiloFeedProgressTombstoneEntity::class,
        BookmarkMirrorEntity::class,
        BookmarkMirrorTagEntity::class,
        BookmarkMirrorStateEntity::class,
        LocalCollectionPoolEntity::class,
        LocalCollectedArtworkEntity::class,
        LocalCollectedArtworkTagEntity::class,
        LocalPoolArtworkLinkEntity::class,
        LocalArtworkSnapshotEntity::class
    ],
    version = 14,
    exportSchema = false
)
abstract class PtiloRoomDatabase : RoomDatabase() {
    abstract fun ptiloDao(): PtiloRoomDao
    abstract fun feedProgressDao(): PtiloFeedProgressDao
    abstract fun multiSourceKeepDao(): PtiloMultiSourceKeepDao
    abstract fun booruDownloadDao(): PtiloBooruDownloadDao
    abstract fun localCollectionPoolDao(): PtiloLocalCollectionPoolDao
}

class RoomPtiloStorageProvider(
    private val db: PtiloRoomDatabase
) : PtiloStorageProvider {

    private val dao: PtiloRoomDao get() = db.ptiloDao()

    override val feedProgressRepository: org.ptilo.core.domain.FeedProgressRepository = RoomFeedProgressRepository(db)

    override val bookmarkMirrorRepository: org.ptilo.core.domain.mirror.BookmarkMirrorRepository = RoomBookmarkMirrorRepository(db)

    override val presetCollectionRepository: org.ptilo.core.domain.PresetCollectionRepository = RoomPresetCollectionRepository(db)

    override val localCollectionPoolRepository: org.ptilo.core.domain.source.LocalCollectionPoolRepository by lazy {
        RoomLocalCollectionPoolRepository(db)
    }

    override val recommendationHistoryRepository = org.ptilo.infrastructure.storage.SqlRecommendationHistoryRepository(
        RoomRecommendationHistoryStore(db)
    )

    override val accountRepository: AccountRepository = object : AccountRepository {
        override fun getActiveAccount(): AccountSession? = runBlocking { dao.getActiveAccount()?.toDomain() }
        override fun getAllAccounts(): List<AccountSession> = runBlocking { dao.getAllAccounts().map { it.toDomain() } }
        override fun saveAndActivate(account: AccountSession) = runBlocking {
            dao.deactivateAllAccounts()
            dao.upsertAccount(account.toEntity(isActive = true, updatedAt = currentTimeMillis()))
        }
        override fun switchAccount(userId: Long): Boolean = runBlocking {
            dao.deactivateAllAccounts()
            dao.activateAccount(userId, currentTimeMillis()) > 0
        }
        override fun updateTokens(userId: Long, accessToken: String, refreshToken: String, expiresAt: Long) = runBlocking {
            dao.updateAccountTokens(userId, accessToken, refreshToken, expiresAt, currentTimeMillis())
        }
        override fun removeAccount(userId: Long): Boolean = runBlocking { dao.deleteAccount(userId) > 0 }
    }

    override val taskRepository: TaskRepository = object : TaskRepository {
        override fun saveTask(task: DownloadTask) = runBlocking { dao.upsertTask(task.toEntity()) }
        override fun getTask(taskId: String): DownloadTask? = runBlocking { dao.getTask(taskId)?.toDomain() }
        override fun listTasks(limit: Int, offset: Int): List<DownloadTask> = runBlocking {
            dao.listTasks(limit, offset).map { it.toDomain() }
        }
        override fun deleteTask(taskId: String): Boolean = runBlocking { dao.deleteTask(taskId) > 0 }
    }

    override val feedMediaFilterRepository = org.ptilo.infrastructure.storage.StoredFeedMediaFilters(
        read = { key -> runBlocking { dao.getPreference(key) } },
        write = { key, value -> runBlocking { dao.upsertPreference(PtiloPreferenceEntity(key, value, currentTimeMillis())) } }
    )

    override val settingsRepository: SettingsRepository = object : SettingsRepository {
        private val prefKey = "ptilo_settings_v2"
        override fun load(): PtiloSettings = runBlocking {
            val raw = dao.getPreference(prefKey) ?: return@runBlocking PtiloSettings()
            ShaftSettingsCompat.importFromJson(raw).settings
        }
        override fun save(settings: PtiloSettings) = runBlocking {
            val json = ShaftSettingsCompat.exportToJson(settings, includeDesktopSection = true)
            dao.upsertPreference(PtiloPreferenceEntity(prefKey, json, currentTimeMillis()))
        }
    }

    override val historyRepository: HistoryRepository = object : HistoryRepository {
        override fun recordVisit(entry: BrowseHistoryEntry) = runBlocking { dao.upsertHistory(entry.toEntity()) }
        override fun listRecent(limit: Int): List<BrowseHistoryEntry> = runBlocking {
            dao.listHistory(limit).map { it.toDomain() }
        }
        override fun clearAll() = runBlocking { dao.clearHistory() }
    }

    override val muteRepository: MuteRepository = object : MuteRepository {
        override fun addMuteTag(tag: String) {
            val clean = tag.trim()
            if (clean.isBlank()) return
            runBlocking { dao.upsertMutedTag(PtiloMutedTagEntity(clean, currentTimeMillis())) }
        }
        override fun removeMuteTag(tag: String): Boolean = runBlocking { dao.deleteMutedTag(tag.trim()) > 0 }
        override fun getMutedTags(): List<MutedTag> = runBlocking {
            dao.getMutedTags().map { MutedTag(it.tagName, it.createdAt) }
        }
        override fun isTagMuted(tag: String): Boolean = tag.trim().takeIf { it.isNotBlank() }?.let {
            runBlocking { dao.countMutedTag(it) > 0 }
        } ?: false

        override fun addMuteUser(userId: Long, userName: String) = runBlocking {
            dao.upsertMutedUser(PtiloMutedUserEntity(userId, userName.trim(), currentTimeMillis()))
        }
        override fun removeMuteUser(userId: Long): Boolean = runBlocking { dao.deleteMutedUser(userId) > 0 }
        override fun getMutedUsers(): List<MutedUser> = runBlocking {
            dao.getMutedUsers().map { MutedUser(it.userId, it.userName, it.createdAt) }
        }
        override fun isUserMuted(userId: Long): Boolean = runBlocking { dao.countMutedUser(userId) > 0 }

        override fun addMuteWork(workId: Long, workType: String, title: String) = runBlocking {
            dao.upsertMutedWork(PtiloMutedWorkEntity(workId, workType, title.trim(), currentTimeMillis()))
        }
        override fun removeMuteWork(workId: Long, workType: String): Boolean = runBlocking {
            dao.deleteMutedWork(workId, workType) > 0
        }
        override fun getMutedWorks(workType: String?): List<MutedWork> = runBlocking {
            val list = if (workType.isNullOrBlank()) dao.getAllMutedWorks() else dao.getMutedWorksByType(workType)
            list.map { MutedWork(it.workId, it.workType, it.title, it.createdAt) }
        }
        override fun isWorkMuted(workId: Long, workType: String): Boolean = runBlocking {
            dao.countMutedWork(workId, workType) > 0
        }
    }

    override val watchLaterRepository: WatchLaterRepository = object : WatchLaterRepository {
        override fun addWatchLater(entry: WatchLaterEntry) = runBlocking {
            dao.upsertWatchLater(
                PtiloWatchLaterEntity(
                    workId = entry.workId,
                    workType = entry.workType,
                    title = entry.title,
                    authorName = entry.authorName,
                    coverUrl = entry.coverUrl,
                    addedAt = entry.addedAt,
                    previewPagesJson = IllustPreviewPagesJson.encode(entry.previewPages)
                )
            )
        }
        override fun removeWatchLater(workId: Long, workType: String): Boolean = runBlocking {
            dao.deleteWatchLater(workId, workType) > 0
        }
        override fun listWatchLater(limit: Int, offset: Int): List<WatchLaterEntry> = runBlocking {
            dao.listWatchLater(limit, offset).map {
                WatchLaterEntry(
                    it.workId, it.workType, it.title, it.authorName, it.coverUrl, it.addedAt,
                    IllustPreviewPagesJson.decode(it.previewPagesJson)
                )
            }
        }
        override fun isWatchLater(workId: Long, workType: String): Boolean = runBlocking {
            dao.countWatchLater(workId, workType) > 0
        }
        override fun clearAll() = runBlocking { dao.clearWatchLater() }
    }

    override val multiSourceKeepRepository: org.ptilo.core.domain.source.MultiSourceKeepRepository by lazy {
        RoomMultiSourceKeepRepository(db.multiSourceKeepDao(), keepRepository)
    }

    override val booruDownloadTaskRepository: org.ptilo.core.domain.source.BooruDownloadTaskRepository by lazy {
        RoomBooruDownloadTaskRepository(db.booruDownloadDao())
    }

    override val keepRepository: KeepRepository = object : KeepRepository {
        override fun addKeep(artworkId: Long, createdAt: Long): Boolean {
            if (artworkId <= 0L) return false
            return runBlocking { dao.insertKeepIgnore(PtiloKeepEntity(artworkId = artworkId, createdAt = createdAt)) != -1L }
        }

        override fun removeKeep(artworkId: Long): Boolean = runBlocking {
            dao.deleteKeep(artworkId) > 0
        }

        override fun toggleKeep(artworkId: Long, createdAt: Long): Boolean {
            if (artworkId <= 0L) return false
            return runBlocking {
                if (dao.countKeep(artworkId) > 0) {
                    dao.deleteKeep(artworkId)
                    false
                } else {
                    dao.insertKeepIgnore(PtiloKeepEntity(artworkId = artworkId, createdAt = createdAt))
                    true
                }
            }
        }

        override fun isKept(artworkId: Long): Boolean = runBlocking {
            dao.countKeep(artworkId) > 0
        }

        override fun getKeptArtworkIds(artworkIds: Collection<Long>): Set<Long> {
            if (artworkIds.isEmpty()) return emptySet()
            val unique = artworkIds.distinct()
            return runBlocking {
                if (unique.size <= 900) {
                    dao.findKeptIds(unique).toSet()
                } else {
                    unique.chunked(900).flatMap { dao.findKeptIds(it) }.toSet()
                }
            }
        }

        override fun listKeeps(limit: Int, offset: Int, ascending: Boolean): List<KeepEntry> = runBlocking {
            val rows = if (ascending) dao.listKeepsAsc(limit, offset) else dao.listKeepsDesc(limit, offset)
            rows.map { KeepEntry(artworkId = it.artworkId, createdAt = it.createdAt) }
        }

        override fun countKeeps(): Int = runBlocking { dao.countAllKeeps() }

        override fun observeKeptArtworkIds(): Flow<Set<Long>> = dao.observeKeptArtworkIds().map { it.toSet() }
    }

    override val bookmarkStateRepository: BookmarkStateRepository = object : BookmarkStateRepository {
        override fun get(accountId: Long, illustId: Long): Boolean? = runBlocking {
            dao.getBookmarkState(accountId, illustId)
        }

        override fun list(accountId: Long): Map<Long, Boolean> = runBlocking {
            dao.listBookmarkStates(accountId).associate { it.illustId to it.bookmarked }
        }

        override fun set(accountId: Long, illustId: Long, bookmarked: Boolean) = runBlocking {
            dao.upsertBookmarkState(
                PtiloBookmarkStateEntity(
                    accountId = accountId,
                    illustId = illustId,
                    bookmarked = bookmarked,
                    updatedAt = currentTimeMillis()
                )
            )
        }

        override fun remove(accountId: Long, illustId: Long): Boolean = runBlocking {
            dao.deleteBookmarkState(accountId, illustId) > 0
        }

        override fun clearAccount(accountId: Long) {
            runBlocking { dao.clearBookmarkStates(accountId) }
        }
    }

    override val statisticsRepository: StatisticsRepository = object : StatisticsRepository {
        override fun recordEvent(event: BehaviorEvent) = recordEvents(listOf(event))

        override fun recordEvents(events: List<BehaviorEvent>) {
            if (events.isEmpty()) return
            runBlocking { dao.insertBehaviorEvents(events.map { it.toEntity() }) }
        }

        override fun listEvents(accountId: Long, fromEpochMs: Long?, toEpochMs: Long?, limit: Int, offset: Int): List<BehaviorEvent> = runBlocking {
            dao.listBehaviorEvents(accountId, fromEpochMs, toEpochMs, limit, offset).map { it.toDomain() }
        }

        override fun countEvents(accountId: Long): Int = runBlocking {
            dao.countBehaviorEvents(accountId)
        }

        private suspend fun raiseClear(accountId: Long, value: Long) {
            val key = "statistics_cleared_through_$accountId"
            val old = dao.getPreference(key)?.toLongOrNull() ?: 0L
            if (value > old) dao.upsertPreference(PtiloPreferenceEntity(key, value.toString(), currentTimeMillis()))
        }

        override fun deleteEventsOlderThan(accountId: Long, cutoffEpochMs: Long): Int = runBlocking {
            val deleted = dao.deleteBehaviorEventsOlderThan(accountId, cutoffEpochMs)
            // Record the tombstone even when nothing was deleted locally (a peer may still hold old rows).
            raiseClear(accountId, cutoffEpochMs)
            deleted
        }

        override fun clearEvents(accountId: Long): Int = runBlocking {
            val deleted = dao.clearBehaviorEvents(accountId)
            raiseClear(accountId, currentTimeMillis())
            deleted
        }

        override fun statisticsClearedThrough(accountId: Long): Long = runBlocking {
            dao.getPreference("statistics_cleared_through_$accountId")?.toLongOrNull() ?: 0L
        }
    }
}

private fun PtiloAccountEntity.toDomain() = AccountSession(
    userId = userId,
    userName = userName,
    userAccount = userAccount,
    avatarUrl = avatarUrl,
    accessToken = accessToken,
    refreshToken = refreshToken,
    expiresAt = expiresAt,
    isPremium = isPremium,
    isActive = isActive,
    updatedAt = updatedAt
)

private fun AccountSession.toEntity(isActive: Boolean, updatedAt: Long) = PtiloAccountEntity(
    userId = userId,
    userName = userName,
    userAccount = userAccount,
    avatarUrl = avatarUrl,
    accessToken = accessToken,
    refreshToken = refreshToken,
    expiresAt = expiresAt,
    isPremium = isPremium,
    isActive = isActive,
    updatedAt = updatedAt
)

private fun PtiloDownloadTaskEntity.toDomain() = DownloadTask(
    taskId = taskId,
    workId = workId,
    title = title,
    authorName = authorName,
    workType = workType,
    sourceUrl = sourceUrl,
    destFilePath = destFilePath,
    format = format,
    downloadedBytes = downloadedBytes,
    totalBytes = totalBytes,
    state = DownloadTaskState.entries.find { it.name == state } ?: DownloadTaskState.QUEUED,
    errorMessage = errorMessage,
    createdAt = createdAt,
    completedAt = completedAt
)

private fun DownloadTask.toEntity() = PtiloDownloadTaskEntity(
    taskId = taskId,
    workId = workId,
    title = title,
    authorName = authorName,
    workType = workType,
    sourceUrl = sourceUrl,
    destFilePath = destFilePath,
    format = format,
    downloadedBytes = downloadedBytes,
    totalBytes = totalBytes,
    state = state.name,
    errorMessage = errorMessage,
    createdAt = createdAt,
    completedAt = completedAt
)

private fun PtiloBrowseHistoryEntity.toDomain() = BrowseHistoryEntry(
    workId = workId,
    title = title,
    authorId = authorId,
    authorName = authorName,
    coverUrl = coverUrl,
    workType = workType,
    visitedAt = visitedAt,
    previewPages = IllustPreviewPagesJson.decode(previewPagesJson)
)

private fun BrowseHistoryEntry.toEntity() = PtiloBrowseHistoryEntity(
    workId = workId,
    title = title,
    authorId = authorId,
    authorName = authorName,
    coverUrl = coverUrl,
    workType = workType,
    visitedAt = visitedAt,
    previewPagesJson = IllustPreviewPagesJson.encode(previewPages)
)
