package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.koinInject
import org.nsh07.pomodoro.ui.novelfeed.LocalNovelNavigation
import org.nsh07.pomodoro.ui.recall.PtiloRecallEntryAction
import org.nsh07.pomodoro.ui.recall.PtiloRecallSourceIds
import org.nsh07.pomodoro.ui.recall.ptiloRecallRequest
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.FeedProgressRepository
import org.ptilo.core.domain.FeedProgressStreamKey
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.refresh

enum class DiscoverChannel(val label: String) {
    RANKING("排行榜"),
    RECOMMENDED("为你推荐"),
    FOLLOWING("关注动态"),
    NEW_ILLUSTS("最新作品"),
    MYPIXIV("好P友")
}

enum class RankingCategory(val label: String) {
    ILLUST("插画"),
    MANGA("漫画")
}

enum class RankingPeriod(
    val label: String,
    val apiMode: String,
    val category: RankingCategory = RankingCategory.ILLUST,
    val isR18: Boolean = false
) {
    // ── 插画榜（对齐 Shaft RankIllustFeedFragment.ILLUST_MODES 14 档） ──
    DAY("今日", "day"),
    WEEK("本周", "week"),
    MONTH("本月", "month"),
    DAY_AI("AI 生成", "day_ai"),
    DAY_MALE("男性向", "day_male"),
    DAY_FEMALE("女性向", "day_female"),
    ORIGINAL("原创", "week_original"),
    ROOKIE("新人", "week_rookie"),
    DAY_R18("R-18 日榜", "day_r18", isR18 = true),
    WEEK_R18("R-18 周榜", "week_r18", isR18 = true),
    DAY_MALE_R18("R-18 男性向", "day_male_r18", isR18 = true),
    DAY_FEMALE_R18("R-18 女性向", "day_female_r18", isR18 = true),
    DAY_R18_AI("R-18 AI", "day_r18_ai", isR18 = true),
    WEEK_R18G("R-18G", "week_r18g", isR18 = true),

    // ── 漫画榜（对齐 Shaft RankIllustFeedFragment.MANGA_MODES 5 档） ──
    DAY_MANGA("今日", "day_manga", RankingCategory.MANGA),
    WEEK_MANGA("本周", "week_manga", RankingCategory.MANGA),
    MONTH_MANGA("本月", "month_manga", RankingCategory.MANGA),
    WEEK_ROOKIE_MANGA("新人", "week_rookie_manga", RankingCategory.MANGA),
    DAY_R18_MANGA("R-18", "day_r18_manga", RankingCategory.MANGA, isR18 = true);

    companion object {
        fun forCategory(category: RankingCategory, includeR18: Boolean): List<RankingPeriod> =
            entries.filter { it.category == category && (includeR18 || !it.isR18) }
    }
}

