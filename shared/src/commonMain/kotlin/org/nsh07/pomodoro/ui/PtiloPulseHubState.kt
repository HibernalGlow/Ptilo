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
import org.nsh07.pomodoro.ui.notification.PtiloAppNotification
import org.nsh07.pomodoro.ui.notification.PtiloNotificationCenter
import org.nsh07.pomodoro.ui.stats.PtiloStatsTracker
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SyncProviderType
import org.ptilo.core.domain.currentTimeMillis
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.backup
import tomato.shared.generated.resources.monitoring
import tomato.shared.generated.resources.query_stats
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

private fun PtiloAppNotification.toPulseHubCard(): PulseHubCard = PulseHubCard(
    kind = PulseHubCardKind.RESUME_PROGRESS,
    title = title,
    compactLabel = compactLabel,
    detailText = detailText,
    actionLabel = actionLabel,
    icon = icon,
    isPriorityInterrupt = true,
    onPrimaryAction = onPrimaryAction,
    onDismiss = onDismiss,
    onMuteForSession = onMuteForSession
)

/**
 * 脉搏信息中枢宿主（纯可选展示容器）：
 * - 只负责管理状态轮播卡片（同步、预设、榜单、统计）与端侧可见性；
 * - 不再持有或拦截应用内通知；仅在用户开启「在中枢中同步显示通知」时，单向订阅 [notificationCenter] 的活跃通知。
 */
@Stable
class PtiloPulseHubHost(
    val notificationCenter: PtiloNotificationCenter = PtiloNotificationCenter()
) {
    private var _settings by mutableStateOf(PtiloSettings())
    var settings: PtiloSettings
        get() = _settings
        set(value) {
            _settings = value
            notificationCenter.settings = value
        }

    var effectiveSidebar by mutableStateOf(false)
    var hideTopBar by mutableStateOf(false)
    var desktopSidebarHasSpace by mutableStateOf(true)
    var mobileTopBarCanHostPulse by mutableStateOf(true)
    var isPaused by mutableStateOf(false)
    var carouselIndex by mutableIntStateOf(0)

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

    /** 是否允许中枢订阅并展示来自独立通知中心的通知。 */
    val canMirrorNotifications: Boolean
        get() {
            val nav = settings.navigation
            return isEnabledForCurrentPlatform &&
                nav.pulseHubReceiveNotifications &&
                nav.pulseHubShowResumeProgressCard
        }

    fun activeInterruptCard(): PulseHubCard? {
        if (!canMirrorNotifications) return null
        return notificationCenter.activeResumeNotification()?.toPulseHubCard()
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
    notificationCenter: PtiloNotificationCenter,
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
        notificationCenter = notificationCenter,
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
    notificationCenter: PtiloNotificationCenter,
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
    val host = remember(notificationCenter) { PtiloPulseHubHost(notificationCenter) }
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
