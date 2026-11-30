package org.nsh07.pomodoro.ui.workspace

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.nsh07.pomodoro.ui.source.PtiloArtworkItem
import org.nsh07.pomodoro.ui.source.SharedAuthorRef
import org.nsh07.pomodoro.ui.source.toPtiloArtworkItem
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.MediaKey
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import org.ptilo.core.domain.recall.RecallSessionRequest

/**
 * 借鉴 Android 17 AOSP BubbleBarView 的三态视觉模型：
 * - [STASHED]: 收缩成小把手，最小化屏幕占用
 * - [COLLAPSED]: 收纳堆叠态，最多展示 2 个头像 + 计数
 * - [EXPANDED]: 横向展开最多 5 个可见气泡 + 溢出入口
 */
enum class BubbleBarVisualState {
    STASHED,
    COLLAPSED,
    EXPANDED
}

/**
 * 气泡窗口的三态呈现模型（参考 Android 17 Bubbles）：
 * - [COLLAPSED]: 收起态，退回主界面，气泡缩成小图标/胶囊
 * - [FLOATING]: 悬浮台（中间态），多气泡工具条与大圆角悬浮窗口共存，支持原地切窗
 * - [FULLSCREEN]: 独占全屏态，沉浸铺满内容区
 */
enum class WorkspaceWindowMode {
    COLLAPSED,
    FLOATING,
    FULLSCREEN
}

enum class WorkspaceKind {
    ARTIST,
    NOVEL,
    NOVEL_SERIES,
    SPECIAL_PANEL
}

enum class SpecialPanelKind(val title: String, val subtitle: String) {
    RECOMMENDED_ARTISTS("推荐画师", "按创作者分组预览作品"),
    QUICK_REVIEW("快速回顾", "补看关注更新与收藏历史"),
    SEARCH("搜索", "插画、画师与小说搜索"),
    LOCAL_RANKING("本地热度榜", "按搜索预设持续采集与排序"),
    SETTINGS("设置", "外观、网络、导航与同步偏好")
}

data class WorkspacePresentationState(
    val style: DetailPresentationStyle = DetailPresentationStyle.SIDE_PANEL,
    val sidebarSide: DetailSidebarSide = DetailSidebarSide.RIGHT,
    val sidebarPinned: Boolean = true,
    val sidebarWidthDp: Int? = null
)

data class ArtistWorkspace(
    val workspaceId: String,
    val artistId: Long,
    val artistName: String,
    val avatarUrl: String = "",
    val authorRef: SharedAuthorRef? = null,
    val artworkTabs: List<IllustSummaryDto> = emptyList(),
    val activeWorkId: Long? = null,
    val artworkItemTabs: List<PtiloArtworkItem> = emptyList(),
    val activeArtworkKey: MediaKey? = null,
    val activeNovel: NovelSummaryDto? = null,
    val activeArtistTab: Int = 0,
    val presentationState: WorkspacePresentationState = WorkspacePresentationState(),
    val lastUsedAt: Long = 0L,
    val dormant: Boolean = false,
    val backgroundLoading: Boolean = false,
    val kind: WorkspaceKind = WorkspaceKind.ARTIST,
    val novelId: Long? = null,
    val novelTitle: String = "",
    val novelCoverUrl: String = "",
    val novelAccountId: Long? = null,
    val novelProgress: Float = 0f,
    val novelMarkerPage: Int? = null,
    val novelSeriesId: Long? = null,
    val novelSeriesTitle: String = "",
    val novelSeriesCoverUrl: String = "",
    val novelSeriesChapterCount: Int = 0,
    val specialPanelKind: SpecialPanelKind? = null,
    val recommendedSeedUsers: List<UserSummaryDto> = emptyList(),
    val recommendedSeedCursor: String? = null,
    val recallSessionRequest: RecallSessionRequest? = null,
    // Special panels keep their own selection instead of opening a detail behind the bubble.
    val specialPanelDetail: SpecialPanelDetail? = null,
    val specialPanelDetailHistory: List<SpecialPanelDetail> = emptyList(),
    val hasLocalPresentation: Boolean = false,
    val preferredWindowMode: WorkspaceWindowMode = WorkspaceWindowMode.FULLSCREEN,
    val pinnedAsBubble: Boolean = false
) {
    val resolvedAuthorRef: SharedAuthorRef?
        get() = authorRef ?: if (artistId > 0L) SharedAuthorRef.pixiv(artistId, artistName, avatarUrl) else null

    val activeWork: IllustSummaryDto?
        get() = artworkTabs.firstOrNull { it.id == activeWorkId } ?: artworkTabs.firstOrNull()

    val activeArtwork: PtiloArtworkItem?
        get() = artworkItemTabs.firstOrNull { it.key == activeArtworkKey }
            ?: artworkItemTabs.firstOrNull()
            ?: activeWork?.toPtiloArtworkItem()

    val specialPanelWork: IllustSummaryDto?
        get() = (specialPanelDetail as? SpecialPanelDetail.Illust)?.work

    val specialPanelArtwork: PtiloArtworkItem?
        get() = (specialPanelDetail as? SpecialPanelDetail.Illust)?.item

    val specialPanelNovel: NovelSummaryDto?
        get() = (specialPanelDetail as? SpecialPanelDetail.Novel)?.work

    /** 当前气泡内是否叠着一层“作品详情”，返回键应先关掉它而不是直接离开气泡。 */
    val hasOpenLocalDetail: Boolean
        get() = when (kind) {
            WorkspaceKind.SPECIAL_PANEL -> specialPanelDetail != null
            WorkspaceKind.ARTIST -> activeArtwork != null || activeWork != null || activeNovel != null
            WorkspaceKind.NOVEL_SERIES -> activeNovel != null
            WorkspaceKind.NOVEL -> false
        }

    val displayTitle: String
        get() = when (kind) {
            WorkspaceKind.NOVEL -> novelTitle.ifBlank { if (novelId != null) "小说 #$novelId" else "本地小说" }
            WorkspaceKind.NOVEL_SERIES -> novelSeriesTitle.ifBlank { if (novelSeriesId != null) "小说系列 #$novelSeriesId" else "小说系列" }
            WorkspaceKind.SPECIAL_PANEL -> specialPanelKind?.title ?: "特殊界面"
            WorkspaceKind.ARTIST -> artistName.ifBlank { authorRef?.name?.ifBlank { null } ?: "画师 #$artistId" }
        }
}

