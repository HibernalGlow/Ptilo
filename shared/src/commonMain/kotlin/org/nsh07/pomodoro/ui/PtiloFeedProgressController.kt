package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.compose.koinInject
import org.nsh07.pomodoro.ui.workspace.LocalWorkspaceActive
import org.nsh07.pomodoro.utils.OS
import org.nsh07.pomodoro.utils.currentOS
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.FeedProgressCheckpoint
import org.ptilo.core.domain.FeedProgressRepository
import org.ptilo.core.domain.FeedProgressResumeMode
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.currentTimeMillis

/**
 * 管理信息流阅读进度记录与恢复状态控制器。
 *
 * 核心能力：
 * 1. 视口监听：debounced 1500ms 记录断点（仅当 approxIndex >= 4 时保存）；在 dispose/pause 时立即 flush。
 * 2. 识别主锚点 (anchorWorkId) 与周边候选邻居 (neighborWorkIds)。
 * 3. 维护顶部浮动恢复胶囊条 (PtiloResumeProgressBanner) 的展示、定位中及撤销回到顶部状态；
 *    开启「每次自动恢复」（[FeedProgressResumeMode.AUTO]）后不再弹出通知，直接静默恢复进度。
 * 4. resume() 恢复：等待数据与滚动器就绪 -> 就地命中 -> 分页跨越（至多 5 页） -> 邻居降级容错 -> 触发 1.2s 高亮脉冲。
 */
