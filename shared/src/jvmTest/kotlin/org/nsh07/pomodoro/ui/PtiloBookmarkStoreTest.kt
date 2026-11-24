package org.nsh07.pomodoro.ui

import org.ptilo.core.contracts.IllustSummaryDto
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PtiloBookmarkStoreTest {

    private fun dummyIllust(id: Long, isBookmarked: Boolean = false) = IllustSummaryDto(
        id = id,
        title = "Test #$id",
        authorId = 42L,
        authorName = "Artist",
        width = 1200,
        height = 1600,
        pageCount = 1,
        totalBookmarks = 10,
        totalViews = 100,
        isBookmarked = isBookmarked,
        isAi = false,
        isR18 = false,
        tags = emptyList(),
        previewUrl = "https://example.com/p$id.jpg"
    )

    @AfterTest
    fun tearDown() {
        PtiloBookmarkStore.refresh(null)
    }

    @Test
    fun `isBookmarked falls back to DTO value when no override is present`() {
        val unbookmarked = dummyIllust(101L, isBookmarked = false)
        val bookmarked = dummyIllust(102L, isBookmarked = true)

        assertFalse(PtiloBookmarkStore.isBookmarked(unbookmarked))
        assertTrue(PtiloBookmarkStore.isBookmarked(bookmarked))
    }

    @Test
    fun `seedServerState populates override when none existed`() {
        val illust = dummyIllust(201L, isBookmarked = false)
        assertFalse(PtiloBookmarkStore.isBookmarked(illust))

        PtiloBookmarkStore.seedServerState(201L, true)
        assertTrue(PtiloBookmarkStore.isBookmarked(illust))
        assertEquals(true, PtiloBookmarkStore.overrides.value[201L])
    }

    @Test
    fun `toggle optimistically updates override immediately`() {
        val illust = dummyIllust(301L, isBookmarked = false)
        assertFalse(PtiloBookmarkStore.isBookmarked(illust))

        var messageReceived: String? = null
        PtiloBookmarkStore.toggle(
            illust = illust,
            onMessage = { messageReceived = it }
        )

        // Optimistic update must happen synchronously before background coroutine finishes
        assertTrue(PtiloBookmarkStore.isBookmarked(illust))
        assertEquals(true, PtiloBookmarkStore.overrides.value[301L])
    }

    @Test
    fun `toggle reverses true state optimistically`() {
        val illust = dummyIllust(401L, isBookmarked = true)
        PtiloBookmarkStore.recordServerState(401L, true)
        assertTrue(PtiloBookmarkStore.isBookmarked(illust))

        PtiloBookmarkStore.toggle(illust = illust)

        // Optimistic update flips to false immediately
        assertFalse(PtiloBookmarkStore.isBookmarked(illust))
        assertEquals(false, PtiloBookmarkStore.overrides.value[401L])
    }
}
