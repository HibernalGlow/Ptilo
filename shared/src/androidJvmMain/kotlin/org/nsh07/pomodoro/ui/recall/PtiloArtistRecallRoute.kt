package org.nsh07.pomodoro.ui.recall

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import org.nsh07.pomodoro.ui.quickreview.QuickReviewPageState
import org.nsh07.pomodoro.ui.quickreview.QuickReviewWorkspaceSession
import org.nsh07.pomodoro.ui.quickreview.quickReviewTransaction
import org.nsh07.pomodoro.ui.quickreview.recoverQuickReviewOperation
import org.nsh07.pomodoro.ui.quickreview.withQuickReviewWorkspace
import org.nsh07.pomodoro.ui.recall.sources.ArtistContentResolver
import org.nsh07.pomodoro.ui.recall.sources.RecallRuntime
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.recall.RecallReadState

@Composable
internal fun PtiloArtistRecallRoute(
    accountId: Long?,
    settings: PtiloSettings,
    bottomPadding: Dp,
    workspace: QuickReviewWorkspaceSession,
    runtime: RecallRuntime,
    onOpenArtist: (UserSummaryDto) -> Unit,
    onMinimize: (() -> Unit)?,
    onClose: (() -> Unit)?,
    onTogglePresentation: (() -> Unit)?,
    topBarTrailingSlot: (@Composable () -> Unit)?
) {
    val request = checkNotNull(workspace.request)
    val pager = checkNotNull(workspace.pager)
    val batches = workspace.artistBatches
    val scope = rememberCoroutineScope()
    var index by remember { mutableIntStateOf(workspace.artistBatchIndex) }
    var busy by remember { mutableStateOf(index < 0) }
    var error by remember { mutableStateOf<String?>(null) }
    suspend fun persistArtistCheckpoint() {
        val saved = workspace.checkpoint() ?: return
        recoverQuickReviewOperation(QuickReviewPageState(), "无法保存画师回顾位置。", onFailure = { error = it.error }) {
            quickReviewTransaction { it.saveWorkspaceCheckpoint(accountId, saved) }
        }
    }
    fun selectBatch(selected: Int) {
        workspace.artistBatchIndex = selected
        index = selected
        error = null
    }
    suspend fun loadNext() {
        if (index + 1 < batches.size) {
            selectBatch(index + 1)
            persistArtistCheckpoint()
            return
        }
        busy = true
        error = null
        try {
            recoverQuickReviewOperation(
                previous = QuickReviewPageState(), fallback = "无法加载画师回顾，请重试。",
                onFailure = { error = it.error }
            ) {
                val preferences = quickReviewTransaction { it.preferences(accountId) }
                val batch = pager.nextBatch(runtime.engine, preferences.limit) { candidates ->
                    val keys = candidates.map { it.key }
                    val states = runtime.activityUseCases.getReadStates(
                        accountId, keys, request.readScope, request.sourceId, pager.session?.sessionId
                    )
                    keys.filterTo(mutableSetOf()) {
                        val state = states[it]
                        state?.status != RecallReadState.SKIPPED && !(preferences.filterRead && state?.hasSeenCover == true)
                    }
                }
                if (batch.isEmpty()) {
                    error = if (pager.hasMore) "这一段没有未回顾的画师，可继续查找。" else "没有更多未回顾的画师。"
                } else {
                    batches.add(batch)
                    if (batches.size > 20) {
                        val removed = batches.removeAt(0)
                        workspace.artistViewports.remove(removed.first().entryId)
                    }
                    selectBatch(batches.lastIndex)
                    persistArtistCheckpoint()
                }
            }
        } finally {
            busy = false
        }
    }
    LaunchedEffect(workspace) {
        try {
            withQuickReviewWorkspace(workspace) { quickReviewTransaction { it.preferences(accountId) } }
            if (workspace.artistBatchIndex >= 0) selectBatch(workspace.artistBatchIndex)
            else loadNext()
        } finally {
            busy = false
        }
    }
    val items = batches.getOrNull(index).orEmpty()
    val batchKey = items.firstOrNull()?.entryId
    key(batchKey) {
        val viewport = workspace.artistViewports[batchKey]
        val listState = rememberLazyListState(viewport?.first ?: 0, viewport?.second ?: 0)
        LaunchedEffect(listState, batchKey) {
            if (batchKey != null) snapshotFlow {
                listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
            }.debounce(300).collect { viewport ->
                if (workspace.artistViewports[batchKey] != viewport) {
                    workspace.artistViewports[batchKey] = viewport
                    persistArtistCheckpoint()
                }
            }
        }
        val label = runtime.registry.get(request.sourceId)?.descriptor?.name ?: "画师回顾"
        val query = request.parameter("query").orEmpty()
        ArtistRecallContent(
            settings, bottomPadding, if (query.isBlank()) label else "$label · $query", items, listState,
            busy, error, index > 0, index + 1 < batches.size || pager.hasMore || (error != null && items.isEmpty()),
            onPrevious = {
                if (!busy && index > 0) {
                    if (batchKey != null) workspace.artistViewports[batchKey] =
                        listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
                    selectBatch(index - 1)
                    scope.launch { persistArtistCheckpoint() }
                }
            },
            onNext = {
                if (!busy) {
                    if (batchKey != null) workspace.artistViewports[batchKey] =
                        listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
                    busy = true
                    scope.launch { try { loadNext() } finally { busy = false } }
                }
            },
            resolveArtist = ArtistContentResolver::resolve,
            onOpenArtist = { artist ->
                pager.session?.let { session ->
                    scope.launch {
                        runtime.activityUseCases.recordArtistVisit(
                            accountId, artist.id, artist.name, session.readScope,
                            runtime.engine.trackingContext(session, queryText = query)
                        )
                    }
                }
                onOpenArtist(artist)
            },
            onMinimize = onMinimize, onClose = onClose,
            onTogglePresentation = onTogglePresentation?.takeUnless { busy }?.let { toggle ->
                {
                    if (batchKey != null) {
                        workspace.artistViewports[batchKey] = listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
                    }
                    busy = true
                    scope.launch {
                        try {
                            persistArtistCheckpoint()
                            toggle()
                        } finally {
                            busy = false
                        }
                    }
                }
            },
            topBarTrailingSlot = topBarTrailingSlot
        )
    }
}