@Stable
class PtiloFeedProgressController(
    val streamKey: String,
    items: List<IllustSummaryDto>,
    var onRequestMore: (() -> Unit)?,
    scrollToIndex: suspend (index: Int, offsetRatio: Float) -> Unit,
    val repository: FeedProgressRepository?,
    val accountId: Long?,
    var settings: PtiloSettings,
    private val coroutineScope: CoroutineScope,
    val currentDeviceId: String = defaultFeedDeviceId(),
    val currentDeviceLabel: String = defaultFeedDeviceLabel(),
    scrollerInitiallyBound: Boolean = true
) {
    var isScrollerBound: Boolean = scrollerInitiallyBound
        private set

    private val readiness = MutableStateFlow(items.isNotEmpty() to scrollerInitiallyBound)

    var items: List<IllustSummaryDto> = items
        set(value) {
            field = value
            readiness.value = value.isNotEmpty() to isScrollerBound
        }

    var scrollToIndex: suspend (index: Int, offsetRatio: Float) -> Unit = scrollToIndex
        set(value) {
            field = value
            isScrollerBound = true
            readiness.value = items.isNotEmpty() to true
        }

    fun bindScroller(scroller: suspend (index: Int, offsetRatio: Float) -> Unit) {
        scrollToIndex = scroller
    }

    val effectiveAccountId: Long
        get() = accountId ?: 0L

    var shouldShowBanner by mutableStateOf(false)
        private set

    var isLocating by mutableStateOf(false)
        private set

    var locatingPage by mutableIntStateOf(1)
        private set

    var targetCheckpoint by mutableStateOf<FeedProgressCheckpoint?>(null)
        private set

    var highlightWorkId by mutableStateOf<Long?>(null)
        private set

    var showUndoTop by mutableStateOf(false)
        private set

    private var locatingJob: Job? = null
    private var highlightJob: Job? = null
    private var undoJob: Job? = null
    private var saveJob: Job? = null

    private var pendingCheckpoint: FeedProgressCheckpoint? = null
    private var lastRecordedIndex = 0
    private var isUserDismissed = false
    private var hasAutoResumed = false

    fun loadInitialCheckpoint() {
        if (!settings.rememberFeedProgress) return
        if (settings.feedProgressResumeMode == FeedProgressResumeMode.MANUAL) return
        val repo = repository ?: return
        val accId = effectiveAccountId
        coroutineScope.launch {
            try {
                val cp = repo.getCheckpoint(accId, streamKey)
                targetCheckpoint = cp
                if (cp != null && cp.approxIndex >= 4 && !isUserDismissed && lastRecordedIndex == 0) {
                    when (settings.feedProgressResumeMode) {
                        FeedProgressResumeMode.AUTO -> {
                            if (!hasAutoResumed) {
                                hasAutoResumed = true
                                shouldShowBanner = false
                                resume(silent = true)
                            }
                        }
                        FeedProgressResumeMode.BANNER -> {
                            if (!PtiloNotificationDndStore.mutedForSession) {
                                shouldShowBanner = true
                            }
                        }
                        FeedProgressResumeMode.MANUAL -> Unit
                    }
                }
            } catch (_: Throwable) {
                // 读取失败静默降级，不阻断正常浏览
            }
        }
    }

    fun onViewportChanged(firstVisibleItemIndex: Int, firstVisibleItemScrollOffset: Int) {
        lastRecordedIndex = firstVisibleItemIndex

        // 用户向下滚动离开顶部时自动收起恢复胶囊
        if (firstVisibleItemIndex > 0 && shouldShowBanner) {
            shouldShowBanner = false
        }

        // 当阅读位置有效且 approxIndex >= 4 时启动防抖保存
        if (settings.rememberFeedProgress && firstVisibleItemIndex >= 4) {
            val anchor = items.getOrNull(firstVisibleItemIndex) ?: return
            val anchorWorkId = anchor.id
            val beforeNeighbors = (maxOf(0, firstVisibleItemIndex - 3) until firstVisibleItemIndex)
                .mapNotNull { items.getOrNull(it)?.id }
            val afterNeighbors = ((firstVisibleItemIndex + 1)..minOf(items.lastIndex, firstVisibleItemIndex + 3))
                .mapNotNull { items.getOrNull(it)?.id }
            val neighborWorkIds = beforeNeighbors + afterNeighbors

            val offsetRatio = (firstVisibleItemScrollOffset.toFloat() / 1000f).coerceIn(0f, 1f)

            pendingCheckpoint = FeedProgressCheckpoint(
                streamKey = streamKey,
                anchorWorkId = anchorWorkId,
                neighborWorkIds = neighborWorkIds,
                approxIndex = firstVisibleItemIndex,
                scrollOffsetRatio = offsetRatio,
                updatedAt = currentTimeMillis(),
                deviceId = currentDeviceId,
                deviceLabel = currentDeviceLabel
            )

            saveJob?.cancel()
            saveJob = coroutineScope.launch {
                delay(1500)
                flushCheckpoint()
            }
        }
    }

    suspend fun flushCheckpoint() {
        if (!settings.rememberFeedProgress) return
        val cp = pendingCheckpoint ?: return
        val repo = repository ?: return
        val accId = effectiveAccountId
        try {
            repo.saveCheckpoint(accId, cp)
        } catch (_: Throwable) {
            // 保存失败降级
        }
    }

    fun flushImmediately() {
        if (!settings.rememberFeedProgress) return
        val cp = pendingCheckpoint ?: return
        val repo = repository ?: return
        val accId = effectiveAccountId
        saveJob?.cancel()
        coroutineScope.launch {
            try {
                repo.saveCheckpoint(accId, cp)
            } catch (_: Throwable) {
                // 保存失败降级
            }
        }
    }

    fun resume(silent: Boolean = false) {
        val cp = targetCheckpoint ?: return
        shouldShowBanner = false

        locatingJob?.cancel()
        locatingJob = coroutineScope.launch {
            try {
                // 本地热榜等异步列表在打开初期可能尚未载入首屏数据或尚未挂载列表状态，等待其就绪再定位
                if (items.isEmpty() || !isScrollerBound) {
                    withTimeoutOrNull(4_000) {
                        readiness.first { (hasItems, bound) -> hasItems && bound }
                    }
                }
                if (items.isEmpty()) {
                    isLocating = false
                    return@launch
                }

                var targetIndex = items.indexOfFirst { it.id == cp.anchorWorkId }
                var matchedWorkId = cp.anchorWorkId

                // 若当前列表中未包含主锚点，且有分页加载回调，至多翻页 5 次寻找
                if (targetIndex == -1 && onRequestMore != null) {
                    if (!silent) isLocating = true
                    for (page in 1..5) {
                        locatingPage = page
                        val prevSize = items.size
                        onRequestMore?.invoke()

                        var waited = 0
                        while (items.size <= prevSize && waited < 2000) {
                            delay(100)
                            waited += 100
                        }

                        targetIndex = items.indexOfFirst { it.id == cp.anchorWorkId }
                        if (targetIndex != -1) break
                        if (items.size <= prevSize) break
                    }
                }

                // 若仍未命中主锚点，按顺序回退到邻居列表中最近的一项
                if (targetIndex == -1 && cp.neighborWorkIds.isNotEmpty()) {
                    for (neighborId in cp.neighborWorkIds) {
                        val nIdx = items.indexOfFirst { it.id == neighborId }
                        if (nIdx != -1) {
                            targetIndex = nIdx
                            matchedWorkId = neighborId
                            break
                        }
                    }
                }

                // 仍未命中时，按保存的大致索引兜底
                if (targetIndex == -1) {
                    targetIndex = cp.approxIndex.coerceAtMost(items.lastIndex.coerceAtLeast(0))
                    matchedWorkId = items.getOrNull(targetIndex)?.id ?: cp.anchorWorkId
                }

                isLocating = false

                // 滚动至目标位置
                if (targetIndex in items.indices) {
                    scrollToIndex(targetIndex, cp.scrollOffsetRatio)
                }

                // 触发 1.2 秒高亮脉冲
                highlightWorkId = matchedWorkId
                highlightJob?.cancel()
                highlightJob = coroutineScope.launch {
                    delay(1200)
                    if (highlightWorkId == matchedWorkId) {
                        highlightWorkId = null
                    }
                }

                // 非静默模式下提供 3 秒回到顶部撤销入口；自动恢复模式不弹出通知
                if (!silent) {
                    showUndoTop = true
                    undoJob?.cancel()
                    undoJob = coroutineScope.launch {
                        delay(3000)
                        showUndoTop = false
                    }
                } else {
                    showUndoTop = false
                }
            } catch (e: CancellationException) {
                isLocating = false
                throw e
            } catch (_: Throwable) {
                isLocating = false
            }
        }
    }

    /**
     * 一键开启「每次自动恢复」：持久化切换为 [FeedProgressResumeMode.AUTO]，
     * 后续不再弹出通知，并立即静默恢复本次阅读进度。
     */
    fun enableAutoResume(onUpdateSettings: ((PtiloSettings) -> Unit)?) {
        val updated = settings.copy(
            browsing = settings.browsing.copy(feedProgressResumeMode = FeedProgressResumeMode.AUTO)
        )
        settings = updated
        onUpdateSettings?.invoke(updated)
        hasAutoResumed = true
        shouldShowBanner = false
        showUndoTop = false
        undoJob?.cancel()
        resume(silent = true)
    }

    fun cancelLocating() {
        locatingJob?.cancel()
        isLocating = false
    }

    fun undoToTop() {
        showUndoTop = false
        undoJob?.cancel()
        coroutineScope.launch {
            try {
                scrollToIndex(0, 0f)
            } catch (_: Throwable) {
                // 忽略
            }
        }
    }

    fun dismissBanner() {
        isUserDismissed = true
        shouldShowBanner = false
    }

    fun muteForSession() {
        PtiloNotificationDndStore.muteForSession()
        isUserDismissed = true
        shouldShowBanner = false
        showUndoTop = false
        undoJob?.cancel()
    }

    fun dismissUndo() {
        showUndoTop = false
        undoJob?.cancel()
    }
}

