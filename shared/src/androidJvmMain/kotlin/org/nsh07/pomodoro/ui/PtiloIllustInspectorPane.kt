package org.nsh07.pomodoro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.pfp

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun IllustInspectorPane(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    pixivUseCases: PixivUseCases,
    bottomPadding: Dp,
    presentationStyle: DetailPresentationStyle,
    sidebarSide: DetailSidebarSide,
    isPhone: Boolean,
    isWideOverlay: Boolean,
    onChangeStyle: (DetailPresentationStyle, DetailSidebarSide) -> Unit,
    onClose: () -> Unit,
    onOpenArtist: () -> Unit,
    onOpenSeries: (Long, String) -> Unit,
    onSelectRelated: (IllustSummaryDto) -> Unit,
    onOpenViewer: (List<String>, Int) -> Unit,
    onTagClick: (String) -> Unit,
    onBookmark: () -> Unit,
    onDownload: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var pageUrls by remember(illust.id) { mutableStateOf(listOf(illust.previewUrl)) }
    var resolvedSeries by remember(illust.id) {
        mutableStateOf(illust.seriesId?.let { it to (illust.seriesTitle ?: "插画系列 #$it") })
    }
    var relatedItems by remember(illust.id) { mutableStateOf<List<IllustSummaryDto>>(emptyList()) }
    var comments by remember(illust.id) { mutableStateOf<List<IllustCommentDto>>(emptyList()) }
    var commentDraft by remember(illust.id) { mutableStateOf("") }
    var postingComment by remember(illust.id) { mutableStateOf(false) }

    LaunchedEffect(illust.id) {
        pixivUseCases.getIllustrationDetail(illust.id).data?.let { detail ->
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

    val containerShape = when (presentationStyle) {
        DetailPresentationStyle.DOME_SHEET -> RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp, bottomStart = 0.dp, bottomEnd = 0.dp)
        DetailPresentationStyle.FLOATING_CENTER -> shapes.extraLargeIncreased
        DetailPresentationStyle.SIDE_PANEL -> shapes.extraLargeIncreased
    }
    val containerModifier = when (presentationStyle) {
        DetailPresentationStyle.SIDE_PANEL -> Modifier
            .width(360.dp)
            .fillMaxHeight()
            .padding(
                start = if (sidebarSide == DetailSidebarSide.LEFT) 16.dp else 0.dp,
                end = if (sidebarSide == DetailSidebarSide.RIGHT) 16.dp else 0.dp,
                bottom = bottomPadding
            )
        DetailPresentationStyle.FLOATING_CENTER -> Modifier.fillMaxSize()
        DetailPresentationStyle.DOME_SHEET -> Modifier.fillMaxSize()
    }

    Surface(
        modifier = containerModifier,
        shape = containerShape,
        color = colorScheme.surfaceContainerLow,
        tonalElevation = if (presentationStyle == DetailPresentationStyle.FLOATING_CENTER) 6.dp else 3.dp,
        border = if (presentationStyle == DetailPresentationStyle.DOME_SHEET) null else BorderStroke(
            width = 1.dp,
            color = colorScheme.outlineVariant.copy(alpha = 0.32f)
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
                        modifier = Modifier.width(40.dp).height(4.dp)
                    ) {}
                }
            }

            // 顶部 Expressive 标题与形态切换栏（支持 Pin 左/右、悬浮居中、圆顶展开）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "作品详情",
                    style = typography.titleMediumEmphasized,
                    color = colorScheme.primary
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!isPhone) {
                        val activeModeIndex = when (presentationStyle) {
                            DetailPresentationStyle.SIDE_PANEL -> if (sidebarSide == DetailSidebarSide.LEFT) 0 else 1
                            DetailPresentationStyle.FLOATING_CENTER -> 2
                            DetailPresentationStyle.DOME_SHEET -> 3
                        }
                        val modeLabels = listOf("左", "右", "居中", "圆顶")
                        SingleChoiceSegmentedButtonRow {
                            modeLabels.forEachIndexed { idx, label ->
                                SegmentedButton(
                                    selected = activeModeIndex == idx,
                                    onClick = {
                                        when (idx) {
                                            0 -> onChangeStyle(DetailPresentationStyle.SIDE_PANEL, DetailSidebarSide.LEFT)
                                            1 -> onChangeStyle(DetailPresentationStyle.SIDE_PANEL, DetailSidebarSide.RIGHT)
                                            2 -> onChangeStyle(DetailPresentationStyle.FLOATING_CENTER, sidebarSide)
                                            3 -> onChangeStyle(DetailPresentationStyle.DOME_SHEET, sidebarSide)
                                        }
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = modeLabels.size),
                                    icon = {},
                                    label = { Text(label, style = typography.labelSmall, maxLines = 1) }
                                )
                            }
                        }
                    }
                    FilledTonalIconButton(
                        onClick = onClose,
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(painterResource(Res.drawable.clear), contentDescription = "关闭", modifier = Modifier.size(16.dp))
                    }
                }
            }

            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.35f))

            @Composable
            fun MetadataAndActionsContent(modifier: Modifier = Modifier) {
                Column(
                    modifier = modifier,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(illust.title.ifBlank { "无题" }, style = typography.titleLargeEmphasized)

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.surfaceContainerHigh,
                            modifier = Modifier.clip(CircleShape).clickable(onClick = onOpenArtist)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(painterResource(Res.drawable.pfp), contentDescription = null, modifier = Modifier.size(16.dp))
                                Text(illust.authorName.ifBlank { "画师 #${illust.authorId}" }, style = typography.labelLarge, color = colorScheme.primary)
                                Text("• 主页 >", style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
                            }
                        }
                        resolvedSeries?.let { (sid, stitle) ->
                            Surface(
                                shape = CircleShape,
                                color = colorScheme.secondaryContainer,
                                modifier = Modifier.clip(CircleShape).clickable { onOpenSeries(sid, stitle) }
                            ) {
                                Text(
                                    text = "所属系列：《$stitle》 >",
                                    style = typography.labelMedium,
                                    color = colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    Text(
                        "#${illust.id} • ${illust.width}×${illust.height} • ${illust.pageCount}P • ♥ ${illust.totalBookmarks}",
                        style = typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onDownload, shape = CircleShape, modifier = Modifier.weight(1f)) {
                            Text("下载原图 (${illust.pageCount}P)")
                        }
                        ToggleButton(
                            checked = illust.isBookmarked,
                            onCheckedChange = { onBookmark() },
                            colors = ToggleButtonDefaults.colors(
                                containerColor = colorScheme.secondaryContainer,
                                contentColor = colorScheme.onSecondaryContainer,
                                checkedContainerColor = colorScheme.tertiaryContainer,
                                checkedContentColor = colorScheme.onTertiaryContainer
                            ),
                            shapes = ToggleButtonShapes(
                                shape = shapes.medium,
                                pressedShape = shapes.small,
                                checkedShape = CircleShape
                            )
                        ) {
                            Text(if (illust.isBookmarked) "已收藏 ♥" else "收藏 ♡")
                        }
                    }

                    if (illust.tags.isNotEmpty()) {
                        Text("标签（点击搜索）", style = typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            illust.tags.forEach { tag ->
                                SuggestionChip(onClick = { onTagClick(tag) }, label = { Text(tag, style = typography.labelSmall) }, shape = CircleShape)
                            }
                        }
                    }

                    if (relatedItems.isNotEmpty()) {
                        Text("相关作品推荐", style = typography.labelLarge)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            relatedItems.forEach { rel ->
                                Box(
                                    modifier = Modifier
                                        .size(105.dp)
                                        .clip(shapes.medium)
                                        .clickable { onSelectRelated(rel) }
                                ) {
                                    PtiloAsyncImage(
                                        url = rel.previewUrl,
                                        settings = settings,
                                        contentDescription = rel.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.35f))
                    Text("评论 (${comments.size})", style = typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = commentDraft,
                            onValueChange = { commentDraft = it },
                            placeholder = { Text("发表评论...") },
                            singleLine = true,
                            shape = CircleShape,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = {
                                if (commentDraft.isBlank() || postingComment) return@FilledTonalButton
                                postingComment = true
                                scope.launch {
                                    val res = pixivUseCases.postIllustComment(illust.id, commentDraft)
                                    if (res.ok) {
                                        commentDraft = ""
                                        comments = pixivUseCases.getIllustComments(illust.id).data.orEmpty()
                                    }
                                    postingComment = false
                                }
                            },
                            enabled = !postingComment && commentDraft.isNotBlank(),
                            shape = CircleShape
                        ) { Text("发送") }
                    }
                    comments.take(8).forEach { c ->
                        Surface(shape = shapes.medium, color = colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(c.userName, style = typography.labelMedium, color = colorScheme.primary)
                                Text(c.comment, style = typography.bodySmall)
                            }
                        }
                    }
                }
            }

            if (isWideOverlay) {
                // 悬浮居中 / 圆顶展开 宽屏双栏 Expressive 布局：左侧完整画作与多图 Carousel，右侧信息与互动
                Row(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1.15f)
                            .fillMaxHeight()
                    ) {
                        IllustMediaShowcase(
                            illust = illust,
                            pageUrls = pageUrls,
                            settings = settings,
                            fillAvailableHeight = true,
                            onOpenViewer = onOpenViewer,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    MetadataAndActionsContent(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                    )
                }
            } else {
                // 侧栏 / 手机单栏布局
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    IllustMediaShowcase(
                        illust = illust,
                        pageUrls = pageUrls,
                        settings = settings,
                        fillAvailableHeight = false,
                        onOpenViewer = onOpenViewer,
                        modifier = Modifier.fillMaxWidth()
                    )
                    MetadataAndActionsContent(modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

/**
 * 作品媒体展示区（Material 3 Expressive）：
 * - 单图：使用 `ContentScale.Fit` + 自适应比例容器，确保画作 100% 完整显示不被裁切。
 * - 多图：使用 Material 3 Expressive `HorizontalMultiBrowseCarousel`，相邻图片自然露出边缘，
 *   且内部图片保持 `ContentScale.Fit` 完整呈现，点击任意一页直接跳到大图查看器对应页码。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun IllustMediaShowcase(
    illust: IllustSummaryDto,
    pageUrls: List<String>,
    settings: PtiloSettings,
    fillAvailableHeight: Boolean,
    onOpenViewer: (List<String>, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val urls = remember(illust.id, pageUrls) {
        pageUrls.ifEmpty { listOf(illust.previewUrl) }
    }
    val naturalRatio = remember(illust.id, illust.width, illust.height) {
        if (illust.width > 0 && illust.height > 0) {
            (illust.width.toFloat() / illust.height.toFloat()).coerceIn(0.5f, 1.85f)
        } else 0.85f
    }

    if (urls.size <= 1) {
        val boxModifier = if (fillAvailableHeight) {
            Modifier.fillMaxSize()
        } else {
            Modifier
                .fillMaxWidth()
                .heightIn(min = 210.dp, max = 430.dp)
                .aspectRatio(naturalRatio, matchHeightConstraintsFirst = false)
        }
        Surface(
            shape = shapes.largeIncreased,
            color = colorScheme.surfaceContainer,
            modifier = modifier
                .then(boxModifier)
                .clip(shapes.largeIncreased)
                .clickable { onOpenViewer(urls, 0) }
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                PtiloAsyncImage(
                    url = urls.first(),
                    settings = settings,
                    contentDescription = illust.title,
                    contentScale = ContentScale.Fit,
                    placeholderUrl = illust.previewUrl,
                    modifier = Modifier.fillMaxSize().padding(4.dp)
                )
                Surface(
                    modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp),
                    shape = CircleShape,
                    color = colorScheme.surfaceContainerHighest.copy(alpha = 0.90f)
                ) {
                    Text(
                        text = "点击查看大图",
                        style = typography.labelSmall,
                        color = colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    } else {
        val scope = rememberCoroutineScope()
        val motion = MaterialTheme.motionScheme
        val carouselState = rememberCarouselState(initialItem = 0) { urls.size }
        BoxWithConstraints(
            modifier = if (fillAvailableHeight) modifier.fillMaxSize() else modifier.fillMaxWidth()
        ) {
            val carouselHeight = if (fillAvailableHeight) maxHeight else 340.dp
            // 留出约 22% 宽度给相邻图片露边预览（Material 3 Expressive Multi-Browse Carousel）
            val preferredItemWidth = (maxWidth * 0.78f).coerceAtLeast(180.dp)

            Box(modifier = Modifier.fillMaxWidth().height(carouselHeight)) {
                HorizontalMultiBrowseCarousel(
                    state = carouselState,
                    preferredItemWidth = preferredItemWidth,
                    itemSpacing = 10.dp,
                    contentPadding = PaddingValues(horizontal = 4.dp),
                    modifier = Modifier.fillMaxSize()
                ) { index ->
                    val pageUrl = urls[index]
                    val isFocused = index == carouselState.currentItem
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .maskClip(shapes.largeIncreased)
                            .background(colorScheme.surfaceContainer)
                            .clickable {
                                if (isFocused) {
                                    onOpenViewer(urls, index)
                                } else {
                                    scope.launch {
                                        carouselState.animateScrollToItem(
                                            item = index,
                                            animationSpec = motion.defaultSpatialSpec()
                                        )
                                    }
                                }
                            }
                    ) {
                        PtiloAsyncImage(
                            url = pageUrl,
                            settings = settings,
                            contentDescription = "${illust.title} (${index + 1}/${urls.size})",
                            contentScale = ContentScale.Fit,
                            placeholderUrl = if (index == 0) illust.previewUrl else null,
                            modifier = Modifier.fillMaxSize().padding(4.dp)
                        )
                        Surface(
                            shape = CircleShape,
                            color = if (isFocused) {
                                colorScheme.primaryContainer.copy(alpha = 0.92f)
                            } else {
                                colorScheme.surfaceContainerHighest.copy(alpha = 0.85f)
                            },
                            modifier = Modifier.align(Alignment.TopEnd).padding(10.dp)
                        ) {
                            Text(
                                text = "${index + 1} / ${urls.size}",
                                style = typography.labelSmall,
                                color = if (isFocused) colorScheme.onPrimaryContainer else colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                        .clip(CircleShape)
                        .clickable { onOpenViewer(urls, carouselState.currentItem) },
                    shape = CircleShape,
                    color = colorScheme.surfaceContainerHighest.copy(alpha = 0.90f)
                ) {
                    Text(
                        text = "查看大图 (${carouselState.currentItem + 1}/${urls.size})",
                        style = typography.labelSmall,
                        color = colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}
