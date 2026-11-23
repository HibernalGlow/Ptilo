package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.WorkTagDto
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import org.ptilo.core.domain.DetailSpotlightContext
import org.ptilo.core.domain.PtiloSettings
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.nsh07.pomodoro.ui.selection.PtiloSelectionContainer
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.bookmark
import tomato.shared.generated.resources.bookmark_border
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.favorite_border
import tomato.shared.generated.resources.keyboard_arrow_right

/**
 * 悬浮居中弹窗形态下的作品详情审查器。
 *
 * 在宽屏（maxWidth >= 640dp 且非手机，或横屏宽屏）下采用左右分栏：
 * 左侧媒体展示（支持大图悬停弹开及平滑压缩右侧栏），右侧垂直堆叠三层卡片（Hero、标签/相关、评论/元数据）。
 * 在窄屏 / 手机下采用单列垂直流动布局，顶部图片支持下推大图弹开。
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun FloatingCenterIllustInspector(
    illust: IllustSummaryDto,
    detailTags: List<WorkTagDto>,
    detailCaption: String,
    pageUrls: List<String>,
    activePageIndex: Int,
    resolvedSeries: Pair<Long, String>?,
    relatedItems: List<IllustSummaryDto>,
    relatedStatus: InspectorLoadStatus,
    comments: List<IllustCommentDto>,
    commentsStatus: InspectorLoadStatus,
    bookmarked: Boolean,
    isWatchLater: Boolean,
    settings: PtiloSettings,
    isPhone: Boolean,
    presentationStyle: DetailPresentationStyle,
    sidebarSide: DetailSidebarSide,
    artworkTabs: (@Composable () -> Unit)? = null,
    onChangeStyle: (DetailPresentationStyle, DetailSidebarSide) -> Unit,
    onSelectPage: (Int) -> Unit,
    onOpenViewer: (List<String>, Int) -> Unit,
    onOpenArtist: () -> Unit,
    onOpenSeries: (Long, String) -> Unit,
    onSelectRelated: (IllustSummaryDto) -> Unit,
    onRetryRelated: () -> Unit,
    onTagClick: (String) -> Unit,
    onBookmark: () -> Unit,
    onDownload: () -> Unit,
    onOpenComments: (Long?) -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onOpenFileWithProgram: suspend (String?) -> Result<Unit>,
    onMessage: (String?) -> Unit,
    onClose: () -> Unit,
    spotlightContext: DetailSpotlightContext = DetailSpotlightContext.DISCOVER,
    spotlightState: DetailMediaSpotlightState = rememberDetailMediaSpotlightState(
        illust.id to spotlightContext,
        settings.artworkDetail.currentSpotlightProfile.isDefaultFor(spotlightContext),
        hoverToRestore = settings.artworkDetail.currentSpotlightProfile.hoverToRestore,
        hoverRestoreDelayMs = settings.artworkDetail.currentSpotlightProfile.hoverRestoreDelayMs,
        isPhone = isPhone,
        seamlessExit = settings.artworkDetail.currentSpotlightProfile.seamlessExit
    ),
    onToggleDefaultSpotlight: (Boolean) -> Unit = {}
) {
    val totalCount = maxOf(illust.pageCount, pageUrls.size, 1)
    val urls = remember(illust.id, pageUrls, totalCount) {
        if (pageUrls.size >= totalCount) {
            pageUrls
        } else {
            List(totalCount) { index ->
                pageUrls.getOrNull(index)?.takeIf(String::isNotBlank)
                    ?: if (index == 0) illust.previewUrl else illust.pageUrls.getOrNull(index)?.takeIf(String::isNotBlank) ?: illust.previewUrl
            }
        }
    }
    val spotlightProfile = settings.artworkDetail.currentSpotlightProfile
    val spotlightProgress = animateSpotlightProgress(spotlightState)
    val defaultSpotlightForContext = spotlightProfile.isDefaultFor(spotlightContext)
    val imageRatio = remember(illust.id, illust.width, illust.height) {
        if (illust.width > 0 && illust.height > 0) {
            (illust.width.toFloat() / illust.height.toFloat()).coerceIn(0.32f, 2.4f)
        } else 0.85f
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useSplitLayout = (!isPhone && maxWidth >= 640.dp) ||
            (maxWidth >= 520.dp && maxWidth > maxHeight * 1.1f)

        @Composable
        fun Tier1HeroAndActions() {
            val authorInteraction = remember { MutableInteractionSource() }
            val authorHovered by authorInteraction.collectIsHoveredAsState()
            val authorAvatarShape = rememberInteractiveRoleMorphShape(
                role = ExpressiveShapeRole.AVATAR,
                interactionSource = authorInteraction,
                groupKey = "floating_author_avatar",
                index = 0
            )
            val authorArrowShift by animateDpAsState(
                targetValue = if (authorHovered) 3.dp else 0.dp,
                animationSpec = motionScheme.fastSpatialSpec(),
                label = "floating_author_arrow"
            )

            PtiloSelectionContainer {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        itemVerticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = illust.title.ifBlank { "无题" },
                            style = typography.titleLargeEmphasized,
                            color = colorScheme.onSurface,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )

                        Surface(
                            onClick = onOpenArtist,
                            interactionSource = authorInteraction,
                            shape = CircleShape,
                            color = if (authorHovered) colorScheme.surfaceContainerHighest else colorScheme.surfaceContainer
                        ) {
                            val isArtistWorkspace = spotlightContext == DetailSpotlightContext.ARTIST_WORKSPACE
                            val showAuthorAvatar = !isArtistWorkspace && settings.cardShowAuthorAvatar
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(
                                    start = if (showAuthorAvatar) 5.dp else 12.dp,
                                    end = 10.dp,
                                    top = if (showAuthorAvatar) 5.dp else 4.dp,
                                    bottom = if (showAuthorAvatar) 5.dp else 4.dp
                                )
                            ) {
                                if (showAuthorAvatar) {
                                    PtiloDisableSelection {
                                        PtiloAuthorAvatar(
                                            avatarUrl = illust.authorAvatarUrl,
                                            authorName = illust.authorName,
                                            settings = settings,
                                            size = 30.dp,
                                            shape = authorAvatarShape
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f, fill = false)) {
                                    Text(
                                        text = illust.authorName.ifBlank { "画师 #${illust.authorId}" },
                                        style = typography.titleSmallEmphasized,
                                        color = colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (isArtistWorkspace) "当前画师全部作品" else "作者主页",
                                        style = typography.labelSmall,
                                        color = colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                PtiloDisableSelection {
                                    Icon(
                                        painterResource(Res.drawable.keyboard_arrow_right),
                                        contentDescription = null,
                                        tint = if (authorHovered) colorScheme.primary else colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp).offset(x = authorArrowShift)
                                    )
                                }
                            }
                        }
                    }

                    PtiloDisableSelection {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilledTonalIconButton(
                                onClick = onDownload,
                                shapes = IconButtonDefaults.shapes(),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = colorScheme.primaryContainer,
                                    contentColor = colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    painterResource(Res.drawable.download),
                                    contentDescription = if (illust.isUgoira) "下载动图" else "下载原图",
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            PtiloBookmarkArtistAnchor(
                                illust = illust,
                                settings = settings,
                                bookmarked = bookmarked,
                                sourceKey = "floating_detail:${illust.id}",
                                onOpenArtist = onOpenArtist,
                                placement = BookmarkArtistCuePlacement.ABOVE_CENTER,
                                compact = true
                            ) { notifyBookmarkTap, heartModifier ->
                                FilledTonalIconToggleButton(
                                    checked = bookmarked,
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
                                        painterResource(if (bookmarked) Res.drawable.favorite else Res.drawable.favorite_border),
                                        contentDescription = if (bookmarked) "取消收藏" else "收藏",
                                        modifier = heartModifier.size(18.dp)
                                    )
                                }
                            }

                            FilledTonalIconToggleButton(
                                checked = isWatchLater,
                                onCheckedChange = { PtiloWatchLaterStore.toggle(illust) },
                                shapes = IconButtonDefaults.toggleableShapes(),
                                colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
                                    containerColor = colorScheme.surfaceContainerHigh,
                                    contentColor = colorScheme.onSurfaceVariant,
                                    checkedContainerColor = colorScheme.primaryContainer,
                                    checkedContentColor = colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    painterResource(if (isWatchLater) Res.drawable.bookmark else Res.drawable.bookmark_border),
                                    contentDescription = "稍后再看",
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            PtiloTranslateActionSlot()
                            DetailExternalOpenMenuButton(
                                contentLabel = "图片",
                                pixivUrl = "https://www.pixiv.net/artworks/${illust.id}",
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
                                onOpenFileWithProgram = onOpenFileWithProgram,
                                onMessage = onMessage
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
                                PtiloDisableSelection {
                                    Icon(
                                        painterResource(Res.drawable.keyboard_arrow_right),
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        @Composable
        fun Tier2TagsAndRelated() {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                PtiloSelectionContainer {
                    InspectorTagsModule(
                        illust = illust,
                        detailTags = detailTags,
                        onTagClick = onTagClick,
                        initialExpanded = true
                    )
                }

                PtiloDisableSelection {
                    InspectorRelatedPreview(
                        items = relatedItems,
                        status = relatedStatus,
                        settings = settings,
                        availableHeight = 116.dp,
                        onSelect = onSelectRelated,
                        onRetry = onRetryRelated,
                        showTitle = true
                    )
                }
            }
        }

        @Composable
        fun Tier3CommentsAndMetadata() {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PtiloSelectionContainer {
                    InspectorCommentStrip(comments, commentsStatus, settings, onOpenComments)
                }

                Surface(
                    shape = shapes.large,
                    color = colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.20f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    PtiloSelectionContainer {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                DetailMetricPill(
                                    text = "收藏 ${illust.totalBookmarks}",
                                    containerColor = colorScheme.primaryContainer.copy(alpha = 0.72f),
                                    contentColor = colorScheme.onPrimaryContainer
                                )
                                DetailMetricPill(
                                    text = "浏览 ${illust.totalViews}",
                                    containerColor = colorScheme.surfaceContainerHigh,
                                    contentColor = colorScheme.onSurfaceVariant
                                )
                                DetailMetricPill(
                                    text = "${illust.pageCount}P",
                                    containerColor = colorScheme.secondaryContainer,
                                    contentColor = colorScheme.onSecondaryContainer
                                )
                                if (illust.width > 0 && illust.height > 0) {
                                    DetailMetricPill(
                                        text = "${illust.width}×${illust.height}",
                                        containerColor = colorScheme.surfaceContainerHigh,
                                        contentColor = colorScheme.onSurfaceVariant
                                    )
                                }
                                if (illust.createDate.isNotBlank()) {
                                    DetailMetricPill(
                                        text = illust.createDate.take(10),
                                        containerColor = colorScheme.surfaceContainerHigh,
                                        contentColor = colorScheme.onSurfaceVariant
                                    )
                                }
                                DetailMetricPill(
                                    text = "#${illust.id}",
                                    containerColor = colorScheme.surfaceContainerHigh,
                                    contentColor = colorScheme.onSurfaceVariant
                                )
                                if (illust.isAi) {
                                    DetailMetricPill(
                                        text = "AI",
                                        containerColor = colorScheme.tertiaryContainer,
                                        contentColor = colorScheme.onTertiaryContainer
                                    )
                                }
                                if (illust.isR18) {
                                    DetailMetricPill(
                                        text = "R-18",
                                        containerColor = colorScheme.errorContainer,
                                        contentColor = colorScheme.onErrorContainer
                                    )
                                }
                            }

                            if (detailCaption.isNotBlank()) {
                                Text(
                                    text = detailCaption,
                                    style = typography.bodySmall,
                                    color = colorScheme.onSurfaceVariant,
                                    maxLines = 5,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        if (useSplitLayout) {
            val sideWidth = (maxWidth * 0.42f).coerceIn(320.dp, 440.dp)
            val mediaPad = lerpFloat(14f, 4f, spotlightProgress).dp
            val endMetrics = computeDetailSpotlightMetrics(
                containerWidthDp = maxWidth.value,
                containerHeightDp = (maxHeight - mediaPad * 2f).coerceAtLeast(1.dp).value,
                imageAspectRatio = imageRatio,
                normalMediaSizeDp = (maxWidth - sideWidth).value,
                edge = DetailSpotlightEdge.END,
                gapDp = 0f
            )
            val animatedSideWidth = lerpFloat(sideWidth.value, endMetrics.edgePeekDp, spotlightProgress).dp
            val showcaseHeightDp = (maxHeight - mediaPad * 2).coerceAtLeast(240.dp)
            Row(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(colorScheme.surfaceContainerLowest)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .detailSpotlightHoverTarget(spotlightState)
                    ) {
                        Box(modifier = Modifier.fillMaxSize().padding(mediaPad)) {
                            IllustMediaShowcase(
                                illust = illust,
                                pageUrls = urls,
                                settings = settings,
                                fillAvailableHeight = true,
                                isPhone = false,
                                carouselHeightDp = showcaseHeightDp,
                                onOpenViewer = onOpenViewer,
                                onCurrentPageChange = onSelectPage,
                                modifier = Modifier.fillMaxSize(),
                                activePageIndex = activePageIndex,
                                spotlightExpanded = spotlightProgress > 0.25f
                            )
                        }
                        FloatingOverlayIconButton(
                            onClick = onClose,
                            contentDescription = "关闭",
                            modifier = Modifier.align(Alignment.TopStart).padding(12.dp)
                        ) {
                            Icon(painterResource(Res.drawable.arrow_back), contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        if (spotlightProgress > 0.25f) {
                            DetailSpotlightDefaultToggleButton(
                                defaultExpanded = defaultSpotlightForContext,
                                onToggleDefault = onToggleDefaultSpotlight,
                                contextLabel = spotlightContext.displayName,
                                onDarkOverlay = true,
                                modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
                            )
                        }
                        LocalDetailSpotlightToolbarOverlay.current?.invoke(this)
                    }
                    LocalDetailSpotlightToolbarBar.current?.invoke()
                }

                Box(
                    modifier = Modifier
                        .width(animatedSideWidth)
                        .fillMaxHeight()
                        .clipToBounds()
                        .background(colorScheme.surfaceContainerLow)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(if (spotlightProfile.seamlessExit) 1f else lerpFloat(1f, 0.55f, spotlightProgress))
                    ) {
                        if (artworkTabs != null) {
                            Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
                                artworkTabs()
                            }
                        } else if (!isPhone) {
                            PtiloDisableSelection {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    DetailSpotlightDefaultToggleButton(
                                        defaultExpanded = defaultSpotlightForContext,
                                        onToggleDefault = onToggleDefaultSpotlight,
                                        contextLabel = spotlightContext.displayName,
                                        compactIconOnly = true
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    DetailContentLayoutToggleButton(
                                        contentLayout = settings.artworkDetail.detailContentLayout,
                                        onChangeContentLayout = { nextLayout ->
                                            onUpdateSettings(settings.copy(artworkDetail = settings.artworkDetail.copy(detailContentLayout = nextLayout)))
                                        }
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    DetailStyleSwitcher(
                                        presentationStyle = presentationStyle,
                                        sidebarSide = sidebarSide,
                                        onChangeStyle = onChangeStyle
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    FilledTonalIconButton(
                                        onClick = onClose,
                                        shapes = IconButtonDefaults.shapes(),
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(painterResource(Res.drawable.clear), contentDescription = "关闭", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState(), enabled = spotlightProgress < 0.08f || spotlightProfile.seamlessExit)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Tier1HeroAndActions()
                            Tier2TagsAndRelated()
                            Tier3CommentsAndMetadata()
                        }
                    }
                    DetailSpotlightEdgeOverlay(
                        progress = spotlightProgress,
                        edge = DetailSpotlightEdge.END,
                        onCollapse = { spotlightState.collapseFromEdge() },
                        hoverToRestore = spotlightProfile.hoverToRestore,
                        hoverRestoreDelayMs = spotlightProfile.hoverRestoreDelayMs,
                        isPhone = isPhone,
                        suppressHover = spotlightState.anyHovered,
                        seamlessExit = spotlightProfile.seamlessExit
                    )
                }
            }
        } else {
            val scrollState = rememberScrollState()
            val isScrolled by remember { derivedStateOf { scrollState.value > 110 } }
            val isUltraTallComic = urls.size == 1 && imageRatio < 0.56f
            val isFusedLayout = isPhone || spotlightProfile.seamlessExit
            val mediaMaxHeight: Dp = when {
                isUltraTallComic -> (maxHeight * 0.50f).coerceIn(240.dp, 410.dp)
                imageRatio >= 1.15f -> (maxHeight * 0.45f).coerceIn(190.dp, 340.dp)
                else -> (maxHeight * 0.54f).coerceIn(250.dp, 450.dp)
            }
            val bottomMetrics = computeDetailSpotlightMetrics(
                containerWidthDp = maxWidth.value,
                containerHeightDp = maxHeight.value,
                imageAspectRatio = imageRatio,
                normalMediaSizeDp = mediaMaxHeight.value,
                edge = DetailSpotlightEdge.BOTTOM,
                gapDp = 0f
            )
            val fusedHeightCap = (maxHeight.value * 0.82f)
                .coerceAtMost(maxHeight.value)
                .coerceAtLeast(1f)
            // 先按原图比例计算自然高度，再只用可视区域上限截断“容器尺寸”。
            // 图片本身使用 ContentScale.Fit，因此超长图也会完整显示，不会被固定高度裁掉。
            val fusedMediaHeight: Dp = (maxWidth.value / imageRatio)
                .coerceAtMost(fusedHeightCap)
                .coerceAtLeast(1f)
                .dp
            val animatedMediaHeight = if (isFusedLayout) {
                fusedMediaHeight
            } else {
                lerpFloat(mediaMaxHeight.value, bottomMetrics.expandedMediaSizeDp, spotlightProgress).dp
            }
            val bottomPeekHeight = (maxHeight - animatedMediaHeight).coerceAtLeast(bottomMetrics.edgePeekDp.dp)

            Column(modifier = Modifier.fillMaxSize()) {
                if (artworkTabs != null) {
                    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
                        artworkTabs()
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState, enabled = spotlightProgress < 0.08f || spotlightProfile.seamlessExit)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colorScheme.surfaceContainerLowest)
                                .detailSpotlightHoverTarget(spotlightState, enableSwipeToExpand = isPhone),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isUltraTallComic) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(animatedMediaHeight)
                                        .clickable { onOpenViewer(urls, 0) }
                                ) {
                                    PtiloAsyncImage(
                                        url = urls.first(),
                                        settings = settings,
                                        contentDescription = illust.title,
                                        contentScale = ContentScale.Fit,
                                        placeholderUrl = illust.previewUrl,
                                        backgroundColor = Color.Transparent,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .fillMaxWidth()
                                            .height(84.dp)
                                            .background(
                                                Brush.verticalGradient(
                                                    listOf(
                                                        Color.Transparent,
                                                        colorScheme.surfaceContainerLow
                                                    )
                                                )
                                            ),
                                        contentAlignment = Alignment.BottomCenter
                                    ) {
                                        FilledTonalButton(
                                            onClick = { onOpenViewer(urls, 0) },
                                            shape = CircleShape,
                                            colors = ButtonDefaults.filledTonalButtonColors(
                                                containerColor = colorScheme.primary,
                                                contentColor = colorScheme.onPrimary
                                            ),
                                            modifier = Modifier.padding(bottom = 10.dp)
                                        ) {
                                            Text("进入完整阅读模式", style = typography.labelLarge)
                                        }
                                    }
                                }
                            } else {
                                Box(modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp)) {
                                    IllustMediaShowcase(
                                        illust = illust,
                                        pageUrls = urls,
                                        settings = settings,
                                        fillAvailableHeight = false,
                                        isPhone = isPhone,
                                        maxHeightDp = animatedMediaHeight,
                                        carouselHeightDp = animatedMediaHeight,
                                        onOpenViewer = onOpenViewer,
                                        onCurrentPageChange = onSelectPage,
                                        modifier = Modifier.fillMaxWidth(),
                                        activePageIndex = activePageIndex,
                                        spotlightExpanded = isFusedLayout || spotlightProgress > 0.25f
                                    )
                                }
                            }
                            LocalDetailSpotlightToolbarOverlay.current?.invoke(this)
                        }
                        LocalDetailSpotlightToolbarBar.current?.invoke()

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (!isFusedLayout && spotlightProgress > 0.08f) Modifier.height(bottomPeekHeight).clipToBounds() else Modifier)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .alpha(if (isFusedLayout) 1f else lerpFloat(1f, 0.55f, spotlightProgress))
                                    .padding(horizontal = 14.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Tier1HeroAndActions()
                                Tier2TagsAndRelated()
                                Tier3CommentsAndMetadata()
                            }
                            if (!isFusedLayout) {
                                DetailSpotlightEdgeOverlay(
                                    progress = spotlightProgress,
                                    edge = DetailSpotlightEdge.BOTTOM,
                                    onCollapse = { spotlightState.collapseFromEdge() },
                                    hoverToRestore = spotlightProfile.hoverToRestore,
                                    hoverRestoreDelayMs = spotlightProfile.hoverRestoreDelayMs,
                                    isPhone = isPhone,
                                    suppressHover = spotlightState.anyHovered,
                                    seamlessExit = false
                                )
                            }
                        }
                    }

                    val barBg by animateColorAsState(
                        targetValue = if (isScrolled) colorScheme.surfaceContainerLow.copy(alpha = 0.94f) else Color.Transparent,
                        animationSpec = motionScheme.fastEffectsSpec(),
                        label = "floating_topbar_bg"
                    )
                    val titleAlpha by animateFloatAsState(
                        targetValue = if (isScrolled) 1f else 0f,
                        animationSpec = motionScheme.fastEffectsSpec(),
                        label = "floating_topbar_title"
                    )
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .background(barBg)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PtiloDisableSelection {
                            FloatingOverlayIconButton(
                                onClick = onClose,
                                contentDescription = "关闭",
                                elevated = isScrolled
                            ) {
                                Icon(painterResource(Res.drawable.arrow_back), contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        }

                        PtiloSelectionContainer(
                            modifier = Modifier.weight(1f).alpha(titleAlpha)
                        ) {
                            Column {
                                Text(
                                    text = illust.title.ifBlank { "无题" },
                                    style = typography.titleSmallEmphasized,
                                    color = colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = illust.authorName.ifBlank { "画师 #${illust.authorId}" },
                                    style = typography.labelSmall,
                                    color = colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        PtiloDisableSelection {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (!isFusedLayout) {
                                    DetailSpotlightDefaultToggleButton(
                                        defaultExpanded = defaultSpotlightForContext,
                                        onToggleDefault = onToggleDefaultSpotlight,
                                        contextLabel = spotlightContext.displayName,
                                        onDarkOverlay = !isScrolled,
                                        compactIconOnly = true
                                    )
                                }

                                DetailContentLayoutToggleButton(
                                    contentLayout = settings.artworkDetail.detailContentLayout,
                                    onChangeContentLayout = { nextLayout ->
                                        onUpdateSettings(settings.copy(artworkDetail = settings.artworkDetail.copy(detailContentLayout = nextLayout)))
                                    }
                                )

                                if (!isPhone) {
                                    DetailStyleSwitcher(
                                        presentationStyle = presentationStyle,
                                        sidebarSide = sidebarSide,
                                        onChangeStyle = onChangeStyle
                                    )
                                }

                                FloatingOverlayIconButton(
                                    onClick = onBookmark,
                                    contentDescription = if (bookmarked) "取消收藏" else "收藏",
                                    elevated = isScrolled
                                ) {
                                    Icon(
                                        painterResource(if (bookmarked) Res.drawable.favorite else Res.drawable.favorite_border),
                                        contentDescription = null,
                                        tint = if (bookmarked) colorScheme.primary else Color.Unspecified,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FloatingOverlayIconButton(
    onClick: () -> Unit,
    contentDescription: String,
    elevated: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    FilledTonalIconButton(
        onClick = onClick,
        shapes = IconButtonDefaults.shapes(),
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = if (elevated) {
                colorScheme.surfaceContainerHigh
            } else {
                Color.Black.copy(alpha = 0.44f)
            },
            contentColor = if (elevated) {
                colorScheme.onSurface
            } else {
                Color.White
            }
        ),
        modifier = modifier.size(36.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}
