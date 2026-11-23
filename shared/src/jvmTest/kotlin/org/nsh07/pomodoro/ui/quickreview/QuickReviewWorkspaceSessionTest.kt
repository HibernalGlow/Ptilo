package org.nsh07.pomodoro.ui.quickreview

import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.defaultPlatformFileSystem
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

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
