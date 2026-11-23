package org.nsh07.pomodoro.ui.quickreview

import org.nsh07.pomodoro.ui.novelfeed.openQuickReviewBubble
import org.nsh07.pomodoro.ui.novelfeed.openQuickReviewLocally
import org.nsh07.pomodoro.ui.recall.PtiloRecallSourceIds
import org.nsh07.pomodoro.ui.recall.ptiloRecallRequest
import org.nsh07.pomodoro.ui.workspace.WorkspaceManager
import org.ptilo.core.application.recall.RecallPagerCheckpoint
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.defaultPlatformFileSystem
import org.ptilo.core.domain.recall.RecallCursor
import org.ptilo.core.domain.recall.RecallItem
import org.ptilo.core.domain.recall.RecallItemKey
import org.ptilo.core.domain.recall.RecallItemSnapshot
import org.ptilo.core.domain.recall.RecallSession
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class QuickReviewWorkspaceSessionTest {
    @Test
    fun `workspace keeps its own batch preferences and viewport across transactions`() = withDisk { fs ->
        val account = 1L
        val original = QuickReviewStore(fs).startBatch(account, listOf(work(1L), work(2L)))
        val first = QuickReviewWorkspaceSession(account)
        val second = QuickReviewWorkspaceSession(account)
        fun open(session: QuickReviewWorkspaceSession) = QuickReviewStore(fs).apply { workspaceSession = session }

        val a = open(first)
        assertEquals(original, a.currentBatch(account))
        assertEquals(original, open(second).currentBatch(account))
        a.saveViewport(account, currentIndex = 1, scrollIndex = 1, scrollOffset = 36)
        a.saveProgress(account, 2L, 2)
        assertNull(a.syncDirtyAccount)

        val resumed = assertNotNull(open(first).currentBatch(account))
        assertEquals(1, resumed.currentIndex)
        assertEquals(36, resumed.scrollOffset)
        assertEquals(2, resumed.lastPageByWork[2L])
        assertEquals(original, open(second).currentBatch(account))
        assertEquals(original, QuickReviewStore(fs).currentBatch(account))
        assertEquals(0, QuickReviewStore(fs).state(account, 2L).lastPage)

        val before = open(second).preferences(account)
        val chosen = before.copy(batchSize = if (before.batchSize == 12) 16 else 12)
        open(first).savePreferences(account, chosen)
        assertEquals(chosen, open(first).preferences(account))
        assertEquals(before, open(second).preferences(account))
        assertEquals(before, QuickReviewStore(fs).preferences(account))
        assertNull(open(first).currentBatch(account))
        val replacement = open(first).startBatch(account, listOf(work(3L)))
        assertEquals(replacement, open(first).currentBatch(account))
        assertEquals(original, open(second).currentBatch(account))

        val reading = open(first)
        reading.markRead(account, 1L)
        assertEquals(account, reading.syncDirtyAccount)
        assertEquals(QuickReviewReadState.READ, open(second).state(account, 1L).status)
        assertEquals(QuickReviewReadState.READ, QuickReviewStore(fs).state(account, 1L).status)
    }

    @Test
    fun `moving a search review preserves its batches without modifying other bubbles or accounts`() = withDisk { fs ->
        val account = 1L
        val otherAccount = 2L
        val request = ptiloRecallRequest(PtiloRecallSourceIds.SEARCH_WORKS, account, "query" to "sky")
        val otherSearch = ptiloRecallRequest(PtiloRecallSourceIds.SEARCH_WORKS, account, "query" to "sea")
        val sameSearchBubble = QuickReviewWorkspaceSession(account, request)
        val anotherSearchBubble = QuickReviewWorkspaceSession(account, otherSearch)
        val local = QuickReviewWorkspaceSession(account, request)
        val manager = WorkspaceManager()
        fun store(session: QuickReviewWorkspaceSession) = QuickReviewStore(fs).apply { workspaceSession = session }

        val otherAccountBatch = QuickReviewStore(fs).startBatch(otherAccount, listOf(work(99L)))
        val sameSearchBatch = store(sameSearchBubble).startBatch(account, listOf(work(91L)))
        manager.openQuickReviewBubble(request, session = sameSearchBubble)
        val sameSearchId = assertNotNull(manager.selectedWorkspaceId)
        val anotherSearchBatch = store(anotherSearchBubble).startBatch(account, listOf(work(92L)))
        manager.openQuickReviewBubble(otherSearch, session = anotherSearchBubble)
        val anotherSearchId = assertNotNull(manager.selectedWorkspaceId)

        manager.openQuickReviewLocally { assertNull(it) }
        assertFalse(manager.isWorkspaceFocused)
        assertSame(anotherSearchBubble, manager.reviewSessions[anotherSearchId])

        val first = store(local).startBatch(account, listOf(work(1L)))
        store(local).startBatch(account, listOf(work(2L), work(3L)))
        store(local).saveViewport(account, currentIndex = 1, scrollIndex = 1, scrollOffset = 36)
        val expected = assertNotNull(store(local).currentBatch(account))
        manager.openQuickReviewBubble(request, session = local)
        val movedId = assertNotNull(manager.selectedWorkspaceId)
        val bubble = assertNotNull(manager.reviewSessions[movedId])
        assertSame(local, bubble)
        assertSame(local.pager, bubble.pager)
        assertEquals(expected, store(bubble).currentBatch(account))

        manager.openQuickReviewLocally(bubble) { restored ->
            assertSame(local, restored)
            val resumed = store(assertNotNull(restored))
            assertEquals(36, resumed.currentBatch(account)?.scrollOffset)
            assertEquals(first, resumed.previousBatch(account))
            assertEquals(expected, resumed.nextSavedBatch(account))
            assertEquals(otherAccountBatch, resumed.currentBatch(otherAccount))
        }
        assertFalse(manager.isWorkspaceFocused)
        assertNull(manager.reviewSessions[movedId])
        assertSame(sameSearchBubble, manager.reviewSessions[sameSearchId])
        assertEquals(sameSearchBatch, store(sameSearchBubble).currentBatch(account))
        assertSame(anotherSearchBubble, manager.reviewSessions[anotherSearchId])
        assertEquals(anotherSearchBatch, store(anotherSearchBubble).currentBatch(account))
        assertTrue(manager.workspaces.none { it.workspaceId == movedId })
        assertNull(QuickReviewStore(fs).currentBatch(account))
    }

    @Test
    fun `contextual checkpoint restores batches cursor and viewport from backup without replacing the main batch`() = withDisk { fs ->
        val account = 1L
        val search = ptiloRecallRequest(PtiloRecallSourceIds.SEARCH_WORKS, account, "query" to "sky")
        val main = QuickReviewStore(fs).startBatch(account, listOf(work(9L)))
        val workspace = QuickReviewWorkspaceSession(account, search, persistContext = true)
        fun store(session: QuickReviewWorkspaceSession) = QuickReviewStore(fs).apply { workspaceSession = session }
        val initial = store(workspace)
        assertNull(initial.currentBatch(account))
        val pending = RecallItem("entry-3", RecallItemKey.artwork(3L), RecallItemSnapshot("Third work"))
        val checkpoint = RecallPagerCheckpoint(
            RecallSession("search-session", search.sourceId, account, search.parameters, RecallCursor("next")),
            listOf(pending),
            setOf(RecallItemKey.artwork(1L), RecallItemKey.artwork(2L)),
            exhausted = false
        )
        assertTrue(assertNotNull(workspace.pager).restore(checkpoint))
        initial.startBatch(account, listOf(work(1L)))
        initial.startBatch(account, listOf(work(2L)))
        initial.saveViewport(account, currentIndex = 0, scrollIndex = 0, scrollOffset = 73)
        assertNull(initial.syncDirtyAccount)
        QuickReviewStore(fs).markRead(account, 9L)
        fs.writeText(fs.joinPath(fs.joinPath(fs.defaultConfigDir(), "quick-review-v1"), "state.json"), "{broken")

        val reopened = QuickReviewWorkspaceSession(account, search, persistContext = true)
        val resumed = store(reopened)
        assertEquals(73, resumed.currentBatch(account)?.scrollOffset)
        assertEquals(checkpoint, reopened.pager?.checkpoint())
        assertEquals(listOf(1L), resumed.previousBatch(account)?.workIds)
        assertEquals(73, resumed.nextSavedBatch(account)?.scrollOffset)
        assertEquals(main, QuickReviewStore(fs).currentBatch(account))
        val otherSearch = ptiloRecallRequest(PtiloRecallSourceIds.SEARCH_WORKS, account, "query" to "sea")
        assertNull(store(QuickReviewWorkspaceSession(account, otherSearch, persistContext = true)).currentBatch(account))
        assertNull(resumed.currentBatch(2L))
    }

    private fun withDisk(block: (PlatformFileSystem) -> Unit) {
        val directory = createTempDirectory("ptilo-workspace-review").toFile()
        try {
            block(object : PlatformFileSystem by defaultPlatformFileSystem() {
                override fun defaultConfigDir() = directory.absolutePath
            })
        } finally {
            directory.deleteRecursively()
        }
    }

    private fun work(id: Long) = IllustSummaryDto(
        id = id, title = "Work $id", authorId = 1, authorName = "Author", width = 900, height = 1200,
        pageCount = 3, totalBookmarks = 0, totalViews = 0, isBookmarked = false, isAi = false,
        isR18 = false, tags = emptyList(), previewUrl = ""
    )
}