/**
 * Ptilo 画师工作区与气泡栏状态管理器。
 *
 * 设计要点（借鉴 AOSP BubbleBarController 与 WindowManager Shell 职责分离）：
 * 1. 每个工作区拥有独立 [ArtistWorkspace.workspaceId]，同一画师多次打开互不串状态。
 * 2. 每个工作区独立持有 [ArtistWorkspace.presentationState] 与 [ArtistWorkspace.artworkTabs]，
 *    切换气泡仅切换宿主工作区，不覆盖各自详情呈现模式。
 * 3. 收起气泡栏（[setBarState]）与返回主 Feed（[collapseToFeed]）只改变视觉容器，不销毁工作区；
 *    非休眠工作区在后台保持存活，允许继续加载并完整保留页面状态与缓存。
 * 4. 仅在活跃数量超过 [LRU_ACTIVE_LIMIT]、估算缓存预算超限或堆内存占用过高时，
 *    通过 [computeDormantWorkspaceIds] 将最久未用的后台实例标记为 [ArtistWorkspace.dormant] 回收，
 *    再次切回时自动唤醒。
 */
@Stable
class WorkspaceManager(
    initialWorkspaces: List<ArtistWorkspace> = emptyList(),
    initialSelectedId: String? = null,
    private val retentionConfig: WorkspaceRetentionConfig = WorkspaceRetentionConfig(),
    private val memorySnapshotProvider: () -> WorkspaceMemorySnapshot? = { readPlatformMemorySnapshot() }
) {
    companion object {
        const val MAX_VISIBLE_EXPANDED = 5
        const val MAX_VISIBLE_COLLAPSED = 2
        const val LRU_ACTIVE_LIMIT = 6
    }

    private var seq = 1L
    private var tick = 1L
    internal val reviewSessions = mutableStateMapOf<String, org.nsh07.pomodoro.ui.quickreview.QuickReviewWorkspaceSession>()
    private val usageById = mutableMapOf<String, WorkspaceResourceUsage>()

    // 只记录本次前台导航路径；后台保留的气泡不等于返回目标。
    private val workspaceBackStack = mutableListOf<String>()

    val workspaces = mutableStateListOf<ArtistWorkspace>().apply {
        addAll(initialWorkspaces)
        seq = (size + 1).toLong()
        tick = (maxOfOrNull { it.lastUsedAt } ?: 0L) + 1L
    }

    var selectedWorkspaceId by mutableStateOf(initialSelectedId)
        private set

    var windowMode by mutableStateOf(
        if (initialSelectedId != null) {
            initialWorkspaces.firstOrNull { it.workspaceId == initialSelectedId }?.preferredWindowMode
                ?.takeIf { it != WorkspaceWindowMode.COLLAPSED }
                ?: WorkspaceWindowMode.FULLSCREEN
        } else {
            WorkspaceWindowMode.COLLAPSED
        }
    )
        private set

    val isWorkspaceFocused: Boolean
        get() = windowMode != WorkspaceWindowMode.COLLAPSED && selectedWorkspaceId != null

    var barState by mutableStateOf(BubbleBarVisualState.COLLAPSED)
        private set

    var overflowOpen by mutableStateOf(false)
        private set

    var lastWakeupMessage by mutableStateOf<String?>(null)
        private set

    var lastTick by mutableLongStateOf(tick)
        private set

    val activeWorkspace: ArtistWorkspace?
        get() = selectedWorkspaceId?.let { id -> workspaces.firstOrNull { it.workspaceId == id } }

    fun visibleCollapsedBubbles(): List<ArtistWorkspace> =
        workspaces.take(MAX_VISIBLE_COLLAPSED)

    fun visibleExpandedBubbles(): List<ArtistWorkspace> =
        workspaces.take(MAX_VISIBLE_EXPANDED)

    fun overflowWorkspaces(): List<ArtistWorkspace> =
        if (workspaces.size > MAX_VISIBLE_EXPANDED) workspaces.drop(MAX_VISIBLE_EXPANDED) else emptyList()

    /** 跨图源强类型打开画师气泡（方案 B · B3），支持 Pixiv 与任意 Booru 站点作者。 */
    fun openArtist(
        authorRef: SharedAuthorRef,
        defaultPresentation: WorkspacePresentationState = WorkspacePresentationState(),
        forceNew: Boolean = false,
        focus: Boolean = true,
        initialWindowMode: WorkspaceWindowMode? = null
    ): ArtistWorkspace {
        val targetMode = activeFocusWindowMode(initialWindowMode)
        val targetCanonical = authorRef.canonicalKey()
        if (!forceNew) {
            val existing = workspaces.firstOrNull {
                it.kind == WorkspaceKind.ARTIST && it.resolvedAuthorRef?.canonicalKey() == targetCanonical
            }
            if (existing != null) {
                if (initialWindowMode != null && initialWindowMode != WorkspaceWindowMode.COLLAPSED) {
                    val idx = workspaces.indexOfFirst { it.workspaceId == existing.workspaceId }
                    if (idx >= 0) {
                        workspaces[idx] = workspaces[idx].copy(preferredWindowMode = initialWindowMode)
                    }
                }
                if (focus) {
                    selectWorkspace(existing.workspaceId, collapseBar = true)
                    return activeWorkspace ?: existing
                }
                wakeInBackground(existing.workspaceId)
                return workspaces.first { it.workspaceId == existing.workspaceId }
            }
        }
        val id = "ws-${seq++}"
        val now = ++tick
        lastTick = now
        val created = ArtistWorkspace(
            workspaceId = id,
            artistId = authorRef.pixivUserIdOrNull() ?: 0L,
            artistName = authorRef.name,
            avatarUrl = authorRef.avatarUrl,
            authorRef = authorRef,
            presentationState = defaultPresentation,
            lastUsedAt = now,
            dormant = false,
            kind = WorkspaceKind.ARTIST,
            preferredWindowMode = targetMode
        )
        workspaces.add(0, created)
        if (focus) {
            recordWorkspaceSelection(id)
            selectedWorkspaceId = id
            windowMode = targetMode
            barState = BubbleBarVisualState.COLLAPSED
            overflowOpen = false
        }
        recomputeLruDormancy(protectedId = if (focus) id else selectedWorkspaceId)
        return workspaces.first { it.workspaceId == id }
    }

    /** Pixiv 兼容重载：保留既有 `Long` 调用点零改动。 */
    fun openArtist(
        artistId: Long,
        artistName: String,
        avatarUrl: String = "",
        defaultPresentation: WorkspacePresentationState = WorkspacePresentationState(),
        forceNew: Boolean = false,
        focus: Boolean = true,
        initialWindowMode: WorkspaceWindowMode? = null
    ): ArtistWorkspace = openArtist(
        authorRef = SharedAuthorRef.pixiv(artistId, artistName, avatarUrl),
        defaultPresentation = defaultPresentation,
        forceNew = forceNew,
        focus = focus,
        initialWindowMode = initialWindowMode
    )

    fun openNovel(
        novelId: Long?,
        novelTitle: String = "",
        coverUrl: String = "",
        accountId: Long? = null,
        progress: Float = 0f,
        markerPage: Int? = null,
        focus: Boolean = true,
        initialWindowMode: WorkspaceWindowMode? = null,
        pinnedAsBubble: Boolean = !focus
    ): ArtistWorkspace {
        val targetMode = activeFocusWindowMode(initialWindowMode)
        val existing = workspaces.firstOrNull {
            it.kind == WorkspaceKind.NOVEL && it.novelId == novelId && it.novelAccountId == accountId
        }
        if (existing != null) {
            val idx = workspaces.indexOfFirst { it.workspaceId == existing.workspaceId }
            if (idx >= 0) {
                var updated = workspaces[idx]
                if (markerPage != null) {
                    updated = updated.copy(novelMarkerPage = markerPage)
                }
                if (initialWindowMode != null && initialWindowMode != WorkspaceWindowMode.COLLAPSED) {
                    updated = updated.copy(preferredWindowMode = initialWindowMode)
                }
                if (pinnedAsBubble && !updated.pinnedAsBubble) {
                    updated = updated.copy(pinnedAsBubble = true)
                }
                workspaces[idx] = updated
            }
            if (focus) {
                selectWorkspace(existing.workspaceId, collapseBar = true)
                return activeWorkspace ?: existing
            }
            wakeInBackground(existing.workspaceId)
            return workspaces.first { it.workspaceId == existing.workspaceId }
        }
        val id = "ws-${seq++}"
        val now = ++tick
        lastTick = now
        val created = ArtistWorkspace(
            workspaceId = id,
            artistId = 0L,
            artistName = "",
            lastUsedAt = now,
            dormant = false,
            kind = WorkspaceKind.NOVEL,
            novelId = novelId,
            novelTitle = novelTitle,
            novelCoverUrl = coverUrl,
            novelAccountId = accountId,
            novelProgress = progress.coerceIn(0f, 1f),
            novelMarkerPage = markerPage,
            preferredWindowMode = targetMode,
            pinnedAsBubble = pinnedAsBubble
        )
        workspaces.add(0, created)
        if (focus) {
            recordWorkspaceSelection(id)
            selectedWorkspaceId = id
            windowMode = targetMode
            barState = BubbleBarVisualState.COLLAPSED
            overflowOpen = false
        }
        recomputeLruDormancy(protectedId = if (focus) id else selectedWorkspaceId)
        return workspaces.first { it.workspaceId == id }
    }

    fun openNovelSeries(
        seriesId: Long,
        seriesTitle: String = "",
        coverUrl: String = "",
        focus: Boolean = true,
        initialWindowMode: WorkspaceWindowMode? = WorkspaceWindowMode.FLOATING
    ): ArtistWorkspace {
        val targetMode = initialWindowMode?.takeIf { it != WorkspaceWindowMode.COLLAPSED } ?: WorkspaceWindowMode.FLOATING
        val existing = workspaces.firstOrNull {
            it.kind == WorkspaceKind.NOVEL_SERIES && it.novelSeriesId == seriesId
        }
        if (existing != null) {
            val idx = workspaces.indexOfFirst { it.workspaceId == existing.workspaceId }
            if (idx >= 0) {
                val cur = workspaces[idx]
                workspaces[idx] = cur.copy(
                    novelSeriesTitle = seriesTitle.ifBlank { cur.novelSeriesTitle },
                    novelSeriesCoverUrl = coverUrl.ifBlank { cur.novelSeriesCoverUrl },
                    preferredWindowMode = targetMode
                )
            }
            if (focus) {
                selectWorkspace(existing.workspaceId, collapseBar = true)
                return activeWorkspace ?: existing
            }
            wakeInBackground(existing.workspaceId)
            return workspaces.first { it.workspaceId == existing.workspaceId }
        }
        val id = "ws-${seq++}"
        val now = ++tick
        lastTick = now
        val created = ArtistWorkspace(
            workspaceId = id,
            artistId = 0L,
            artistName = "",
            lastUsedAt = now,
            dormant = false,
            kind = WorkspaceKind.NOVEL_SERIES,
            novelSeriesId = seriesId,
            novelSeriesTitle = seriesTitle,
            novelSeriesCoverUrl = coverUrl,
            preferredWindowMode = targetMode
        )
        workspaces.add(0, created)
        if (focus) {
            recordWorkspaceSelection(id)
            selectedWorkspaceId = id
            windowMode = targetMode
            barState = BubbleBarVisualState.COLLAPSED
            overflowOpen = false
        }
        recomputeLruDormancy(protectedId = if (focus) id else selectedWorkspaceId)
        return workspaces.first { it.workspaceId == id }
    }

    fun updateNovelSeriesMeta(
        workspaceId: String,
        title: String,
        coverUrl: String = "",
        chapterCount: Int = 0,
        artistId: Long = 0L,
        artistName: String = ""
    ) {
        val idx = workspaces.indexOfFirst { it.workspaceId == workspaceId }
        if (idx < 0) return
        val ws = workspaces[idx]
        if (ws.kind != WorkspaceKind.NOVEL_SERIES) return
        val nextTitle = title.ifBlank { ws.novelSeriesTitle }
        val nextCover = coverUrl.ifBlank { ws.novelSeriesCoverUrl }
        val nextCount = if (chapterCount > 0) chapterCount else ws.novelSeriesChapterCount
        val nextArtistId = if (artistId > 0L) artistId else ws.artistId
        val nextArtistName = artistName.ifBlank { ws.artistName }
        if (ws.novelSeriesTitle != nextTitle || ws.novelSeriesCoverUrl != nextCover ||
            ws.novelSeriesChapterCount != nextCount || ws.artistId != nextArtistId || ws.artistName != nextArtistName
        ) {
            workspaces[idx] = ws.copy(
                novelSeriesTitle = nextTitle,
                novelSeriesCoverUrl = nextCover,
                novelSeriesChapterCount = nextCount,
                artistId = nextArtistId,
                artistName = nextArtistName
            )
        }
    }

    fun openSpecialPanel(
        panelKind: SpecialPanelKind,
        singleInstance: Boolean = true,
        seedUsers: List<UserSummaryDto> = emptyList(),
        seedCursor: String? = null,
        recallSessionRequest: RecallSessionRequest? = null,
        focus: Boolean = true,
        initialWindowMode: WorkspaceWindowMode? = null
    ): ArtistWorkspace {
        val targetMode = activeFocusWindowMode(initialWindowMode)
        if (singleInstance) {
            val existingIdx = workspaces.indexOfFirst {
                it.kind == WorkspaceKind.SPECIAL_PANEL && it.specialPanelKind == panelKind
            }
            if (existingIdx >= 0) {
                val existing = workspaces[existingIdx]
                var updated = existing
                if (seedUsers.isNotEmpty() && existing.recommendedSeedUsers.isEmpty()) {
                    updated = updated.copy(
                        recommendedSeedUsers = seedUsers,
                        recommendedSeedCursor = seedCursor,
                        recallSessionRequest = recallSessionRequest ?: existing.recallSessionRequest
                    )
                } else if (recallSessionRequest != null && existing.recallSessionRequest != recallSessionRequest) {
                    updated = updated.copy(recallSessionRequest = recallSessionRequest)
                }
                if (initialWindowMode != null && initialWindowMode != WorkspaceWindowMode.COLLAPSED) {
                    updated = updated.copy(preferredWindowMode = initialWindowMode)
                }
                if (updated != existing) {
                    workspaces[existingIdx] = updated
                }
                if (focus) {
                    selectWorkspace(existing.workspaceId, collapseBar = true)
                    return activeWorkspace ?: workspaces[existingIdx]
                }
                wakeInBackground(existing.workspaceId)
                return workspaces.first { it.workspaceId == existing.workspaceId }
            }
        }
        val id = "ws-${seq++}"
        val now = ++tick
        lastTick = now
        val created = ArtistWorkspace(
            workspaceId = id,
            artistId = 0L,
            artistName = "",
            lastUsedAt = now,
            dormant = false,
            kind = WorkspaceKind.SPECIAL_PANEL,
            specialPanelKind = panelKind,
            recommendedSeedUsers = seedUsers,
            recommendedSeedCursor = seedCursor,
            recallSessionRequest = recallSessionRequest,
            preferredWindowMode = targetMode
        )
        workspaces.add(0, created)
        if (focus) {
            recordWorkspaceSelection(id)
            selectedWorkspaceId = id
            windowMode = targetMode
            barState = BubbleBarVisualState.COLLAPSED
            overflowOpen = false
        }
        recomputeLruDormancy(protectedId = if (focus) id else selectedWorkspaceId)
        return workspaces.first { it.workspaceId == id }
    }

    fun openSpecialPanelWork(workspaceId: String, illust: IllustSummaryDto, pushHistory: Boolean = false, preserveHistory: Boolean = false) =
        openSpecialPanelDetail(workspaceId, SpecialPanelDetail.Illust(illust), pushHistory, preserveHistory)

    fun openSpecialPanelArtwork(workspaceId: String, item: PtiloArtworkItem, pushHistory: Boolean = false, preserveHistory: Boolean = false) =
        openSpecialPanelDetail(workspaceId, SpecialPanelDetail.Illust(item.toIllustSummaryDto(), item), pushHistory, preserveHistory)

    fun openSpecialPanelNovel(workspaceId: String, novel: NovelSummaryDto, pushHistory: Boolean = false, preserveHistory: Boolean = false) =
        openSpecialPanelDetail(workspaceId, SpecialPanelDetail.Novel(novel), pushHistory, preserveHistory)

    private fun openSpecialPanelDetail(workspaceId: String, detail: SpecialPanelDetail, pushHistory: Boolean, preserveHistory: Boolean) {
        val index = workspaces.indexOfFirst { it.workspaceId == workspaceId }
        if (index < 0) return
        val current = workspaces[index]
        val prev = current.specialPanelDetail
        val nextHistory = when {
            preserveHistory -> current.specialPanelDetailHistory
            pushHistory && prev != null && !isSameSpecialPanelDetail(prev, detail) -> current.specialPanelDetailHistory + prev
            pushHistory -> current.specialPanelDetailHistory
            else -> emptyList()
        }
        workspaces[index] = current.copy(
            specialPanelDetail = detail,
            specialPanelDetailHistory = nextHistory,
            lastUsedAt = ++tick,
            dormant = false
        )
    }

    fun popSpecialPanelDetail(workspaceId: String): Boolean {
        val index = workspaces.indexOfFirst { it.workspaceId == workspaceId }
        if (index < 0) return false
        val current = workspaces[index]
        if (current.specialPanelDetailHistory.isNotEmpty()) {
            workspaces[index] = current.copy(
                specialPanelDetail = current.specialPanelDetailHistory.last(),
                specialPanelDetailHistory = current.specialPanelDetailHistory.dropLast(1)
            )
            return true
        }
        if (current.specialPanelDetail != null) {
            workspaces[index] = current.copy(specialPanelDetail = null, specialPanelDetailHistory = emptyList())
            return true
        }
        return false
    }

    fun closeSpecialPanelWork(workspaceId: String) {
        val index = workspaces.indexOfFirst { it.workspaceId == workspaceId }
        if (index >= 0) workspaces[index] = workspaces[index].copy(specialPanelDetail = null, specialPanelDetailHistory = emptyList())
    }

    private fun isSameSpecialPanelDetail(a: SpecialPanelDetail, b: SpecialPanelDetail): Boolean = when {
        a is SpecialPanelDetail.Illust && b is SpecialPanelDetail.Illust -> a.item.key == b.item.key
        a is SpecialPanelDetail.Novel && b is SpecialPanelDetail.Novel -> a.work.id == b.work.id
        else -> false
    }

    fun updateNovelProgress(novelId: Long?, accountId: Long?, progress: Float) {
        val clamped = progress.coerceIn(0f, 1f)
        for (i in workspaces.indices) {
            val ws = workspaces[i]
            if (ws.kind == WorkspaceKind.NOVEL && ws.novelId == novelId && ws.novelAccountId == accountId) {
                if (kotlin.math.abs(ws.novelProgress - clamped) >= 0.005f) {
                    workspaces[i] = ws.copy(novelProgress = clamped)
                }
            }
        }
    }

    fun updateNovelMeta(novelId: Long?, accountId: Long?, title: String, coverUrl: String = "") {
        for (i in workspaces.indices) {
            val ws = workspaces[i]
            if (ws.kind == WorkspaceKind.NOVEL && ws.novelId == novelId && ws.novelAccountId == accountId) {
                val nextTitle = title.ifBlank { ws.novelTitle }
                val nextCover = coverUrl.ifBlank { ws.novelCoverUrl }
                if (ws.novelTitle != nextTitle || ws.novelCoverUrl != nextCover) {
                    workspaces[i] = ws.copy(novelTitle = nextTitle, novelCoverUrl = nextCover)
                }
            }
        }
    }

    fun selectWorkspace(
        workspaceId: String,
        collapseBar: Boolean = false,
        recordCurrentInBackStack: Boolean = true
    ) {
        val index = workspaces.indexOfFirst { it.workspaceId == workspaceId }
        if (index < 0) return
        val current = workspaces[index]
        val wasDormant = current.dormant
        val now = ++tick
        lastTick = now
        workspaces[index] = current.copy(lastUsedAt = now, dormant = false)
        if (recordCurrentInBackStack) {
            recordWorkspaceSelection(workspaceId)
        } else {
            workspaceBackStack.remove(workspaceId)
            workspaceBackStack.add(workspaceId)
        }
        selectedWorkspaceId = workspaceId
        windowMode = current.preferredWindowMode.takeIf { it != WorkspaceWindowMode.COLLAPSED } ?: WorkspaceWindowMode.FULLSCREEN
        overflowOpen = false
        if (collapseBar) {
            barState = BubbleBarVisualState.COLLAPSED
        }
        recomputeLruDormancy()
        lastWakeupMessage = if (wasDormant) "已从后台休眠恢复 ${current.displayTitle}" else null
    }

    @JvmName("applyWindowMode")
    fun setWindowMode(mode: WorkspaceWindowMode) {
        if (mode == WorkspaceWindowMode.COLLAPSED) {
            collapseToFeed()
            return
        }
        val targetId = selectedWorkspaceId ?: workspaces.firstOrNull()?.workspaceId ?: return
        if (!isWorkspaceFocused) {
            selectWorkspace(targetId, collapseBar = true)
        }
        windowMode = mode
        val idx = workspaces.indexOfFirst { it.workspaceId == targetId }
        if (idx >= 0) {
            workspaces[idx] = workspaces[idx].copy(preferredWindowMode = mode)
        }
        overflowOpen = false
        barState = BubbleBarVisualState.COLLAPSED
    }

    fun toggleFloatingMode() {
        when (windowMode) {
            WorkspaceWindowMode.FLOATING -> setWindowMode(WorkspaceWindowMode.FULLSCREEN)
            WorkspaceWindowMode.FULLSCREEN -> setWindowMode(WorkspaceWindowMode.FLOATING)
            WorkspaceWindowMode.COLLAPSED -> setWindowMode(WorkspaceWindowMode.FLOATING)
        }
    }

    private fun activeFocusWindowMode(preferred: WorkspaceWindowMode? = null): WorkspaceWindowMode {
        if (preferred != null && preferred != WorkspaceWindowMode.COLLAPSED) {
            return preferred
        }
        return if (windowMode == WorkspaceWindowMode.FLOATING) WorkspaceWindowMode.FLOATING
        else WorkspaceWindowMode.FULLSCREEN
    }

    fun collapseToFeed() {
        workspaceBackStack.clear()
        windowMode = WorkspaceWindowMode.COLLAPSED
        overflowOpen = false
        if (barState == BubbleBarVisualState.EXPANDED) {
            barState = BubbleBarVisualState.COLLAPSED
        }
    }

    /**
     * 气泡内的逐级返回：作品详情 → 当前气泡页 → 上一层打开它的气泡页 → 主信息流。
     *
     * 详情是气泡内部的一层，不属于“打开气泡之前”的界面；因此返回时先关闭详情并保留当前工作区。
     * 若当前气泡本身没有可关闭的详情，且它是从另一个工作区（如快速回顾、搜索、另一位画师）跳转打开的，
     * 则先退回上一层工作区，只有回到前台导航栈底时才收起回主信息流。
     */
    /** 主动将当前小说收起到气泡栏并回到上一层页面。 */
    fun pinWorkspaceAsBubble(workspaceId: String) {
        val idx = workspaces.indexOfFirst { it.workspaceId == workspaceId }
        if (idx >= 0 && !workspaces[idx].pinnedAsBubble) {
            workspaces[idx] = workspaces[idx].copy(pinnedAsBubble = true)
        }
        if (selectedWorkspaceId == workspaceId && isWorkspaceFocused) {
            navigateBackInWorkspace()
        }
    }

    fun navigateBackInWorkspace() {
        val ws = activeWorkspace
        if (ws != null && closeBalloonLocalDetail(ws)) return
        // 普通进入的小说阅读器未主动挂入气泡时，返回应直接关闭退出而非自动滞留为气泡。
        if (ws != null && ws.kind == WorkspaceKind.NOVEL && !ws.pinnedAsBubble) {
            dismissWorkspace(ws.workspaceId)
            return
        }
        workspaceBackStack.removeAll { id -> workspaces.none { it.workspaceId == id } }
        if (ws != null) {
            workspaceBackStack.remove(ws.workspaceId)
        }
        val previousId = workspaceBackStack.lastOrNull()
        if (previousId != null) {
            selectWorkspace(previousId, collapseBar = true, recordCurrentInBackStack = false)
            return
        }
        collapseToFeed()
    }

    private fun closeBalloonLocalDetail(ws: ArtistWorkspace): Boolean = when (ws.kind) {
        WorkspaceKind.SPECIAL_PANEL -> popSpecialPanelDetail(ws.workspaceId)
        WorkspaceKind.ARTIST -> {
            if (ws.activeNovel != null) {
                closeNovelInWorkspace(ws.workspaceId)
                true
            } else {
                val workId = ws.activeWorkId ?: ws.activeWork?.id
                if (workId != null) closeArtworkTab(ws.workspaceId, workId)
                workId != null
            }
        }
        WorkspaceKind.NOVEL_SERIES -> {
            if (ws.activeNovel != null) {
                closeNovelInWorkspace(ws.workspaceId)
                true
            } else false
        }
        WorkspaceKind.NOVEL -> false
    }

    fun dismissWorkspace(workspaceId: String) {
        val index = workspaces.indexOfFirst { it.workspaceId == workspaceId }
        if (index < 0) return
        workspaces.removeAt(index)
        usageById.remove(workspaceId)
        reviewSessions.remove(workspaceId)
        workspaceBackStack.removeAll { id -> workspaces.none { it.workspaceId == id } }
        if (selectedWorkspaceId == workspaceId) {
            val returnId = workspaceBackStack.lastOrNull().takeIf { isWorkspaceFocused }
            if (returnId != null) {
                selectWorkspace(returnId, collapseBar = true, recordCurrentInBackStack = false)
            } else {
                selectedWorkspaceId = null
                lastWakeupMessage = null
                collapseToFeed()
                barState = BubbleBarVisualState.COLLAPSED
            }
        }
        if (overflowWorkspaces().isEmpty()) {
            overflowOpen = false
        }
        recomputeLruDormancy()
    }

    @JvmName("updateBarState")
    fun setBarState(next: BubbleBarVisualState) {
        barState = next
        if (next != BubbleBarVisualState.EXPANDED) {
            overflowOpen = false
        }
    }

    fun toggleOverflow() {
        if (overflowWorkspaces().isNotEmpty()) {
            overflowOpen = !overflowOpen
        } else {
            overflowOpen = false
        }
    }

    fun openArtworkInWorkspace(workspaceId: String, item: PtiloArtworkItem) {
        val index = workspaces.indexOfFirst { it.workspaceId == workspaceId }
        if (index < 0) return
        val ws = workspaces[index]
        val summary = item.toIllustSummaryDto()
        val existingItemIdx = ws.artworkItemTabs.indexOfFirst { it.key == item.key }
        val updatedItems = if (existingItemIdx >= 0) {
            ws.artworkItemTabs.toMutableList().apply { set(existingItemIdx, item) }
        } else {
            ws.artworkItemTabs + item
        }
        val existingIdx = ws.artworkTabs.indexOfFirst { it.id == summary.id }
        val updatedTabs = if (existingIdx >= 0) {
            ws.artworkTabs.toMutableList().apply { set(existingIdx, summary) }
        } else {
            ws.artworkTabs + summary
        }
        workspaces[index] = ws.copy(
            artworkTabs = updatedTabs,
            activeWorkId = summary.id,
            artworkItemTabs = updatedItems,
            activeArtworkKey = item.key,
            activeNovel = null,
            lastUsedAt = ++tick,
            dormant = false
        )
        recomputeLruDormancy()
    }

    fun openArtworkInWorkspace(workspaceId: String, illust: IllustSummaryDto) =
        openArtworkInWorkspace(workspaceId, illust.toPtiloArtworkItem())

    fun closeArtworkTab(workspaceId: String, key: MediaKey) {
        val index = workspaces.indexOfFirst { it.workspaceId == workspaceId }
        if (index < 0) return
        val ws = workspaces[index]
        val removed = ws.artworkItemTabs.firstOrNull { it.key == key }
        val remainingItems = ws.artworkItemTabs.filterNot { it.key == key }
        val nextKey = if (ws.activeArtworkKey == key) remainingItems.lastOrNull()?.key else ws.activeArtworkKey
        val removedId = removed?.toIllustSummaryDto()?.id
        val remainingTabs = if (removedId != null) ws.artworkTabs.filterNot { it.id == removedId } else ws.artworkTabs
        val nextWorkId = if (ws.activeWorkId == removedId) remainingTabs.lastOrNull()?.id else ws.activeWorkId
        workspaces[index] = ws.copy(
            artworkTabs = remainingTabs,
            activeWorkId = nextWorkId,
            artworkItemTabs = remainingItems,
            activeArtworkKey = nextKey
        )
    }

    fun closeArtworkTab(workspaceId: String, workId: Long) {
        val index = workspaces.indexOfFirst { it.workspaceId == workspaceId }
        if (index < 0) return
        val ws = workspaces[index]
        val remaining = ws.artworkTabs.filterNot { it.id == workId }
        val nextActive = if (ws.activeWorkId == workId) remaining.lastOrNull()?.id else ws.activeWorkId
        val remainingItems = ws.artworkItemTabs.filterNot { it.toIllustSummaryDto().id == workId }
        val nextKey = if (ws.activeWorkId == workId) remainingItems.lastOrNull()?.key else ws.activeArtworkKey
        workspaces[index] = ws.copy(
            artworkTabs = remaining,
            activeWorkId = nextActive,
            artworkItemTabs = remainingItems,
            activeArtworkKey = nextKey
        )
    }

    fun openNovelInWorkspace(workspaceId: String, novel: NovelSummaryDto) {
        val index = workspaces.indexOfFirst { it.workspaceId == workspaceId }
        if (index < 0) return
        val ws = workspaces[index]
        workspaces[index] = ws.copy(
            activeNovel = novel,
            lastUsedAt = ++tick,
            dormant = false
        )
        recomputeLruDormancy()
    }

    fun closeNovelInWorkspace(workspaceId: String) {
        val index = workspaces.indexOfFirst { it.workspaceId == workspaceId }
        if (index < 0) return
        workspaces[index] = workspaces[index].copy(activeNovel = null)
    }

    fun updatePresentation(
        workspaceId: String,
        style: DetailPresentationStyle,
        side: DetailSidebarSide,
        pinned: Boolean? = null
    ) {
        val index = workspaces.indexOfFirst { it.workspaceId == workspaceId }
        if (index < 0) return
        val ws = workspaces[index]
        workspaces[index] = ws.copy(
            presentationState = ws.presentationState.copy(
                style = style,
                sidebarSide = side,
                sidebarPinned = pinned ?: ws.presentationState.sidebarPinned
            ),
            hasLocalPresentation = true
        )
    }

    fun updateSidebarWidth(workspaceId: String, widthDp: Int) {
        val index = workspaces.indexOfFirst { it.workspaceId == workspaceId }
        if (index < 0) return
        val workspace = workspaces[index]
        workspaces[index] = workspace.copy(presentationState = workspace.presentationState.copy(sidebarWidthDp = widthDp))
    }

    fun updateArtistMeta(workspaceId: String, name: String, avatarUrl: String) {
        val index = workspaces.indexOfFirst { it.workspaceId == workspaceId }
        if (index < 0) return
        val ws = workspaces[index]
        if (ws.artistName == name && ws.avatarUrl == avatarUrl) return
        workspaces[index] = ws.copy(
            artistName = name.ifBlank { ws.artistName },
            avatarUrl = avatarUrl.ifBlank { ws.avatarUrl }
        )
    }

    fun setActiveArtistSubTab(workspaceId: String, tab: Int) {
        val index = workspaces.indexOfFirst { it.workspaceId == workspaceId }
        if (index < 0) return
        workspaces[index] = workspaces[index].copy(activeArtistTab = tab)
    }

    fun consumeWakeupMessage() {
        lastWakeupMessage = null
    }

    /**
     * 上报单个活跃工作区的估算缓存占用与后台加载状态。
     * 仅在缓存预算超限或系统内存压力偏高时触发后台最久未用实例回收。
     */
    fun reportWorkspaceUsage(
        workspaceId: String,
        estimatedBytes: Long = DEFAULT_WORKSPACE_BASE_BYTES,
        itemCount: Int = 0,
        isLoading: Boolean = false
    ) {
        val index = workspaces.indexOfFirst { it.workspaceId == workspaceId }
        if (index < 0) return
        val ws = workspaces[index]
        if (ws.dormant) return
        val normalized = WorkspaceResourceUsage(
            estimatedBytes = estimatedBytes.coerceAtLeast(DEFAULT_WORKSPACE_BASE_BYTES),
            itemCount = itemCount.coerceAtLeast(0),
            isLoading = isLoading
        )
        val previous = usageById[workspaceId]
        usageById[workspaceId] = normalized
        if (ws.backgroundLoading != isLoading) {
            workspaces[index] = ws.copy(backgroundLoading = isLoading)
        }
        if (previous == null || normalized.estimatedBytes > previous.estimatedBytes) {
            recomputeLruDormancy()
        }
    }

    /** 显式检查当前内存占用并在高占用时回收后台最久未用的气泡实例，返回本次新回收数量。 */
    fun trimUnderMemoryPressure(snapshot: WorkspaceMemorySnapshot? = memorySnapshotProvider()): Int {
        return recomputeLruDormancy(snapshotOverride = snapshot)
    }

    fun liveWorkspaceCount(): Int = workspaces.count { !it.dormant }

    fun estimatedRetainedCacheBytes(): Long = workspaces
        .filterNot { it.dormant }
        .sumOf { usageById[it.workspaceId]?.estimatedBytes ?: DEFAULT_WORKSPACE_BASE_BYTES }

    private fun wakeInBackground(workspaceId: String) {
        val index = workspaces.indexOfFirst { it.workspaceId == workspaceId }
        if (index < 0) return
        val now = ++tick
        lastTick = now
        workspaces[index] = workspaces[index].copy(lastUsedAt = now, dormant = false)
        recomputeLruDormancy(protectedId = selectedWorkspaceId ?: workspaceId)
    }

    private fun recordWorkspaceSelection(workspaceId: String) {
        if (!isWorkspaceFocused) {
            workspaceBackStack.clear()
        } else {
            activeWorkspace?.workspaceId?.let { currentId ->
                workspaceBackStack.remove(currentId)
                workspaceBackStack.add(currentId)
            }
        }
        // 重选或复用工作区时移动到栈顶，避免 A → B → A 产生循环。
        workspaceBackStack.remove(workspaceId)
        workspaceBackStack.add(workspaceId)
    }

    private fun recomputeLruDormancy(
        protectedId: String? = selectedWorkspaceId,
        snapshotOverride: WorkspaceMemorySnapshot? = null
    ): Int {
        val snapshot = snapshotOverride ?: memorySnapshotProvider()
        val dormantIds = computeDormantWorkspaceIds(
            workspaces = workspaces,
            protectedWorkspaceId = protectedId,
            usageById = usageById,
            memorySnapshot = snapshot,
            config = retentionConfig
        )
        var newlyRecycled = 0
        for (i in workspaces.indices) {
            val ws = workspaces[i]
            val shouldDormant = ws.workspaceId in dormantIds
            if (ws.dormant != shouldDormant) {
                if (shouldDormant) {
                    usageById.remove(ws.workspaceId)
                    newlyRecycled++
                }
                workspaces[i] = ws.copy(
                    dormant = shouldDormant,
                    backgroundLoading = if (shouldDormant) false else ws.backgroundLoading
                )
            }
        }
        return newlyRecycled
    }
}
