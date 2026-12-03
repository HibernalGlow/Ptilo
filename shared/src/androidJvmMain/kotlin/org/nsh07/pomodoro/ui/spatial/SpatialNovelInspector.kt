package org.nsh07.pomodoro.ui.spatial

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.DetailSectionHeader
import org.nsh07.pomodoro.ui.InspectorCommentStrip
import org.nsh07.pomodoro.ui.InspectorLoadStatus
import org.nsh07.pomodoro.ui.LocalTagFavoriteSource
import org.nsh07.pomodoro.ui.PtiloTagCollection
import org.nsh07.pomodoro.ui.TagFavoriteSource
import org.nsh07.pomodoro.ui.TagRepresentative
import org.nsh07.pomodoro.ui.novelfeed.LocalNovelNavigation
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.nsh07.pomodoro.ui.selection.PtiloSelectionContainer
import org.nsh07.pomodoro.ui.tagRepresentative
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.contracts.WorkTagDto
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import org.ptilo.core.domain.DetailSpotlightContext
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.mobile_text
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class NovelGestureLock { NONE, SWIPE_RIGHT_AUTHOR, SWIPE_LEFT_READ, SWIPE_UP_COVER }

/**
 * 新版小说空间详情画布（与插画 [SpatialAdaptiveInspector] 共享同一套无外框 Bento 语言与手势直觉）：
 * - 内容优先：封面采用右上角内嵌紧凑卡片（无封面时自动折叠让出宽度），点击或上滑即可放大查看原封面；
 * - 信息层级：标签与评论置于简介上方，首屏即可直达核心元信息与读者反馈；
 * - 空间手势：右滑展开作者与更多小说侧栏（左滑收起），左滑直达阅读，在封面/顶部手势区上滑打开封面大图预览。
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SpatialNovelInspector(
    novel: NovelSummaryDto,
    rawNovel: NovelSummaryDto,
    displayCaption: String,
    displayTags: List<WorkTagDto>,
    comments: List<IllustCommentDto>,
    commentsStatus: InspectorLoadStatus,
    settings: PtiloSettings,
    pixivUseCases: PixivUseCases,
    isPhone: Boolean,
    presentationStyle: DetailPresentationStyle,
    sidebarSide: DetailSidebarSide,
    spotlightContext: DetailSpotlightContext,
    showTopControls: Boolean,
    onChangeStyle: (DetailPresentationStyle, DetailSidebarSide) -> Unit,
    onClose: () -> Unit,
    onStartReading: (NovelSummaryDto) -> Unit,
    onPinBubble: ((NovelSummaryDto) -> Unit)?,
    onOpenArtist: (Long, String) -> Unit,
    onOpenSeries: ((Long, String) -> Unit)?,
    onSelectRelatedNovel: ((NovelSummaryDto) -> Unit)?,
    onTagClick: (String) -> Unit,
    onBookmark: (NovelSummaryDto) -> Unit,
    onOpenComments: (Long?) -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onOpenFileWithProgram: suspend (String?) -> Result<Unit>,
    onMessage: (String?) -> Unit
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val spatialSpec = motionScheme.defaultSpatialSpec<Float>()
    val fastSpatialSpec = motionScheme.fastSpatialSpec<Float>()

    val leftScroll = rememberScrollState()
    val rightScroll = rememberScrollState()
    val drawerScroll = rememberScrollState()
    val authorState = rememberSpatialNovelAuthorState(rawNovel, pixivUseCases, onMessage)
    var showCoverPreview by remember(novel.id) { mutableStateOf(false) }

    val authorDrawerProgress = remember(novel.id) { Animatable(0f) }
    val leftReadProgress = remember(novel.id) { Animatable(0f) }
    val coverSwipeProgress = remember(novel.id) { Animatable(0f) }

    LaunchedEffect(novel.id) {
        leftScroll.scrollTo(0)
        rightScroll.scrollTo(0)
        drawerScroll.scrollTo(0)
        authorDrawerProgress.snapTo(0f)
        leftReadProgress.snapTo(0f)
        coverSwipeProgress.snapTo(0f)
    }

    val heroBlock: @Composable (Boolean) -> Unit = { isWide ->
        SpatialBentoCard {
            SpatialNovelHeroContent(
                novel = novel,
                rawNovel = rawNovel,
                settings = settings,
                spotlightContext = spotlightContext,
                isWide = isWide,
                authorFollowed = authorState.followed,
                followBusy = authorState.followBusy,
                onToggleFollow = authorState.onToggleFollow,
                onPreviewCover = { if (novel.coverUrl.isNotBlank()) showCoverPreview = true },
                onOpenArtist = { onOpenArtist(rawNovel.authorId, rawNovel.authorName) },
                onOpenSeries = onOpenSeries,
                onStartReading = { onStartReading(rawNovel) },
                onPinBubble = onPinBubble?.let { pin -> { pin(rawNovel) } },
                onBookmark = { onBookmark(rawNovel) },
                onUpdateSettings = onUpdateSettings,
                onOpenFileWithProgram = onOpenFileWithProgram,
                onMessage = onMessage
            )
        }
    }

    val captionBlock: @Composable () -> Unit = {
        if (displayCaption.isNotBlank()) {
            SpatialBentoCard {
                DetailSectionHeader(title = "简介", badgeText = "${displayCaption.length} 字", accentColor = colorScheme.primary)
                PtiloSelectionContainer {
                    Text(text = displayCaption, style = typography.bodyMedium, color = colorScheme.onSurface)
                }
            }
        }
    }

    val tagsBlock: @Composable () -> Unit = {
        val searchableTags = displayTags.distinctBy { it.name }
        val legacyLabels = if (searchableTags.isEmpty()) novel.tags.distinct() else emptyList()
        if (searchableTags.isNotEmpty() || legacyLabels.isNotEmpty()) {
            SpatialBentoCard {
                PtiloSelectionContainer {
                    if (searchableTags.isNotEmpty()) {
                        CompositionLocalProvider(
                            LocalTagFavoriteSource provides TagFavoriteSource(
                                LocalNovelNavigation.current?.accountId,
                                rawNovel.tagRepresentative(TagRepresentative.Origin.SAVED_FROM)
                            )
                        ) {
                            PtiloTagCollection(
                                tags = searchableTags,
                                onTagClick = onTagClick,
                                resetKey = novel.id,
                                initialExpanded = true,
                                sectionTitle = "标签"
                            )
                        }
                    } else {
                        DetailSectionHeader(title = "标签", badgeText = "${legacyLabels.size}", accentColor = colorScheme.secondary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            legacyLabels.forEach { label ->
                                Surface(onClick = { onTagClick(label) }, shape = CircleShape, color = colorScheme.surfaceContainerHigh) {
                                    Text(text = "#$label", style = typography.labelSmall, color = colorScheme.primary, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val commentsBlock: @Composable (Boolean) -> Unit = { isWide ->
        SpatialBentoCard {
            PtiloSelectionContainer {
                InspectorCommentStrip(
                    comments = comments,
                    status = commentsStatus,
                    settings = settings,
                    onOpenComments = onOpenComments,
                    expandedList = isWide,
                    maxListHeight = if (isWide) 280.dp else 180.dp
                )
            }
        }
    }

    val authorNovelsBlock: @Composable () -> Unit = {
        if (rawNovel.authorId > 0L) {
            SpatialBentoCard {
                PtiloDisableSelection {
                    SpatialAuthorNovelsStrip(
                        authorName = novel.authorName,
                        novels = authorState.novels,
                        status = authorState.status,
                        settings = settings,
                        onSelectNovel = { target ->
                            scope.launch { authorDrawerProgress.animateTo(0f, fastSpatialSpec) }
                            if (onSelectRelatedNovel != null) onSelectRelatedNovel(target)
                            else onStartReading(target)
                        },
                        onOpenArtist = {
                            scope.launch { authorDrawerProgress.animateTo(0f, fastSpatialSpec) }
                            onOpenArtist(rawNovel.authorId, rawNovel.authorName)
                        },
                        onRetry = authorState.onRetryNovels
                    )
                }
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(colorScheme.surfaceContainerLowest)
            .pointerInput(novel.id, novel.coverUrl, rawNovel.authorId) {
                val slopPx = maxOf(with(density) { 14.dp.toPx() }, viewConfiguration.touchSlop + with(density) { 2.dp.toPx() })
                val drawerSpanPx = with(density) { 210.dp.toPx() }
                val readSpanPx = with(density) { 130.dp.toPx() }
                val coverSpanPx = with(density) { 115.dp.toPx() }
                val coverZoneTopPx = with(density) { 230.dp.toPx() }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val startX = down.position.x
                    val startY = down.position.y
                    val startDrawer = authorDrawerProgress.value
                    val startedNearTopRightCover = novel.coverUrl.isNotBlank() &&
                        startX >= size.width * 0.56f &&
                        startY <= coverZoneTopPx
                    var lock = NovelGestureLock.NONE
                    var childClaimedHorizontal = false
                    var accumDx = 0f
                    var accumDy = 0f
                    var lastDx = 0f
                    var lastDy = 0f

                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        val delta = change.positionChange()
                        if (delta.x == 0f && delta.y == 0f) continue
                        accumDx += delta.x
                        accumDy += delta.y
                        lastDx = delta.x
                        lastDy = delta.y

                        if (lock == NovelGestureLock.NONE && !childClaimedHorizontal) {
                            val absX = abs(accumDx)
                            val absY = abs(accumDy)
                            if (startedNearTopRightCover && absY > slopPx && absY > absX * 1.25f && accumDy < 0f && startDrawer < 0.1f) {
                                lock = NovelGestureLock.SWIPE_UP_COVER
                            }
                        }

                        if (lock != NovelGestureLock.NONE) {
                            change.consume()
                        } else {
                            val mainEvent = awaitPointerEvent(PointerEventPass.Main)
                            val mainChange = mainEvent.changes.firstOrNull { it.id == down.id } ?: break
                            if (!mainChange.pressed) break
                            if (mainChange.isConsumed) {
                                childClaimedHorizontal = true
                            } else if (!childClaimedHorizontal) {
                                val absX = abs(accumDx)
                                val absY = abs(accumDy)
                                if (absX > slopPx && absX > absY * 1.25f) {
                                    lock = when {
                                        startDrawer > 0.1f -> NovelGestureLock.SWIPE_RIGHT_AUTHOR
                                        accumDx > 0f && rawNovel.authorId > 0L -> NovelGestureLock.SWIPE_RIGHT_AUTHOR
                                        accumDx < 0f -> NovelGestureLock.SWIPE_LEFT_READ
                                        else -> NovelGestureLock.NONE
                                    }
                                    if (lock != NovelGestureLock.NONE) mainChange.consume()
                                }
                            }
                        }

                        if (lock != NovelGestureLock.NONE) {
                            when (lock) {
                                NovelGestureLock.SWIPE_RIGHT_AUTHOR -> {
                                    val next = (authorDrawerProgress.value + delta.x / drawerSpanPx).coerceIn(0f, 1f)
                                    scope.launch { authorDrawerProgress.snapTo(next) }
                                }
                                NovelGestureLock.SWIPE_LEFT_READ -> {
                                    val next = (leftReadProgress.value - delta.x / readSpanPx).coerceIn(0f, 1f)
                                    scope.launch { leftReadProgress.snapTo(next) }
                                }
                                NovelGestureLock.SWIPE_UP_COVER -> {
                                    val next = (coverSwipeProgress.value - delta.y / coverSpanPx).coerceIn(0f, 1f)
                                    scope.launch { coverSwipeProgress.snapTo(next) }
                                }
                                NovelGestureLock.NONE -> Unit
                            }
                        }
                    }

                    when (lock) {
                        NovelGestureLock.SWIPE_RIGHT_AUTHOR -> {
                            val open = authorDrawerProgress.value > 0.36f || (lastDx > 10f && authorDrawerProgress.value > 0.14f)
                            scope.launch { authorDrawerProgress.animateTo(if (open) 1f else 0f, spatialSpec) }
                        }
                        NovelGestureLock.SWIPE_LEFT_READ -> {
                            val trigger = leftReadProgress.value > 0.56f || (lastDx < -12f && leftReadProgress.value > 0.28f)
                            scope.launch {
                                if (trigger) {
                                    leftReadProgress.snapTo(0f)
                                    onStartReading(rawNovel)
                                } else {
                                    leftReadProgress.animateTo(0f, fastSpatialSpec)
                                }
                            }
                        }
                        NovelGestureLock.SWIPE_UP_COVER -> {
                            val trigger = coverSwipeProgress.value > 0.42f || (lastDy < -10f && coverSwipeProgress.value > 0.22f)
                            scope.launch {
                                if (trigger && novel.coverUrl.isNotBlank()) {
                                    coverSwipeProgress.snapTo(0f)
                                    showCoverPreview = true
                                } else {
                                    coverSwipeProgress.animateTo(0f, fastSpatialSpec)
                                }
                            }
                        }
                        NovelGestureLock.NONE -> Unit
                    }
                }
            }
    ) {
        val isWide = !isPhone && maxWidth >= 680.dp
        val maxW = maxWidth
        if (isWide) {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (showTopControls) {
                    SpatialNovelTopBar(presentationStyle, sidebarSide, onChangeStyle, onClose)
                }
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(0.56f).fillMaxHeight().verticalScroll(leftScroll),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        heroBlock(true)
                        tagsBlock()
                        captionBlock()
                        Spacer(Modifier.height(16.dp))
                    }
                    Column(
                        modifier = Modifier.weight(0.44f).fillMaxHeight().verticalScroll(rightScroll),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        commentsBlock(true)
                        authorNovelsBlock()
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }
        } else {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(leftScroll).padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (showTopControls) {
                        SpatialNovelTopBar(presentationStyle, sidebarSide, onChangeStyle, onClose)
                    } else if (isPhone && presentationStyle == DetailPresentationStyle.FLOATING_CENTER) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(shape = CircleShape, color = colorScheme.tertiaryContainer, contentColor = colorScheme.onTertiaryContainer) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(painterResource(Res.drawable.mobile_text), contentDescription = null, modifier = Modifier.size(13.dp))
                                    Text("小说详情", style = typography.labelMedium)
                                }
                            }
                            FilledTonalIconButton(
                                onClick = onClose,
                                shapes = IconButtonDefaults.shapes(),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = colorScheme.surfaceContainerHigh,
                                    contentColor = colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(painterResource(Res.drawable.clear), contentDescription = "关闭", modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                    SpatialNovelGestureHintBar(
                        hasAuthor = rawNovel.authorId > 0L,
                        hasCover = novel.coverUrl.isNotBlank(),
                        onOpenAuthorDrawer = { scope.launch { authorDrawerProgress.animateTo(1f, spatialSpec) } },
                        onOpenCover = { if (novel.coverUrl.isNotBlank()) showCoverPreview = true },
                        onStartReading = { onStartReading(rawNovel) }
                    )
                    heroBlock(false)
                    tagsBlock()
                    commentsBlock(false)
                    captionBlock()
                    authorNovelsBlock()
                    Spacer(Modifier.height(24.dp))
                }
            }
        }

        val drawerP = authorDrawerProgress.value
        if (drawerP > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.28f * drawerP))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        scope.launch { authorDrawerProgress.animateTo(0f, spatialSpec) }
                    }
            )
            val drawerWidth = (maxW * if (isWide) 0.44f else 0.84f).coerceAtMost(380.dp)
            val drawerWidthPx = with(density) { drawerWidth.toPx() }
            Surface(
                shape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp),
                color = colorScheme.surfaceContainerLow,
                tonalElevation = 8.dp,
                shadowElevation = 14.dp,
                border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.35f)),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(drawerWidth)
                    .fillMaxHeight()
                    .offset { IntOffset(x = (-(1f - drawerP) * drawerWidthPx).roundToInt(), y = 0) }
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(drawerScroll).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = "作者与更多作品", style = typography.titleSmallEmphasized, color = colorScheme.onSurface)
                        FilledTonalIconButton(
                            onClick = { scope.launch { authorDrawerProgress.animateTo(0f, spatialSpec) } },
                            shapes = IconButtonDefaults.shapes(),
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(painterResource(Res.drawable.arrow_back), contentDescription = "收起侧栏", modifier = Modifier.size(16.dp))
                        }
                    }
                    authorNovelsBlock()
                    Spacer(Modifier.height(16.dp))
                }
            }
        }

        if (leftReadProgress.value > 0.04f) {
            val p = leftReadProgress.value
            val ready = p > 0.56f
            Surface(
                shape = CircleShape,
                color = if (ready) colorScheme.primary else colorScheme.secondaryContainer,
                contentColor = if (ready) colorScheme.onPrimary else colorScheme.onSecondaryContainer,
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 12.dp)
                    .alpha(p.coerceIn(0f, 1f))
                    .graphicsLayer {
                        val s = 0.86f + 0.16f * p
                        scaleX = s
                        scaleY = s
                    }
            ) {
                Row(
                    modifier = Modifier.padding(start = 10.dp, end = 13.dp, top = 7.dp, bottom = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    SpatialDirectionArrowIcon(
                        direction = SpatialChevronDirection.LEFT,
                        size = 15.dp,
                        tint = if (ready) colorScheme.onPrimary else colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = if (ready) "松手开始阅读" else "左滑开始阅读",
                        style = typography.labelMedium
                    )
                }
            }
        }

        if (coverSwipeProgress.value > 0.04f) {
            val p = coverSwipeProgress.value
            val ready = p > 0.42f
            Surface(
                shape = CircleShape,
                color = if (ready) colorScheme.tertiary else colorScheme.tertiaryContainer,
                contentColor = if (ready) colorScheme.onTertiary else colorScheme.onTertiaryContainer,
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp).alpha(p.coerceIn(0f, 1f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = if (ready) "松手查看原封面" else "上滑查看原封面",
                        style = typography.labelMedium
                    )
                    if (!ready) {
                        SpatialDirectionArrowIcon(
                            direction = SpatialChevronDirection.UP,
                            size = 14.dp,
                            tint = colorScheme.onTertiaryContainer
                        )
                    }
                }
            }
        }
    }

    if (showCoverPreview && novel.coverUrl.isNotBlank()) {
        SpatialNovelCoverPreviewDialog(
            novel = novel,
            settings = settings,
            isPhone = isPhone,
            onStartReading = {
                showCoverPreview = false
                onStartReading(rawNovel)
            },
            onDismiss = { showCoverPreview = false }
        )
    }
}
