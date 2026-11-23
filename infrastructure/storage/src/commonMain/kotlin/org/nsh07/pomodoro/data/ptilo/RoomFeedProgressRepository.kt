package org.nsh07.pomodoro.data.ptilo

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import org.ptilo.core.domain.FEED_PROGRESS_TTL_MS
import org.ptilo.core.domain.FeedProgressCheckpoint
import org.ptilo.core.domain.FeedProgressRepository
import org.ptilo.core.domain.FeedProgressSyncArchive
import org.ptilo.core.domain.MAX_FEED_PROGRESS_ITEMS
import org.ptilo.core.domain.currentTimeMillis

class RoomFeedProgressRepository(
    private val db: PtiloRoomDatabase,
    private val clock: () -> Long = ::currentTimeMillis
) : FeedProgressRepository {

    private val dao: PtiloFeedProgressDao get() = db.feedProgressDao()
    private val changes = MutableSharedFlow<Long>(extraBufferCapacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    override val feedProgressChanges: Flow<Long> = changes

    override suspend fun getCheckpoint(accountId: Long, streamKey: String): FeedProgressCheckpoint? {
        val entity = dao.getProgress(accountId, streamKey) ?: return null
        val cutoff = clock() - FEED_PROGRESS_TTL_MS
        if (entity.updatedAt < cutoff) {
            dao.deleteProgress(accountId, streamKey)
            return null
        }
        return entity.toDomain()
    }

    override suspend fun saveCheckpoint(accountId: Long, checkpoint: FeedProgressCheckpoint) {
        val cutoff = clock() - FEED_PROGRESS_TTL_MS
        if (checkpoint.updatedAt < cutoff) {
            return
        }

        val tombstoneDeletedAt = dao.getTombstoneDeletedAt(accountId, checkpoint.streamKey)
        if (tombstoneDeletedAt != null && tombstoneDeletedAt >= checkpoint.updatedAt) {
            return
        }

        dao.deleteTombstone(accountId, checkpoint.streamKey)
        dao.upsertProgress(PtiloFeedProgressEntity.fromDomain(accountId, checkpoint))

        dao.deleteProgressOlderThan(accountId, cutoff)
        dao.deleteTombstonesOlderThan(accountId, cutoff)
        dao.pruneProgressExcess(accountId, MAX_FEED_PROGRESS_ITEMS)
        dao.pruneTombstonesExcess(accountId, MAX_FEED_PROGRESS_ITEMS)

        changes.tryEmit(accountId)
    }

    override suspend fun deleteCheckpoint(accountId: Long, streamKey: String, deletedAt: Long) {
        dao.deleteProgress(accountId, streamKey)
        dao.upsertTombstone(PtiloFeedProgressTombstoneEntity(accountId, streamKey, deletedAt))

        val cutoff = deletedAt - FEED_PROGRESS_TTL_MS
        dao.deleteProgressOlderThan(accountId, cutoff)
        dao.deleteTombstonesOlderThan(accountId, cutoff)
        dao.pruneTombstonesExcess(accountId, MAX_FEED_PROGRESS_ITEMS)

        changes.tryEmit(accountId)
    }

    override suspend fun clearAllCheckpoints(accountId: Long, deletedAt: Long) {
        val existing = dao.getAllProgress(accountId)
        for (item in existing) {
            dao.upsertTombstone(PtiloFeedProgressTombstoneEntity(accountId, item.streamKey, deletedAt))
        }
        dao.clearAllProgress(accountId)

        val cutoff = deletedAt - FEED_PROGRESS_TTL_MS
        dao.deleteTombstonesOlderThan(accountId, cutoff)
        dao.pruneTombstonesExcess(accountId, MAX_FEED_PROGRESS_ITEMS)

        changes.tryEmit(accountId)
    }

    override suspend fun getAllCheckpoints(accountId: Long): List<FeedProgressCheckpoint> {
        val cutoff = clock() - FEED_PROGRESS_TTL_MS
        dao.deleteProgressOlderThan(accountId, cutoff)
        return dao.getAllProgress(accountId).map { it.toDomain() }
    }

    override suspend fun getSyncArchive(accountId: Long): FeedProgressSyncArchive {
        val cutoff = clock() - FEED_PROGRESS_TTL_MS
        dao.deleteProgressOlderThan(accountId, cutoff)
        dao.deleteTombstonesOlderThan(accountId, cutoff)
        dao.pruneProgressExcess(accountId, MAX_FEED_PROGRESS_ITEMS)
        dao.pruneTombstonesExcess(accountId, MAX_FEED_PROGRESS_ITEMS)

        val checkpoints = dao.getAllProgress(accountId).associate { it.streamKey to it.toDomain() }
        val tombstones = dao.getAllTombstones(accountId).associate { it.streamKey to it.deletedAt }

        return FeedProgressSyncArchive(
            version = 1,
            checkpoints = checkpoints,
            tombstones = tombstones
        )
    }

    override suspend fun mergeSyncArchive(
        accountId: Long,
        remote: FeedProgressSyncArchive,
        now: Long
    ): FeedProgressSyncArchive {
        val local = getSyncArchive(accountId)
        val merged = local.merge(remote, now)

        for ((streamKey, deletedAt) in merged.tombstones) {
            dao.upsertTombstone(PtiloFeedProgressTombstoneEntity(accountId, streamKey, deletedAt))
            dao.deleteProgress(accountId, streamKey)
        }

        for (checkpoint in merged.checkpoints.values) {
            dao.upsertProgress(PtiloFeedProgressEntity.fromDomain(accountId, checkpoint))
            dao.deleteTombstone(accountId, checkpoint.streamKey)
        }

        for (key in local.checkpoints.keys) {
            if (key !in merged.checkpoints) {
                dao.deleteProgress(accountId, key)
            }
        }
        for (key in local.tombstones.keys) {
            if (key !in merged.tombstones) {
                dao.deleteTombstone(accountId, key)
            }
        }

        val cutoff = now - FEED_PROGRESS_TTL_MS
        dao.deleteProgressOlderThan(accountId, cutoff)
        dao.deleteTombstonesOlderThan(accountId, cutoff)
        dao.pruneProgressExcess(accountId, MAX_FEED_PROGRESS_ITEMS)
        dao.pruneTombstonesExcess(accountId, MAX_FEED_PROGRESS_ITEMS)

        changes.tryEmit(accountId)
        return merged
    }
}
