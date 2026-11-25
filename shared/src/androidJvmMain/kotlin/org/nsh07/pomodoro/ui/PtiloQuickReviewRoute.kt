package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.nsh07.pomodoro.ui.novelfeed.LocalNovelNavigation
import org.nsh07.pomodoro.ui.quickreview.QuickReviewAction
import org.nsh07.pomodoro.ui.quickreview.QuickReviewCommand
import org.nsh07.pomodoro.ui.quickreview.QuickReviewMedia
import org.nsh07.pomodoro.ui.quickreview.QuickReviewPage
import org.nsh07.pomodoro.ui.quickreview.QuickReviewPageState
import org.nsh07.pomodoro.ui.quickreview.QuickReviewReadState
import org.nsh07.pomodoro.ui.quickreview.QuickReviewStore
import org.nsh07.pomodoro.ui.quickreview.QuickReviewUndoToken
import org.nsh07.pomodoro.ui.quickreview.QuickReviewWorkspaceSession
import org.nsh07.pomodoro.ui.quickreview.withQuickReviewWorkspace
import org.nsh07.pomodoro.ui.workspace.LocalWorkspaceActive
import org.nsh07.pomodoro.ui.quickreview.displayStatus
import org.nsh07.pomodoro.ui.quickreview.invalidateReviewMarks
import org.nsh07.pomodoro.ui.quickreview.importedReviewRevision
import org.nsh07.pomodoro.ui.quickreview.quickReviewTransaction
import org.nsh07.pomodoro.ui.quickreview.recoverQuickReviewOperation
import org.nsh07.pomodoro.ui.quickreview.rememberReviewMarks
import org.nsh07.pomodoro.ui.quickreview.rememberReviewRevision
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.statistics.StatisticsUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.recall.RecallItemKey
import org.nsh07.pomodoro.ui.recall.PtiloArtistRecallRoute
import org.nsh07.pomodoro.ui.recall.isArtistReview
import org.nsh07.pomodoro.ui.recall.loadContextualWorkBatch
import org.nsh07.pomodoro.ui.recall.parameter
import org.nsh07.pomodoro.ui.recall.reviewMedia
import org.nsh07.pomodoro.ui.recall.sources.createRecallRuntime

@Composable
internal fun PtiloQuickReviewRoute(
    accountId: Long?,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier = PtiloWindowTier.DESKTOP,
    selectedIllustId: Long? = null,
    bottomPadding: Dp,
    pixiv: PixivUseCases,
    onOpenWork: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit = {},
    onMinimize: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null,
    topBarTrailingSlot: (@Composable () -> Unit)? = null,
    bottomBarTrailingSlot: (@Composable () -> Unit)? = null,
    onShowMessage: (String) -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit = {},
    workspaceSession: QuickReviewWorkspaceSession? = null
) = key(accountId, workspaceSession) {
    // 早期 return 不能写在 `key {}` 这类 inline Composable lambda 里：Kotlin 2.4 会为它生成
    // 非法合成类 `$$$$$NON_LOCAL_RETURN$$$$$."<anonymous>"`，D8 直接报“cannot be represented
    // in dex format”。因此 key 只负责作用域，具体内容放进普通私有 Composable。
    PtiloQuickReviewRouteContent(
        accountId = accountId,
        settings = settings,
        windowTier = windowTier,
        selectedIllustId = selectedIllustId,
        bottomPadding = bottomPadding,
        pixiv = pixiv,
        onOpenWork = onOpenWork,
        onQuickDownload = onQuickDownload,
        onMinimize = onMinimize,
        onClose = onClose,
        topBarTrailingSlot = topBarTrailingSlot,
        bottomBarTrailingSlot = bottomBarTrailingSlot,
        onShowMessage = onShowMessage,
        onUpdateSettings = onUpdateSettings,
        workspaceSession = workspaceSession
    )
}

