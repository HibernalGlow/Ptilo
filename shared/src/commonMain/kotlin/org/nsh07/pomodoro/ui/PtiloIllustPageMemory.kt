package org.nsh07.pomodoro.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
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
    private var latestTap: Pair<Long, Int>? = null
    var tapSequence by mutableIntStateOf(0)
        private set

    fun request(illustId: Long, pageIndex: Int) {
        if (illustId <= 0L || pageIndex < 0) return
        if (pageIndex > 0) requestedPages[illustId] = pageIndex
        else requestedPages.remove(illustId)
        latestTap = illustId to pageIndex
        tapSequence++
    }

    fun consume(illustId: Long): Int? {
        if (latestTap?.first == illustId) latestTap = null
        return requestedPages.remove(illustId)
    }

    fun consumeTap(illustId: Long): Int? {
        val tap = latestTap ?: return null
        if (tap.first != illustId) return null
        latestTap = null
        requestedPages.remove(illustId)
        return tap.second
    }

    fun clear() {
        requestedPages.clear()
        latestTap = null
    }
}
