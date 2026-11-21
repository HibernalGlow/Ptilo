package org.nsh07.pomodoro.ui.quickreview

import kotlinx.coroutines.CancellationException

internal class QuickReviewSourceException(message: String) : Exception(message)

internal suspend fun <T> recoverQuickReviewOperation(
    previous: QuickReviewPageState,
    fallback: String,
    onFailure: (QuickReviewPageState) -> T,
    operation: suspend () -> T
): T {
    val failure = try {
        return operation()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: LinkageError) {
        // Hot reload can leave a caller and its referenced model on different binary versions.
        previous.copy(busy = false, error = QUICK_REVIEW_RESTART_MESSAGE, requiresRestart = true)
    } catch (source: QuickReviewSourceException) {
        previous.copy(busy = false, error = source.message ?: fallback)
    } catch (_: Exception) {
        previous.copy(busy = false, error = fallback)
    }
    return onFailure(failure)
}
