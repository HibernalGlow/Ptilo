package org.nsh07.pomodoro.ui.spatial

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.BookmarkArtistCuePlacement
import org.nsh07.pomodoro.ui.DetailExternalOpenMenuButton
import org.nsh07.pomodoro.ui.DetailMetricPill
import org.nsh07.pomodoro.ui.DetailSectionHeader
import org.nsh07.pomodoro.ui.DetailStyleSwitcher
import org.nsh07.pomodoro.ui.ExpressiveShapeRole
import org.nsh07.pomodoro.ui.InspectorCommentStrip
import org.nsh07.pomodoro.ui.InspectorLoadStatus
import org.nsh07.pomodoro.ui.LocalTagFavoriteSource
import org.nsh07.pomodoro.ui.PtiloAsyncImage
import org.nsh07.pomodoro.ui.PtiloAuthorAvatar
import org.nsh07.pomodoro.ui.PtiloBookmarkArtistAnchor
import org.nsh07.pomodoro.ui.PtiloExpressiveDialog
import org.nsh07.pomodoro.ui.PtiloTagCollection
import org.nsh07.pomodoro.ui.PtiloTranslateActionSlot
import org.nsh07.pomodoro.ui.TagFavoriteSource
import org.nsh07.pomodoro.ui.TagRepresentative
import org.nsh07.pomodoro.ui.novelfeed.LocalNovelNavigation
import org.nsh07.pomodoro.ui.rememberInteractiveRoleMorphShape
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.nsh07.pomodoro.ui.selection.PtiloSelectionContainer
import org.nsh07.pomodoro.ui.tagRepresentative
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.contracts.WorkTagDto
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import org.ptilo.core.domain.DetailSpotlightContext
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.favorite_border
import tomato.shared.generated.resources.keyboard_arrow_right
import tomato.shared.generated.resources.mobile_text
import tomato.shared.generated.resources.open_in_browser