@Composable
private fun PtiloQuickReviewRouteContent(
    accountId: Long?,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    selectedIllustId: Long?,
    bottomPadding: Dp,
    pixiv: PixivUseCases,
    onOpenWork: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    onMinimize: (() -> Unit)?,
    onClose: (() -> Unit)?,
    topBarTrailingSlot: (@Composable () -> Unit)?,
    bottomBarTrailingSlot: (@Composable () -> Unit)?,
    onShowMessage: (String) -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit,
    workspaceSession: QuickReviewWorkspaceSession?
) {
    val request = workspaceSession?.request
    val statistics = koinInject<StatisticsUseCases>()
    val navigation = LocalNovelNavigation.current
    val isBubble = onMinimize != null
    val modeChange = navigation?.moveQuickReview
    val togglePresentation: (() -> Unit)? = if (modeChange != null && (isBubble || settings.navigation.specialPanelBubblesEnabled)) {
        {
            val moving = workspaceSession ?: QuickReviewWorkspaceSession(accountId)
            val targetInBubble = !isBubble
            if (settings.navigation.quickReviewInBubble != targetInBubble) {
                onUpdateSettings(settings.copy(navigation = settings.navigation.copy(quickReviewInBubble = targetInBubble)))
            }
            modeChange(targetInBubble, moving)
        }
    } else null
    if (request != null && request.accountId != accountId) {
        QuickReviewPage(
            state = QuickReviewPageState(error = "当前账号已切换，请从浏览页面重新打开回顾。"),
            settings = settings, bottomPadding = bottomPadding, hasAccount = accountId != null,
            accountId = accountId, windowTier = windowTier, selectedIllustId = null,
            onAction = {}, onSelectIllust = {}, onQuickDownload = {}, onOpenNovel = {},
            onMinimize = onMinimize, onClose = onClose
        )
        return
    }
    val runtime = remember(pixiv, statistics) { createRecallRuntime(pixiv, statistics) }
    if (request?.isArtistReview == true) {
        PtiloArtistRecallRoute(
            accountId, settings, bottomPadding, checkNotNull(workspaceSession), runtime,
            onOpenArtist = { artist -> navigation?.author?.invoke(artist.id, artist.name) },
            onMinimize = onMinimize, onClose = onClose, onTogglePresentation = togglePresentation,
            topBarTrailingSlot = topBarTrailingSlot
        )
        return
    }
    suspend fun startBatch(): QuickReviewPageState = if (request != null) {
        loadContextualWorkBatch(runtime, checkNotNull(workspaceSession), accountId)
    } else startReview(pixiv, statistics, accountId)
    suspend fun nextBatch(): QuickReviewPageState = if (request != null) {
        loadContextualWorkBatch(runtime, checkNotNull(workspaceSession), accountId, next = true)
    } else advanceToNextReviewBatch(pixiv, statistics, accountId)
    var state by remember { mutableStateOf(QuickReviewPageState(busy = true)) }
    var undoToken by remember { mutableStateOf(workspaceSession?.legacyUndoToken) }
    // The initial busy state means "not loaded yet", not "an action is running".
    // Only an in-flight action may suppress recovery when marks change; otherwise a
    // fresh entry after any read mark would stay on the loading indicator forever.
    var actionInFlight by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope { workspaceSession ?: kotlin.coroutines.EmptyCoroutineContext }
    val isForeground by rememberUpdatedState(LocalWorkspaceActive.current)
    val openWork by rememberUpdatedState(onOpenWork)
    val showMessage by rememberUpdatedState(onShowMessage)

    val reviewRevision = rememberReviewRevision()
    val imported by importedReviewRevision.collectAsState()
    var lastImported by remember { mutableStateOf(imported) }
    LaunchedEffect(pixiv, accountId, reviewRevision, imported) {
        withQuickReviewWorkspace(workspaceSession) {
            if (actionInFlight) return@withQuickReviewWorkspace
            // A synced review can replace the batch/preferences; the undo token no longer applies.
            if (imported != lastImported) {
                undoToken = null
                workspaceSession?.legacyUndoToken = null
                lastImported = imported
            }
            val latest = recoverQuickReviewOperation(
                previous = if (reviewRevision == 0L) QuickReviewPageState() else state,
                fallback = "无法恢复回顾批次，请重试。",
                onFailure = { it }
            ) {
                if (request != null && state.busy) startBatch() else quickReviewTransaction { it.pageState(accountId) }
            }
            if (state.busy || latest.preferences != state.preferences || latest.batch?.id != state.batch?.id || latest.batchHistoryCount != state.batchHistoryCount) {
                state = latest
            }
        }
    }

    val selectNovel by rememberUpdatedState(navigation?.selectNovel)
    val openAuthor by rememberUpdatedState(navigation?.author)
    val searchTag by rememberUpdatedState(navigation?.search)
    fun tracking() = workspaceSession?.pager?.session?.let { session ->
        runtime.engine.trackingContext(session, queryText = request?.parameter("query").orEmpty())
    }
    suspend fun trackDecision(key: RecallItemKey, skipped: Boolean) {
        val context = tracking() ?: return
        // A telemetry failure must never hide or roll back the reading decision or its undo token.
        try {
            runtime.activityUseCases.recordCommittedDecision(accountId, key, context, skipped = skipped)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
        }
    }
    val batch = state.batch
    // Cloud-synced batches can carry ID-only placeholders; hydrate the focused work on demand.
    val focused = batch?.displayWorks?.getOrNull(batch.currentIndex)
    LaunchedEffect(batch?.id, focused?.id, focused?.authorId) {
        withQuickReviewWorkspace(workspaceSession) {
            if (batch == null || focused == null || focused.authorId != 0L) return@withQuickReviewWorkspace
            val restored = recoverQuickReviewOperation(
                previous = state,
                fallback = "此作品暂不可用，可以跳过或继续浏览本批次。",
                onFailure = { it }
            ) {
                if (batch.media == QuickReviewMedia.NOVELS) {
                    val novel = pixiv.getNovelDetail(focused.id).data ?: error("小说不可用")
                    quickReviewTransaction { it.updateNovelPreview(accountId, batch.id, novel); it.pageState(accountId) }
                } else {
                    val work = pixiv.getIllustrationInfo(focused.id).data ?: error("作品不可用")
                    quickReviewTransaction { it.updatePreview(accountId, batch.id, work); it.pageState(accountId) }
                }
            }
            if (state.batch?.id == batch.id && state.batch?.displayWorks?.getOrNull(batch.currentIndex)?.id == focused.id && !state.busy) state = restored
        }
    }
    val illustMarks = rememberReviewMarks(accountId, QuickReviewMedia.ILLUSTRATIONS)
    val novelMarks = rememberReviewMarks(accountId, QuickReviewMedia.NOVELS)
    val liveStatuses = remember(batch?.works, batch?.novels, illustMarks, novelMarks, state.statuses) {
        buildMap {
            batch?.works?.forEach { work ->
                put(work.id, illustMarks[work.id]?.displayStatus(work) ?: state.statuses[work.id] ?: QuickReviewReadState.UNREAD)
            }
            batch?.novels?.forEach { novel ->
                put(novel.id, novelMarks[novel.id]?.status ?: state.statuses[novel.id] ?: QuickReviewReadState.UNREAD)
            }
        }
    }
    val displayState = state.copy(
        preferences = if (request != null) state.preferences.copy(media = request.reviewMedia) else state.preferences,
        canUndo = undoToken != null,
        sourceLabel = request?.let {
            val label = runtime.registry.get(it.sourceId)?.descriptor?.name ?: "当前浏览来源"
            val query = it.parameter("query").orEmpty()
            if (query.isBlank()) label else "$label · $query"
        },
        statuses = liveStatuses,
        status = liveStatuses[batch?.workIds?.getOrNull(batch.currentIndex)] ?: state.status,
        reviewedCount = liveStatuses.values.count {
            it == QuickReviewReadState.READ || it == QuickReviewReadState.VIEWED || it == QuickReviewReadState.SKIPPED
        }
    )

    QuickReviewPage(
        state = displayState,
        settings = settings,
        windowTier = windowTier,
        selectedIllustId = selectedIllustId,
        bottomPadding = bottomPadding,
        hasAccount = accountId != null,
        accountId = accountId,
        onAction = { action ->
            if (action is QuickReviewCommand.SaveViewport) {
                val targetBatchId = state.batch?.id
                if (targetBatchId != null && !state.busy && !state.requiresRestart) {
                    scope.launch {
                        runCatching {
                            quickReviewTransaction { store ->
                                val current = store.currentBatch(accountId)
                                if (current?.id == targetBatchId) {
                                    store.saveViewport(accountId, current.currentIndex, action.index, action.offset)
                                }
                            }
                        }
                    }
                }
                return@QuickReviewPage
            }
            if (!state.busy && !state.requiresRestart) {
                val previous = state
                val token = undoToken
                state = state.copy(busy = true, error = null)
                actionInFlight = true
                scope.launch {
                    try {
                        val result = recoverQuickReviewOperation<ReviewResult?>(
                            previous = previous,
                            fallback = when (action) {
                                QuickReviewAction.Start -> "无法创建回顾批次，请重试。"
                                QuickReviewAction.NextBatch -> "无法加载下一批次，请重试。"
                                QuickReviewAction.PreviousBatch -> "无法返回上一批次，请重试。"
                                QuickReviewAction.CompleteBatch -> "无法标记当前批次，请重试。"
                                else -> "无法保存回顾进度，请重试。"
                            },
                            onFailure = {
                                state = it
                                null
                            }
                        ) {
                            when (action) {
                                QuickReviewAction.Start -> ReviewResult(startBatch())
                                is QuickReviewCommand.SavePreferences, is QuickReviewCommand.ResetRead ->
                                    ReviewResult(editQuickReview(pixiv, statistics, accountId, action) {
                                        workspaceSession?.pager?.restart()
                                        startBatch()
                                    })
                                QuickReviewAction.NextBatch -> ReviewResult(nextBatch())
                                QuickReviewAction.PreviousBatch -> quickReviewTransaction { store ->
                                    store.previousBatch(accountId)
                                    ReviewResult(store.pageState(accountId))
                                }
                                QuickReviewAction.CompleteBatch -> {
                                    val keys = quickReviewTransaction { store ->
                                        val current = store.currentBatch(accountId)
                                        if (current == null || current.id != previous.batch?.id) emptyList()
                                        else {
                                            store.markBatchRead(accountId)
                                            current.works.map { RecallItemKey.artwork(it.id) } + current.novels.map { RecallItemKey.novel(it.id) }
                                        }
                                    }
                                    val count = keys.size
                                    invalidateReviewMarks()
                                    keys.forEach { trackDecision(it, skipped = false) }
                                    if (settings.ptiloExtensions.completeBatchAdvances) {
                                        val next = nextBatch()
                                        ReviewResult(next, notice = "已完成本批 $count 件，进入下一批")
                                    } else {
                                        ReviewResult(
                                            quickReviewTransaction { it.pageState(accountId) },
                                            notice = "已将本批 $count 件标为已读"
                                        )
                                    }
                                }
                                else -> quickReviewTransaction { it.applyAction(accountId, previous, action, token) }
                            }
                        } ?: return@launch
                        undoToken = result.undoToken
                        workspaceSession?.legacyUndoToken = result.undoToken
                        result.decision?.let { trackDecision(it, skipped = action == QuickReviewAction.Skip) }
                        result.openWork?.let { work -> tracking()?.let { runtime.activityUseCases.recordArtworkOpen(accountId, work, tracking = it) } }
                        state = result.state
                        if (isForeground) {
                            result.notice?.let(showMessage)
                            result.openWork?.let(openWork)
                            result.openNovel?.let { selectNovel?.invoke(it) }
                        }
                    } finally {
                        actionInFlight = false
                    }
                }
            }
        },
        onSelectIllust = { illust ->
            // Opt-out keeps the user in the review batch; the tap still records a view.
            if (state.preferences.openDetailOnImageTap) openWork(illust)
            scope.launch {
                runCatching {
                    val context = tracking()
                    if (context != null && state.preferences.openDetailOnImageTap) {
                        runtime.activityUseCases.recordArtworkOpen(accountId, illust, tracking = context)
                    } else quickReviewTransaction { it.markViewed(accountId, illust.id) }
                    invalidateReviewMarks()
                }
            }
        },
        onQuickDownload = onQuickDownload,
        onOpenNovel = { novel ->
            selectNovel?.invoke(novel)
            scope.launch {
                runCatching {
                    val context = tracking()
                    if (context != null) runtime.activityUseCases.markRead(accountId, org.ptilo.core.domain.recall.RecallItemKey.novel(novel.id), tracking = context)
                    else quickReviewTransaction { it.markRead(accountId, novel.id, media = QuickReviewMedia.NOVELS) }
                    invalidateReviewMarks()
                }
            }
        },
        onOpenAuthor = openAuthor,
        onSearchTag = searchTag,
        onMinimize = onMinimize,
        onClose = onClose,
        isBubble = isBubble,
        onTogglePresentation = togglePresentation?.takeUnless { state.busy }?.let { toggle ->
            { viewport ->
                val current = state.batch
                if (viewport == null || current == null || viewport == (current.scrollIndex to current.scrollOffset)) {
                    toggle()
                } else if (!actionInFlight) {
                    actionInFlight = true
                    state = state.copy(busy = true)
                    scope.launch {
                        try {
                            val saved = recoverQuickReviewOperation(
                                previous = state, fallback = "无法保存回顾位置，请重试。", onFailure = { state = it; false }
                            ) {
                                quickReviewTransaction { store ->
                                    val stored = store.currentBatch(accountId)
                                    if (stored?.id == current.id) {
                                        store.saveViewport(accountId, stored.currentIndex, viewport.first, viewport.second)
                                    }
                                }
                                true
                            }
                            if (saved) toggle()
                        } finally {
                            state = state.copy(busy = false)
                            actionInFlight = false
                        }
                    }
                }
            }
        },
        topBarTrailingSlot = topBarTrailingSlot,
        bottomBarTrailingSlot = bottomBarTrailingSlot,
        onUpdateSettings = onUpdateSettings
    )
}

