package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.nsh07.pomodoro.ui.quickreview.QuickReviewAction
import org.nsh07.pomodoro.ui.quickreview.QuickReviewPage
import org.nsh07.pomodoro.ui.quickreview.QuickReviewPageState
import org.nsh07.pomodoro.ui.quickreview.QuickReviewReadState
import org.nsh07.pomodoro.ui.quickreview.QuickReviewSourceException
import org.nsh07.pomodoro.ui.quickreview.QuickReviewStore
import org.nsh07.pomodoro.ui.quickreview.QuickReviewUndoToken
import org.nsh07.pomodoro.ui.quickreview.recoverQuickReviewOperation
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings

// All accounts share one file, so serialize disk transactions even across account changes.
private val quickReviewFileLock = Mutex()

private suspend fun <T> quickReviewTransaction(block: (QuickReviewStore) -> T): T =
    withContext(Dispatchers.IO) { quickReviewFileLock.withLock { block(QuickReviewStore()) } }

@Composable
internal fun PtiloQuickReviewRoute(
    accountId: Long?,
    settings: PtiloSettings,
    bottomPadding: Dp,
    pixiv: PixivUseCases,
    onOpenWork: (IllustSummaryDto) -> Unit,
    onShowMessage: (String) -> Unit
) = key(accountId) {
    var state by remember { mutableStateOf(QuickReviewPageState(busy = true)) }
    var undoToken by remember { mutableStateOf<QuickReviewUndoToken?>(null) }
    val scope = rememberCoroutineScope()
    val openWork by rememberUpdatedState(onOpenWork)
    val showMessage by rememberUpdatedState(onShowMessage)

    LaunchedEffect(pixiv) {
        state = recoverQuickReviewOperation(
            previous = QuickReviewPageState(),
            fallback = "无法恢复回顾批次，请重试。",
            onFailure = { it }
        ) {
            quickReviewTransaction { it.pageState(accountId) }
        }
    }

    QuickReviewPage(state, bottomPadding, onAction = { action ->
        if (!state.busy && !state.requiresRestart) {
            val previous = state
            val token = undoToken
            state = state.copy(busy = true, error = null)
            scope.launch {
                val result = recoverQuickReviewOperation<ReviewResult?>(
                    previous = previous,
                    fallback = if (action == QuickReviewAction.Start) {
                        "无法创建回顾批次，请重试。"
                    } else {
                        "无法保存回顾进度，请重试。"
                    },
                    onFailure = {
                        state = it
                        null
                    }
                ) {
                    if (action == QuickReviewAction.Start) {
                        ReviewResult(startReview(pixiv, accountId))
                    } else {
                        quickReviewTransaction { it.applyAction(accountId, previous, action, token) }
                    }
                } ?: return@launch
                undoToken = result.undoToken
                state = result.state
                result.notice?.let(showMessage)
                result.openWork?.let(openWork)
            }
        }
    }) { work, modifier ->
        PtiloAsyncImage(
            url = work.previewUrl,
            settings = settings,
            contentDescription = if (work.title.isBlank()) "作品预览" else "《${work.title}》的预览图",
            modifier = modifier,
            contentScale = ContentScale.Fit
        )
    }
}

private suspend fun startReview(pixiv: PixivUseCases, accountId: Long?): QuickReviewPageState {
    val saved = quickReviewTransaction { it.pageState(accountId) }
    if (saved.batch != null) return saved
    val items = withContext(Dispatchers.IO) {
        val history = mapBrowseHistoryToIllustSummaries(pixiv.getBrowseHistory(limit = 60).data.orEmpty())
        if (accountId == null) {
            history
        } else {
            val response = pixiv.listBookmarks(limit = 40)
            ensureActive()
            if (!response.ok) throw QuickReviewSourceException("无法读取近期收藏，请检查网络或登录状态后重试。")
            if (response.meta?.activeUserId != accountId) {
                throw QuickReviewSourceException("当前账号已变化，请重新进入快速回顾。")
            }
            response.data?.items.orEmpty() + history
        }
    }
    return quickReviewTransaction { store ->
        store.resumeOrStartBatch(accountId, items)
        val state = store.pageState(accountId)
        if (state.batch == null) state.copy(error = "还没有可回顾的作品。收藏或浏览一些作品后再试。") else state
    }
}

private data class ReviewResult(
    val state: QuickReviewPageState,
    val undoToken: QuickReviewUndoToken? = null,
    val openWork: IllustSummaryDto? = null,
    val notice: String? = null
)

private fun QuickReviewStore.applyAction(
    accountId: Long?,
    previous: QuickReviewPageState,
    action: QuickReviewAction,
    token: QuickReviewUndoToken?
): ReviewResult {
    val batch = currentBatch(accountId)
    val work = batch?.works?.getOrNull(batch.currentIndex)
    val displayedBatch = previous.batch
    if (batch == null || work == null || displayedBatch == null ||
        batch.id != displayedBatch.id || batch.currentIndex != displayedBatch.currentIndex
    ) {
        return ReviewResult(pageState(accountId))
    }
    var nextToken = token
    var openWork: IllustSummaryDto? = null
    var notice: String? = null
    when (action) {
        QuickReviewAction.Previous, QuickReviewAction.Next -> {
            val offset = if (action == QuickReviewAction.Previous) -1 else 1
            saveViewport(accountId, batch.currentIndex + offset, batch.scrollIndex, batch.scrollOffset)
        }
        QuickReviewAction.Open -> {
            markViewed(accountId, work.id)
            openWork = work
        }
        QuickReviewAction.Read -> nextToken = markRead(accountId, work.id)
        QuickReviewAction.Skip -> markSkipped(accountId, work.id)
        QuickReviewAction.Undo -> {
            if (token != null && !undo(token)) notice = "该作品的状态已有变化，无法撤销。"
            nextToken = null
        }
        QuickReviewAction.Clear -> {
            clearBatch(accountId)
            nextToken = null
        }
        QuickReviewAction.Start -> error("Start must load the batch sources first.")
    }
    return ReviewResult(pageState(accountId, nextToken != null), nextToken, openWork, notice)
}

private fun QuickReviewStore.pageState(accountId: Long?, canUndo: Boolean = false): QuickReviewPageState {
    val batch = currentBatch(accountId)?.takeIf { it.works.isNotEmpty() }
    val states = states(accountId, batch?.workIds.orEmpty())
    val currentId = batch?.let { it.workIds.getOrNull(it.currentIndex) }
    return QuickReviewPageState(
        batch = batch,
        status = states[currentId]?.status ?: QuickReviewReadState.UNREAD,
        reviewedCount = states.values.count {
            it.status == QuickReviewReadState.READ || it.status == QuickReviewReadState.SKIPPED
        },
        canUndo = canUndo
    )
}
