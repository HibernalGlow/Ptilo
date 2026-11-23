package org.nsh07.pomodoro.ui

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.nsh07.pomodoro.ui.novelfeed.CursorFeedState
import org.nsh07.pomodoro.ui.novelfeed.FeedPage
import org.nsh07.pomodoro.ui.novelfeed.NOVEL_SEARCH_MODE
import org.nsh07.pomodoro.ui.novelfeed.NovelFeedEntry
import org.nsh07.pomodoro.ui.novelfeed.NovelFeedSource
import org.nsh07.pomodoro.ui.workspace.SpecialPanelKind
import org.nsh07.pomodoro.ui.workspace.WorkspaceManager
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.contracts.PagedResult
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SearchSortType
import org.ptilo.core.domain.ShaftSearchFilterV3
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

class PtiloSearchSessionsTest {
    @Test
    fun twoBubblesAndMainTabKeepSeparateSearchesAndPagination() = runBlocking {
        val calls = mutableListOf<Triple<String, ShaftSearchFilterV3, String?>>()
        val sessions = sessions { word, filter, cursor ->
            calls.add(Triple(word, filter, cursor))
            val id = when {
                cursor != null -> 4L
                word == "cat" -> 1L
                else -> 3L
            }
            page(id, "next".takeIf { word == "cat" && cursor == null })
        }
        val manager = WorkspaceManager()
        val first = manager.openSpecialPanel(SpecialPanelKind.SEARCH, singleInstance = false)
        val a = sessions.forWorkspace(first.workspaceId)
        val filter = a.filter.copy(bookmarkFilter = true)
        a.activePresetId = "preset-a"
        a.submit("cat", filter)

        val second = manager.openSpecialPanel(SpecialPanelKind.SEARCH, singleInstance = false)
        val b = sessions.forWorkspace(second.workspaceId)
        b.mode = 1
        b.submit("artist-b")
        sessions.main.submit("main")
        manager.selectWorkspace(first.workspaceId)
        sessions.reconcile(manager.workspaces)

        assertSame(a, sessions.forWorkspace(first.workspaceId))
        assertEquals("preset-a", a.activePresetId)
        assertEquals("cat", a.query)
        assertEquals("artist-b", b.query)
        assertEquals("artist-b", b.userItems.single().name)
        assertFalse(b.filter.bookmarkFilter)
        assertEquals("main", sessions.main.query)

        a.updateQuery("unsubmitted draft")
        a.loadMore()
        assertEquals(Triple("cat", filter, "next"), calls.last())
        assertEquals(listOf(1L, 4L), a.items.map { it.id })
        assertEquals(listOf(3L), sessions.main.items.map { it.id })
        assertEquals(1, b.userItems.size)
    }

    @Test
    fun replacingOrClosingOneSearchCannotCancelOrOverwriteAnother() = runBlocking {
        val original = CompletableDeferred<PtiloResponse<PagedResult<IllustSummaryDto>>>()
        val other = CompletableDeferred<PtiloResponse<PagedResult<IllustSummaryDto>>>()
        val sessions = sessions { word, _, _ ->
            // Simulate a backend that responds even after cancellation.
            withContext(NonCancellable) {
                when (word) {
                    "original" -> original.await()
                    "other" -> other.await()
                    else -> page(3)
                }
            }
        }
        val manager = WorkspaceManager()
        val first = manager.openSpecialPanel(SpecialPanelKind.SEARCH, singleInstance = false)
        val a = sessions.forWorkspace(first.workspaceId)
        val b = sessions.forWorkspace(manager.openSpecialPanel(SpecialPanelKind.SEARCH, singleInstance = false).workspaceId)
        a.submit("original")
        b.submit("other")
        a.submit("replacement")
        original.complete(page(1))
        assertEquals(listOf(3L), a.items.map { it.id })
        assertTrue(b.loading)

        manager.dismissWorkspace(first.workspaceId)
        sessions.reconcile(manager.workspaces)
        other.complete(page(2))
        assertEquals(listOf(2L), b.items.map { it.id })
        assertFalse(b.loading)
        assertTrue(a.items.isEmpty())
        assertNotSame(a, sessions.forWorkspace(first.workspaceId))
    }

    @Test
    fun popOutCopiesNovelResultsWithoutSharingCursorOrSort() = runBlocking {
        val sessions = sessions()
        val tab = sessions.main
        tab.mode = NOVEL_SEARCH_MODE
        tab.submit("story")
        val bubble = sessions.forWorkspace("bubble")
        bubble.copyFrom(tab)
        assertNotSame(tab.novelFeed, bubble.novelFeed)
        assertEquals(tab.novelFeed.snapshot, bubble.novelFeed.snapshot)

        bubble.novelFeed.loadMore()
        assertEquals(listOf(1L, 2L), bubble.novelFeed.snapshot.items.map { it.novel.id })
        assertEquals(listOf(1L), tab.novelFeed.snapshot.items.map { it.novel.id })
        bubble.novelSort = SearchSortType.DATE_ASC
        bubble.submit()
        assertEquals(SearchSortType.DATE_ASC, bubble.novelSearch?.sort)
        assertEquals(SearchSortType.DATE_DESC, tab.novelSearch?.sort)
    }

    @Test
    fun dormantBubbleReleasesResultsAndRestoresOnlyItsOwnSearch() = runBlocking {
        val sessions = sessions { _, _, _ -> page(1) }
        val manager = WorkspaceManager()
        val workspace = manager.openSpecialPanel(SpecialPanelKind.SEARCH)
        val bubble = sessions.forWorkspace(workspace.workspaceId)
        bubble.submit("cat")
        sessions.reconcile(listOf(workspace.copy(dormant = true)))
        assertTrue(bubble.items.isEmpty())
        assertEquals("cat", bubble.query)

        sessions.reconcile(listOf(workspace))
        assertEquals(listOf(1L), bubble.items.map { it.id })
        assertTrue(sessions.main.items.isEmpty())
    }

    private fun CoroutineScope.sessions(
        searchIllusts: suspend (String, ShaftSearchFilterV3, String?) -> PtiloResponse<PagedResult<IllustSummaryDto>> =
            { _, _, _ -> error("Unexpected illustration search") }
    ): PtiloSearchSessions {
        val scope = CoroutineScope(coroutineContext + Dispatchers.Unconfined)
        return PtiloSearchSessions {
            PtiloSearchSession(
                initialMode = 0,
                initialFilter = defaultIllustSearchFilter(PtiloSettings()),
                scope = scope,
                isCurrentAccount = { true },
                searchIllusts = searchIllusts,
                searchUsers = { PtiloResponse.success(PagedResult(listOf(UserSummaryDto(1, it, it, "")))) },
                novelFeed = CursorFeedState<NovelFeedSource, NovelFeedEntry>(scope, { 1L }, { it.novel.id }) { _, cursor ->
                    val id = if (cursor == null) 1L else 2L
                    FeedPage(listOf(NovelFeedEntry(NovelSummaryDto(id, "Story", 1, "Author", 100, 0, false, tags = emptyList()))),
                        nextCursor = "next".takeIf { cursor == null })
                },
                onSubmit = { _, _ -> },
                onFirstPage = { _, _ -> },
                prefetch = {},
                accountId = 1L
            )
        }
    }

    private fun page(id: Long, cursor: String? = null) = PtiloResponse.success(PagedResult(
        listOf(IllustSummaryDto(id, "Work", 1, "Author", 1, 1, 1, 0, 0, false, false, false, emptyList(), "")), cursor
    ))
}
