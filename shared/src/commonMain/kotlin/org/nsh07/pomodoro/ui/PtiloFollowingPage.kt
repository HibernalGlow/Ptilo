package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.novelfeed.FeedSnapshot
import org.nsh07.pomodoro.ui.novelfeed.LocalNovelNavigation
import org.nsh07.pomodoro.ui.novelfeed.NovelFeedEntry
import org.nsh07.pomodoro.ui.novelfeed.NovelFeedSource
import org.nsh07.pomodoro.ui.novelfeed.PtiloMediaLens
import org.nsh07.pomodoro.ui.novelfeed.PtiloMediaLensSelector
import org.nsh07.pomodoro.ui.novelfeed.PtiloUnifiedFeedLayout
import org.nsh07.pomodoro.ui.novelfeed.ptiloMediaLensPreference
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.FeedMediaSurface
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.refresh

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloFollowingPage(
    restrict: String,
    items: List<IllustSummaryDto>,
    hasMore: Boolean,
    selectedId: Long?,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    isLoading: Boolean,
    error: String?,
    isLoggedIn: Boolean,
    bottomPadding: Dp,
    onSelectRestrict: (String) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenLogin: () -> Unit,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit
) {
    val (lens, selectLens) = ptiloMediaLensPreference(FeedMediaSurface.FOLLOWING)
    val isPhone = windowTier == PtiloWindowTier.PHONE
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

    val navigation = LocalNovelNavigation.current
    val scope = rememberCoroutineScope()
    // 手动刷新动态时一并刷新推荐画师；平时只有切到本页才会自动刷新。
    val refreshRecommendedArtists: () -> Unit = {
        val nav = navigation
        val accountId = nav?.accountId
        if (nav != null && accountId != null) {
            scope.launch { PtiloRecommendedArtistsStore.refresh(accountId, nav.pixiv) }
        }
    }
    val novelSource = NovelFeedSource.Following(restrict)
    val novelFeedState = if (navigation != null && navigation.accountId != null) {
        navigation.feedStore.feedFor(novelSource)
    } else null
    LaunchedEffect(novelFeedState, novelSource, lens, isLoggedIn) {
        if (isLoggedIn && lens != PtiloMediaLens.PICTURES && novelFeedState != null) {
            novelFeedState.loadIfNeeded(novelSource)
        }
    }
    val novelSnapshot = novelFeedState?.snapshot ?: FeedSnapshot<NovelFeedEntry>()
    LaunchedEffect(items) {
        if (items.isNotEmpty()) {
            PtiloArtistStatusStore.seedFollowedUsers(items.map { it.authorId })
        }
    }

    PtiloScrollAwayHeader(
        enabled = windowTier != PtiloWindowTier.DESKTOP,
        resetKey = Triple(lens, restrict, isLoading),
        modifier = Modifier.fillMaxSize().padding(horizontal = horizontalPad),
        header = {
        Column(
            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            PtiloTomatoSectionTitle(
                title = "关注动态",
                style = typography.headlineMediumEmphasized,
                accentRole = ExpressiveShapeRole.HERO_DECOR,
                accentGroupKey = "following_page_title",
                accentIndex = 1
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (navigation != null) {
                    PtiloMediaLensSelector(
                        selected = lens,
                        onSelect = selectLens,
                        modifier = Modifier.weight(1f, fill = false),
                        compact = isPhone,
                        counts = mapOf(
                            PtiloMediaLens.ALL to (items.size + novelSnapshot.items.size),
                            PtiloMediaLens.PICTURES to items.size,
                            PtiloMediaLens.NOVELS to novelSnapshot.items.size
                        )
                    )
                }
                if (!isLoggedIn && !isPhone) {
                    FilledTonalButton(onClick = onOpenLogin, shape = shapes.large) {
                        Text("登录查看关注", style = typography.labelMedium)
                    }
                }
                PtiloExpressiveIconAction(
                    icon = Res.drawable.refresh,
                    contentDescription = "刷新",
                    tooltipText = "刷新关注动态",
                    enabled = !(isLoading || novelSnapshot.loading),
                    size = 44.dp,
                    morphGroupKey = "following_refresh",
                    onClick = {
                        if (lens != PtiloMediaLens.NOVELS) onRefresh()
                        if (lens != PtiloMediaLens.PICTURES) novelFeedState?.refresh()
                        refreshRecommendedArtists()
                    }
                )
            }
        }

        navigation?.let { nav ->
            PtiloFollowingUserRail(
                navigation = nav,
                settings = settings,
                selectedId = selectedId,
                onSelectIllust = onSelectIllust,
                onQuickDownload = onQuickDownload
            )
        }

        PtiloFeedLayoutFilterBar(FeedLayoutDestination.FOLLOWING, settings, showSwitch = lens != PtiloMediaLens.NOVELS) {
            val tabs = listOf("all" to "全部", "public" to "公开关注", "private" to "悄悄关注")
            tabs.forEach { (key, label) ->
                val isSelected = restrict == key
                ToggleButton(
                    checked = isSelected,
                    onCheckedChange = { if (it) onSelectRestrict(key) },
                    colors = ToggleButtonDefaults.colors(
                        containerColor = colorScheme.surfaceContainerHigh,
                        contentColor = colorScheme.onSurfaceVariant,
                        checkedContainerColor = colorScheme.primaryContainer,
                        checkedContentColor = colorScheme.onPrimaryContainer
                    ),
                    shapes = ToggleButtonShapes(
                        shape = shapes.medium,
                        pressedShape = shapes.small,
                        checkedShape = CircleShape
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    if (isSelected) {
                        Icon(
                            painter = painterResource(Res.drawable.check),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                    }
                    Text(label, style = typography.labelLarge, maxLines = 1, softWrap = false)
                }
            }
        }

        if (error != null && items.isNotEmpty() && lens != PtiloMediaLens.NOVELS) {
            Text(error, color = colorScheme.error, style = typography.bodyMedium)
        }
        } // end header Column
        }, // end header slot
        content = {
            Box(Modifier.fillMaxSize()) {

        val showEmptyAuth = !isLoggedIn && (lens == PtiloMediaLens.NOVELS || (items.isEmpty() && !isLoading))
        val bothLoading = (isLoading || (lens != PtiloMediaLens.PICTURES && novelSnapshot.loading)) &&
            items.isEmpty() && novelSnapshot.items.isEmpty()
        val allEmpty = when (lens) {
            PtiloMediaLens.ALL -> items.isEmpty() && novelSnapshot.items.isEmpty() && !isLoading && !novelSnapshot.loading
            PtiloMediaLens.PICTURES -> items.isEmpty() && !isLoading
            PtiloMediaLens.NOVELS -> novelSnapshot.items.isEmpty() && !novelSnapshot.loading
        }

        when {
            showEmptyAuth -> ExpressiveEmptyCard(
                title = "登录后查看关注动态",
                subtitle = "登录 Pixiv 后即可在同一时间线查看关注画师的插画与小说更新。",
                actionLabel = "登录账号",
                onAction = onOpenLogin
            )
            bothLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                ContainedLoadingIndicator(modifier = Modifier.semantics { contentDescription = "正在加载关注动态" })
            }
            error != null && items.isEmpty() && lens == PtiloMediaLens.PICTURES -> ExpressiveEmptyCard(
                title = "动态加载失败",
                subtitle = error,
                actionLabel = "重试",
                onAction = onRefresh
            )
            allEmpty -> ExpressiveEmptyCard(
                title = "暂无关注动态",
                subtitle = "关注更多创作者后即可在此接收最新插画与小说动态",
                actionLabel = "刷新",
                onAction = {
                    if (lens != PtiloMediaLens.NOVELS) onRefresh()
                    if (lens != PtiloMediaLens.PICTURES) novelFeedState?.refresh()
                    refreshRecommendedArtists()
                }
            )
            else -> org.nsh07.pomodoro.ui.quickreview.FollowingImageMarks(navigation?.accountId, items) {
                PtiloUnifiedFeedLayout(
                    lens = if (navigation == null) PtiloMediaLens.PICTURES else lens,
                    illustItems = items,
                    novelSnapshot = novelSnapshot,
                    settings = settings,
                    layoutMode = settings.followingFeedLayout,
                    selectedIllustId = selectedId,
                    bottomPadding = bottomPadding,
                    minCardWidth = gridMinDp,
                    spacing = spacing,
                    illustHasMore = hasMore,
                    illustLoading = isLoading,
                    onLoadMoreIllusts = onLoadMore,
                    onSelectIllust = onSelectIllust,
                    onQuickDownload = onQuickDownload,
                    onOpenNovel = { novel -> navigation?.selectNovel?.invoke(novel) },
                    onOpenAuthor = navigation?.author,
                    onSearchTag = navigation?.search,
                    onRefreshNovels = { novelFeedState?.refresh() },
                    onRetryNovels = { novelFeedState?.retry() },
                    onLoadMoreNovels = { novelFeedState?.loadMore() }
                )
            }
        }
            }
        }
    ) // end PtiloScrollAwayHeader
}