/**
 * 新版小说空间详情画布（与插画 [SpatialAdaptiveInspector] 共享同一套无外框 Bento 语言）：
 * - 内容优先：封面采用右上角内嵌紧凑卡片（无封面时自动折叠让出宽度），点击可放大预览；
 * - 宽屏采用无外框双栏 Bento（左列：标题/作者/内嵌封面/操作 + 简介 + 标签；右列：评论 + 作者更多小说）；
 * - 窄屏 / 侧栏采用单列紧凑 Bento，首屏即见标题、内嵌封面、核心操作与简介；
 * - 完整支持气泡能力：收藏后画师快跳气泡、一键挂入阅读气泡栏、画师工作区与特殊气泡内本地切换。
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
    val leftScroll = rememberScrollState()
    val rightScroll = rememberScrollState()
    val authorState = rememberSpatialNovelAuthorState(rawNovel, pixivUseCases, onMessage)
    var showCoverPreview by remember(novel.id) { mutableStateOf(false) }

    LaunchedEffect(novel.id) {
        leftScroll.scrollTo(0)
        rightScroll.scrollTo(0)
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
                DetailSectionHeader(
                    title = "简介",
                    badgeText = "${displayCaption.length} 字",
                    accentColor = colorScheme.primary
                )
                PtiloSelectionContainer {
                    Text(
                        text = displayCaption,
                        style = typography.bodyMedium,
                        color = colorScheme.onSurface
                    )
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
                        DetailSectionHeader(
                            title = "标签",
                            badgeText = "${legacyLabels.size}",
                            accentColor = colorScheme.secondary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            legacyLabels.forEach { label ->
                                Surface(
                                    onClick = { onTagClick(label) },
                                    shape = CircleShape,
                                    color = colorScheme.surfaceContainerHigh
                                ) {
                                    Text(
                                        text = "#$label",
                                        style = typography.labelSmall,
                                        color = colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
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
                            if (onSelectRelatedNovel != null) onSelectRelatedNovel(target)
                            else onStartReading(target)
                        },
                        onOpenArtist = { onOpenArtist(rawNovel.authorId, rawNovel.authorName) },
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
    ) {
        val isWide = !isPhone && maxWidth >= 680.dp
        if (isWide) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (showTopControls) {
                    SpatialNovelTopBar(
                        presentationStyle = presentationStyle,
                        sidebarSide = sidebarSide,
                        onChangeStyle = onChangeStyle,
                        onClose = onClose
                    )
                }
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier
                            .weight(0.56f)
                            .fillMaxHeight()
                            .verticalScroll(leftScroll),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        heroBlock(true)
                        captionBlock()
                        tagsBlock()
                        Spacer(Modifier.height(16.dp))
                    }
                    Column(
                        modifier = Modifier
                            .weight(0.44f)
                            .fillMaxHeight()
                            .verticalScroll(rightScroll),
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
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(leftScroll)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (showTopControls) {
                        SpatialNovelTopBar(
                            presentationStyle = presentationStyle,
                            sidebarSide = sidebarSide,
                            onChangeStyle = onChangeStyle,
                            onClose = onClose
                        )
                    } else if (isPhone && presentationStyle == DetailPresentationStyle.FLOATING_CENTER) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = colorScheme.tertiaryContainer,
                                contentColor = colorScheme.onTertiaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        painterResource(Res.drawable.mobile_text),
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp)
                                    )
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
                                Icon(
                                    painterResource(Res.drawable.clear),
                                    contentDescription = "关闭",
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                    heroBlock(false)
                    captionBlock()
                    tagsBlock()
                    commentsBlock(false)
                    authorNovelsBlock()
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }

    if (showCoverPreview && novel.coverUrl.isNotBlank()) {
        PtiloExpressiveDialog(
            onDismissRequest = { showCoverPreview = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) { entrance ->
            Surface(
                shape = shapes.extraLargeIncreased,
                color = colorScheme.surfaceContainerHigh,
                tonalElevation = 8.dp,
                modifier = Modifier
                    .padding(24.dp)
                    .fillMaxWidth(if (isPhone) 0.92f else 0.56f)
                    .fillMaxHeight(0.76f)
                    .then(entrance)
            ) {
                Box(Modifier.fillMaxSize()) {
                    PtiloAsyncImage(
                        url = novel.coverUrl,
                        settings = settings,
                        contentDescription = novel.title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(16.dp)
                    )
                    FilledTonalIconButton(
                        onClick = { showCoverPreview = false },
                        shapes = IconButtonDefaults.shapes(),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = Color.Black.copy(alpha = 0.48f),
                            contentColor = Color.White
                        ),
                        modifier = Modifier.align(Alignment.TopEnd).padding(12.dp).size(34.dp)
                    ) {
                        Icon(painterResource(Res.drawable.clear), contentDescription = "关闭封面预览", modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SpatialNovelTopBar(
    presentationStyle: DetailPresentationStyle,
    sidebarSide: DetailSidebarSide,
    onChangeStyle: (DetailPresentationStyle, DetailSidebarSide) -> Unit,
    onClose: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = CircleShape,
            color = colorScheme.surfaceContainer,
            tonalElevation = 1.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    painterResource(Res.drawable.mobile_text),
                    contentDescription = null,
                    tint = colorScheme.primary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "小说详情",
                    style = typography.labelLarge,
                    color = colorScheme.onSurface
                )
            }
        }
        PtiloDisableSelection {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DetailStyleSwitcher(presentationStyle, sidebarSide, onChangeStyle)
                FilledTonalIconButton(
                    onClick = onClose,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        painterResource(Res.drawable.clear),
                        contentDescription = "关闭",
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SpatialNovelHeroContent(
    novel: NovelSummaryDto,
    rawNovel: NovelSummaryDto,
    settings: PtiloSettings,
    spotlightContext: DetailSpotlightContext,
    isWide: Boolean,
    authorFollowed: Boolean?,
    followBusy: Boolean,
    onToggleFollow: () -> Unit,
    onPreviewCover: () -> Unit,
    onOpenArtist: () -> Unit,
    onOpenSeries: ((Long, String) -> Unit)?,
    onStartReading: () -> Unit,
    onPinBubble: (() -> Unit)?,
    onBookmark: () -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onOpenFileWithProgram: suspend (String?) -> Result<Unit>,
    onMessage: (String?) -> Unit
) {
    val authorInteraction = remember { MutableInteractionSource() }
    val authorHovered by authorInteraction.collectIsHoveredAsState()
    val authorAvatarShape = rememberInteractiveRoleMorphShape(
        role = ExpressiveShapeRole.AVATAR,
        interactionSource = authorInteraction,
        groupKey = "spatial_novel_author_avatar",
        index = 0
    )
    val authorArrowShift by animateDpAsState(
        targetValue = if (authorHovered) 3.dp else 0.dp,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "spatial_novel_author_arrow"
    )
    val bookmarkAnchorAdapter = remember(rawNovel) {
        IllustSummaryDto(
            id = rawNovel.id,
            title = rawNovel.title,
            authorId = rawNovel.authorId,
            authorName = rawNovel.authorName,
            width = 0,
            height = 0,
            pageCount = 1,
            totalBookmarks = rawNovel.totalBookmarks,
            totalViews = 0,
            isBookmarked = rawNovel.isBookmarked,
            isAi = false,
            isR18 = false,
            tags = rawNovel.tags,
            previewUrl = rawNovel.coverUrl,
            authorAvatarUrl = rawNovel.authorAvatarUrl
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 顶部主信息 + 右上角自适应内嵌封面（无封面时不占空间）
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            PtiloSelectionContainer(modifier = Modifier.weight(1f)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = novel.title.ifBlank { "小说 #${novel.id}" },
                        style = if (isWide) typography.titleLargeEmphasized else typography.titleMediumEmphasized,
                        color = colorScheme.onSurface,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (rawNovel.authorId > 0L) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            itemVerticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                onClick = onOpenArtist,
                                interactionSource = authorInteraction,
                                shape = CircleShape,
                                color = if (authorHovered) colorScheme.surfaceContainerHighest else colorScheme.surfaceContainerHigh
                            ) {
                                val isArtistWorkspace = spotlightContext == DetailSpotlightContext.ARTIST_WORKSPACE
                                val showAuthorAvatar = !isArtistWorkspace && settings.cardShowAuthorAvatar
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                    modifier = Modifier.padding(
                                        start = if (showAuthorAvatar) 4.dp else 10.dp,
                                        end = 8.dp,
                                        top = 4.dp,
                                        bottom = 4.dp
                                    )
                                ) {
                                    if (showAuthorAvatar) {
                                        PtiloDisableSelection {
                                            PtiloAuthorAvatar(
                                                avatarUrl = rawNovel.authorAvatarUrl,
                                                authorName = novel.authorName,
                                                settings = settings,
                                                size = 24.dp,
                                                shape = authorAvatarShape
                                            )
                                        }
                                    }
                                    Text(
                                        text = novel.authorName.ifBlank { "作者 #${rawNovel.authorId}" },
                                        style = typography.labelLarge,
                                        color = colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    PtiloDisableSelection {
                                        Icon(
                                            painterResource(Res.drawable.keyboard_arrow_right),
                                            contentDescription = null,
                                            tint = if (authorHovered) colorScheme.primary else colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(14.dp).offset(x = authorArrowShift)
                                        )
                                    }
                                }
                            }

                            if (authorFollowed != null) {
                                PtiloDisableSelection {
                                    ToggleButton(
                                        checked = authorFollowed,
                                        onCheckedChange = { onToggleFollow() },
                                        enabled = !followBusy,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                        colors = ToggleButtonDefaults.colors(
                                            containerColor = colorScheme.primaryContainer,
                                            contentColor = colorScheme.onPrimaryContainer,
                                            checkedContainerColor = colorScheme.tertiaryContainer,
                                            checkedContentColor = colorScheme.onTertiaryContainer
                                        ),
                                        shapes = ToggleButtonShapes(
                                            shape = shapes.medium,
                                            pressedShape = shapes.small,
                                            checkedShape = CircleShape
                                        ),
                                        modifier = Modifier.height(32.dp)
                                    ) {
                                        Text(
                                            text = if (authorFollowed) "已关注 ✓" else "+ 关注",
                                            style = typography.labelMedium
                                        )
                                    }
                                }
                            }
                        }
                    }

                    novel.seriesTitle?.takeIf { it.isNotBlank() }?.let { stitle ->
                        val seriesId = rawNovel.seriesId
                        val clickableSeries = seriesId != null && onOpenSeries != null
                        Surface(
                            onClick = { if (seriesId != null) onOpenSeries?.invoke(seriesId, stitle) },
                            enabled = clickableSeries,
                            shape = CircleShape,
                            color = colorScheme.tertiaryContainer,
                            contentColor = colorScheme.onTertiaryContainer
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = "系列 · 《$stitle》",
                                    style = typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (clickableSeries) {
                                    Icon(
                                        painterResource(Res.drawable.keyboard_arrow_right),
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (novel.textLength > 0) {
                            DetailMetricPill(
                                text = "${novel.textLength} 字",
                                containerColor = colorScheme.secondaryContainer,
                                contentColor = colorScheme.onSecondaryContainer
                            )
                        }
                        DetailMetricPill(
                            text = "收藏 ${novel.totalBookmarks}",
                            containerColor = colorScheme.primaryContainer.copy(alpha = 0.72f),
                            contentColor = colorScheme.onPrimaryContainer
                        )
                        DetailMetricPill(
                            text = "#${novel.id}",
                            containerColor = colorScheme.surfaceContainerHigh,
                            contentColor = colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 右上角自适应内嵌封面（小面积占位，点击可看原封面）
            if (novel.coverUrl.isNotBlank()) {
                val coverWidth = if (isWide) 96.dp else 78.dp
                val coverHeight = if (isWide) 132.dp else 108.dp
                PtiloDisableSelection {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colorScheme.surfaceContainerHighest,
                        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.28f)),
                        tonalElevation = 2.dp,
                        modifier = Modifier
                            .size(width = coverWidth, height = coverHeight)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(onClick = onPreviewCover)
                    ) {
                        PtiloAsyncImage(
                            url = novel.coverUrl,
                            settings = settings,
                            contentDescription = novel.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }

        // 操作区：开始阅读 + 收藏（含画师快跳气泡）+ 挂起为气泡 + 一键翻译 + 外部打开
        PtiloDisableSelection {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onStartReading,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f).height(40.dp)
                ) {
                    Icon(painterResource(Res.drawable.mobile_text), contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("开始阅读", style = typography.labelLarge, maxLines = 1)
                }

                PtiloBookmarkArtistAnchor(
                    illust = bookmarkAnchorAdapter,
                    settings = settings,
                    bookmarked = rawNovel.isBookmarked,
                    sourceKey = "spatial_novel_detail:${rawNovel.id}",
                    onOpenArtist = if (rawNovel.authorId > 0L) onOpenArtist else null,
                    placement = BookmarkArtistCuePlacement.ABOVE_CENTER,
                    compact = true
                ) { notifyBookmarkTap, heartModifier ->
                    FilledTonalIconToggleButton(
                        checked = rawNovel.isBookmarked,
                        onCheckedChange = {
                            notifyBookmarkTap()
                            onBookmark()
                        },
                        shapes = IconButtonDefaults.toggleableShapes(),
                        colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
                            containerColor = colorScheme.secondaryContainer,
                            contentColor = colorScheme.onSecondaryContainer,
                            checkedContainerColor = colorScheme.tertiaryContainer,
                            checkedContentColor = colorScheme.onTertiaryContainer
                        ),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            painterResource(if (rawNovel.isBookmarked) Res.drawable.favorite else Res.drawable.favorite_border),
                            contentDescription = if (rawNovel.isBookmarked) "取消收藏" else "收藏",
                            modifier = heartModifier.size(18.dp)
                        )
                    }
                }

                if (onPinBubble != null) {
                    FilledTonalIconButton(
                        onClick = onPinBubble,
                        shapes = IconButtonDefaults.shapes(),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = colorScheme.surfaceContainerHigh,
                            contentColor = colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            painterResource(Res.drawable.open_in_browser),
                            contentDescription = "挂入阅读气泡栏",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                PtiloTranslateActionSlot()

                DetailExternalOpenMenuButton(
                    contentLabel = "小说",
                    pixivUrl = "https://www.pixiv.net/novel/show.php?id=${rawNovel.id}",
                    savedProgramPath = settings.ptiloExtensions.externalNovelProgram,
                    onSaveProgramPath = { nextPath ->
                        onUpdateSettings(
                            settings.copy(
                                ptiloExtensions = settings.ptiloExtensions.copy(
                                    externalNovelProgram = nextPath
                                )
                            )
                        )
                    },
                    onOpenFileWithProgram = onOpenFileWithProgram,
                    onMessage = onMessage
                )
            }
        }
    }
}

@Composable
private fun SpatialAuthorNovelsStrip(
    authorName: String,
    novels: List<NovelSummaryDto>,
    status: InspectorLoadStatus,
    settings: PtiloSettings,
    onSelectNovel: (NovelSummaryDto) -> Unit,
    onOpenArtist: () -> Unit,
    onRetry: () -> Unit
) {
    if (status == InspectorLoadStatus.Ready && novels.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        DetailSectionHeader(
            title = if (authorName.isNotBlank()) "$authorName 的更多小说" else "作者更多小说",
            badgeText = if (novels.isNotEmpty()) "${novels.size}" else "…",
            accentColor = colorScheme.primary,
            trailingAction = {
                TextButton(
                    onClick = onOpenArtist,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(26.dp)
                ) {
                    Text("主页 ›", style = typography.labelSmall)
                }
            }
        )
        when {
            novels.isNotEmpty() -> {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    novels.take(6).forEach { item ->
                        Surface(
                            onClick = { onSelectNovel(item) },
                            shape = shapes.large,
                            color = colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.16f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (item.coverUrl.isNotBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .size(width = 38.dp, height = 50.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(colorScheme.surfaceContainerHighest)
                                    ) {
                                        PtiloAsyncImage(
                                            url = item.coverUrl,
                                            settings = settings,
                                            contentDescription = item.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = item.title.ifBlank { "小说 #${item.id}" },
                                        style = typography.labelLarge,
                                        color = colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildString {
                                            if (item.textLength > 0) append("${item.textLength} 字 · ")
                                            append("收藏 ${item.totalBookmarks}")
                                            item.seriesTitle?.takeIf { it.isNotBlank() }?.let { append(" · $it") }
                                        },
                                        style = typography.labelSmall,
                                        color = colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    painterResource(Res.drawable.keyboard_arrow_right),
                                    contentDescription = null,
                                    tint = colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
            status == InspectorLoadStatus.Loading -> {
                Text(
                    text = "正在加载作者更多小说…",
                    style = typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )
            }
            else -> {
                TextButton(onClick = onRetry) {
                    Text("作者小说加载失败 · 重试", style = typography.labelSmall)
                }
            }
        }
    }
}

internal class SpatialNovelAuthorState(
    val followed: Boolean?,
    val followBusy: Boolean,
    val novels: List<NovelSummaryDto>,
    val status: InspectorLoadStatus,
    val onToggleFollow: () -> Unit,
    val onRetryNovels: () -> Unit
)

@Composable
private fun rememberSpatialNovelAuthorState(
    novel: NovelSummaryDto,
    pixivUseCases: PixivUseCases,
    onMessage: (String?) -> Unit
): SpatialNovelAuthorState {
    val scope = rememberCoroutineScope()
    var followed by remember(novel.authorId) { mutableStateOf<Boolean?>(null) }
    var followBusy by remember(novel.authorId) { mutableStateOf(false) }
    var novels by remember(novel.authorId) { mutableStateOf<List<NovelSummaryDto>>(emptyList()) }
    var status by remember(novel.authorId) { mutableStateOf(InspectorLoadStatus.Loading) }
    var refresh by remember(novel.authorId) { mutableIntStateOf(0) }

    LaunchedEffect(novel.authorId, novel.id, refresh, pixivUseCases) {
        if (novel.authorId <= 0L) {
            status = InspectorLoadStatus.Ready
            return@LaunchedEffect
        }
        status = InspectorLoadStatus.Loading
        val profile = pixivUseCases.getUserProfile(novel.authorId).data
        if (profile != null) followed = profile.isFollowed
        val res = pixivUseCases.getUserNovels(novel.authorId, limit = 12)
        if (res.ok) novels = res.data?.items.orEmpty().filter { it.id != novel.id }
        status = if (res.ok) InspectorLoadStatus.Ready else InspectorLoadStatus.Failed
    }

    return SpatialNovelAuthorState(
        followed = followed,
        followBusy = followBusy,
        novels = novels,
        status = status,
        onToggleFollow = {
            val current = followed ?: return@SpatialNovelAuthorState
            if (followBusy) return@SpatialNovelAuthorState
            followBusy = true
            scope.launch {
                val res = if (current) pixivUseCases.unfollowUser(novel.authorId) else pixivUseCases.followUser(novel.authorId)
                if (res.ok) {
                    followed = !current
                    onMessage(if (!current) "已关注 ${novel.authorName.ifBlank { "作者" }}" else "已取消关注")
                } else {
                    onMessage(res.error?.message ?: "关注操作失败")
                }
                followBusy = false
            }
        },
        onRetryNovels = { refresh++ }
    )
}
