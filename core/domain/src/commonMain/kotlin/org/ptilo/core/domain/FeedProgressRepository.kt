package org.ptilo.core.domain

import kotlinx.coroutines.flow.Flow

interface FeedProgressRepository {
    val feedProgressChanges: Flow<Long>
    suspend fun getCheckpoint(accountId: Long, streamKey: String): FeedProgressCheckpoint?
    suspend fun saveCheckpoint(accountId: Long, checkpoint: FeedProgressCheckpoint)
    suspend fun deleteCheckpoint(accountId: Long, streamKey: String, deletedAt: Long = currentTimeMillis())
    suspend fun clearAllCheckpoints(accountId: Long, deletedAt: Long = currentTimeMillis())
    suspend fun getAllCheckpoints(accountId: Long): List<FeedProgressCheckpoint>
    suspend fun getSyncArchive(accountId: Long): FeedProgressSyncArchive
    suspend fun mergeSyncArchive(accountId: Long, remote: FeedProgressSyncArchive, now: Long = currentTimeMillis()): FeedProgressSyncArchive
}
