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
import org.ptilo.core.contracts.IllustSummaryDto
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

enum class RankingPeriod(val label: String, val apiMode: String) {
    DAY("今日", "day"),
    WEEK("本周", "week"),
    MONTH("本月", "month"),
    ORIGINAL("原创", "week_original"),
    ROOKIE("新人", "week_rookie")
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
    headerTrailing: (@Composable RowScope.() -> Unit)? = null
) {
    val motion = motionScheme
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

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = horizontalPad), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val orderedChannels = remember(settings.tabOrders) {
            resolveTabOrder(settings, PtiloTabGroups.DISCOVER_CHANNEL)
                .mapNotNull { key -> DiscoverChannel.entries.find { it.name == key } }
        }
        val orderedPeriods = remember(settings.tabOrders) {
            resolveTabOrder(settings, PtiloTabGroups.RANKING_PERIOD)
                .mapNotNull { key -> RankingPeriod.entries.find { it.name == key } }
        }

        // 一级 Expressive 分段导航（支持自定义顺序；手机档改为可横向滚动的胶囊标签，避免文字被裁切）
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isCompact) {
                PtiloMobileTabStrip(
                    selectedIndex = orderedChannels.indexOf(channel),
                    itemCount = orderedChannels.size,
                    modifier = Modifier.weight(1f)
                ) {
                    items(orderedChannels.size) { index ->
                        val ch = orderedChannels[index]
                        PtiloMobileTabChip(
                            label = ch.label,
                            selected = channel == ch,
                            onClick = { onSelectChannel(ch) }
                        )
                    }
                }
            } else {
                SingleChoiceSegmentedButtonRow {
                    orderedChannels.forEachIndexed { index, ch ->
                        SegmentedButton(
                            selected = channel == ch,
                            onClick = { onSelectChannel(ch) },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = orderedChannels.size),
                            label = { Text(ch.label, maxLines = 1) }
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                headerTrailing?.invoke(this)
                if (!isLoggedIn && !isCompact) {
                    FilledTonalButton(onClick = onOpenLogin, shape = CircleShape) { Text("登录解锁完整排行") }
                }
                FilledTonalIconButton(onClick = onRefresh, enabled = !isLoading, shapes = IconButtonDefaults.shapes()) {
                    Icon(painterResource(Res.drawable.refresh), contentDescription = "刷新")
                }
            }
        }

        val periodChip: @Composable (RankingPeriod) -> Unit = { p ->
            ToggleButton(
                checked = p == period,
                onCheckedChange = { if (it) onSelectPeriod(p) },
                colors = ToggleButtonDefaults.colors(
                    containerColor = colorScheme.surfaceContainerHigh,
                    contentColor = colorScheme.onSurfaceVariant,
                    checkedContainerColor = colorScheme.secondaryContainer,
                    checkedContentColor = colorScheme.onSecondaryContainer
                ),
                shapes = ToggleButtonShapes(
                    shape = shapes.medium,
                    pressedShape = shapes.small,
                    checkedShape = CircleShape
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Text("${p.label}榜", style = typography.labelLarge, maxLines = 1, softWrap = false)
            }
        }

        // 二级榜单周期条：仅在「排行榜」频道下以弹簧动效展开，选中胶囊形变（支持自定义顺序）
        AnimatedVisibility(
            visible = channel == DiscoverChannel.RANKING,
            enter = fadeIn(motion.fastEffectsSpec()) + expandVertically(motion.defaultSpatialSpec()),
            exit = fadeOut(motion.fastEffectsSpec()) + shrinkVertically(motion.defaultSpatialSpec())
        ) {
            if (isCompact) {
                // 手机档自动换行，五个周期全部可见，不再有被裁掉一半的胶囊
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    orderedPeriods.forEach { periodChip(it) }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    orderedPeriods.forEach { periodChip(it) }
                }
            }
        }

        if (error != null && items.isNotEmpty()) {
            Text(error, color = colorScheme.error, style = typography.bodyMedium)
        }

        when {
            isLoading && items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                ContainedLoadingIndicator(modifier = Modifier.semantics { contentDescription = "正在加载发现内容" })
            }
            error != null && items.isEmpty() -> ExpressiveEmptyCard(
                title = "内容加载失败",
                subtitle = error,
                actionLabel = if (!isLoggedIn) "登录账号" else "重试",
                onAction = if (!isLoggedIn) onOpenLogin else onRefresh
            )
            else -> {
                val gridState = rememberLazyStaggeredGridState()
                LaunchedEffect(gridState, channel, settings.autoLoadMoreRecommendations, hasMore, isLoading) {
                    if (channel != DiscoverChannel.RECOMMENDED || !settings.autoLoadMoreRecommendations || !hasMore) return@LaunchedEffect
                    snapshotFlow {
                        val info = gridState.layoutInfo
                        val total = info.totalItemsCount
                        val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                        total > 0 && lastVisible >= total - 6
                    }.collect { nearBottom ->
                        if (nearBottom && !isLoading && hasMore) {
                            onLoadMore()
                        }
                    }
                }
                LazyVerticalStaggeredGrid(
                    state = gridState,
                    columns = StaggeredGridCells.Adaptive(minSize = gridMinDp),
                    contentPadding = PaddingValues(bottom = bottomPadding),
                    horizontalArrangement = Arrangement.spacedBy(spacing),
                    verticalItemSpacing = spacing,
                    modifier = Modifier.fillMaxSize()
                ) {
                items(items, key = { it.id }) { illust ->
                    PtiloIllustMasonryCard(
                        illust = illust,
                        settings = settings,
                        selected = illust.id == selectedId,
                        onClick = { onSelectIllust(illust) },
                        onDownload = { onQuickDownload(illust) }
                    )
                }
                if (hasMore) {
                    item(span = StaggeredGridItemSpan.FullLine) {
                        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                            FilledTonalButton(onClick = onLoadMore, enabled = !isLoading, shape = CircleShape) {
                                Text(if (isLoading) "正在加载更多..." else "加载更多作品")
                            }
                        }
                    }
                }
            }
            }
        }
    }
}
