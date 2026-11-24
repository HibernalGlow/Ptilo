package org.nsh07.pomodoro.ui

import org.ptilo.core.contracts.IllustSummaryDto
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PtiloWatchLaterStoreTest {

    private fun dummyIllust(id: Long) = IllustSummaryDto(
        id = id,
        title = "WatchLater #$id",
        authorId = 42L,
        authorName = "Artist",
        width = 800,
        height = 1200,
        pageCount = 1,
        totalBookmarks = 5,
        totalViews = 50,
        isBookmarked = false,
        isAi = false,
        isR18 = false,
        tags = emptyList(),
        previewUrl = "https://example.com/w$id.jpg"
    )

    @AfterTest
    fun tearDown() {
        PtiloWatchLaterStore.clearAll()
    }

    @Test
    fun `toggle adds and removes artwork from watch later reactive items flow`() {
        val illust = dummyIllust(501L)
        assertFalse(PtiloWatchLaterStore.isSaved(illust.id))
        assertFalse(PtiloWatchLaterStore.items.value.any { it.id == illust.id })

        PtiloWatchLaterStore.toggle(illust)
        assertTrue(PtiloWatchLaterStore.isSaved(illust.id))
        assertTrue(PtiloWatchLaterStore.items.value.any { it.id == illust.id })

        PtiloWatchLaterStore.toggle(illust)
        assertFalse(PtiloWatchLaterStore.isSaved(illust.id))
        assertFalse(PtiloWatchLaterStore.items.value.any { it.id == illust.id })
    }
}
