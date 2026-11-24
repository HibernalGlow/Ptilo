package org.ptilo.infrastructure.sync

import org.ptilo.core.domain.SyncConflictPolicy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FavoriteTagSyncTest {
    @Test
    fun `disjoint device favorites are merged`() {
        val local = SyncedFavoriteTag("cat", "Cat", 10)
        val remote = SyncedFavoriteTag("dog", "dog", 12)
        val result = PtiloSyncMergeEngine.merge(
            PtiloSyncEnvelope(favoriteTags = listOf(local)),
            PtiloSyncEnvelope(favoriteTags = listOf(remote)),
            SyncConflictPolicy.MERGE_THREE_WAY, 20
        )
        assertEquals(listOf(local, remote), result.favoriteTags)
    }

    @Test
    fun `newer deletion survives a stale offline device`() {
        val old = SyncedFavoriteTag("cat", "Cat", 10)
        val removed = old.copy(updatedAt = 20, deleted = true)
        assertEquals(listOf(removed), mergeFavoriteTags(listOf(old), listOf(removed)))
        assertEquals(listOf(removed), mergeFavoriteTags(listOf(removed), listOf(old)))
        assertEquals(listOf(old.copy(updatedAt = 30)), mergeFavoriteTags(listOf(removed), listOf(old.copy(updatedAt = 30))))
    }

    @Test
    fun `old envelopes cannot erase supported favorite records`() {
        val record = SyncedFavoriteTag("cat", "Cat", 0)
        assertNull(mergeFavoriteTags(null, null))
        assertEquals(listOf(record), mergeFavoriteTags(null, listOf(record)))
        assertEquals(listOf(record), mergeFavoriteTags(listOf(record), null))
    }
}
