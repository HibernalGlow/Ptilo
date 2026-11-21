package org.nsh07.pomodoro.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.refresh

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun PtiloRankingPage(
    period: RankingPeriod,
    selectedDate: String?,
    items: List<IllustSummaryDto>,
    hasMore: Boolean,
    selectedId: Long?,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    isLoading: Boolean,
    error: String?,
    isLoggedIn: Boolean,
    bottomPadding: Dp,
    onSelectPeriod: (RankingPeriod) -> Unit,
    onOpenDatePicker: () -> Unit,
    onClearDate: () -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenLogin: () -> Unit,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit
) {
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

    val orderedPeriods = remember(settings.tabOrders) {
        resolveTabOrder(settings, PtiloTabGroups.RANKING_PERIOD)
            .mapNotNull { key -> RankingPeriod.entries.find { it.name == key } }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = horizontalPad),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Top Header Row: "排行榜" + Date Travel button + Refresh
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "排行榜",
                    style = typography.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
                    color = colorScheme.onSurface
                )
                if (!selectedDate.isNullOrBlank()) {
                    Text(
                        text = "回溯日期：$selectedDate",
                        style = typography.labelSmall,
                        color = colorScheme.primary
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!selectedDate.isNullOrBlank()) {
                    FilledTonalButton(onClick = onClearDate, shape = CircleShape) {
                        Text("重置为今日", style = typography.labelSmall)
                    }
                }
                FilledTonalButton(onClick = onOpenDatePicker, shape = CircleShape) {
                    Text(if (selectedDate.isNullOrBlank()) "时间旅行 📅" else selectedDate, style = typography.labelMedium)
                }
                if (!isLoggedIn && !isCompact) {
                    FilledTonalButton(onClick = onOpenLogin, shape = CircleShape) {
                        Text("登录解锁完整排行", style = typography.labelMedium)
                    }
                }
                FilledTonalIconButton(onClick = onRefresh, enabled = !isLoading, shapes = IconButtonDefaults.shapes()) {
                    Icon(painterResource(Res.drawable.refresh), contentDescription = "刷新")
                }
            }
        }

        // Period chips row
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

        if (isCompact) {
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

        if (error != null && items.isNotEmpty()) {
            Text(error, color = colorScheme.error, style = typography.bodyMedium)
        }

        when {
            isLoading && items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                ContainedLoadingIndicator(modifier = Modifier.semantics { contentDescription = "正在加载排行内容" })
            }
            error != null && items.isEmpty() -> ExpressiveEmptyCard(
                title = "排行加载失败",
                subtitle = error,
                actionLabel = if (!isLoggedIn) "登录账号" else "重试",
                onAction = if (!isLoggedIn) onOpenLogin else onRefresh
            )
            else -> LazyVerticalStaggeredGrid(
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
                                Text(if (isLoading) "正在加载更多..." else "加载更多排行作品")
                            }
                        }
                    }
                }
            }
        }
    }
}
