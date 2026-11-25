package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.DrawableResource
import org.nsh07.pomodoro.ui.stats.PtiloStatsTracker
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SyncProviderType
import org.ptilo.core.domain.currentTimeMillis
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.backup
import tomato.shared.generated.resources.monitoring
import tomato.shared.generated.resources.query_stats
import tomato.shared.generated.resources.restore
import tomato.shared.generated.resources.view_day

enum class PulseHubCardKind {
    RESUME_PROGRESS,
    SYNC,
    PRESET_UPDATES,
    RANKING_FOLLOWING,
    TODAY_STATS
}

data class PulseHubCard(
    val kind: PulseHubCardKind,
    val title: String,
    val compactLabel: String,
    val detailText: String,
    val actionLabel: String,
    val icon: DrawableResource,
    val isPriorityInterrupt: Boolean = false,
    val onPrimaryAction: () -> Unit,
    val onDismiss: (() -> Unit)? = null,
    val onMuteForSession: (() -> Unit)? = null
)

@Stable
class PtiloPulseHubHost {
    var settings by mutableStateOf(PtiloSettings())
    var effectiveSidebar by mutableStateOf(false)
    var hideTopBar by mutableStateOf(false)
    var desktopSidebarHasSpace by mutableStateOf(true)
    var mobileTopBarCanHostPulse by mutableStateOf(true)
    var isPaused by mutableStateOf(false)
    var carouselIndex by mutableIntStateOf(0)

    var activeProgressController by mutableStateOf<PtiloFeedProgressController?>(null)
        private set

    var carouselCards by mutableStateOf<List<PulseHubCard>>(emptyList())

    val isEnabledForCurrentPlatform: Boolean
        get() {
            val nav = settings.navigation
            if (!nav.pulseHubEnabled) return false
            return if (effectiveSidebar) {
                nav.pulseHubDesktopSidebarEnabled && desktopSidebarHasSpace
            } else {
                nav.pulseHubMobileTopBarEnabled && !hideTopBar && mobileTopBarCanHostPulse
            }
        }

    /** 桌面端侧栏轮播当前是否正在承载高优恢复进度通知；关闭侧栏轮播或窗口过矮时回退到统一顶栏悬浮通知层。 */
    val isDesktopSidebarHostingInterrupt: Boolean
        get() {
            val nav = settings.navigation
            return effectiveSidebar &&
                nav.pulseHubEnabled &&
                nav.pulseHubDesktopSidebarEnabled &&
                desktopSidebarHasSpace &&
                nav.pulseHubShowResumeProgressCard
        }

    /** 移动端开启底部脉搏条时由底部 Rhythm 迷你条承载；否则走统一顶栏悬浮层。 */
    fun shouldShowTopNotificationOverlay(): Boolean {
        if (PtiloNotificationDndStore.mutedForSession) return false
        if (isDesktopSidebarHostingInterrupt) return false
        if (!effectiveSidebar && settings.navigation.pulseHubEnabled && settings.navigation.pulseHubBottomMiniBarEnabled) return false
        val controller = activeProgressController ?: return false
        return controller.shouldShowBanner || controller.isLocating || controller.showUndoTop
    }

    fun shouldSuppressFloatingBanner(controller: PtiloFeedProgressController): Boolean {
        return activeProgressController === controller || activeProgressController == null
    }

    fun registerProgressController(controller: PtiloFeedProgressController) {
        activeProgressController = controller
    }

    fun unregisterProgressController(controller: PtiloFeedProgressController) {
        if (activeProgressController === controller) {
            activeProgressController = null
        }
    }

    fun activeInterruptCard(): PulseHubCard? {
        if (PtiloNotificationDndStore.mutedForSession) return null
        if (!isDesktopSidebarHostingInterrupt) return null
        val controller = activeProgressController ?: return null
        return when {
            controller.isLocating -> PulseHubCard(
                kind = PulseHubCardKind.RESUME_PROGRESS,
                title = "正在定位",
                compactLabel = "定位 ${controller.locatingPage}/5",
                detailText = "正在定位第 ${controller.locatingPage}/5 页…",
                actionLabel = "停止",
                icon = Res.drawable.restore,
                isPriorityInterrupt = true,
                onPrimaryAction = { controller.cancelLocating() }
            )
            controller.showUndoTop -> PulseHubCard(
                kind = PulseHubCardKind.RESUME_PROGRESS,
                title = "已恢复位置",
                compactLabel = "已定位 · 回顶部",
                detailText = "已定位到上次阅读位置",
                actionLabel = "回顶部",
                icon = Res.drawable.restore,
                isPriorityInterrupt = true,
                onPrimaryAction = { controller.undoToTop() },
                onDismiss = { controller.dismissUndo() },
                onMuteForSession = { controller.muteForSession() }
            )
            controller.shouldShowBanner -> {
                val cp = controller.targetCheckpoint
                val compact = when {
                    cp == null -> "恢复进度"
                    cp.deviceId.isNotBlank() && cp.deviceId != controller.currentDeviceId ->
                        "接力 · 第${cp.approxIndex + 1}项"
                    else -> "第${cp.approxIndex + 1}项 · 恢复"
                }
                val detail = when {
                    cp == null -> "上次看到历史位置"
                    cp.deviceId.isNotBlank() && cp.deviceId != controller.currentDeviceId -> {
                        val deviceName = cp.deviceLabel.ifBlank { "其他设备" }
                        "接力 $deviceName · 第 ${cp.approxIndex + 1} 项"
                    }
                    else -> {
                        val timeDesc = formatFeedRelativeTime(cp.updatedAt)
                        "上次看到第 ${cp.approxIndex + 1} 项 · $timeDesc"
                    }
                }
                PulseHubCard(
                    kind = PulseHubCardKind.RESUME_PROGRESS,
                    title = "恢复进度",
                    compactLabel = compact,
                    detailText = detail,
                    actionLabel = "恢复",
                    icon = Res.drawable.restore,
                    isPriorityInterrupt = true,
                    onPrimaryAction = { controller.resume() },
                    onDismiss = { controller.dismissBanner() },
                    onMuteForSession = { controller.muteForSession() }
                )
            }
            else -> null
        }
    }

