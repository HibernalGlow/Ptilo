package org.nsh07.pomodoro.ui.quickreview

import androidx.compose.runtime.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.update
import androidx.compose.ui.platform.LocalInspectionMode
import org.nsh07.pomodoro.ui.novelfeed.LocalNovelNavigation
import org.nsh07.pomodoro.ui.workspace.LocalWorkspaceActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.ptilo.core.application.statistics.StatisticsUseCases

// All accounts share one file. Settings, the timeline and the reviewer must not overwrite each other.
private val fileLock = Mutex()
private val markRevision = MutableStateFlow(0L)
internal val importedRecommendationsRevision = MutableStateFlow(0L)
internal val importedReviewRevision = MutableStateFlow(0L)
internal val localReadingRevision = kotlinx.coroutines.flow.MutableSharedFlow<Long>(extraBufferCapacity = 64)
internal fun invalidateReviewMarks() { markRevision.update { it + 1 } }

@Composable
internal fun rememberReviewRevision(): Long {
    val rev by markRevision.collectAsState()
    return rev
}

internal suspend fun <T> quickReviewTransaction(block: (QuickReviewStore) -> T): T =
    withContext(Dispatchers.IO) {
        fileLock.withLock {
            val store = QuickReviewStore().apply { workspaceSession = coroutineContext[QuickReviewWorkspaceSession] }
            block(store).also { store.syncDirtyAccount?.let(localReadingRevision::tryEmit) }
        }
    }

internal suspend fun recordReviewImage(accountId: Long?, workId: Long, page: Int) =
    recordReadVisit(accountId, workId, page, QuickReviewMedia.ILLUSTRATIONS)

private suspend fun recordReadVisit(accountId: Long?, workId: Long, page: Int, media: QuickReviewMedia) {
    quickReviewTransaction { if (it.recordSeenPage(accountId, workId, page, media)) invalidateReviewMarks() }
}

/** A confirmed bookmark must survive the screen closing immediately after the request. */
internal suspend fun recordBookmarkedWork(accountId: Long?, workId: Long, media: QuickReviewMedia = QuickReviewMedia.ILLUSTRATIONS) {
    if (accountId == null) return
    withContext(NonCancellable) { runCatching { recordReadVisit(accountId, workId, 0, media) } }
}

@Composable
internal fun ObserveReadVisit(
    workId: Long,
    page: Int = 0,
    media: QuickReviewMedia = QuickReviewMedia.ILLUSTRATIONS,
    accountId: Long? = LocalNovelNavigation.current?.accountId,
    onFailure: (String) -> Unit = {}
) {
    if (LocalInspectionMode.current || !LocalWorkspaceActive.current || workId <= 0) return
    val report by rememberUpdatedState(onFailure)
    LaunchedEffect(accountId, workId, page, media) {
        try { recordReadVisit(accountId, workId, page, media) }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { report("已读状态未能保存") }
    }
}

internal val LocalNovelReadMarks = compositionLocalOf<Map<Long, QuickReviewWorkState>> { emptyMap() }

@Composable
internal fun rememberReviewMarks(
    accountId: Long?, media: QuickReviewMedia = QuickReviewMedia.ILLUSTRATIONS
): Map<Long, QuickReviewWorkState> {
    if (LocalInspectionMode.current) return emptyMap()
    return key(accountId, media) {
        var marks by remember { mutableStateOf(emptyMap<Long, QuickReviewWorkState>()) }
        LaunchedEffect(accountId, media) {
            markRevision.collect {
                try { marks = quickReviewTransaction { store -> store.marks(accountId, media) } }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { /* Keep the last known marks if storage is temporarily unavailable. */ }
            }
        }
        marks
    }
}

internal suspend fun importHistoricalReviewMarks(accountId: Long, statistics: StatisticsUseCases) {
    quickReviewTransaction { store ->
        if (!store.hasImportedWorkViews(accountId)) {
            store.importWorkViews(accountId, statistics.openedIllustrationIds(accountId))
            invalidateReviewMarks()
        }
    }
}
