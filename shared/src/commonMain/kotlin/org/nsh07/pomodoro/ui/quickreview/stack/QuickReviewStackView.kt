package org.nsh07.pomodoro.ui.quickreview.stack

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.LocalPtiloOpenArtist
import org.nsh07.pomodoro.ui.PtiloArtistIdentityRow
import org.nsh07.pomodoro.ui.PtiloArtistStatusStore
import org.nsh07.pomodoro.ui.PtiloAsyncImage
import org.nsh07.pomodoro.ui.PtiloBookmarkStore
import org.nsh07.pomodoro.ui.PtiloCardTags
import org.nsh07.pomodoro.ui.PtiloDetailHighlightStore
import org.nsh07.pomodoro.ui.PtiloExpressiveBookmarkButton
import org.nsh07.pomodoro.ui.PtiloExpressiveIconAction
import org.nsh07.pomodoro.ui.PtiloKeepStore
import org.nsh07.pomodoro.ui.PtiloMasonryMediaCarousel
import org.nsh07.pomodoro.ui.PtiloMuteStore
import org.nsh07.pomodoro.ui.ptiloSharedArtwork
import org.nsh07.pomodoro.ui.rememberSocialImagePage
import org.nsh07.pomodoro.ui.resolveIllustMediaUrls
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.archive_filled
import tomato.shared.generated.resources.download

