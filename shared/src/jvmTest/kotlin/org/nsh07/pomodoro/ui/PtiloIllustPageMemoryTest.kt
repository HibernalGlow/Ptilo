package org.nsh07.pomodoro.ui

import org.ptilo.core.domain.PtiloExtensionSettings
import org.ptilo.core.domain.PtiloSettings
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PtiloIllustPageMemoryTest {
    @BeforeTest
    fun clear() = PtiloIllustPageMemory.clear()

    @Test
    fun remembersOnlyTheTappedNonFirstPageAndConsumesItOnce() {
        val settings = PtiloSettings()
        settings.rememberSocialImagePage(42L, 3)
        assertEquals(3, PtiloIllustPageMemory.consume(42L))
        assertNull(PtiloIllustPageMemory.consume(42L))
    }

    @Test
    fun firstPageAndDisabledPreferenceLeaveNoRequest() {
        val settings = PtiloSettings()
        settings.rememberSocialImagePage(1L, 0)
        assertNull(PtiloIllustPageMemory.consume(1L))

        val disabled = PtiloSettings(
            ptiloExtensions = PtiloExtensionSettings(openSocialImageAtPage = false)
        )
        disabled.rememberSocialImagePage(2L, 4)
        assertNull(PtiloIllustPageMemory.consume(2L))
    }

    @Test
    fun tapSequenceTracksRepeatedTapsIncludingFirstPage() {
        val settings = PtiloSettings()
        val initialSeq = PtiloIllustPageMemory.tapSequence

        settings.rememberSocialImagePage(99L, 2)
        assertEquals(initialSeq + 1, PtiloIllustPageMemory.tapSequence)
        assertEquals(2, PtiloIllustPageMemory.consumeTap(99L))
        assertNull(PtiloIllustPageMemory.consumeTap(99L))

        settings.rememberSocialImagePage(99L, 0)
        assertEquals(initialSeq + 2, PtiloIllustPageMemory.tapSequence)
        assertEquals(0, PtiloIllustPageMemory.consumeTap(99L))
    }
}
