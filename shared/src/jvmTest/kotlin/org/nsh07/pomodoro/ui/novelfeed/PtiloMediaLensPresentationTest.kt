package org.nsh07.pomodoro.ui.novelfeed

import kotlin.test.Test
import kotlin.test.assertEquals

class PtiloMediaLensPresentationTest {
    @Test
    fun selectsRichestFittingPresentationAndKeepsEveryIconBelowMinimum() {
        val labels = mediaLensLabelVariants(
            PtiloMediaLens.entries,
            mapOf(PtiloMediaLens.PICTURES to 9),
            includeCounts = true
        )
        val presentations = labels.zip(listOf(294, 254, 226, 154)) { variant, width ->
            MediaLensPresentation(variant, emptyList(), width)
        }

        assertEquals(listOf("全部", "插画·漫画 9", "小说"), selectMediaLensPresentation(presentations, 294).labels)
        assertEquals(listOf("全部", "插画·漫画", "小说"), selectMediaLensPresentation(presentations, 293).labels)
        assertEquals(listOf("全部", "插画", "小说"), selectMediaLensPresentation(presentations, 253).labels)
        assertEquals(List(3) { null }, selectMediaLensPresentation(presentations, 225).labels)
        assertEquals(List(3) { null }, selectMediaLensPresentation(presentations, 110).labels)
    }

    @Test
    fun preservesSubsetAndOrderWithoutCounts() {
        val options = listOf(PtiloMediaLens.NOVELS, PtiloMediaLens.PICTURES)
        assertEquals(
            listOf(listOf("小说", "插画·漫画"), listOf("小说", "插画"), listOf(null, null)),
            mediaLensLabelVariants(options, mapOf(PtiloMediaLens.NOVELS to 7), includeCounts = false)
        )
    }
}
