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
import kotlinx.coroutines.runBlocking
import org.ptilo.core.contracts.MediaKey
import org.ptilo.core.domain.DownloadTaskState
import org.ptilo.core.domain.source.BooruDownloadTaskRepository
import org.ptilo.core.domain.source.BooruPersistedDownloadTask

@Entity(
    tableName = "ptilo_booru_download_tasks",
    primaryKeys = ["sourceId", "nativeId"],
    indices = [Index(value = ["createdAt"])]
)
data class PtiloBooruDownloadTaskEntity(
    val sourceId: String,
    val nativeId: String,
    val sourceDisplayName: String,
    val title: String,
    val mediaUrl: String,
    val destFilePath: String,
    val state: String,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val errorMessage: String?,
    val createdAt: Long
)

val PTILO_MIGRATION_12_13 = object : Migration(12, 13) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            """CREATE TABLE IF NOT EXISTS `ptilo_booru_download_tasks` (
                `sourceId` TEXT NOT NULL,
                `nativeId` TEXT NOT NULL,
                `sourceDisplayName` TEXT NOT NULL,
                `title` TEXT NOT NULL,
                `mediaUrl` TEXT NOT NULL,
                `destFilePath` TEXT NOT NULL,
                `state` TEXT NOT NULL,
                `downloadedBytes` INTEGER NOT NULL,
                `totalBytes` INTEGER NOT NULL,
                `errorMessage` TEXT,
                `createdAt` INTEGER NOT NULL,
                PRIMARY KEY(`sourceId`, `nativeId`)
            )"""
        )
        connection.execSQL(
            """CREATE INDEX IF NOT EXISTS `index_ptilo_booru_download_tasks_createdAt` ON `ptilo_booru_download_tasks` (`createdAt`)"""
        )
    }
}

@Dao
interface PtiloBooruDownloadDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PtiloBooruDownloadTaskEntity)

    @Query("SELECT * FROM ptilo_booru_download_tasks ORDER BY createdAt DESC LIMIT :limit")
    suspend fun listAll(limit: Int): List<PtiloBooruDownloadTaskEntity>

    @Query("DELETE FROM ptilo_booru_download_tasks WHERE sourceId = :sourceId AND nativeId = :nativeId")
    suspend fun delete(sourceId: String, nativeId: String): Int

    @Query("DELETE FROM ptilo_booru_download_tasks WHERE state = 'COMPLETED'")
    suspend fun clearCompleted(): Int
}

class RoomBooruDownloadTaskRepository(
    private val dao: PtiloBooruDownloadDao
) : BooruDownloadTaskRepository {
    override fun upsert(task: BooruPersistedDownloadTask) = runBlocking {
        dao.upsert(
            PtiloBooruDownloadTaskEntity(
                sourceId = task.key.sourceId,
                nativeId = task.key.nativeId,
                sourceDisplayName = task.sourceDisplayName,
                title = task.title,
                mediaUrl = task.mediaUrl,
                destFilePath = task.destFilePath,
                state = task.state.name,
                downloadedBytes = task.downloadedBytes,
                totalBytes = task.totalBytes,
                errorMessage = task.errorMessage,
                createdAt = task.createdAt
            )
        )
    }

    override fun listAll(limit: Int): List<BooruPersistedDownloadTask> = runBlocking {
        dao.listAll(limit).map { row ->
            BooruPersistedDownloadTask(
                key = MediaKey(row.sourceId, row.nativeId),
                sourceDisplayName = row.sourceDisplayName,
                title = row.title,
                mediaUrl = row.mediaUrl,
                destFilePath = row.destFilePath,
                state = DownloadTaskState.entries.find { it.name == row.state } ?: DownloadTaskState.PAUSED,
                downloadedBytes = row.downloadedBytes,
                totalBytes = row.totalBytes,
                errorMessage = row.errorMessage,
                createdAt = row.createdAt
            )
        }
    }

    override fun delete(key: MediaKey): Boolean = runBlocking {
        dao.delete(key.sourceId, key.nativeId) > 0
    }

    override fun clearCompleted(): Int = runBlocking {
        dao.clearCompleted()
    }
}
