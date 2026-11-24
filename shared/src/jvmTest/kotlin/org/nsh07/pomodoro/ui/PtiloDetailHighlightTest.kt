package org.nsh07.pomodoro.ui

import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PtiloDetailHighlightTest {

    @BeforeTest
    @AfterTest
    fun cleanup() {
        PtiloDetailHighlightStore.clear()
    }

    @Test
    fun initial_highlight_is_null() {
        assertNull(PtiloDetailHighlightStore.highlightedIllustId.value)
        assertFalse(PtiloDetailHighlightStore.isHighlighted(12345L))
    }

    @Test
    fun markDetailEntered_sets_highlighted_id() {
        PtiloDetailHighlightStore.markDetailEntered(1001L)

        assertEquals(1001L, PtiloDetailHighlightStore.highlightedIllustId.value)
        assertTrue(PtiloDetailHighlightStore.isHighlighted(1001L))
        assertFalse(PtiloDetailHighlightStore.isHighlighted(1002L))
    }

    @Test
    fun markDetailEntered_ignores_invalid_ids() {
        PtiloDetailHighlightStore.markDetailEntered(1001L)
        PtiloDetailHighlightStore.markDetailEntered(null)
        PtiloDetailHighlightStore.markDetailEntered(0L)
        PtiloDetailHighlightStore.markDetailEntered(-5L)

        assertEquals(1001L, PtiloDetailHighlightStore.highlightedIllustId.value)
        assertTrue(PtiloDetailHighlightStore.isHighlighted(1001L))
    }

    @Test
    fun markDetailEntered_updates_to_new_illust() {
        PtiloDetailHighlightStore.markDetailEntered(1001L)
        assertEquals(1001L, PtiloDetailHighlightStore.highlightedIllustId.value)

        PtiloDetailHighlightStore.markDetailEntered(2002L)
        assertEquals(2002L, PtiloDetailHighlightStore.highlightedIllustId.value)
        assertFalse(PtiloDetailHighlightStore.isHighlighted(1001L))
        assertTrue(PtiloDetailHighlightStore.isHighlighted(2002L))
    }

    @Test
    fun clear_resets_highlight() {
        PtiloDetailHighlightStore.markDetailEntered(1001L)
        assertTrue(PtiloDetailHighlightStore.isHighlighted(1001L))

        PtiloDetailHighlightStore.clear()
        assertNull(PtiloDetailHighlightStore.highlightedIllustId.value)
        assertFalse(PtiloDetailHighlightStore.isHighlighted(1001L))
    }
}