    fun currentCard(): PulseHubCard? {
        if (!isEnabledForCurrentPlatform) return null
        activeInterruptCard()?.let { return it }
        if (carouselCards.isEmpty()) return null
        return carouselCards[carouselIndex.mod(carouselCards.size)]
    }

    fun nextCard() {
        if (carouselCards.isNotEmpty()) {
            carouselIndex = (carouselIndex + 1).mod(carouselCards.size)
        }
    }

    fun prevCard() {
        if (carouselCards.isNotEmpty()) {
            carouselIndex = (carouselIndex - 1).mod(carouselCards.size)
        }
    }
}

val LocalPulseHubHost = compositionLocalOf<PtiloPulseHubHost?> { null }

@Composable
internal fun rememberPtiloPulseHubHostForScreen(
    activeAccountId: Long?,
    settings: PtiloSettings,
    effectiveSidebar: Boolean,
    hideTopBar: Boolean,
    isSyncing: Boolean,
    rankingPreviewCount: Int,
    activeDownloadCount: Int,
    onTriggerSync: () -> Unit,
    onOpenPresets: () -> Unit,
    onOpenRanking: () -> Unit,
    onOpenStats: () -> Unit
): PtiloPulseHubHost {
    var lastSyncAtMs by remember(activeAccountId) { mutableStateOf<Long?>(null) }
    var wasSyncing by remember { mutableStateOf(false) }
    LaunchedEffect(isSyncing) {
        if (wasSyncing && !isSyncing) {
            lastSyncAtMs = currentTimeMillis()
        }
        wasSyncing = isSyncing
    }
    return rememberPtiloPulseHubHost(
        settings = settings,
        effectiveSidebar = effectiveSidebar,
        hideTopBar = hideTopBar,
        isSyncing = isSyncing,
        lastSyncAtMs = lastSyncAtMs,
        presetCount = settings.searchPresets.size,
        presetUpdatesCount = 0,
        rankingPreviewCount = rankingPreviewCount,
        activeDownloadCount = activeDownloadCount,
        onTriggerSync = onTriggerSync,
        onOpenPresets = onOpenPresets,
        onOpenRanking = onOpenRanking,
        onOpenStats = onOpenStats
    )
}

