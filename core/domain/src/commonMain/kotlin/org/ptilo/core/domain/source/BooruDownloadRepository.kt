package org.ptilo.core.domain.source

import kotlinx.serialization.Serializable
import org.ptilo.core.contracts.MediaKey
import org.ptilo.core.domain.DownloadTaskState
import org.ptilo.core.domain.currentTimeMillis

@Serializable
data class BooruPersistedDownloadTask(
    val key: MediaKey,
    val sourceDisplayName: String,
    val title: String,
    val mediaUrl: String,
    val destFilePath: String,
    val state: DownloadTaskState = DownloadTaskState.QUEUED,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val errorMessage: String? = null,
    val createdAt: Long = currentTimeMillis()
)

/**
 * Booru 下载队列持久化仓储契约：确保重启应用后完整保留任务状态与已下载偏移，支持 Range 断点续传。
 */
interface BooruDownloadTaskRepository {
    fun upsert(task: BooruPersistedDownloadTask)
    fun listAll(limit: Int = 500): List<BooruPersistedDownloadTask>
    fun delete(key: MediaKey): Boolean
    fun clearCompleted(): Int
}