private data class ReviewResult(
    val state: QuickReviewPageState,
    val undoToken: QuickReviewUndoToken? = null,
    val openWork: IllustSummaryDto? = null,
    val notice: String? = null,
    val openNovel: NovelSummaryDto? = null,
    val decision: RecallItemKey? = null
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
    if (batch == null || work == null || displayedBatch == null || batch.id != displayedBatch.id) {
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
        is QuickReviewCommand.SaveViewport ->
            saveViewport(accountId, batch.currentIndex, action.index, action.offset)
        is QuickReviewCommand.SelectWork ->
            saveViewport(accountId, action.index, batch.scrollIndex, batch.scrollOffset)
        is QuickReviewCommand.SelectPage -> saveProgress(accountId, work.id, action.index)
        QuickReviewAction.Open -> {
            if (work.authorId == 0L) notice = "此作品暂不可用"
            else if (batch.media == QuickReviewMedia.NOVELS) openNovel = batch.novels.getOrNull(batch.currentIndex)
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
        is QuickReviewCommand.SaveViewport, is QuickReviewCommand.SavePreferences, is QuickReviewCommand.ResetRead,
        QuickReviewAction.Start, QuickReviewAction.LoadImages, QuickReviewAction.PreviousBatch, QuickReviewAction.NextBatch,
        QuickReviewAction.CompleteBatch -> error("This command is handled before updating the active work.")
    }
    if (action in listOf(QuickReviewAction.Read, QuickReviewAction.Skip, QuickReviewAction.Undo)) invalidateReviewMarks()
    val decision = if (action == QuickReviewAction.Read || action == QuickReviewAction.Skip) {
        if (batch.media == QuickReviewMedia.NOVELS) RecallItemKey.novel(work.id) else RecallItemKey.artwork(work.id)
    } else null
    return ReviewResult(pageState(accountId, nextToken != null), nextToken, openWork, notice, openNovel, decision)
}

internal fun QuickReviewStore.pageState(accountId: Long?, canUndo: Boolean = false): QuickReviewPageState {
    val batch = currentBatch(accountId)?.takeIf { it.workIds.isNotEmpty() }
    val illustStates = states(accountId, batch?.works?.map { it.id }.orEmpty(), QuickReviewMedia.ILLUSTRATIONS)
    val novelStates = states(accountId, batch?.novels?.map { it.id }.orEmpty(), QuickReviewMedia.NOVELS)
    val mergedStates = illustStates + novelStates
    val currentId = batch?.let { it.workIds.getOrNull(it.currentIndex) }
    val (batchPos, batchCount) = batchHistoryPosition(accountId)
    return QuickReviewPageState(
        batch = batch,
        status = mergedStates[currentId]?.status ?: QuickReviewReadState.UNREAD,
        reviewedCount = mergedStates.values.count {
            it.status == QuickReviewReadState.READ || it.status == QuickReviewReadState.VIEWED || it.status == QuickReviewReadState.SKIPPED
        },
        canUndo = canUndo,
        preferences = preferences(accountId),
        statuses = mergedStates.mapValues { it.value.status },
        canGoPreviousBatch = canGoPreviousBatch(accountId),
        canGoNextSavedBatch = canGoNextSavedBatch(accountId),
        batchIndex = batchPos,
        batchHistoryCount = batchCount
    )
}
