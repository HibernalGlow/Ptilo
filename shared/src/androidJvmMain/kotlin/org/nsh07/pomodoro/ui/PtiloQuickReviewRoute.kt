package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import org.nsh07.pomodoro.ui.novelfeed.LocalNovelNavigation
import org.nsh07.pomodoro.ui.quickreview.QuickReviewMedia
import org.ptilo.core.contracts.NovelSummaryDto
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.nsh07.pomodoro.ui.quickreview.QuickReviewAction
import org.nsh07.pomodoro.ui.quickreview.QuickReviewCommand
import org.nsh07.pomodoro.ui.quickreview.QuickReviewPage
import org.nsh07.pomodoro.ui.quickreview.QuickReviewPageState
import org.nsh07.pomodoro.ui.quickreview.QuickReviewReadState
import org.nsh07.pomodoro.ui.quickreview.QuickReviewSourceException
import org.nsh07.pomodoro.ui.quickreview.QuickReviewStore
import org.nsh07.pomodoro.ui.quickreview.QuickReviewUndoToken
import org.nsh07.pomodoro.ui.quickreview.recoverQuickReviewOperation
import org.nsh07.pomodoro.ui.quickreview.reviewPageUrls
import org.nsh07.pomodoro.ui.quickreview.displayStatus
import org.nsh07.pomodoro.ui.quickreview.invalidateReviewMarks
import org.nsh07.pomodoro.ui.quickreview.importedReviewRevision
import org.nsh07.pomodoro.ui.quickreview.quickReviewTransaction
import org.nsh07.pomodoro.ui.quickreview.rememberReviewMarks
import org.nsh07.pomodoro.ui.quickreview.RememberDisplayedReviewPage
import org.koin.compose.koinInject
import org.ptilo.core.application.statistics.StatisticsUseCases
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings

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

    val statistics = koinInject<StatisticsUseCases>()
    val imported by importedReviewRevision.collectAsState()
    LaunchedEffect(pixiv, imported) {
        undoToken = null
        state = recoverQuickReviewOperation(
            previous = QuickReviewPageState(),
            fallback = "无法恢复回顾批次，请重试。",
            onFailure = { it }
        ) {
            quickReviewTransaction { it.pageState(accountId) }
        }
    }

    val selectNovel by rememberUpdatedState(LocalNovelNavigation.current?.selectNovel)
    val batch = state.batch
    val focused = batch?.displayWorks?.getOrNull(batch.currentIndex)
    LaunchedEffect(batch?.id, focused?.id, focused?.authorId) {
        if (batch == null || focused == null || focused.authorId != 0L) return@LaunchedEffect
        val restored = recoverQuickReviewOperation(
            previous = state,
            fallback = "此作品暂不可用，可以跳过或继续浏览本批次。",
            onFailure = { it }
        ) {
            if (batch.media == QuickReviewMedia.NOVELS) {
                val novel = pixiv.getNovelDetail(focused.id).data ?: error("小说不可用")
                quickReviewTransaction { it.updateNovelPreview(accountId, batch.id, novel); it.pageState(accountId) }
            } else loadReviewImages(pixiv, accountId, state, undoToken).state
        }
        if (state.batch?.id == batch.id && state.batch?.displayWorks?.getOrNull(batch.currentIndex)?.id == focused.id && !state.busy) state = restored
    }
    val marks = rememberReviewMarks(accountId, batch?.media ?: QuickReviewMedia.ILLUSTRATIONS)
    val liveStatuses = remember(batch?.displayWorks, marks, state.statuses) {
        batch?.displayWorks?.associate { it.id to (marks[it.id]?.displayStatus(it) ?: state.statuses[it.id] ?: QuickReviewReadState.UNREAD) }.orEmpty()
    }
    val displayState = state.copy(statuses = liveStatuses,
        status = liveStatuses[batch?.workIds?.getOrNull(batch.currentIndex)] ?: state.status,
        reviewedCount = liveStatuses.values.count { it == QuickReviewReadState.READ || it == QuickReviewReadState.SKIPPED })
    QuickReviewPage(displayState, bottomPadding, hasAccount = accountId != null, onAction = { action ->
        if (!state.busy && !state.requiresRestart) {
            val previous = state
            val token = undoToken
            state = state.copy(busy = true, error = null)
            scope.launch {
                val result = recoverQuickReviewOperation<ReviewResult?>(
                    previous = previous,
                    fallback = when (action) {
                        QuickReviewAction.Start -> "无法创建回顾批次，请重试。"
                        QuickReviewAction.LoadImages -> "无法加载作品图片，请重试。"
                        else -> "无法保存回顾进度，请重试。"
                    },
                    onFailure = {
                        state = it
                        null
                    }
                ) {
                    when (action) {
                        QuickReviewAction.Start -> ReviewResult(startReview(pixiv, statistics, accountId))
                        QuickReviewAction.LoadImages -> loadReviewImages(pixiv, accountId, previous, token)
                        else -> quickReviewTransaction { it.applyAction(accountId, previous, action, token) }
                    }
                } ?: return@launch
                undoToken = result.undoToken
                state = result.state
                result.notice?.let(showMessage)
                result.openWork?.let(openWork)
                result.openNovel?.let { selectNovel?.invoke(it) }
            }
        }
    }) { url, description, modifier, visit ->
        PtiloAsyncImage(
            url = url,
            settings = settings,
            contentDescription = description,
            modifier = modifier,
            onImageDisplayed = { visit?.let { RememberDisplayedReviewPage(it.workId, it.page, accountId) } },
            contentScale = ContentScale.Fit
        )
    }
}

