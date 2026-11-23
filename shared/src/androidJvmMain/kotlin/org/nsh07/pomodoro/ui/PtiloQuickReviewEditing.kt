package org.nsh07.pomodoro.ui

import org.nsh07.pomodoro.ui.quickreview.QuickReviewCommand
import org.nsh07.pomodoro.ui.quickreview.QuickReviewPageState
import org.nsh07.pomodoro.ui.quickreview.invalidateReviewMarks
import org.nsh07.pomodoro.ui.quickreview.quickReviewTransaction
import org.nsh07.pomodoro.ui.quickreview.recoverQuickReviewOperation
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.statistics.StatisticsUseCases

/** Persist the edit first. A failed refill must never restore the pre-reset batch in the UI. */
internal suspend fun editQuickReview(
    pixiv: PixivUseCases,
    statistics: StatisticsUseCases,
    accountId: Long?,
    command: QuickReviewCommand,
    loadBatch: suspend () -> QuickReviewPageState = { startReview(pixiv, statistics, accountId) }
): QuickReviewPageState {
    val clean = quickReviewTransaction { store ->
        when (command) {
            is QuickReviewCommand.SavePreferences -> store.savePreferences(accountId, command.preferences)
            is QuickReviewCommand.ResetRead -> store.resetReadState(accountId, command.scope)
            else -> error("Not a review settings command")
        }
        store.pageState(accountId)
    }
    invalidateReviewMarks()
    return refillEditedQuickReview(clean, loadBatch)
}

internal suspend fun refillEditedQuickReview(
    clean: QuickReviewPageState,
    loadBatch: suspend () -> QuickReviewPageState
): QuickReviewPageState {
    if (clean.batch != null) return clean
    return recoverQuickReviewOperation(
        previous = clean,
        fallback = "设置已应用，但新批次加载失败。请重试，旧批次不会恢复。",
        onFailure = { it }
    ) { loadBatch() }
}
