package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.WorkTagDto
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.bookmark
import tomato.shared.generated.resources.bookmark_border
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.favorite_border
import tomato.shared.generated.resources.keyboard_arrow_right
import tomato.shared.generated.resources.pfp
import tomato.shared.generated.resources.view_day
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun IllustInspectorPane(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    pixivUseCases: PixivUseCases,
    bottomPadding: Dp,
    presentationStyle: DetailPresentationStyle,
    sidebarSide: DetailSidebarSide,
    sidebarPinned: Boolean = true,
    isPhone: Boolean,
    isWideOverlay: Boolean,
    sidebarWidthDp: Int,
    onChangeStyle: (DetailPresentationStyle, DetailSidebarSide) -> Unit,
    onToggleSidebarPinned: (Boolean) -> Unit = {},
    onChangeSidebarWidth: (Int) -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit = {},
    onClose: () -> Unit,
    onOpenArtist: () -> Unit,
    onOpenSeries: (Long, String) -> Unit,
    onSelectRelated: (IllustSummaryDto) -> Unit,
    onOpenViewer: (List<String>, Int) -> Unit,
    onTagClick: (String) -> Unit,
    onBookmark: () -> Unit,
    onDownload: () -> Unit,
    onMessage: (String?) -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val externalOpener = rememberPtiloExternalOpener()
    val motion = motionScheme
    var pageUrls by remember(illust.id) { mutableStateOf(listOf(illust.previewUrl)) }
    var activePageIndex by remember(illust.id) { mutableIntStateOf(0) }
    var resolvedSeries by remember(illust.id) {
        mutableStateOf(illust.seriesId?.let { it to (illust.seriesTitle ?: "插画系列 #$it") })
    }
    var detailTags by remember(illust.id) { mutableStateOf(emptyList<WorkTagDto>()) }
    var relatedItems by remember(illust.id) { mutableStateOf<List<IllustSummaryDto>>(emptyList()) }
    var comments by remember(illust.id) { mutableStateOf<List<IllustCommentDto>>(emptyList()) }
    var commentDraft by remember(illust.id) { mutableStateOf("") }
    var postingComment by remember(illust.id) { mutableStateOf(false) }
    var showFullComments by remember(illust.id) { mutableStateOf(false) }
    var userTopHeightRatio by remember(illust.id) { mutableStateOf<Float?>(null) }
    val sendComment: (Long) -> Unit = { targetId ->
        if (commentDraft.isNotBlank() && !postingComment) {
            postingComment = true
            scope.launch {
                val res = pixivUseCases.postIllustComment(targetId, commentDraft)
                if (res.ok) {
                    commentDraft = ""
                    comments = pixivUseCases.getIllustComments(targetId).data.orEmpty()
                }
                postingComment = false
            }
        }
    }
    val bookmarkOverrides by PtiloBookmarkStore.overrides.collectAsState()
    val bookmarked = bookmarkOverrides[illust.id] ?: illust.isBookmarked
    val watchLaterItems by PtiloWatchLaterStore.items.collectAsState()
    val isWatchLater = watchLaterItems.any { it.id == illust.id }

    LaunchedEffect(illust.id) {
        pixivUseCases.getIllustrationDetail(illust.id).data?.let { detail ->
            // 详情接口是该作品最新的服务端状态，用它修正推荐历史里保存时的旧收藏态。
            PtiloBookmarkStore.seedServerState(detail.summary.id, detail.summary.isBookmarked)
            detailTags = detail.summary.tagDetails
            if (detail.pageUrls.isNotEmpty()) {
                pageUrls = detail.pageUrls
                PtiloDesktopImageCache.prefetch(detail.pageUrls, settings, maxCount = 6)
            }
            detail.summary.seriesId?.let { sid ->
                resolvedSeries = sid to (detail.summary.seriesTitle ?: "插画系列 #$sid")
            }
        }
        relatedItems = pixivUseCases.getRelatedIllustrations(illust.id, limit = 12).data?.items.orEmpty()
        comments = pixivUseCases.getIllustComments(illust.id).data.orEmpty()
    }

    val isFloatingSidePanel = presentationStyle == DetailPresentationStyle.SIDE_PANEL && !sidebarPinned
    val containerShape = when (presentationStyle) {
        DetailPresentationStyle.DOME_SHEET -> RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp, bottomStart = 0.dp, bottomEnd = 0.dp)
        DetailPresentationStyle.FLOATING_CENTER -> shapes.extraLargeIncreased
        DetailPresentationStyle.SIDE_PANEL -> shapes.extraLargeIncreased
    }
    // 侧栏模式（固定与悬浮均支持）拖拽内侧边缘实时调宽，拖拽结束后再持久化
    var liveSidebarWidthDp by remember(sidebarWidthDp) {
        mutableFloatStateOf(
            sidebarWidthDp.toFloat().coerceIn(
                DETAIL_SIDEBAR_MIN_WIDTH_DP.toFloat(),
                DETAIL_SIDEBAR_MAX_WIDTH_DP.toFloat()
            )
        )
    }
    val containerModifier = when (presentationStyle) {
        DetailPresentationStyle.SIDE_PANEL -> Modifier
            .width(liveSidebarWidthDp.dp)
            .fillMaxHeight()
            .padding(
                start = if (sidebarSide == DetailSidebarSide.LEFT) 14.dp else 0.dp,
                end = if (sidebarSide == DetailSidebarSide.RIGHT) 14.dp else 0.dp,
                top = if (isFloatingSidePanel) 6.dp else 0.dp,
                bottom = bottomPadding
            )
        DetailPresentationStyle.FLOATING_CENTER -> Modifier.fillMaxSize()
        DetailPresentationStyle.DOME_SHEET -> Modifier.fillMaxSize()
    }

    val headerBadgeShape = rememberRoleMorphShape(
        role = ExpressiveShapeRole.FEATURE_BADGE,
        groupKey = "detail_header_badge",
        index = 0
    )

    Box(modifier = containerModifier) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            shape = containerShape,
            color = colorScheme.surfaceContainerLow,
            tonalElevation = when {
                presentationStyle == DetailPresentationStyle.FLOATING_CENTER -> 6.dp
                isFloatingSidePanel -> 6.dp
                else -> 3.dp
            },
            shadowElevation = when {
                presentationStyle == DetailPresentationStyle.FLOATING_CENTER -> 16.dp
                isFloatingSidePanel -> 18.dp
                else -> 0.dp
            },
            border = if (presentationStyle == DetailPresentationStyle.DOME_SHEET) null else BorderStroke(
                width = 1.dp,
                color = if (isFloatingSidePanel) {
                    colorScheme.primary.copy(alpha = 0.26f)
                } else {
                    colorScheme.outlineVariant.copy(alpha = 0.30f)
                }
            )
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // 圆顶展开模式顶部 M3 Expressive 拖拽指示条
                if (presentationStyle == DetailPresentationStyle.DOME_SHEET) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                            modifier = Modifier.width(42.dp).height(4.dp)
                        ) {}
                    }
                }

                // 顶部 Expressive 标题与形态/Pin 控制栏（紧凑高度，把最大面积留给画作）
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Surface(
                            shape = headerBadgeShape,
                            color = colorScheme.primaryContainer,
                            contentColor = colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painterResource(Res.drawable.view_day),
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                        Text(
                            text = "作品详情",
                            style = typography.titleMediumEmphasized,
                            color = colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (!isPhone && presentationStyle == DetailPresentationStyle.SIDE_PANEL) {
                            DetailSidebarPinButton(
                                pinned = sidebarPinned,
                                onToggle = { onToggleSidebarPinned(!sidebarPinned) }
                            )
                        }
                        if (!isPhone) {
                            DetailStyleSwitcher(
                                presentationStyle = presentationStyle,
                                sidebarSide = sidebarSide,
                                onChangeStyle = onChangeStyle
                            )
                        }
                        FilledTonalIconButton(
                            onClick = onClose,
                            shapes = IconButtonDefaults.shapes(),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = colorScheme.surfaceContainerHigh,
                                contentColor = colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(painterResource(Res.drawable.clear), contentDescription = "关闭", modifier = Modifier.size(16.dp))
                        }
                    }
                }

                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.28f))

                @Composable
                fun MetadataAndActionsContent(
                    targetIllust: IllustSummaryDto,
                    twoColumnBento: Boolean = false,
                    modifier: Modifier = Modifier
                ) {
                    val authorInteraction = remember { MutableInteractionSource() }
                    val authorHovered by authorInteraction.collectIsHoveredAsState()
                    val authorAvatarShape = rememberInteractiveRoleMorphShape(
                        role = ExpressiveShapeRole.AVATAR,
                        interactionSource = authorInteraction,
                        groupKey = "detail_author_avatar",
                        index = 0
                    )
                    val authorArrowShift by animateDpAsState(
                        targetValue = if (authorHovered) 3.dp else 0.dp,
                        animationSpec = motion.fastSpatialSpec(),
                        label = "detail_author_arrow"
                    )

                    @Composable
                    fun HeroCard(cardModifier: Modifier = Modifier) {
                        Surface(
                            shape = shapes.extraLarge,
                            color = colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.22f)),
                            modifier = cardModifier
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = targetIllust.title.ifBlank { "无题" },
                                    style = typography.titleLargeEmphasized,
                                    color = colorScheme.onSurface,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Surface(
                                    onClick = onOpenArtist,
                                    interactionSource = authorInteraction,
                                    shape = shapes.large,
                                    color = if (authorHovered) colorScheme.surfaceContainerHighest else colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp)
                                    ) {
                                        PtiloAuthorAvatar(
                                            avatarUrl = targetIllust.authorAvatarUrl,
                                            authorName = targetIllust.authorName,
                                            settings = settings,
                                            size = 32.dp,
                                            shape = authorAvatarShape
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = targetIllust.authorName.ifBlank { "画师 #${targetIllust.authorId}" },
                                                style = typography.titleSmallEmphasized,
                                                color = colorScheme.primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "查看画师全部作品与简介",
                                                style = typography.labelSmall,
                                                color = colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                        }
                                        Icon(
                                            painterResource(Res.drawable.keyboard_arrow_right),
                                            contentDescription = null,
                                            tint = if (authorHovered) colorScheme.primary else colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp).offset(x = authorArrowShift)
                                        )
                                    }
                                }

                                resolvedSeries?.let { (sid, stitle) ->
                                    Surface(
                                        onClick = { onOpenSeries(sid, stitle) },
                                        shape = CircleShape,
                                        color = colorScheme.tertiaryContainer,
                                        contentColor = colorScheme.onTertiaryContainer
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                        ) {
                                            Text(
                                                text = "系列 · 《$stitle》",
                                                style = typography.labelMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Icon(
                                                painterResource(Res.drawable.keyboard_arrow_right),
                                                contentDescription = null,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    DetailMetricPill(
                                        text = "收藏 ${targetIllust.totalBookmarks}",
                                        containerColor = colorScheme.primaryContainer.copy(alpha = 0.72f),
                                        contentColor = colorScheme.onPrimaryContainer
                                    )
                                    DetailMetricPill(
                                        text = "${targetIllust.pageCount}P",
                                        containerColor = colorScheme.secondaryContainer,
                                        contentColor = colorScheme.onSecondaryContainer
                                    )
                                    if (targetIllust.width > 0 && targetIllust.height > 0) {
                                        DetailMetricPill(
                                            text = "${targetIllust.width}×${targetIllust.height}",
                                            containerColor = colorScheme.surfaceContainerHigh,
                                            contentColor = colorScheme.onSurfaceVariant
                                        )
                                    }
                                    DetailMetricPill(
                                        text = "#${targetIllust.id}",
                                        containerColor = colorScheme.surfaceContainerHigh,
                                        contentColor = colorScheme.onSurfaceVariant
                                    )
                                    if (targetIllust.isAi) {
                                        DetailMetricPill(
                                            text = "AI",
                                            containerColor = colorScheme.tertiaryContainer,
                                            contentColor = colorScheme.onTertiaryContainer
                                        )
                                    }
                                    if (targetIllust.isR18) {
                                        DetailMetricPill(
                                            text = "R-18",
                                            containerColor = colorScheme.errorContainer,
                                            contentColor = colorScheme.onErrorContainer
                                        )
                                    }
                                }
                            }
                        }
                    }

                    @Composable
                    fun ActionRow(rowModifier: Modifier = Modifier) {
                        Row(
                            modifier = rowModifier,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = onDownload,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                modifier = Modifier.weight(1f).height(44.dp)
                            ) {
                                Icon(
                                    painterResource(Res.drawable.download),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "下载原图 (${targetIllust.pageCount}P)",
                                    style = typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            ToggleButton(
                                checked = bookmarked,
                                onCheckedChange = { onBookmark() },
                                colors = ToggleButtonDefaults.colors(
                                    containerColor = colorScheme.secondaryContainer,
                                    contentColor = colorScheme.onSecondaryContainer,
                                    checkedContainerColor = colorScheme.tertiaryContainer,
                                    checkedContentColor = colorScheme.onTertiaryContainer
                                ),
                                shapes = ToggleButtonShapes(
                                    shape = shapes.large,
                                    pressedShape = shapes.small,
                                    checkedShape = CircleShape
                                ),
                                modifier = Modifier.height(44.dp)
                            ) {
                                Icon(
                                    painterResource(if (bookmarked) Res.drawable.favorite else Res.drawable.favorite_border),
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(if (bookmarked) "已收藏" else "收藏", style = typography.labelLarge)
                            }
                            TooltipBox(
                                positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
                                tooltip = { PlainTooltip { Text(if (isWatchLater) "移出稍后再看" else "加入稍后再看") } },
                                state = rememberTooltipState()
                            ) {
                                FilledTonalIconToggleButton(
                                    checked = isWatchLater,
                                    onCheckedChange = { PtiloWatchLaterStore.toggle(targetIllust) },
                                    shapes = IconButtonDefaults.toggleableShapes(),
                                    colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
                                        containerColor = colorScheme.surfaceContainerHigh,
                                        contentColor = colorScheme.onSurfaceVariant,
                                        checkedContainerColor = colorScheme.primaryContainer,
                                        checkedContentColor = colorScheme.onPrimaryContainer
                                    ),
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(
                                        painterResource(if (isWatchLater) Res.drawable.bookmark else Res.drawable.bookmark_border),
                                        contentDescription = "稍后再看",
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                            DetailExternalOpenMenuButton(
                                contentLabel = "图片",
                                pixivUrl = "https://www.pixiv.net/artworks/${targetIllust.id}",
                                savedProgramPath = settings.ptiloExtensions.externalImageProgram,
                                onSaveProgramPath = { nextPath ->
                                    onUpdateSettings(
                                        settings.copy(
                                            ptiloExtensions = settings.ptiloExtensions.copy(
                                                externalImageProgram = nextPath
                                            )
                                        )
                                    )
                                },
                                onOpenFileWithProgram = { programPath ->
                                    val url = pageUrls.getOrElse(activePageIndex) { targetIllust.previewUrl }
                                        .ifBlank { targetIllust.previewUrl }
                                    val bytes = fetchPtiloImageBytes(url, settings)
                                        ?: return@DetailExternalOpenMenuButton Result.failure(
                                            IllegalStateException("未能获取图片数据")
                                        )
                                    val (ext, mime) = detectImageExtensionAndMime(bytes, url)
                                    val pageSuffix = if (pageUrls.size > 1) "_p${activePageIndex + 1}" else ""
                                    val safeTitle = sanitizeExternalFileName(
                                        "${targetIllust.id}_${targetIllust.title}$pageSuffix",
                                        "illust_${targetIllust.id}"
                                    )
                                    externalOpener.openFile("$safeTitle.$ext", bytes, mime, programPath)
                                },
                                onMessage = onMessage
                            )
                        }
                    }

                    @Composable
                    fun TagsAndRelatedSection(sectionModifier: Modifier = Modifier) {
                        Column(modifier = sectionModifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            val searchableTags = detailTags.ifEmpty { targetIllust.tagDetails }.distinctBy { it.name }
                            val legacyLabels = if (searchableTags.isEmpty()) targetIllust.tags.distinct() else emptyList()
                            if (searchableTags.isNotEmpty() || legacyLabels.isNotEmpty()) {
                                DetailSectionHeader(
                                    title = "作品标签",
                                    badgeText = "${searchableTags.size + legacyLabels.size}",
                                    accentColor = colorScheme.primary
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    searchableTags.forEach { tag ->
                                        DetailExpressiveTagChip(
                                            tag = tag.displayName,
                                            onClick = { onTagClick(tag.name) }
                                        )
                                    }
                                    legacyLabels.forEach { label ->
                                        Text("#$label", style = typography.labelSmall, color = colorScheme.primary)
                                    }
                                }
                            }

                            if (relatedItems.isNotEmpty()) {
                                DetailSectionHeader(
                                    title = "相关作品推荐",
                                    badgeText = "${relatedItems.size}",
                                    accentColor = colorScheme.secondary
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    relatedItems.forEach { rel ->
                                        DetailRelatedThumbCard(
                                            illust = rel,
                                            settings = settings,
                                            onClick = { onSelectRelated(rel) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    @Composable
                    fun CommentsSection(sectionModifier: Modifier = Modifier) {
                        Column(modifier = sectionModifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            DetailSectionHeader(
                                title = "评论",
                                badgeText = "${comments.size}",
                                accentColor = colorScheme.tertiary
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = commentDraft,
                                    onValueChange = { commentDraft = it },
                                    placeholder = { Text("发表评论...", style = typography.bodyMedium) },
                                    singleLine = true,
                                    shape = CircleShape,
                                    modifier = Modifier.weight(1f)
                                )
                                FilledTonalButton(
                                    onClick = {
                                        if (commentDraft.isBlank() || postingComment) return@FilledTonalButton
                                        postingComment = true
                                        scope.launch {
                                            val res = pixivUseCases.postIllustComment(targetIllust.id, commentDraft)
                                            if (res.ok) {
                                                commentDraft = ""
                                                comments = pixivUseCases.getIllustComments(targetIllust.id).data.orEmpty()
                                            }
                                            postingComment = false
                                        }
                                    },
                                    enabled = !postingComment && commentDraft.isNotBlank(),
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                                ) { Text("发送") }
                            }
                            if (comments.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    comments.take(8).forEach { c ->
                                        Surface(
                                            shape = shapes.large,
                                            color = colorScheme.surfaceContainer,
                                            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.18f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            val openCommentUser = LocalPtiloOpenArtist.current
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                verticalAlignment = Alignment.Top
                                            ) {
                                                PtiloAuthorAvatar(
                                                    avatarUrl = c.userAvatarUrl,
                                                    authorName = c.userName,
                                                    settings = settings,
                                                    size = 28.dp,
                                                    modifier = Modifier
                                                        .clip(CircleShape)
                                                        .then(
                                                            if (c.userId > 0L && openCommentUser != null) {
                                                                Modifier.clickable { openCommentUser(c.userId, c.userName) }
                                                            } else Modifier
                                                        )
                                                )
                                                Column(
                                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Text(
                                                        text = c.userName,
                                                        style = typography.labelLarge,
                                                        color = colorScheme.primary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = c.comment,
                                                        style = typography.bodySmall,
                                                        color = colorScheme.onSurface
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (twoColumnBento) {
                        Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                HeroCard(Modifier.weight(1.25f))
                                Surface(
                                    shape = shapes.extraLarge,
                                    color = colorScheme.surfaceContainer,
                                    border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.22f)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = "快捷操作",
                                            style = typography.labelLarge,
                                            color = colorScheme.onSurfaceVariant
                                        )
                                        ActionRow(Modifier.fillMaxWidth())
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                TagsAndRelatedSection(Modifier.weight(1.1f))
                                CommentsSection(Modifier.weight(1f))
                            }
                        }
                    } else {
                        Column(
                            modifier = modifier,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            HeroCard(Modifier.fillMaxWidth())
                            ActionRow(Modifier.fillMaxWidth())
                            TagsAndRelatedSection(Modifier.fillMaxWidth())
                            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.28f))
                            CommentsSection(Modifier.fillMaxWidth())
                        }
                    }
                }

                // 切换不同作品时的丝滑淡入轻缩放转场 + 图片显示面积优先响应式排版
                AnimatedContent(
                    targetState = illust,
                    contentKey = { it.id },
                    transitionSpec = {
                        (fadeIn(motion.fastEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), initialScale = 0.985f))
                            .togetherWith(fadeOut(motion.fastEffectsSpec()))
                    },
                    label = "detail_illust_content_switch",
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) { activeIllust ->
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val imageRatio = if (activeIllust.width > 0 && activeIllust.height > 0) {
                            activeIllust.width.toFloat() / activeIllust.height.toFloat()
                        } else {
                            0.85f
                        }
                        if (presentationStyle == DetailPresentationStyle.SIDE_PANEL && !isPhone) {
                            SidebarZeroScrollContent(
                                activeIllust = activeIllust,
                                availableWidthDp = maxWidth.value,
                                availableHeightDp = maxHeight.value,
                                pageUrls = pageUrls,
                                activePageIndex = activePageIndex,
                                resolvedSeries = resolvedSeries,
                                detailTags = detailTags,
                                relatedItems = relatedItems,
                                comments = comments,
                                commentDraft = commentDraft,
                                postingComment = postingComment,
                                bookmarked = bookmarked,
                                isWatchLater = isWatchLater,
                                settings = settings,
                                userTopHeightRatio = userTopHeightRatio,
                                onChangeTopHeightRatio = { userTopHeightRatio = it },
                                onSelectPage = { activePageIndex = it },
                                onOpenViewer = onOpenViewer,
                                onOpenArtist = onOpenArtist,
                                onOpenSeries = onOpenSeries,
                                onSelectRelated = onSelectRelated,
                                onTagClick = onTagClick,
                                onDownload = onDownload,
                                onBookmark = onBookmark,
                                onDraftChange = { commentDraft = it },
                                onSendComment = { sendComment(activeIllust.id) },
                                onExpandFullComments = { showFullComments = true },
                                onUpdateSettings = onUpdateSettings,
                                onMessage = onMessage
                            )
                        } else {
                        val plan = remember(maxWidth, maxHeight, imageRatio, isPhone, pageUrls.size) {
                            computeDetailResponsivePlan(
                                availableWidthDp = (maxWidth.value - 24f).coerceAtLeast(240f),
                                availableHeightDp = (maxHeight.value - 24f).coerceAtLeast(320f),
                                imageAspectRatio = imageRatio,
                                isPhone = isPhone,
                                isMultiPage = pageUrls.size > 1
                            )
                        }

                        if (plan.mode == DetailResponsiveMode.SPLIT_HORIZONTAL) {
                            // 宽画布 + 紧凑侧信息栏：把 68%~74% 宽度留给画作，消除大面积留白
                            Row(
                                modifier = Modifier.fillMaxSize().padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                ) {
                                    IllustMediaShowcase(
                                        illust = activeIllust,
                                        pageUrls = pageUrls,
                                        settings = settings,
                                        fillAvailableHeight = true,
                                        isPhone = isPhone,
                                        carouselHeightDp = plan.carouselHeightDp.dp,
                                        onOpenViewer = onOpenViewer,
                                        onCurrentPageChange = { activePageIndex = it },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                MetadataAndActionsContent(
                                    targetIllust = activeIllust,
                                    twoColumnBento = false,
                                    modifier = Modifier
                                        .width(plan.sideMetaWidthDp.dp)
                                        .fillMaxHeight()
                                        .verticalScroll(rememberScrollState())
                                )
                            }
                        } else {
                            // 全宽大图置顶 + 下方响应式信息区（宽屏自动双栏 Bento，侧栏/手机流畅单栏）
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                IllustMediaShowcase(
                                    illust = activeIllust,
                                    pageUrls = pageUrls,
                                    settings = settings,
                                    fillAvailableHeight = false,
                                    isPhone = isPhone,
                                    maxHeightDp = plan.stackedMediaMaxHeightDp.dp,
                                    carouselHeightDp = plan.carouselHeightDp.dp,
                                    onOpenViewer = onOpenViewer,
                                    onCurrentPageChange = { activePageIndex = it },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                MetadataAndActionsContent(
                                    targetIllust = activeIllust,
                                    twoColumnBento = plan.stackedTwoColumnMeta,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                        }
                    }
                }
            }
            InspectorFullCommentsSheet(
                visible = showFullComments,
                comments = comments,
                commentDraft = commentDraft,
                postingComment = postingComment,
                settings = settings,
                onDraftChange = { commentDraft = it },
                onSendComment = { sendComment(illust.id) },
                onClose = { showFullComments = false }
            )
        }
        // 侧栏模式（无论固定还是悬浮）均支持内侧边缘拖拽实时调宽，轻点握把收起
        if (presentationStyle == DetailPresentationStyle.SIDE_PANEL) {
            IllustSidebarResizeHandle(
                side = sidebarSide,
                onResize = { delta ->
                    liveSidebarWidthDp = (liveSidebarWidthDp + delta).coerceIn(
                        DETAIL_SIDEBAR_MIN_WIDTH_DP.toFloat(),
                        DETAIL_SIDEBAR_MAX_WIDTH_DP.toFloat()
                    )
                },
                onResizeFinished = { onChangeSidebarWidth(liveSidebarWidthDp.roundToInt()) },
                onCollapse = onClose,
                modifier = Modifier.align(
                    if (sidebarSide == DetailSidebarSide.RIGHT) Alignment.CenterStart else Alignment.CenterEnd
                )
            )
        }
    }
}