@Composable
internal fun rememberPtiloPulseHubHost(
    settings: PtiloSettings,
    effectiveSidebar: Boolean,
    hideTopBar: Boolean,
    isSyncing: Boolean,
    lastSyncAtMs: Long?,
    presetCount: Int,
    presetUpdatesCount: Int,
    rankingPreviewCount: Int,
    activeDownloadCount: Int,
    onTriggerSync: () -> Unit,
    onOpenPresets: () -> Unit,
    onOpenRanking: () -> Unit,
    onOpenStats: () -> Unit
): PtiloPulseHubHost {
    val host = remember { PtiloPulseHubHost() }
    val sessionViews by PtiloStatsTracker.sessionViewCount.collectAsState()
    val sessionBookmarks by PtiloStatsTracker.sessionBookmarkCount.collectAsState()

    host.settings = settings
    host.effectiveSidebar = effectiveSidebar
    host.hideTopBar = hideTopBar

    val nav = settings.navigation
    val cards = remember(
        nav.pulseHubShowSyncCard,
        nav.pulseHubShowPresetUpdatesCard,
        nav.pulseHubShowRankingAndFollowingCard,
        nav.pulseHubShowStatsCard,
        settings.syncProvider,
        isSyncing,
        lastSyncAtMs,
        presetCount,
        presetUpdatesCount,
        rankingPreviewCount,
        activeDownloadCount,
        sessionViews,
        sessionBookmarks
    ) {
        buildList {
            if (nav.pulseHubShowSyncCard) {
                val hasSync = settings.syncProvider != SyncProviderType.NONE
                val syncTimeText = when {
                    isSyncing -> "正在同步…"
                    lastSyncAtMs != null -> "上次同步 ${formatPulseElapsed(lastSyncAtMs)}"
                    hasSync -> "云同步已就绪"
                    else -> "未配置云同步"
                }
                val compact = when {
                    isSyncing -> "同步中…"
                    lastSyncAtMs != null -> formatPulseCompactElapsed(lastSyncAtMs)
                    hasSync -> "点此同步"
                    else -> "配置同步"
                }
                add(
                    PulseHubCard(
                        kind = PulseHubCardKind.SYNC,
                        title = "云端同步",
                        compactLabel = compact,
                        detailText = syncTimeText,
                        actionLabel = if (isSyncing) "同步中" else "立即同步",
                        icon = Res.drawable.backup,
                        onPrimaryAction = onTriggerSync
                    )
                )
            }
            if (nav.pulseHubShowPresetUpdatesCard) {
                val detail = when {
                    presetUpdatesCount > 0 -> "$presetCount 个搜索预设 · 新增 $presetUpdatesCount 项"
                    presetCount > 0 -> "已保存 $presetCount 个搜索预设"
                    else -> "点击前往管理搜索预设"
                }
                val compact = if (presetUpdatesCount > 0) "预设 +$presetUpdatesCount" else "预设 $presetCount"
                add(
                    PulseHubCard(
                        kind = PulseHubCardKind.PRESET_UPDATES,
                        title = "搜索预设",
                        compactLabel = compact,
                        detailText = detail,
                        actionLabel = "打开搜索",
                        icon = Res.drawable.query_stats,
                        onPrimaryAction = onOpenPresets
                    )
                )
            }
            if (nav.pulseHubShowRankingAndFollowingCard) {
                val detail = if (rankingPreviewCount > 0) {
                    "今日榜已就绪 · 精选 $rankingPreviewCount 作"
                } else {
                    "查看今日榜与关注画师动态"
                }
                add(
                    PulseHubCard(
                        kind = PulseHubCardKind.RANKING_FOLLOWING,
                        title = "榜单动态",
                        compactLabel = if (rankingPreviewCount > 0) "今日榜 $rankingPreviewCount" else "今日榜单",
                        detailText = detail,
                        actionLabel = "去看看",
                        icon = Res.drawable.view_day,
                        onPrimaryAction = onOpenRanking
                    )
                )
            }
            if (nav.pulseHubShowStatsCard) {
                val detail = buildString {
                    append("本次已看 $sessionViews 作")
                    if (sessionBookmarks > 0) append(" · 收藏 $sessionBookmarks")
                    if (activeDownloadCount > 0) append(" · 下载 $activeDownloadCount")
                }
                val compact = if (activeDownloadCount > 0) "下载 $activeDownloadCount" else "已看 $sessionViews 作"
                add(
                    PulseHubCard(
                        kind = PulseHubCardKind.TODAY_STATS,
                        title = "今日脉搏",
                        compactLabel = compact,
                        detailText = detail,
                        actionLabel = "看统计",
                        icon = Res.drawable.monitoring,
                        onPrimaryAction = onOpenStats
                    )
                )
            }
        }
    }
    host.carouselCards = cards

    LaunchedEffect(
        host.isEnabledForCurrentPlatform,
        nav.pulseHubAutoCarousel,
        nav.pulseHubCarouselIntervalSeconds,
        cards.size,
        host.isPaused
    ) {
        if (!host.isEnabledForCurrentPlatform || !nav.pulseHubAutoCarousel || cards.size <= 1 || host.isPaused) {
            return@LaunchedEffect
        }
        val intervalMs = nav.pulseHubCarouselIntervalSeconds.coerceIn(3, 60) * 1000L
        while (true) {
            delay(intervalMs)
            if (host.activeInterruptCard() == null && !host.isPaused) {
                host.nextCard()
            }
        }
    }

    return host
}

private fun formatPulseElapsed(timestampMs: Long, now: Long = currentTimeMillis()): String {
    val diff = maxOf(0L, now - timestampMs)
    val mins = diff / 60_000L
    val hours = diff / 3_600_000L
    return when {
        mins < 1 -> "刚刚"
        mins < 60 -> "$mins 分钟前"
        hours < 24 -> "$hours 小时前"
        else -> "${hours / 24} 天前"
    }
}

private fun formatPulseCompactElapsed(timestampMs: Long, now: Long = currentTimeMillis()): String {
    val diff = maxOf(0L, now - timestampMs)
    val mins = diff / 60_000L
    val hours = diff / 3_600_000L
    return when {
        mins < 1 -> "刚刚同步"
        mins < 60 -> "${mins}分前同步"
        hours < 24 -> "${hours}时前同步"
        else -> "${hours / 24}天前同步"
    }
}
