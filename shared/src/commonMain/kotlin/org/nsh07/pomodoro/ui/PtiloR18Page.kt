package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.koinInject
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.FeedProgressRepository
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.refresh

enum class R18ChannelMode(val label: String, val apiMode: String) {
    DAY_R18("今日 R-18", "day_r18"),
    WEEK_R18("本周 R-18", "week_r18"),
    MALE_R18("男性向 R-18", "day_male_r18"),
    FEMALE_R18("女性向 R-18", "day_female_r18"),
    R18G("R-18G", "week_r18g")
}

/**
 * Shaft 隐藏 R-18 专区 Tab（Material 3 Expressive 规范）：
 * 支持今日/本周/男性向/女性向/R-18G 榜单切换与瀑布流展示，可在 Dock 自定义中按需显隐。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloR18Page(
    mode: R18ChannelMode,
    items: List<IllustSummaryDto>,
    hasMore: Boolean,
    selectedId: Long?,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    isLoading: Boolean,
    error: String?,
    isLoggedIn: Boolean,
    bottomPadding: Dp,
    onSelectMode: (R18ChannelMode) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenLogin: () -> Unit,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    accountId: Long? = null
) {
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
    val streamKey = remember(mode) { "r18:${mode.apiMode}" }
    val progressController = rememberPtiloFeedProgressController(
        streamKey = streamKey,
        items = items,
        onRequestMore = onLoadMore.takeIf { hasMore },
        repository = feedProgressRepo,
        accountId = accountId,
        settings = settings
    )

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = horizontalPad),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PtiloTomatoSectionTitle(
                    title = "R-18 专区",
                    style = typography.headlineMediumEmphasized,
                    accentRole = ExpressiveShapeRole.HERO_DECOR,
                    accentGroupKey = "r18_page_title",
                    accentIndex = 1,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Surface(shape = CircleShape, color = colorScheme.errorContainer) {
                    Text(
                        text = "18+",
                        style = typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = colorScheme.onErrorContainer,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!isLoggedIn) {
                    FilledTonalButton(onClick = onOpenLogin, shape = CircleShape) {
                        Text("登录解锁", style = typography.labelMedium)
                    }
                }
                PtiloExpressiveIconAction(
                    icon = Res.drawable.refresh,
                    contentDescription = "刷新",
                    onClick = onRefresh,
                    enabled = !isLoading,
                    size = 40.dp,
                    iconSize = 20.dp,
                    morphGroupKey = "r18_refresh",
                    morphIndex = 0
                )
            }
        }

        PtiloFeedLayoutFilterBar(FeedLayoutDestination.R18, settings) {
            PtiloConnectedTabGroup(
                items = R18ChannelMode.entries,
                selectedItem = mode,
                label = { it.label },
                onSelect = onSelectMode
            )
        }

        when {
            !isLoggedIn -> ExpressiveEmptyCard(
                title = "需要登录 Pixiv 账号",
                subtitle = "R-18 专区需使用已开启成人内容浏览权限的账号登录后查看。",
                actionLabel = "立即登录",
                onAction = onOpenLogin
            )
            isLoading && items.isEmpty() -> PtiloCenteredStatusBox(bottomPadding = bottomPadding) {
                ContainedLoadingIndicator(modifier = Modifier.semantics { contentDescription = "正在加载 R-18 内容" })
            }
            error != null && items.isEmpty() -> ExpressiveEmptyCard(
                title = "加载失败",
                subtitle = error,
                actionLabel = "重试",
                onAction = onRefresh
            )
            else -> PtiloIllustFeedLayout(
                items = items,
                settings = settings,
                layoutMode = settings.r18FeedLayout,
                selectedId = selectedId,
                bottomPadding = bottomPadding,
                minCardWidth = gridMinDp,
                spacing = spacing,
                onSelectIllust = onSelectIllust,
                onQuickDownload = onQuickDownload,
                hasMore = hasMore,
                isLoading = isLoading,
                onLoadMore = onLoadMore,
                loadMoreLabel = "加载更多",
                progressController = progressController,
                muteContext = org.ptilo.core.domain.MuteFilterContext.DISCOVER,
            )
        }
    }
}
