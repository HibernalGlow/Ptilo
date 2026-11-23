package org.nsh07.pomodoro.ui

import org.ptilo.core.contracts.UserSummaryDto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RecommendedArtistsWorkspaceTest {
    @Test
    fun `workspace copies recommendation data without sharing loading or list changes`() {
        val user = UserSummaryDto(1L, "A", "a", "")
        val shared = RecommendedArtistsState(
            accountId = 10L, users = listOf(user), cursor = "next",
            loading = true, loadingMore = true, error = "network",
            inFlightArtists = setOf(user.id), failedArtists = setOf(user.id)
        )
        val a = RecommendedArtistsStore(shared.forWorkspace(10L, emptyList(), null), persistHistory = false)
        val b = RecommendedArtistsStore(shared.forWorkspace(10L, emptyList(), null), persistHistory = false)
        assertFalse(b.state.value.loading)
        assertFalse(b.state.value.loadingMore)
        assertNull(b.state.value.error)
        assertTrue(b.state.value.inFlightArtists.isEmpty())
        assertTrue(b.state.value.failedArtists.isEmpty())

        a.reset()
        assertTrue(a.state.value.users.isEmpty())
        assertEquals(listOf(user), b.state.value.users)
        assertEquals("next", b.state.value.cursor)
        assertEquals(setOf(user.id), shared.inFlightArtists)
        assertTrue(shared.forWorkspace(11L, emptyList(), null).users.isEmpty())
    }
}
