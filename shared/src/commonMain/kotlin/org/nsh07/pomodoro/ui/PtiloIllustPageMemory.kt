package org.nsh07.pomodoro.ui

import org.ptilo.core.domain.PtiloSettings

/** Remember the tapped page only when the user opted into page-accurate detail entry. */
internal fun PtiloSettings.rememberSocialImagePage(illustId: Long, pageIndex: Int) {
    if (ptiloExtensions.openSocialImageAtPage) PtiloIllustPageMemory.request(illustId, pageIndex)
}

/**
 * One-shot hand-off from a feed thumbnail to the artwork detail.
 *
 * The feed knows which image of a multi-page work was tapped; the detail pane is
 * composed elsewhere and owns its own page index. This keeps that index out of
 * the shared [org.ptilo.core.contracts.IllustSummaryDto] model.
 */
internal object PtiloIllustPageMemory {
    private val requestedPages = mutableMapOf<Long, Int>()

    fun request(illustId: Long, pageIndex: Int) {
        if (illustId > 0L && pageIndex > 0) requestedPages[illustId] = pageIndex
    }

    fun consume(illustId: Long): Int? = requestedPages.remove(illustId)

    fun clear() = requestedPages.clear()
}