data class CachedFeed(
    val items: List<IllustSummaryDto>,
    val nextCursor: String?,
    val batchId: String? = null,
    val localOffset: Int = 0,
    val localCount: Int = 0,
    val remoteCursor: String? = null
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun DiscoverPage(
    channel: DiscoverChannel,
    period: RankingPeriod,
    items: List<IllustSummaryDto>,
    hasMore: Boolean,
    selectedId: Long?,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    isLoading: Boolean,
    error: String?,
    isLoggedIn: Boolean,
    bottomPadding: Dp,
    onSelectChannel: (DiscoverChannel) -> Unit,
    onSelectPeriod: (RankingPeriod) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenLogin: () -> Unit,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    headerTrailing: (@Composable RowScope.() -> Unit)? = null,
    accountId: Long? = null
) {
    val motion = motionScheme
    val navigation = LocalNovelNavigation.current
    val isCompact = windowTier == PtiloWindowTier.PHONE
    val horizontalPad = when (windowTier) {
        PtiloWindowTier.PHONE -> 12.dp
        PtiloWindowTier.TABLET -> 18.dp
        PtiloWindowTier.DESKTOP -> 24.dp
    }
    val gridMinDp = when (windowTier) {
        PtiloWindowTier.PHONE -> settings.cardMinWidthDp.coerceIn(135, 165).dp
        PtiloWindowTier.TABLET -> settings.cardMinWidthDp.coerceIn(150, 200).dp
        PtiloWindowTier.DESKTOP -> settings.cardMinWidthDp.coerceIn(140, 320).dp
    }
    val spacing = when (windowTier) {
        PtiloWindowTier.PHONE -> 8.dp
        PtiloWindowTier.TABLET -> 10.dp
        PtiloWindowTier.DESKTOP -> 12.dp
    }

    val orderedChannels = remember(settings.tabOrders) {
        resolveTabOrder(settings, PtiloTabGroups.DISCOVER_CHANNEL)
            .mapNotNull { key -> DiscoverChannel.entries.find { it.name == key } }
    }
    val orderedPeriods = remember(settings.tabOrders) {
        resolveTabOrder(settings, PtiloTabGroups.RANKING_PERIOD)
            .mapNotNull { key -> RankingPeriod.entries.find { it.name == key } }
    }

    val layoutDestination = when (channel) {
        DiscoverChannel.RANKING -> FeedLayoutDestination.RANKING
        DiscoverChannel.RECOMMENDED -> FeedLayoutDestination.RECOMMENDATIONS
        DiscoverChannel.FOLLOWING, DiscoverChannel.MYPIXIV -> FeedLayoutDestination.FOLLOWING
        DiscoverChannel.NEW_ILLUSTS -> FeedLayoutDestination.DISCOVER
    }

    val feedProgressRepo: FeedProgressRepository = koinInject()
    val streamKey = remember(channel, period) {
        when (channel) {
            DiscoverChannel.RANKING -> FeedProgressStreamKey.ranking(period.apiMode, "all")
            DiscoverChannel.RECOMMENDED -> FeedProgressStreamKey.recommend("all")
            DiscoverChannel.FOLLOWING -> FeedProgressStreamKey.following("all", "all")
            DiscoverChannel.NEW_ILLUSTS -> "discover:new"
            DiscoverChannel.MYPIXIV -> "mypixiv:all"
        }
    }
    val progressController = rememberPtiloFeedProgressController(
        streamKey = streamKey,
        items = items,
        onRequestMore = onLoadMore.takeIf { hasMore },
        repository = feedProgressRepo,
        accountId = accountId,
        settings = settings
    )

    PtiloScrollAwayHeader(
        // 桌面档同样让页头随内容滚走：固定页头会把瀑布流锁在自己的区域里滚动。
        enabled = items.isNotEmpty() && !isLoading,
        // 加载与分页不改变当前内容流，不应把已经滚走的页头弹回来。
        resetKey = channel to period,
        modifier = Modifier.fillMaxSize().padding(horizontal = horizontalPad),
        header = {
        Column(
            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {

        // 一级 Expressive Connected Button Group 分段导航（支持自定义顺序）
        val renderMobileChannels: @Composable (Modifier) -> Unit = { stripMod ->
            PtiloMobileTabStrip(
                selectedIndex = orderedChannels.indexOf(channel),
                itemCount = orderedChannels.size,
                modifier = stripMod
            ) {
                items(orderedChannels.size) { index ->
                    val ch = orderedChannels[index]
                    PtiloMobileTabChip(
                        label = ch.label,
                        selected = channel == ch,
                        onClick = { onSelectChannel(ch) },
                        index = index,
                        count = orderedChannels.size
                    )
                }
            }
        }
        val renderTrailingActions: @Composable () -> Unit = {
            if (navigation != null && items.isNotEmpty()) {
                val source = when (channel) {
                    DiscoverChannel.RANKING -> PtiloRecallSourceIds.RANKING_ILLUSTRATIONS
                    DiscoverChannel.FOLLOWING -> PtiloRecallSourceIds.FOLLOWING_WORKS
                    else -> PtiloRecallSourceIds.DISCOVER_WORKS
                }
                PtiloRecallEntryAction(
                    request = ptiloRecallRequest(
                        source,
                        navigation.accountId,
                        "contentType" to "artwork",
                        "period" to period.apiMode,
                        "channel" to channel.name
                    ),
                    onOpen = navigation::openRecall,
                    contentDescription = "回顾${channel.label}",
                    size = 40.dp,
                    morphGroupKey = "discover_actions",
                    morphIndex = 0
                )
            }
            PtiloFeedLayoutSwitch(layoutDestination, settings)
            if (!isLoggedIn && !isCompact) {
                FilledTonalButton(onClick = onOpenLogin, shape = CircleShape) { Text("登录解锁完整排行") }
            }
            PtiloExpressiveIconAction(
                icon = Res.drawable.refresh,
                contentDescription = "刷新",
                onClick = onRefresh,
                enabled = !isLoading,
                size = 40.dp,
                iconSize = 20.dp,
                morphGroupKey = "discover_refresh",
                morphIndex = 0
            )
        }

        if (isCompact && headerTrailing != null) {
            renderMobileChannels(Modifier.fillMaxWidth())
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    headerTrailing()
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    renderTrailingActions()
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isCompact) {
                    renderMobileChannels(Modifier.weight(1f))
                } else {
                    PtiloConnectedTabGroup(
                        items = orderedChannels,
                        selectedItem = channel,
                        label = { it.label },
                        onSelect = onSelectChannel,
                        scrollable = true,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    headerTrailing?.invoke(this)
                    renderTrailingActions()
                }
            }
        }

        // 二级榜单周期条：仅在「排行榜」频道下以弹簧动效展开，采用 Connected Button Group 半椭圆朝向形变
        AnimatedVisibility(
            visible = channel == DiscoverChannel.RANKING,
            enter = fadeIn(motion.fastEffectsSpec()) + expandVertically(motion.defaultSpatialSpec()),
            exit = fadeOut(motion.fastEffectsSpec()) + shrinkVertically(motion.defaultSpatialSpec())
        ) {
            PtiloConnectedTabGroup(
                items = orderedPeriods,
                selectedItem = period,
                label = { "${it.label}榜" },
                onSelect = onSelectPeriod,
                scrollable = true,
                checkedContainerColor = colorScheme.secondaryContainer,
                checkedContentColor = colorScheme.onSecondaryContainer,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (error != null && items.isNotEmpty()) {
            Text(error, color = colorScheme.error, style = typography.bodyMedium)
        }
        } // end header Column
        }, // end header slot
        content = {
            Box(Modifier.fillMaxSize()) {
        when {
            isLoading && items.isEmpty() -> PtiloCenteredStatusBox(bottomPadding = bottomPadding) {
                ContainedLoadingIndicator(modifier = Modifier.semantics { contentDescription = "正在加载发现内容" })
            }
            error != null && items.isEmpty() -> ExpressiveEmptyCard(
                title = "内容加载失败",
                subtitle = error,
                actionLabel = if (!isLoggedIn) "登录账号" else "重试",
                onAction = if (!isLoggedIn) onOpenLogin else onRefresh,
                bottomPadding = bottomPadding
            )
            else -> PtiloIllustFeedLayout(
                items = items,
                settings = settings,
                layoutMode = layoutDestination.mode(settings),
                selectedId = selectedId,
                bottomPadding = bottomPadding,
                hasMore = hasMore,
                isLoading = isLoading,
                minCardWidth = gridMinDp,
                spacing = spacing,
                autoLoadMore = channel == DiscoverChannel.RECOMMENDED && settings.autoLoadMoreRecommendations && error == null,
                onLoadMore = onLoadMore,
                onSelectIllust = onSelectIllust,
                onQuickDownload = onQuickDownload,
                progressController = progressController,
                muteContext = if (channel == DiscoverChannel.FOLLOWING || channel == DiscoverChannel.MYPIXIV) {
                    org.ptilo.core.domain.MuteFilterContext.FOLLOWING
                } else {
                    org.ptilo.core.domain.MuteFilterContext.DISCOVER
                }
            )
        }
            }
        }
    ) // end PtiloScrollAwayHeader
}