/**
 * 快速回顾页的卡片栈视图：
 * - 接入真实作品队列与持久化的 [org.ptilo.core.domain.StackReviewSettings]；
 * - 卡片内多图作品继续复用 Expressive 横向轮播，与纵向卡片栈拖拽正交不冲突；
 * - 保留底部安全留白，避免遮挡快速回顾底部悬浮操作栏。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun QuickReviewStackView(
    works: List<IllustSummaryDto>,
    settings: PtiloSettings,
    bottomPadding: Dp,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    onOpenAuthor: ((Long, String) -> Unit)? = null,
    onCurrentIndexChanged: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val stackItems = remember(works) {
        works.map { StackReviewItem(id = it.id.toString(), content = it) }
    }
    val stackState = rememberStackReviewState(
        items = stackItems,
        config = settings.ptiloExtensions.stackReview
    )

    LaunchedEffect(stackState.currentIndex) {
        onCurrentIndexChanged?.invoke(stackState.currentIndex)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(bottom = bottomPadding)
            .testTag("quick_review_stack_view"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 轻量状态与快捷操作条（撤销 / 展开多卡）
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    shape = CircleShape,
                    color = colorScheme.secondaryContainer,
                    contentColor = colorScheme.onSecondaryContainer
                ) {
                    Text(
                        text = if (works.isEmpty()) "0/0" else "${stackState.currentIndex + 1}/${works.size}",
                        style = typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        maxLines = 1
                    )
                }
                Text(
                    text = if (stackState.phase == ReviewPhase.Expanded) "点击卡片聚焦" else "下拉切卡 · 深拉展开",
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (stackState.canUndo) {
                    FilledTonalButton(
                        onClick = { stackState.undo() },
                        enabled = !stackState.isSettling,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text("撤销", style = typography.labelMedium, maxLines = 1, softWrap = false)
                    }
                }
                OutlinedButton(
                    onClick = {
                        if (stackState.phase == ReviewPhase.Expanded) stackState.collapse()
                        else stackState.triggerExpand()
                    },
                    enabled = stackState.phase == ReviewPhase.Expanded || (stackState.phase == ReviewPhase.Collapsed && stackState.hasNext),
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (stackState.phase == ReviewPhase.Expanded) "收起" else "展开",
                        style = typography.labelMedium,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            StackReviewEngine(state = stackState) { item, isExpanded, isFocused ->
                QuickReviewStackIllustCard(
                    illust = item.content,
                    settings = settings,
                    isExpanded = isExpanded,
                    isFocused = isFocused,
                    onOpenDetail = { pageIndex ->
                        PtiloDetailHighlightStore.markDetailEntered(item.content.id)
                        if (pageIndex != null) {
                            settings.rememberSocialImagePage(item.content.id, pageIndex)
                        }
                        onSelectIllust(item.content)
                    },
                    onQuickDownload = { onQuickDownload(item.content) },
                    onOpenAuthor = onOpenAuthor
                )
            }
        }
    }
}

@Composable
private fun QuickReviewStackIllustCard(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    isExpanded: Boolean,
    isFocused: Boolean,
    onOpenDetail: (pageIndex: Int?) -> Unit,
    onQuickDownload: () -> Unit,
    onOpenAuthor: ((Long, String) -> Unit)?
) {
    val openArtistFromLocal = LocalPtiloOpenArtist.current
    val resolvedOpenArtist: (() -> Unit)? = when {
        illust.authorId <= 0L -> null
        onOpenAuthor != null -> ({ onOpenAuthor(illust.authorId, illust.authorName) })
        openArtistFromLocal != null -> ({ openArtistFromLocal(illust.authorId, illust.authorName) })
        else -> null
    }
    val bookmarkOverrides by PtiloBookmarkStore.overrides.collectAsState()
    val bookmarked = bookmarkOverrides[illust.id] ?: illust.isBookmarked
    val keptIds by PtiloKeepStore.keptIds.collectAsState()
    val isKept = keptIds.contains(illust.id)
    val mediaUrls = remember(illust.pageUrls, illust.previewUrl, illust.pageCount) {
        resolveIllustMediaUrls(illust)
    }
    val useCarousel = !isExpanded && settings.feedPresentation.masonryMultiImageCarousel && mediaUrls.size > 1
    var activePage by remember(illust.id, mediaUrls.size) { mutableIntStateOf(0) }

    if (!LocalInspectionMode.current) {
        LaunchedEffect(illust.id, illust.isBookmarked, bookmarked) {
            PtiloBookmarkStore.seedBookmarked(illust.id, illust.isBookmarked)
            PtiloArtistStatusStore.observeIllustSignals(
                illust = illust,
                isBookmarked = bookmarked,
                isWorkOrTagMuted = PtiloMuteStore.isWorkMuted(illust.id) || illust.tags.any { PtiloMuteStore.isTagMuted(it) }
            )
            org.nsh07.pomodoro.ui.stats.PtiloStatsTracker.recordImpression(illust)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (!isExpanded && !useCarousel) {
                    Modifier.clickable(role = Role.Button, onClickLabel = "查看作品详情") {
                        onOpenDetail(null)
                    }
                } else Modifier
            )
    ) {
        if (useCarousel) {
            PtiloMasonryMediaCarousel(
                illust = illust,
                urls = mediaUrls,
                settings = settings,
                itemCornerRadius = 22.dp,
                showPageDots = false,
                onSelectPage = { pageIdx -> onOpenDetail(pageIdx) },
                onCurrentPageChange = { activePage = it },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val sharedMod = if (isFocused && !isExpanded) Modifier.ptiloSharedArtwork(illust.id) else Modifier
            PtiloAsyncImage(
                url = illust.previewUrl,
                settings = settings,
                contentDescription = illust.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().then(sharedMod)
            )
        }

        // 顶部角标与快捷收藏/留存/下载
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopStart)
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (illust.pageCount > 1 || mediaUrls.size > 1) {
                    val pageText = if (useCarousel) {
                        "${(activePage + 1).coerceIn(1, mediaUrls.size)}/${mediaUrls.size}P"
                    } else {
                        "${maxOf(illust.pageCount, mediaUrls.size)}P"
                    }
                    Surface(shape = RoundedCornerShape(8.dp), color = Color.Black.copy(alpha = 0.65f)) {
                        Text(
                            text = pageText,
                            style = typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                if (illust.isAi) {
                    Surface(shape = RoundedCornerShape(8.dp), color = colorScheme.tertiaryContainer) {
                        Text(
                            text = "AI",
                            style = typography.labelSmall,
                            color = colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                if (illust.isR18) {
                    Surface(shape = RoundedCornerShape(8.dp), color = colorScheme.errorContainer) {
                        Text(
                            text = "R-18",
                            style = typography.labelSmall,
                            color = colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (isKept) {
                    Surface(
                        shape = CircleShape,
                        color = colorScheme.secondaryContainer.copy(alpha = 0.92f),
                        contentColor = colorScheme.onSecondaryContainer
                    ) {
                        Box(Modifier.padding(6.dp), contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(Res.drawable.archive_filled),
                                contentDescription = "已留存",
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
                PtiloExpressiveBookmarkButton(
                    bookmarked = bookmarked,
                    onClick = { PtiloBookmarkStore.toggle(illust) },
                    overlay = true,
                    size = 34.dp,
                    iconSize = 17.dp
                )
                if (settings.cardShowQuickDownload) {
                    PtiloExpressiveIconAction(
                        icon = Res.drawable.download,
                        contentDescription = "下载",
                        tooltipText = null,
                        onClick = onQuickDownload,
                        size = 34.dp,
                        iconSize = 16.dp,
                        containerColor = Color.Black.copy(alpha = 0.52f),
                        contentColor = Color.White,
                        morphGroupKey = "stack_review_dl"
                    )
                }
            }
        }

        // 底部作品信息浮层
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomStart)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                    )
                )
                .padding(horizontal = 14.dp, vertical = if (isExpanded) 10.dp else 14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = illust.title.ifBlank { "无题 #${illust.id}" },
                    style = if (isExpanded) typography.titleSmall else typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = if (isExpanded) 1 else 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (!isExpanded && illust.tags.isNotEmpty()) {
                    PtiloCardTags(illust = illust, color = Color.White, compact = true, maxLines = 1)
                }
                val authorLine = buildList {
                    if (illust.authorName.isNotBlank()) add(illust.authorName)
                    add("收藏 ${illust.totalBookmarks}")
                }.joinToString(" · ")
                PtiloArtistIdentityRow(
                    authorId = illust.authorId,
                    authorName = illust.authorName,
                    authorAvatarUrl = illust.authorAvatarUrl,
                    settings = settings,
                    showAvatar = settings.cardShowAuthorAvatar,
                    displayText = authorLine,
                    avatarSize = if (isExpanded) 18.dp else 22.dp,
                    overlay = true,
                    textStyle = if (isExpanded) typography.labelSmall else typography.bodySmall,
                    onClick = resolvedOpenArtist
                )
            }
        }
    }
}

@Preview(name = "QuickReviewStackView · Light 360dp", widthDp = 360, heightDp = 640)
@Composable
private fun QuickReviewStackViewLightPreview() {
    val works = listOf(
        IllustSummaryDto(
            id = 2001L,
            title = "晨光下的白羽观测站",
            authorId = 10L,
            authorName = "画师 A",
            width = 1000,
            height = 1400,
            pageCount = 3,
            totalBookmarks = 5240,
            totalViews = 21000,
            isBookmarked = false,
            isAi = false,
            isR18 = false,
            tags = listOf("原创", "光影", "风景"),
            previewUrl = "preview://stack/1.jpg",
            pageUrls = listOf("preview://stack/1.jpg", "preview://stack/2.jpg", "preview://stack/3.jpg")
        ),
        IllustSummaryDto(
            id = 2002L,
            title = "雨后霓虹电车站",
            authorId = 11L,
            authorName = "画师 B",
            width = 1200,
            height = 900,
            pageCount = 1,
            totalBookmarks = 3120,
            totalViews = 11800,
            isBookmarked = true,
            isAi = false,
            isR18 = false,
            tags = listOf("夜景", "城市"),
            previewUrl = "preview://stack/4.jpg"
        )
    )
    TomatoTheme(darkTheme = false, dynamicColor = false) {
        Surface(color = colorScheme.surface) {
            Box(Modifier.fillMaxSize().padding(12.dp)) {
                QuickReviewStackView(
                    works = works,
                    settings = PtiloSettings(),
                    bottomPadding = 16.dp,
                    onSelectIllust = {},
                    onQuickDownload = {}
                )
            }
        }
    }
}
