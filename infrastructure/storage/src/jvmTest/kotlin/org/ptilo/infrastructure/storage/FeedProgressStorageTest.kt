package org.ptilo.infrastructure.storage

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.ptilo.core.domain.FEED_PROGRESS_TTL_MS
import org.ptilo.core.domain.FeedProgressCheckpoint
import org.ptilo.core.domain.FeedProgressStreamKey
import org.ptilo.core.domain.FeedProgressSyncArchive
import org.ptilo.core.domain.currentTimeMillis
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FeedProgressStorageTest {
    @get:Rule val files = TemporaryFolder()

    private fun sampleCheckpoint(
        streamKey: String = "ranking:daily:all",
        anchorWorkId: Long = 1001L,
        neighborWorkIds: List<Long> = listOf(1000L, 1002L, 1003L),
        approxIndex: Int = 12,
        scrollOffsetRatio: Float = 0.35f,
        batchId: String? = "batch_1",
        nextCursor: String? = "cursor_1",
        updatedAt: Long = currentTimeMillis(),
        deviceId: String = "device_test_1",
        deviceLabel: String = "Test Device"
    ) = FeedProgressCheckpoint(
        streamKey = streamKey,
        anchorWorkId = anchorWorkId,
        neighborWorkIds = neighborWorkIds,
        approxIndex = approxIndex,
        scrollOffsetRatio = scrollOffsetRatio,
        batchId = batchId,
        nextCursor = nextCursor,
        updatedAt = updatedAt,
        deviceId = deviceId,
        deviceLabel = deviceLabel
    )

    @Test
    fun `save and load checkpoint preserves all fields and isolates accounts`() = runBlocking<Unit> {
        JvmPtiloStorageProvider(files.newFolder()).use { storage ->
            val repo = storage.feedProgressRepository
            val now = currentTimeMillis()
            val checkpoint = sampleCheckpoint(
                streamKey = FeedProgressStreamKey.ranking("day", "all"),
                anchorWorkId = 12345L,
                neighborWorkIds = listOf(12344L, 12346L),
                approxIndex = 8,
                scrollOffsetRatio = 0.42f,
                batchId = "b99",
                nextCursor = "cur99",
                updatedAt = now,
                deviceId = "mac-1",
                deviceLabel = "MacBook Pro"
            )

            repo.saveCheckpoint(accountId = 1L, checkpoint = checkpoint)

            val loaded = repo.getCheckpoint(accountId = 1L, streamKey = checkpoint.streamKey)
            assertNotNull(loaded)
            assertEquals(checkpoint.streamKey, loaded.streamKey)
            assertEquals(checkpoint.anchorWorkId, loaded.anchorWorkId)
            assertEquals(checkpoint.neighborWorkIds, loaded.neighborWorkIds)
            assertEquals(checkpoint.approxIndex, loaded.approxIndex)
            assertEquals(checkpoint.scrollOffsetRatio, loaded.scrollOffsetRatio, 0.0001f)
            assertEquals(checkpoint.batchId, loaded.batchId)
            assertEquals(checkpoint.nextCursor, loaded.nextCursor)
            assertEquals(checkpoint.updatedAt, loaded.updatedAt)
            assertEquals(checkpoint.deviceId, loaded.deviceId)
            assertEquals(checkpoint.deviceLabel, loaded.deviceLabel)

            // Account isolation
            assertNull(repo.getCheckpoint(accountId = 2L, streamKey = checkpoint.streamKey))
        }
    }

    @Test
    fun `tombstone beats checkpoint if deletedAt greater or equal updatedAt and allows newer updates`() = runBlocking<Unit> {
        JvmPtiloStorageProvider(files.newFolder()).use { storage ->
            val repo = storage.feedProgressRepository
            val key = FeedProgressStreamKey.recommend("illust")
            val t0 = currentTimeMillis()

            // 1. Save checkpoint at t = t0 + 1000
            repo.saveCheckpoint(1L, sampleCheckpoint(streamKey = key, updatedAt = t0 + 1000L))
            assertNotNull(repo.getCheckpoint(1L, key))

            // 2. Delete checkpoint at t = t0 + 2000
            repo.deleteCheckpoint(1L, key, deletedAt = t0 + 2000L)
            assertNull(repo.getCheckpoint(1L, key))

            // 3. Stale save at t = t0 + 1500 (<= tombstone t0 + 2000) should be ignored
            repo.saveCheckpoint(1L, sampleCheckpoint(streamKey = key, updatedAt = t0 + 1500L))
            assertNull(repo.getCheckpoint(1L, key))

            // 4. Stale save at t = t0 + 2000 (equal tombstone t0 + 2000) should be ignored
            repo.saveCheckpoint(1L, sampleCheckpoint(streamKey = key, updatedAt = t0 + 2000L))
            assertNull(repo.getCheckpoint(1L, key))

            // 5. Fresh save at t = t0 + 2500 (> tombstone t0 + 2000) should succeed
            repo.saveCheckpoint(1L, sampleCheckpoint(streamKey = key, updatedAt = t0 + 2500L))
            val fresh = repo.getCheckpoint(1L, key)
            assertNotNull(fresh)
            assertEquals(t0 + 2500L, fresh.updatedAt)

            // 6. Clear all checkpoints tombstones everything
            repo.clearAllCheckpoints(1L, deletedAt = t0 + 3000L)
            assertNull(repo.getCheckpoint(1L, key))
            assertEquals(emptyList(), repo.getAllCheckpoints(1L))
        }
    }

    @Test
    fun `pruning caps at 200 items keeping most recently updated`() = runBlocking<Unit> {
        JvmPtiloStorageProvider(files.newFolder()).use { storage ->
            val repo = storage.feedProgressRepository
            val baseTime = currentTimeMillis() - 500_000L

            for (i in 1..210) {
                val key = "stream_$i"
                repo.saveCheckpoint(
                    accountId = 1L,
                    checkpoint = sampleCheckpoint(
                        streamKey = key,
                        anchorWorkId = i.toLong(),
                        updatedAt = baseTime + i * 1000L
                    )
                )
            }

            val all = repo.getAllCheckpoints(accountId = 1L)
            assertEquals(200, all.size)

            // Stream keys 1..10 (the oldest 10) should have been pruned
            for (i in 1..10) {
                assertNull(repo.getCheckpoint(1L, "stream_$i"))
            }

            // Stream keys 11..210 (the newest 200) should remain
            for (i in 11..210) {
                assertNotNull(repo.getCheckpoint(1L, "stream_$i"))
            }
        }
    }

    @Test
    fun `ttl purges checkpoints older than 30 days`() = runBlocking<Unit> {
        JvmPtiloStorageProvider(files.newFolder()).use { storage ->
            val repo = storage.feedProgressRepository
            val now = currentTimeMillis()
            val oldTime = now - FEED_PROGRESS_TTL_MS - 100_000L
            val recentTime = now - 10_000L

            val oldKey = "stream_old"
            val recentKey = "stream_recent"

            val archive = FeedProgressSyncArchive(
                version = 1,
                checkpoints = mapOf(
                    oldKey to sampleCheckpoint(streamKey = oldKey, updatedAt = oldTime),
                    recentKey to sampleCheckpoint(streamKey = recentKey, updatedAt = recentTime)
                ),
                tombstones = mapOf(
                    "tomb_old" to oldTime,
                    "tomb_recent" to recentTime
                )
            )

            val merged = repo.mergeSyncArchive(accountId = 1L, remote = archive, now = now)

            // Old items (> 30 days) are pruned
            assertNull(merged.checkpoints[oldKey])
            assertNull(merged.tombstones["tomb_old"])

            // Recent items are retained
            assertNotNull(merged.checkpoints[recentKey])
            assertNotNull(merged.tombstones["tomb_recent"])
        }
    }

    @Test
    fun `sync archive LWW merge and tombstones`() = runBlocking<Unit> {
        JvmPtiloStorageProvider(files.newFolder()).use { storage ->
            val repo = storage.feedProgressRepository
            val now = currentTimeMillis()

            // Setup local state
            repo.saveCheckpoint(1L, sampleCheckpoint(streamKey = "key_local_newer", updatedAt = now - 5000L))
            repo.saveCheckpoint(1L, sampleCheckpoint(streamKey = "key_remote_newer", updatedAt = now - 10000L))
            repo.saveCheckpoint(1L, sampleCheckpoint(streamKey = "key_deleted_by_remote", updatedAt = now - 8000L))
            repo.deleteCheckpoint(1L, "key_deleted_by_local", deletedAt = now - 3000L)

            val remote = FeedProgressSyncArchive(
                version = 1,
                checkpoints = mapOf(
                    "key_local_newer" to sampleCheckpoint(streamKey = "key_local_newer", updatedAt = now - 9000L),
                    "key_remote_newer" to sampleCheckpoint(streamKey = "key_remote_newer", updatedAt = now - 2000L),
                    "key_deleted_by_local" to sampleCheckpoint(streamKey = "key_deleted_by_local", updatedAt = now - 6000L),
                    "key_new_from_remote" to sampleCheckpoint(streamKey = "key_new_from_remote", updatedAt = now - 1000L)
                ),
                tombstones = mapOf(
                    "key_deleted_by_remote" to now - 4000L
                )
            )

            val merged = repo.mergeSyncArchive(1L, remote, now)

            // 1. key_local_newer: local (now - 5000) won over remote (now - 9000)
            assertEquals(now - 5000L, merged.checkpoints["key_local_newer"]?.updatedAt)

            // 2. key_remote_newer: remote (now - 2000) won over local (now - 10000)
            assertEquals(now - 2000L, merged.checkpoints["key_remote_newer"]?.updatedAt)

            // 3. key_deleted_by_remote: remote tombstone (now - 4000) beats local (now - 8000)
            assertNull(merged.checkpoints["key_deleted_by_remote"])
            assertEquals(now - 4000L, merged.tombstones["key_deleted_by_remote"])

            // 4. key_deleted_by_local: local tombstone (now - 3000) beats remote (now - 6000)
            assertNull(merged.checkpoints["key_deleted_by_local"])
            assertEquals(now - 3000L, merged.tombstones["key_deleted_by_local"])

            // 5. key_new_from_remote: added
            assertNotNull(merged.checkpoints["key_new_from_remote"])
        }
    }

    @Test
    fun `streamKey helpers produce correct formatted strings`() {
        assertEquals(
            "preset_rank:p1:r1:date_desc:hash123",
            FeedProgressStreamKey.presetRank("p1", "r1", "date_desc", "hash123")
        )
        assertEquals(
            "search:illust:frieren:filter456",
            FeedProgressStreamKey.search("illust", "frieren", "filter456")
        )
        assertEquals(
            "following:public:all",
            FeedProgressStreamKey.following("public", "all")
        )
        assertEquals(
            "ranking:daily:all",
            FeedProgressStreamKey.ranking("daily", "all")
        )
        assertEquals(
            "recommend:illust",
            FeedProgressStreamKey.recommend("illust")
        )
        assertEquals(
            "library:bookmarks:public",
            FeedProgressStreamKey.library("bookmarks", "public")
        )
        assertEquals(
            "keep:date_desc",
            FeedProgressStreamKey.keep("date_desc")
        )
        assertEquals(
            "watch_later:date_asc",
            FeedProgressStreamKey.watchLater("date_asc")
        )
    }
}
