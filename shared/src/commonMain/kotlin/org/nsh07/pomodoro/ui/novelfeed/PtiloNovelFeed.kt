package org.nsh07.pomodoro.ui.novelfeed

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import androidx.compose.foundation.clickable
import org.nsh07.pomodoro.ui.ExpressiveEmptyCard
import org.nsh07.pomodoro.ui.ViewportChangeEffect
import org.nsh07.pomodoro.ui.LocalPtiloOpenArtist
import org.nsh07.pomodoro.ui.PtiloAsyncImage
import org.nsh07.pomodoro.ui.PtiloAuthorAvatar
import org.nsh07.pomodoro.ui.PtiloScrollToTopEffect
import org.nsh07.pomodoro.ui.quickreview.LocalNovelReadMarks
import org.nsh07.pomodoro.ui.quickreview.QuickReviewReadState
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.mobile_text
import tomato.shared.generated.resources.palette

/**
 * Material 3 Expressive 内联内容切换按钮（插画/漫画 ↔ 小说）：
 * - 非 Tab / 非 SegmentedButton，固定高度可自然融入任意顶栏或工具行，不单开一行；
 * - 点击一键弹性形变切换：容器配色在 secondaryContainer / tertiaryContainer 之间平滑过渡，
 *   圆角随内容形态与按压状态做弹簧形变，图标与单行短标签做弹簧纵滑过渡。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloContentSwitch(
    contentType: PtiloContentType,
    modifier: Modifier = Modifier,
    onSelect: (PtiloContentType) -> Unit
) {
    val isNovel = contentType == PtiloContentType.NOVELS
    val nextType = if (isNovel) PtiloContentType.PICTURES else PtiloContentType.NOVELS
    val motion = motionScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val cornerRadius by animateDpAsState(
        targetValue = when {
            pressed -> 11.dp
            isNovel -> 14.dp
            else -> 20.dp
        },
        animationSpec = motion.fastSpatialSpec(),
        label = "content_switch_corner"
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = motion.fastSpatialSpec(),
        label = "content_switch_scale"
    )
    val containerColor by animateColorAsState(
        targetValue = if (isNovel) colorScheme.tertiaryContainer else colorScheme.secondaryContainer,
        animationSpec = motion.fastEffectsSpec(),
        label = "content_switch_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (isNovel) colorScheme.onTertiaryContainer else colorScheme.onSecondaryContainer,
        animationSpec = motion.fastEffectsSpec(),
        label = "content_switch_fg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isNovel) colorScheme.tertiary.copy(alpha = 0.28f) else colorScheme.secondary.copy(alpha = 0.24f),
        animationSpec = motion.fastEffectsSpec(),
        label = "content_switch_border"
    )

    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below),
        tooltip = {
            PlainTooltip {
                Text(if (isNovel) "当前为小说，点击切换为插画 / 漫画" else "当前为插画 / 漫画，点击切换为小说")
            }
        },
        state = rememberTooltipState(),
        modifier = modifier
    ) {
        Surface(
            onClick = { onSelect(nextType) },
            interactionSource = interactionSource,
            shape = RoundedCornerShape(cornerRadius),
            color = containerColor,
            contentColor = contentColor,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier
                .height(38.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AnimatedContent(
                    targetState = isNovel,
                    transitionSpec = {
                        val dir = if (targetState) 1 else -1
                        (fadeIn(motion.fastEffectsSpec()) + slideInVertically(motion.fastSpatialSpec()) { it / 2 * dir })
                            .togetherWith(fadeOut(motion.fastEffectsSpec()) + slideOutVertically(motion.fastSpatialSpec()) { -it / 2 * dir })
                    },
                    label = "content_switch_body"
                ) { novelMode ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            painter = painterResource(if (novelMode) Res.drawable.mobile_text else Res.drawable.palette),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (novelMode) "小说" else "插画",
                            style = typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                Text(
                    text = "⇄",
                    style = typography.labelMedium,
                    color = contentColor.copy(alpha = 0.72f),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
fun PtiloFollowingRestrict(restrict: String, onSelect: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        listOf("all" to "全部", "public" to "公开关注", "private" to "悄悄关注").forEach { (id, label) ->
            FilterChip(selected = restrict == id, onClick = { onSelect(id) }, label = { Text(label) })
        }
    }
}

@Composable
fun rememberNovelFeedState(pixiv: PixivUseCases, accountId: Long?): CursorFeedState<NovelFeedSource, NovelFeedEntry> {
    val scope = rememberCoroutineScope()
    val state = remember(pixiv, accountId) {
        CursorFeedState(scope, { pixiv.accountRepository.getActiveAccount()?.userId }, { it: NovelFeedEntry -> it.novel.id }) {
            source: NovelFeedSource, cursor -> pixiv.fetchNovelFeed(source, cursor)
        }
    }
    DisposableEffect(state) { onDispose { state.reset() } }
    return state
}

@Composable
fun PtiloNovelFeed(
    source: NovelFeedSource,
    pixiv: PixivUseCases,
    accountId: Long?,
    bottomPadding: Dp,
    refreshKey: Int = 0,
    onOpenNovel: (NovelSummaryDto) -> Unit,
    onOpenAuthor: ((Long, String) -> Unit)? = null,
    onSearchTag: ((String) -> Unit)? = null,
    onOpenMarker: ((NovelFeedEntry) -> Unit)? = null,
    onOpenRanking: (() -> Unit)? = null,
    feedState: CursorFeedState<NovelFeedSource, NovelFeedEntry>? = null
) {
    val nav = LocalNovelNavigation.current
    val state = feedState ?: nav?.feedStore?.feedFor(source) ?: rememberNovelFeedState(pixiv, accountId)
    var lastRefreshKey by remember(state, source) { mutableIntStateOf(refreshKey) }
    LaunchedEffect(state, source, refreshKey) {
        if (refreshKey != lastRefreshKey) {
            lastRefreshKey = refreshKey
            state.refresh()
        } else {
            state.loadIfNeeded(source)
        }
    }
    key(source, accountId) {
        PtiloNovelFeedList(
            snapshot = state.snapshot,
            bottomPadding = bottomPadding,
            onRefresh = {
                if (source == NovelFeedSource.Recommended && nav != null) nav.feedStore.refreshRecommended()
                else state.refresh()
            },
            onRetry = state::retry,
            onLoadMore = state::loadMore,
            onOpenNovel = onOpenNovel,
            onOpenAuthor = onOpenAuthor,
            onSearchTag = onSearchTag,
            onOpenMarker = onOpenMarker,
            onOpenRanking = onOpenRanking
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloNovelFeedList(
    snapshot: FeedSnapshot<NovelFeedEntry>,
    bottomPadding: Dp,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenNovel: (NovelSummaryDto) -> Unit,
    onOpenAuthor: ((Long, String) -> Unit)? = null,
    onSearchTag: ((String) -> Unit)? = null,
    onOpenMarker: ((NovelFeedEntry) -> Unit)? = null,
    onOpenRanking: (() -> Unit)? = null,
    onViewportChange: ((Int, Int) -> Unit)? = null,
    initialViewport: Pair<Int, Int> = 0 to 0
) {
    val showRanking = onOpenRanking != null && snapshot.rankingPreview.isNotEmpty()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onRefresh, enabled = !snapshot.loading) { Text("刷新小说") }
        }
        when {
            snapshot.loading && snapshot.items.isEmpty() && !showRanking -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                ContainedLoadingIndicator()
            }
            snapshot.error != null && snapshot.items.isEmpty() && !showRanking -> ExpressiveEmptyCard(
                "小说加载失败", snapshot.error, "重试", onRetry
            )
            snapshot.loaded && snapshot.items.isEmpty() && snapshot.nextCursor == null && !showRanking -> ExpressiveEmptyCard(
                "暂无小说", "这里还没有可显示的小说，可以刷新或切换内容来源。", "刷新", onRefresh
            )
            else -> {
                val state = rememberLazyListState(initialViewport.first, initialViewport.second)
                PtiloScrollToTopEffect { state.animateScrollToItem(0) }
                ViewportChangeEffect({ state.firstVisibleItemIndex }, { state.firstVisibleItemScrollOffset }, onViewportChange)
                LazyColumn(
                    state = state,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = bottomPadding),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                if (onOpenRanking != null && showRanking) {
                    item(key = "ranking-preview") {
                        NovelRankingPreview(snapshot.rankingPreview.map { it.novel }, onOpenNovel, onOpenRanking)
                    }
                }
                items(snapshot.items, key = { it.novel.id }) { entry ->
                    PtiloNovelCard(entry, onOpen = {
                        if (entry.markerPage != null && onOpenMarker != null) onOpenMarker(entry)
                        else onOpenNovel(entry.novel)
                    }, onOpenAuthor, onSearchTag)
                }
                snapshot.persistenceWarning?.let { warning ->
                    item(key = "history-warning") {
                        Text(warning, color = MaterialTheme.colorScheme.error)
                    }
                }
                snapshot.error?.let { message ->
                    item(key = "error") {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(message, color = MaterialTheme.colorScheme.error)
                            TextButton(onClick = onRetry, enabled = !snapshot.loading) { Text("重试失败的请求") }
                        }
                    }
                }
                if (snapshot.nextCursor != null) {
                    item(key = "more") {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            FilledTonalButton(onClick = onLoadMore, enabled = !snapshot.loading, shape = CircleShape) {
                                Text(if (snapshot.loading) "正在加载…" else "加载更多小说")
                            }
                        }
                    }
                }
                if (snapshot.loading && (snapshot.items.isNotEmpty() || showRanking)) {
                    item(key = "loading") { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                }
                }
            }
        }
    }
}

@Composable
fun PtiloNovelCard(
    entry: NovelFeedEntry,
    onOpen: () -> Unit,
    onOpenAuthor: ((Long, String) -> Unit)? = null,
    onSearchTag: ((String) -> Unit)? = null,
    settings: PtiloSettings? = LocalNovelNavigation.current?.settings
) {
    val novel = entry.novel
    val readMark = LocalNovelReadMarks.current[novel.id]
    val read = (novel.isBookmarked && readMark?.ignoreBookmarkRead != true) || readMark?.let { it.status == QuickReviewReadState.READ || 0 in it.seenPages } == true
    Card(onClick = onOpen, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .width(86.dp)
                    .height(120.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center
            ) {
                if (novel.coverUrl.isNotBlank() && settings != null) {
                    PtiloAsyncImage(
                        url = novel.coverUrl,
                        settings = settings,
                        contentDescription = novel.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        painter = painterResource(Res.drawable.mobile_text),
                        contentDescription = null,
                        tint = colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    novel.title.ifBlank { "小说 #${novel.id}" },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (read) Text("已读", style = MaterialTheme.typography.labelMedium, color = colorScheme.tertiary)
                val openArtistFromLocal = LocalPtiloOpenArtist.current
                val resolvedOpenAuthor: (() -> Unit)? = when {
                    novel.authorId > 0 && onOpenAuthor != null -> ({ onOpenAuthor(novel.authorId, novel.authorName) })
                    novel.authorId > 0 && openArtistFromLocal != null -> ({ openArtistFromLocal(novel.authorId, novel.authorName) })
                    else -> null
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clip(CircleShape)
                        .then(if (resolvedOpenAuthor != null) Modifier.clickable(onClick = resolvedOpenAuthor) else Modifier)
                        .padding(end = 4.dp, top = 2.dp, bottom = 2.dp)
                ) {
                    PtiloAuthorAvatar(
                        avatarUrl = novel.authorAvatarUrl,
                        authorName = novel.authorName,
                        settings = settings ?: PtiloSettings(),
                        size = 20.dp
                    )
                    Text(
                        novel.authorName.ifBlank { if (novel.authorId > 0) "作者 #${novel.authorId}" else "作者未知" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (resolvedOpenAuthor != null) colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!entry.fromHistory) {
                    Text(
                        "${novel.textLength} 字 · ${novel.totalBookmarks} 收藏${if (novel.isBookmarked) " · 已收藏" else ""}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                novel.seriesTitle?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        "系列 · $it",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                entry.markerPage?.let {
                    Text("云端书签 · 第 $it 页", style = MaterialTheme.typography.labelMedium, color = colorScheme.primary)
                }
                if (entry.fromHistory) {
                    Text("浏览历史 · 点击查看详情", style = MaterialTheme.typography.labelSmall, color = colorScheme.onSurfaceVariant)
                }
                if (novel.tagDetails.isNotEmpty() || novel.tags.isNotEmpty()) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (onSearchTag != null && novel.tagDetails.isNotEmpty()) {
                            novel.tagDetails.distinctBy { it.name }.take(10).forEach { tag ->
                                AssistChip(
                                    onClick = { onSearchTag(tag.name) },
                                    label = { Text("#${tag.displayName}", maxLines = 1) }
                                )
                            }
                        } else {
                            val labels = novel.tagDetails.map { it.displayName }.ifEmpty { novel.tags }
                            labels.distinct().take(10).forEach { label ->
                                Text("#$label", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }
}