private suspend fun loadReviewImages(
    pixiv: PixivUseCases,
    accountId: Long?,
    previous: QuickReviewPageState,
    token: QuickReviewUndoToken?
): ReviewResult {
    val batch = requireNotNull(previous.batch)
    val work = batch.displayWorks[batch.currentIndex]
    val response = withContext(Dispatchers.IO) { pixiv.getIllustrationDetail(work.id) }
    val detail = response.data ?: throw QuickReviewSourceException("无法加载作品图片，请检查网络后重试。")
    val previews = detail.summary.reviewPageUrls()
    val fullPages = detail.pageUrls.filter { it.isNotBlank() }
    val pages = if (previews.size >= fullPages.size) previews else fullPages
    val updated = detail.summary.copy(pageUrls = pages)
    val stillIncomplete = pages.isEmpty() || pages.size < updated.pageCount
    return quickReviewTransaction { store ->
        store.updatePreview(accountId, batch.id, updated)
        val state = store.pageState(accountId, token != null)
        val error = if (stillIncomplete) "尚未取得全部图片，可以重试或打开作品。" else null
        ReviewResult(state.copy(error = error), token)
    }
}

private data class ReviewResult(
    val state: QuickReviewPageState,
    val undoToken: QuickReviewUndoToken? = null,
    val openWork: IllustSummaryDto? = null,
    val notice: String? = null,
    val openNovel: NovelSummaryDto? = null
)

private fun QuickReviewStore.applyAction(
    accountId: Long?,
    previous: QuickReviewPageState,
    action: QuickReviewCommand,
    token: QuickReviewUndoToken?
): ReviewResult {
    val batch = currentBatch(accountId)
    val work = batch?.displayWorks?.getOrNull(batch.currentIndex)
    val displayedBatch = previous.batch
    if (batch == null || work == null || displayedBatch == null ||
        batch.id != displayedBatch.id || batch.currentIndex != displayedBatch.currentIndex
    ) {
        return ReviewResult(pageState(accountId))
    }
    var nextToken = token
    var openWork: IllustSummaryDto? = null
    var openNovel: NovelSummaryDto? = null
    var notice: String? = null
    when (action) {
        QuickReviewAction.Previous, QuickReviewAction.Next -> {
            val offset = if (action == QuickReviewAction.Previous) -1 else 1
            saveViewport(accountId, batch.currentIndex + offset, batch.scrollIndex, batch.scrollOffset)
        }
        is QuickReviewCommand.SelectWork ->
            saveViewport(accountId, action.index, batch.scrollIndex, batch.scrollOffset)
        is QuickReviewCommand.SelectPage -> {
            if (action.index in work.reviewPageUrls().indices) saveProgress(accountId, work.id, action.index)
        }
        QuickReviewAction.Open -> {
            if (work.authorId == 0L) notice = "此作品暂不可用"
            else if (batch.media == QuickReviewMedia.NOVELS) openNovel = batch.novels[batch.currentIndex]
            else openWork = work
        }
        QuickReviewAction.Read -> nextToken = markRead(accountId, work.id, media = batch.media)
        QuickReviewAction.Skip -> markSkipped(accountId, work.id, media = batch.media)
        QuickReviewAction.Undo -> {
            if (token != null && !undo(token)) notice = "该作品的状态已有变化，无法撤销。"
            nextToken = null
        }
        QuickReviewAction.Clear -> {
            clearBatch(accountId)
            nextToken = null
        }
        QuickReviewAction.Start, QuickReviewAction.LoadImages ->
            error("This command is handled before updating the active work.")
    }
    if (action in listOf(QuickReviewAction.Read, QuickReviewAction.Skip, QuickReviewAction.Undo)) invalidateReviewMarks()
    return ReviewResult(pageState(accountId, nextToken != null), nextToken, openWork, notice, openNovel)
}

internal fun QuickReviewStore.pageState(accountId: Long?, canUndo: Boolean = false): QuickReviewPageState {
    val batch = currentBatch(accountId)?.takeIf { it.workIds.isNotEmpty() }
    val states = states(accountId, batch?.workIds.orEmpty(), batch?.media ?: QuickReviewMedia.ILLUSTRATIONS)
    val statuses = batch?.displayWorks?.associate { it.id to states.getValue(it.id).displayStatus(it) }.orEmpty()
    val currentId = batch?.let { it.workIds.getOrNull(it.currentIndex) }
    return QuickReviewPageState(
        batch = batch,
        status = statuses[currentId] ?: QuickReviewReadState.UNREAD,
        reviewedCount = statuses.values.count { it == QuickReviewReadState.READ || it == QuickReviewReadState.SKIPPED },
        canUndo = canUndo,
        preferences = preferences(accountId),
        statuses = statuses
    )
}
