package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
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
import org.koin.compose.koinInject
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.FeedProgressRepository
import org.ptilo.core.domain.FeedProgressStreamKey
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
    onQuickDownload: (IllustSummaryDto) -> Unit,
    headerTrailing: (@Composable RowScope.() -> Unit)? = null,
    accountId: Long? = null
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

    val feedProgressRepo: FeedProgressRepository = koinInject()
    val streamKey = remember(period) {
        FeedProgressStreamKey.ranking(period.apiMode, "all")
    }
    val progressController = rememberPtiloFeedProgressController(
        streamKey = streamKey,
        items = items,
        onRequestMore = onLoadMore.takeIf { hasMore },
        repository = feedProgressRepo,
        accountId = accountId,
        settings = settings
    )

    val activeCategory = period.category
    val includeR18 = settings.showR18TabInRecommend
    val orderedPeriods = remember(activeCategory, includeR18, settings.tabOrders) {
        val base = RankingPeriod.forCategory(activeCategory, includeR18)
        if (activeCategory == RankingCategory.ILLUST) {
            val preferred = resolveTabOrder(settings, PtiloTabGroups.RANKING_PERIOD)
                .mapNotNull { key -> base.find { it.name == key } }
            preferred + base.filterNot { it in preferred }
        } else {
            base
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = horizontalPad),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Top Header Row: "排行榜" + Date Travel button + Refresh
        BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            val wrapActions = !selectedDate.isNullOrBlank() && maxWidth < 460.dp
            val titleBlock: @Composable (Modifier) -> Unit = { mod ->
                PtiloTomatoSectionTitle(
                    title = "排行榜",
                    subtitle = selectedDate?.takeIf { it.isNotBlank() }?.let { "回溯日期：$it" },
                    style = typography.headlineMediumEmphasized,
                    accentRole = ExpressiveShapeRole.HERO_DECOR,
                    accentGroupKey = "ranking_page_title",
                    accentIndex = 2,
                    modifier = mod
                )
            }
            val dateButtons: @Composable () -> Unit = {
                if (!selectedDate.isNullOrBlank()) {
                    FilledTonalButton(onClick = onClearDate, shape = shapes.medium) {
                        Text("重置为今日", style = typography.labelSmall, maxLines = 1, softWrap = false)
                    }
                }
                FilledTonalButton(onClick = onOpenDatePicker, shape = shapes.medium) {
                    Text(
                        text = if (selectedDate.isNullOrBlank()) "时间旅行 📅" else selectedDate,
                        style = typography.labelMedium,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                if (!isLoggedIn && !isCompact) {
                    FilledTonalButton(onClick = onOpenLogin, shape = shapes.medium) {
                        Text("登录解锁完整排行", style = typography.labelMedium, maxLines = 1, softWrap = false)
                    }
                }
            }
            val refreshButton: @Composable () -> Unit = {
                PtiloExpressiveIconAction(
                    icon = Res.drawable.refresh,
                    contentDescription = "刷新",
                    tooltipText = "刷新排行榜",
                    enabled = !isLoading,
                    size = 44.dp,
                    morphGroupKey = "ranking_refresh",
                    onClick = onRefresh
                )
            }

            if (wrapActions) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        titleBlock(Modifier.weight(1f))
                        refreshButton()
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.Start)
                    ) {
                        headerTrailing?.invoke(this)
                        dateButtons()
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    titleBlock(Modifier.weight(1f))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        headerTrailing?.invoke(this)
                        dateButtons()
                        refreshButton()
                    }
                }
            }
        }

        // Shaft 排行榜一级分类（插画 / 漫画）+ 完整模式横滑条
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PtiloConnectedTabGroup(
                items = RankingCategory.entries,
                selectedItem = activeCategory,
                label = { it.label },
                onSelect = { nextCat ->
                    if (nextCat != activeCategory) {
                        onSelectPeriod(RankingPeriod.forCategory(nextCat, includeR18).first())
                    }
                },
                scrollable = false
            )
            PtiloConnectedTabGroup(
                items = orderedPeriods,
                selectedItem = orderedPeriods.firstOrNull { it == period } ?: orderedPeriods.first(),
                label = { it.label },
                onSelect = onSelectPeriod,
                scrollable = true,
                checkedContainerColor = colorScheme.secondaryContainer,
                checkedContentColor = colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f)
            )
            PtiloFeedLayoutSwitch(FeedLayoutDestination.RANKING, settings, showLabel = !isCompact)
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
            else -> PtiloIllustFeedLayout(
                items = items,
                settings = settings,
                layoutMode = settings.rankingFeedLayout,
                selectedId = selectedId,
                bottomPadding = bottomPadding,
                minCardWidth = gridMinDp,
                spacing = spacing,
                onSelectIllust = onSelectIllust,
                onQuickDownload = onQuickDownload,
                hasMore = hasMore,
                isLoading = isLoading,
                onLoadMore = onLoadMore,
                loadMoreLabel = "加载更多排行作品",
                progressController = progressController,
                muteContext = org.ptilo.core.domain.MuteFilterContext.DISCOVER,
            )
        }
    }
}