internal fun defaultFeedDeviceLabel(): String = when (currentOS) {
    OS.ANDROID -> "Android"
    OS.MACOS -> "Mac"
    OS.WINDOWS -> "Windows"
    OS.LINUX -> "Linux"
}

internal fun defaultFeedDeviceId(): String = "${currentOS.name.lowercase()}-client"

internal fun formatFeedRelativeTime(updatedAt: Long, now: Long = currentTimeMillis()): String {
    val diff = maxOf(0L, now - updatedAt)
    val minutes = diff / (60 * 1000L)
    val hours = diff / (60 * 60 * 1000L)
    val days = diff / (24 * 60 * 60 * 1000L)
    return when {
        minutes < 1 -> "刚刚"
        minutes < 60 -> "$minutes 分钟前"
        hours < 24 -> "$hours 小时前"
        else -> "$days 天前"
    }
}

@Composable
fun rememberPtiloFeedProgressController(
    streamKey: String,
    items: List<IllustSummaryDto>,
    onRequestMore: (() -> Unit)? = null,
    scrollToIndex: (suspend (index: Int, offsetRatio: Float) -> Unit)? = null,
    repository: FeedProgressRepository? = null,
    accountId: Long? = null,
    settings: PtiloSettings,
    active: Boolean = LocalWorkspaceActive.current
): PtiloFeedProgressController {
    val scope = rememberCoroutineScope()
    val repo = if (repository != null) repository else koinInject<FeedProgressRepository>()
    val resolvedAccountId = if (accountId != null) accountId else (koinInject<AccountRepository>().getActiveAccount()?.userId ?: 0L)
    val controller = remember(streamKey, resolvedAccountId) {
        PtiloFeedProgressController(
            streamKey = streamKey,
            items = items,
            onRequestMore = onRequestMore,
            scrollToIndex = scrollToIndex ?: { _, _ -> },
            repository = repo,
            accountId = resolvedAccountId,
            settings = settings,
            coroutineScope = scope,
            scrollerInitiallyBound = scrollToIndex != null
        )
    }

    controller.items = items
    controller.onRequestMore = onRequestMore
    controller.settings = settings
    // Feed layouts bind the real lazy-state scroller in their own effect.
    // Do not replace that binding with the composable's default no-op on every
    // recomposition (the resume banner itself recomposes when it is clicked).
    if (scrollToIndex != null) {
        controller.bindScroller(scrollToIndex)
    }

    LaunchedEffect(streamKey, resolvedAccountId, active) {
        if (active) {
            controller.loadInitialCheckpoint()
        }
    }

    val notificationCenter = org.nsh07.pomodoro.ui.notification.LocalNotificationCenter.current
        ?: LocalPulseHubHost.current?.notificationCenter
    DisposableEffect(controller, notificationCenter, active) {
        if (active) {
            notificationCenter?.registerProgressController(controller)
        } else {
            notificationCenter?.unregisterProgressController(controller)
        }
        onDispose {
            notificationCenter?.unregisterProgressController(controller)
            controller.flushImmediately()
        }
    }

    return controller
}
