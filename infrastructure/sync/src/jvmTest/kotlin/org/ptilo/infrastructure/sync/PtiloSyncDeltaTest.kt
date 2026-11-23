package org.ptilo.infrastructure.sync

import org.ptilo.core.domain.BrowseHistoryEntry
import org.ptilo.core.domain.SearchPreset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PtiloSyncDeltaTest {

    private fun history(id: Long, visitedAt: Long) =
        BrowseHistoryEntry(id, "Work $id", 1L, "Author", "", "illust", visitedAt = visitedAt)

    @Test
    fun `diff counts local and remote winners per item`() {
        val local = PtiloSyncEnvelope(
            exportedAt = 200L,
            browseHistory = listOf(history(1L, 10L), history(2L, 5L)),
            searchPresets = listOf(SearchPreset("p1", "One", "q1", lastCheckedAt = 10L))
        )
        val remote = PtiloSyncEnvelope(
            exportedAt = 100L,
            browseHistory = listOf(history(1L, 5L), history(3L, 9L)),
            searchPresets = listOf(SearchPreset("p2", "Two", "q2", lastCheckedAt = 9L))
        )

        val delta = PtiloSyncMergeEngine.diff(local, remote)
        // History: id 1 local is newer, id 2 local only, id 3 remote only.
        // Presets: p1 local only, p2 remote only.
        assertEquals(3, delta.localWins)
        assertEquals(2, delta.remoteWins)
    }

    @Test
    fun `identical envelopes produce an empty delta`() {
        val envelope = PtiloSyncEnvelope(
            exportedAt = 100L,
            browseHistory = listOf(history(1L, 10L)),
            searchPresets = listOf(SearchPreset("p1", "One", "q1"))
        )
        assertTrue(PtiloSyncMergeEngine.diff(envelope, envelope).isEmpty)
    }
}
