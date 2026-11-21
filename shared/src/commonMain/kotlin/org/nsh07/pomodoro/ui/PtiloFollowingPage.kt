package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import org.nsh07.pomodoro.ui.novelfeed.LocalNovelNavigation
import org.nsh07.pomodoro.ui.novelfeed.NovelFeedSource
import org.nsh07.pomodoro.ui.novelfeed.PtiloContentSwitch
import org.nsh07.pomodoro.ui.novelfeed.PtiloContentType
import org.nsh07.pomodoro.ui.novelfeed.PtiloNovelFeed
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
    var contentType by rememberSaveable { mutableStateOf(PtiloContentType.PICTURES) }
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

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = horizontalPad),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "关注动态",
                style = typography.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
                color = colorScheme.onSurface
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                PtiloContentSwitch(contentType) { contentType = it }
                if (!isLoggedIn) {
                    FilledTonalButton(onClick = onOpenLogin, shape = CircleShape) {
                        Text("登录查看关注", style = typography.labelMedium)
                    }
                }
                if (contentType == PtiloContentType.PICTURES) FilledTonalIconButton(onClick = onRefresh, enabled = !isLoading, shapes = IconButtonDefaults.shapes()) {
                    Icon(painterResource(Res.drawable.refresh), contentDescription = "刷新")
                }
            }
        }

        LocalNovelNavigation.current?.let { navigation ->
            PtiloFollowingUserRail(navigation, settings)
        }

        // Restriction tabs
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val tabs = listOf("all" to "全部", "public" to "公开关注", "private" to "悄悄关注")
            tabs.forEach { (key, label) ->
                FilterChip(
                    selected = restrict == key,
                    onClick = { onSelectRestrict(key) },
                    label = { Text(label) },
                    shape = CircleShape
                )
            }
        }

        if (contentType == PtiloContentType.NOVELS) {
            val navigation = LocalNovelNavigation.current
            if (navigation == null || navigation.accountId == null) {
                ExpressiveEmptyCard("登录后查看关注动态", "登录 Pixiv 后可查看关注者的小说。", "登录", onOpenLogin)
            } else {
                PtiloNovelFeed(
                    NovelFeedSource.Following(restrict), navigation.pixiv, navigation.accountId, bottomPadding,
                    onOpenNovel = navigation.selectNovel,
                    onOpenAuthor = navigation.author, onSearchTag = navigation.search
                )
            }
            return@Column
        }

        if (error != null && items.isNotEmpty()) {
            Text(error, color = colorScheme.error, style = typography.bodyMedium)
        }

        when {
            isLoading && items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                ContainedLoadingIndicator(modifier = Modifier.semantics { contentDescription = "正在加载关注动态" })
            }
            error != null && items.isEmpty() -> ExpressiveEmptyCard(
                title = "动态加载失败",
                subtitle = error,
                actionLabel = if (!isLoggedIn) "登录账号" else "重试",
                onAction = if (!isLoggedIn) onOpenLogin else onRefresh
            )
            items.isEmpty() -> ExpressiveEmptyCard(
                title = "暂无关注动态",
                subtitle = if (!isLoggedIn) "请登录账号以获取关注画师的最新作品" else "关注更多画师后即可在此接收最新动态",
                actionLabel = if (!isLoggedIn) "登录账号" else "刷新",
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
                                Text(if (isLoading) "正在加载更多..." else "加载更多动态")
                            }
                        }
                    }
                }
            }
        }
    }
}
