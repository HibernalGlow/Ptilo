package org.nsh07.pomodoro.ui.workspace

import androidx.compose.runtime.compositionLocalOf

/**
 * 标识当前组合子树所处的工作区气泡是否位于前台交互态。
 * 后台保活中的气泡该值为 false：继续允许数据加载与状态保持，
 * 但禁止拦截返回键、修改窗口亮度/系统栏或触发护眼提醒等前台独占副作用。
 */
internal val LocalWorkspaceActive = compositionLocalOf { true }

data class WorkspaceMemorySnapshot(
    val usedBytes: Long,
    val maxBytes: Long
) {
    val usageRatio: Float
        get() = if (maxBytes > 0L) (usedBytes.toFloat() / maxBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

data class WorkspaceResourceUsage(
    val estimatedBytes: Long = DEFAULT_WORKSPACE_BASE_BYTES,
    val itemCount: Int = 0,
    val isLoading: Boolean = false
)

data class WorkspaceRetentionConfig(
    val maxLiveWorkspaces: Int = WorkspaceManager.LRU_ACTIVE_LIMIT,
    val maxRetainedCacheBytes: Long = DEFAULT_MAX_RETAINED_CACHE_BYTES,
    val highMemoryUsageRatio: Float = DEFAULT_HIGH_MEMORY_RATIO,
    val highMemoryTargetLiveCount: Int = DEFAULT_HIGH_MEMORY_LIVE_COUNT,
    val criticalMemoryUsageRatio: Float = DEFAULT_CRITICAL_MEMORY_RATIO,
    val criticalMemoryTargetLiveCount: Int = DEFAULT_CRITICAL_MEMORY_LIVE_COUNT
)

internal const val DEFAULT_WORKSPACE_BASE_BYTES: Long = 2L * 1024L * 1024L
internal const val DEFAULT_MAX_RETAINED_CACHE_BYTES: Long = 64L * 1024L * 1024L
internal const val DEFAULT_HIGH_MEMORY_RATIO: Float = 0.80f
internal const val DEFAULT_HIGH_MEMORY_LIVE_COUNT: Int = 3
internal const val DEFAULT_CRITICAL_MEMORY_RATIO: Float = 0.90f
internal const val DEFAULT_CRITICAL_MEMORY_LIVE_COUNT: Int = 1

internal fun estimateArtistWorkspaceBytes(
    worksCount: Int,
    bookmarksCount: Int,
    artworkTabsCount: Int
): Long {
    val safeWorks = worksCount.coerceAtLeast(0).toLong()
    val safeBookmarks = bookmarksCount.coerceAtLeast(0).toLong()
    val safeTabs = artworkTabsCount.coerceAtLeast(0).toLong()
    return DEFAULT_WORKSPACE_BASE_BYTES +
        (safeWorks + safeBookmarks) * 48L * 1024L +
        safeTabs * 512L * 1024L
}

internal fun estimateNovelWorkspaceBytes(
    textChars: Int,
    imageCount: Int
): Long {
    val safeChars = textChars.coerceAtLeast(0).toLong()
    val safeImages = imageCount.coerceAtLeast(0).toLong()
    return DEFAULT_WORKSPACE_BASE_BYTES +
        safeChars * 6L +
        safeImages * 256L * 1024L
}

internal fun estimateSpecialPanelBytes(
    itemCount: Int,
    hasDetailOpen: Boolean
): Long {
    val safeItems = itemCount.coerceAtLeast(0).toLong()
    val detailBytes = if (hasDetailOpen) 512L * 1024L else 0L
    return DEFAULT_WORKSPACE_BASE_BYTES + safeItems * 48L * 1024L + detailBytes
}

/**
 * 计算应进入休眠（从组合树卸载以释放内存与缓存）的工作区 ID 集合。
 *
 * 回收原则：
 * 1. 仅在超出实时存活上限、估算缓存预算超限或堆内存压力较高时触发回收；
 * 2. 当前受保护工作区（[protectedWorkspaceId]）永不被回收；
 * 3. 非危急内存压力下优先回收空闲（未在后台加载）且最久未用的工作区，避免打断后台加载；
 * 4. 已经休眠的工作区保持休眠，直到被显式切回唤醒，避免关闭其它气泡时意外触发冷重载。
 */
internal fun computeDormantWorkspaceIds(
    workspaces: List<ArtistWorkspace>,
    protectedWorkspaceId: String?,
    usageById: Map<String, WorkspaceResourceUsage>,
    memorySnapshot: WorkspaceMemorySnapshot?,
    config: WorkspaceRetentionConfig
): Set<String> {
    if (workspaces.isEmpty()) return emptySet()

    val dormantIds = workspaces.asSequence()
        .filter { it.dormant }
        .map { it.workspaceId }
        .toMutableSet()

    val live = workspaces.filterNot { it.dormant }.toMutableList()
    if (live.size <= 1) return dormantIds

    val ratio = memorySnapshot?.usageRatio ?: 0f
    val isCriticalMemory = memorySnapshot != null && ratio >= config.criticalMemoryUsageRatio
    val isHighMemory = memorySnapshot != null && ratio >= config.highMemoryUsageRatio
    val targetLiveCount = when {
        isCriticalMemory -> config.criticalMemoryTargetLiveCount
        isHighMemory -> config.highMemoryTargetLiveCount
        else -> config.maxLiveWorkspaces
    }.coerceAtLeast(1)

    fun workspaceBytes(ws: ArtistWorkspace): Long =
        usageById[ws.workspaceId]?.estimatedBytes ?: DEFAULT_WORKSPACE_BASE_BYTES

    var totalBytes = live.sumOf { workspaceBytes(it) }
    val needsCountTrim = live.size > targetLiveCount
    val needsBudgetTrim = totalBytes > config.maxRetainedCacheBytes
    if (!needsCountTrim && !needsBudgetTrim) {
        return dormantIds
    }

    val candidates = live
        .filter { it.workspaceId != protectedWorkspaceId }
        .sortedWith(
            if (isCriticalMemory) {
                compareBy<ArtistWorkspace> { it.lastUsedAt }
            } else {
                compareBy<ArtistWorkspace>(
                    { (usageById[it.workspaceId]?.isLoading == true) || it.backgroundLoading },
                    { it.lastUsedAt }
                )
            }
        )

    for (candidate in candidates) {
        val overCount = live.size > targetLiveCount
        val overBudget = totalBytes > config.maxRetainedCacheBytes && live.size > 1
        if (!overCount && !overBudget) break
        live.remove(candidate)
        totalBytes -= workspaceBytes(candidate)
        dormantIds.add(candidate.workspaceId)
    }

    return dormantIds
}

internal expect fun readPlatformMemorySnapshot(): WorkspaceMemorySnapshot?
