package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.contextmenu.ptiloTagMenuClickable
import org.nsh07.pomodoro.ui.danmaku.LocalPtiloDanmakuController
import org.nsh07.pomodoro.ui.danmaku.PtiloDanmakuOverlay
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.ThumbnailItemShape
import org.ptilo.core.domain.ThumbnailPageIndicatorPosition
import org.ptilo.core.domain.ThumbnailStripContainerStyle
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.style

/**
 * 侧栏固定（Pin）/ 悬浮（Floating）一键切换胶囊：
 * - 固定态：主色容器 + 全圆角胶囊 + 竖直图钉图标，停靠在主内容旁；
 * - 悬浮态：第三色容器 + 圆角方胶囊 + 45° 倾斜图钉图标，悬浮覆盖于主内容之上，不触发布局重排。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DetailSidebarPinButton(
    pinned: Boolean,
    onToggle: () -> Unit
) {
    val motion = motionScheme
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pinRotation by animateFloatAsState(
        targetValue = if (pinned) 0f else 42f,
        animationSpec = motion.fastSpatialSpec(),
        label = "detail_pin_rotation"
    )
    val cornerRadius by animateDpAsState(
        targetValue = when {
            isPressed -> 10.dp
            pinned -> 18.dp
            else -> 12.dp
        },
        animationSpec = motion.fastSpatialSpec(),
        label = "detail_pin_corner"
    )
    val containerColor by animateColorAsState(
        targetValue = if (pinned) colorScheme.primaryContainer else colorScheme.tertiaryContainer,
        animationSpec = motion.fastEffectsSpec(),
        label = "detail_pin_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (pinned) colorScheme.onPrimaryContainer else colorScheme.onTertiaryContainer,
        animationSpec = motion.fastEffectsSpec(),
        label = "detail_pin_fg"
    )

    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below),
        tooltip = {
            PlainTooltip {
                Text(
                    if (pinned) "取消固定：切换为悬浮侧栏（不挤占底层界面）"
                    else "固定侧栏：停靠在主界面旁并行浏览"
                )
            }
        },
        state = rememberTooltipState()
    ) {
        Surface(
            onClick = onToggle,
            interactionSource = interactionSource,
            shape = RoundedCornerShape(cornerRadius),
            color = containerColor,
            contentColor = contentColor,
            modifier = Modifier.height(34.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(horizontal = 11.dp)
            ) {
                ExpressivePushPinIcon(
                    color = contentColor,
                    filled = pinned,
                    modifier = Modifier
                        .size(15.dp)
                        .graphicsLayer { rotationZ = pinRotation }
                )
                AnimatedContent(
                    targetState = pinned,
                    transitionSpec = {
                        val dir = if (targetState) -1 else 1
                        (fadeIn(motion.fastEffectsSpec()) + slideInVertically(motion.fastSpatialSpec()) { it / 2 * dir })
                            .togetherWith(fadeOut(motion.fastEffectsSpec()) + slideOutVertically(motion.fastSpatialSpec()) { -it / 2 * dir })
                    },
                    label = "detail_pin_label"
                ) { isPinned ->
                    Text(
                        text = if (isPinned) "已固定" else "悬浮",
                        style = typography.labelMedium
                    )
                }
            }
        }
    }
}

@Composable
internal fun ExpressivePushPinIcon(
    color: Color,
    filled: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.13f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val body = Path().apply {
            moveTo(w * 0.28f, h * 0.16f)
            lineTo(w * 0.72f, h * 0.16f)
            lineTo(w * 0.65f, h * 0.48f)
            lineTo(w * 0.80f, h * 0.62f)
            lineTo(w * 0.20f, h * 0.62f)
            lineTo(w * 0.35f, h * 0.48f)
            close()
        }
        if (filled) {
            drawPath(path = body, color = color)
        } else {
            drawPath(path = body, color = color, style = stroke)
        }
        drawLine(
            color = color,
            start = Offset(w * 0.50f, h * 0.62f),
            end = Offset(w * 0.50f, h * 0.90f),
            strokeWidth = w * 0.14f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
internal fun DetailMetricPill(
    text: String,
    containerColor: Color,
    contentColor: Color
) {
    Surface(
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor
    ) {
        Text(
            text = text,
            style = typography.labelSmall,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DetailSectionHeader(
    title: String,
    badgeText: String,
    accentColor: Color,
    trailingAction: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = accentColor,
                modifier = Modifier.size(width = 5.dp, height = 14.dp)
            ) {}
            Text(
                text = title,
                style = typography.titleSmallEmphasized,
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = colorScheme.surfaceContainerHigh
            ) {
                Text(
                    text = badgeText,
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
            trailingAction?.invoke()
        }
    }
}

/** 分区标题右侧的展开/收起胶囊；标签与相关作品推荐共用，保持交互动效一致。 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DetailExpandToggleChip(
    expanded: Boolean,
    onToggle: () -> Unit,
    contentLabel: String
) {
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "detail_expand_arrow"
    )
    Surface(
        onClick = onToggle,
        shape = CircleShape,
        color = if (expanded) colorScheme.secondaryContainer else colorScheme.surfaceContainerHigh,
        contentColor = if (expanded) colorScheme.onSecondaryContainer else colorScheme.onSurfaceVariant,
        modifier = Modifier.heightIn(min = 24.dp).semantics {
            contentDescription = if (expanded) "收起$contentLabel" else "展开全部$contentLabel"
        }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp)
        ) {
            Text(
                text = if (expanded) "收起" else "展开",
                style = typography.labelSmall
            )
            Icon(
                painter = painterResource(Res.drawable.arrow_down),
                contentDescription = null,
                modifier = Modifier
                    .size(13.dp)
                    .graphicsLayer { rotationZ = arrowRotation }
            )
        }
    }
}

/**
 * 作品详情页标签胶囊。交互：
 * - 普通模式：单击打开标签操作菜单（搜索 / 收藏 / 屏蔽 / 复制都在菜单内）；移动端长按、桌面右键同样打开菜单；
 *   桌面悬停浮出复制按钮。
 * - 多选模式（[selectable] = true）：点击 = 切换选中态（[selected]），增加对勾、描边和形状反馈，保留收藏或屏蔽标记；
 *   移动端长按、桌面右键仍可打开标签菜单。
 * - 复制内容取 [copyText]（默认即显示文本），调用方可传入不带 `#` 的原始标签名。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DetailExpressiveTagChip(
    tag: String,
    onClick: () -> Unit,
    copyText: String = tag,
    modifier: Modifier = Modifier,
    selectable: Boolean = false,
    selected: Boolean = false,
    translatedName: String? = null,
    onSearchTag: ((String) -> Unit)? = null,
    onToggleSelection: (() -> Unit)? = null,
    minHeight: Dp = 0.dp,
    highlight: TagHighlightKind = TagHighlightKind.NORMAL
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val clipboard = LocalClipboardManager.current
    var justCopied by remember { mutableStateOf(false) }
    var showActionMenu by remember { mutableStateOf(false) }

    LaunchedEffect(justCopied) {
        if (justCopied) {
            delay(1400)
            justCopied = false
        }
    }

    val copyTag: () -> Unit = {
        clipboard.setText(AnnotatedString(copyText))
        justCopied = true
    }

    val palette = colorScheme.tagStatusColors(highlight)
    val checked = selectable && selected
    val shape = tagStatusShape(highlight, checked)
    val bgColor by animateColorAsState(
        targetValue = if (isHovered) palette.content.copy(alpha = 0.08f).compositeOver(palette.container) else palette.container,
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "detail_tag_bg"
    )
    val border = when {
        checked -> BorderStroke(2.dp, palette.content)
        highlight == TagHighlightKind.BLOCKED -> BorderStroke(1.dp, palette.accent)
        selectable -> BorderStroke(1.dp, colorScheme.outlineVariant)
        else -> null
    }
    // 单击（触屏）/ 长按（触屏）/ 右键（桌面）都打开标签菜单；多选模式下单击只切换选中，菜单仍走长按或右键。
    val openMenu: () -> Unit = { showActionMenu = true }
    PtiloDisableSelection {
        Box(modifier = modifier) {
            Surface(
                modifier = Modifier
                    .heightIn(min = minHeight)
                    .clip(shape)
                    .ptiloTagMenuClickable(
                        interactionSource = interactionSource,
                        onClick = if (selectable) onClick else openMenu,
                        onOpenMenu = openMenu,
                        onClickLabel = if (selectable) {
                            if (selected) "取消选择" else "选中标签"
                        } else {
                            "打开标签菜单"
                        },
                        role = if (selectable) Role.Checkbox else Role.Button
                    )
                    .semantics {
                        if (selectable) toggleableState = ToggleableState(selected)
                        val selectionLabel = if (!selectable) "" else if (checked) "，已选中" else "，未选中"
                        stateDescription = highlight.statusLabel + selectionLabel
                    },
                shape = shape,
                color = bgColor,
                contentColor = palette.content,
                border = border
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                ) {
                    TagStatusMark(highlight, palette.content, 13.dp)
                    Text(
                        text = tag,
                        modifier = Modifier.widthIn(max = 160.dp),
                        style = typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    AnimatedVisibility(
                        visible = checked,
                        enter = fadeIn(motionScheme.fastEffectsSpec()) + scaleIn(motionScheme.fastSpatialSpec()),
                        exit = fadeOut(motionScheme.fastEffectsSpec()) + scaleOut(motionScheme.fastSpatialSpec())
                    ) {
                        Icon(painterResource(Res.drawable.check), contentDescription = null, modifier = Modifier.size(13.dp))
                    }
                    AnimatedVisibility(
                        visible = (!selectable && isHovered) || justCopied,
                        enter = fadeIn(motionScheme.fastEffectsSpec()) + scaleIn(motionScheme.fastSpatialSpec()),
                        exit = fadeOut(motionScheme.fastEffectsSpec()) + scaleOut(motionScheme.fastSpatialSpec())
                    ) {
                        val feedbackColor = if (justCopied) palette.accent else palette.content
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .clickable { copyTag() }
                                .semantics { contentDescription = "复制标签 $tag" },
                            contentAlignment = Alignment.Center
                        ) {
                            if (justCopied) {
                                Icon(
                                    painter = painterResource(Res.drawable.check),
                                    contentDescription = null,
                                    tint = feedbackColor,
                                    modifier = Modifier.size(13.dp)
                                )
                            } else {
                                DetailCopyIcon(color = feedbackColor, modifier = Modifier.size(13.dp))
                            }
                        }
                    }
                }
            }

            val tagRouter = LocalTagSearchRouter.current
            PtiloTagActionMenu(
                expanded = showActionMenu,
                onDismissRequest = { showActionMenu = false },
                tag = copyText.ifBlank { tag },
                translatedName = translatedName,
                onSearchTag = onSearchTag ?: tagRouter?.let { r -> { r.onMenuSearchTag(copyText.ifBlank { tag }) } } ?: { onClick() },
                isTagSelected = selectable && selected,
                onToggleSelection = onToggleSelection,
                onCopiedFeedback = {
                    justCopied = true
                }
            )
        }
    }
}

/** 轻量复制图标（两张叠放的圆角卡片），与本文件的 [ExpressivePushPinIcon] 同属 Canvas 绘制风格。 */
@Composable
private fun DetailCopyIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val corner = androidx.compose.ui.geometry.CornerRadius(w * 0.18f, w * 0.18f)
        val stroke = Stroke(width = (w * 0.095f).coerceAtLeast(1f), cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.30f, h * 0.10f),
            size = Size(w * 0.60f, h * 0.60f),
            cornerRadius = corner,
            style = stroke
        )
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.10f, h * 0.30f),
            size = Size(w * 0.60f, h * 0.60f),
            cornerRadius = corner,
            style = stroke
        )
    }
}

/**
 * 作品媒体展示区（Material 3 Expressive）：
 * - 单图：使用 `ContentScale.Fit` + 自适应比例容器，确保画作 100% 完整显示不被裁切。
 * - 多图：使用 Material 3 Expressive `HorizontalMultiBrowseCarousel`，相邻图片自然露出边缘，
 *   且内部图片保持 `ContentScale.Fit` 完整呈现；点露边相邻页先聚焦，再点聚焦页才进入大图查看器。
 */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun IllustMediaShowcase(
    illust: IllustSummaryDto,
    pageUrls: List<String>,
    settings: PtiloSettings,
    fillAvailableHeight: Boolean,
    isPhone: Boolean = false,
    maxHeightDp: Dp = 540.dp,
    carouselHeightDp: Dp = 420.dp,
    onOpenViewer: (List<String>, Int) -> Unit,
    onCurrentPageChange: (Int) -> Unit = {},
    modifier: Modifier = Modifier,
    activePageIndex: Int = 0,
    spotlightExpanded: Boolean = false,
    showPageDots: Boolean = true,
    onLongClick: (() -> Unit)? = null
) {
    val isMultiPage = illust.pageCount > 1 || pageUrls.size > 1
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
    val naturalRatio = remember(illust.id, illust.width, illust.height) {
        if (illust.width > 0 && illust.height > 0) {
            (illust.width.toFloat() / illust.height.toFloat()).coerceIn(0.42f, 2.35f)
        } else 0.85f
    }

    if (!isMultiPage) {
        LaunchedEffect(illust.id) { onCurrentPageChange(0) }
        val boxModifier = when {
            fillAvailableHeight -> Modifier.fillMaxSize()
            isPhone -> Modifier
                .fillMaxWidth()
                .heightIn(min = 220.dp, max = maxHeightDp)
                .aspectRatio(naturalRatio, matchHeightConstraintsFirst = false)
            else -> Modifier
                .fillMaxWidth()
                .heightIn(min = 240.dp, max = maxHeightDp)
                .aspectRatio(naturalRatio, matchHeightConstraintsFirst = false)
        }
        Surface(
            shape = if (spotlightExpanded) shapes.large else shapes.extraLarge,
            color = if (spotlightExpanded) Color.Transparent else colorScheme.surfaceContainerLowest.copy(alpha = 0.65f),
            border = if (spotlightExpanded) null else BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.20f)),
            modifier = modifier
                .then(boxModifier)
                .clip(if (spotlightExpanded) shapes.large else shapes.extraLarge)
                .then(
                    if (illust.isUgoira) Modifier
                    else Modifier.combinedClickable(
                        onClick = { onOpenViewer(urls, 0) },
                        onLongClick = onLongClick
                    )
                )
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (illust.isUgoira) {
                    org.nsh07.pomodoro.ui.ugoira.InlineUgoiraPlayerBox(
                        illust = illust,
                        settings = settings,
                        onOpenFullscreen = { onOpenViewer(urls, 0) },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    PtiloAsyncImage(
                        url = urls.first(),
                        settings = settings,
                        contentDescription = illust.title,
                        contentScale = ContentScale.Fit,
                        placeholderUrl = illust.previewUrl,
                        backgroundColor = Color.Transparent,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                LocalPtiloDanmakuController.current?.let { danmaku ->
                    PtiloDanmakuOverlay(controller = danmaku, settings = settings, isViewerScene = false)
                }
            }
        }
    } else {
        // 多图默认始终采用 Material 3 Expressive 轮播图：支持直接触控左右滑动切页、相邻图片自然露边，无需点边缘箭头
        BoxWithConstraints(
            modifier = if (fillAvailableHeight) modifier.fillMaxSize() else modifier.fillMaxWidth()
        ) {
            val carouselHeight = if (fillAvailableHeight) maxHeight else carouselHeightDp
            Box(modifier = Modifier.fillMaxWidth().height(carouselHeight)) {
                ExpressiveMediaCarousel(
                    urls = urls,
                    onOpen = { index -> onOpenViewer(urls, index) },
                    onCurrentPageChange = onCurrentPageChange,
                    initialPage = activePageIndex,
                    // 详情页多图始终固定走原生 M3E HorizontalMultiBrowseCarousel，不被全屏阅读器的 Engine 模式覆盖
                    // mode = org.ptilo.reader.ReaderMode.Paged,
                    bindingPreset = settings.ptiloExtensions.readerBindingPreset,
                    readingDirection = settings.ptiloExtensions.readerReadingDirection,
                    bindingsJson = settings.ptiloExtensions.readerBindingsJson,
                    radialJson = settings.ptiloExtensions.readerRadialConfigJson,
                    modifier = Modifier.fillMaxSize(),
                    itemShape = shapes.extraLarge,
                    itemSpacing = 10.dp,
                    itemBackground = colorScheme.surfaceContainer,
                    showPageDots = showPageDots,
                    onLongClick = onLongClick
                ) { index, imageModifier ->
                    PtiloAsyncImage(
                        url = urls[index].ifBlank { if (index == 0) illust.previewUrl else "" },
                        settings = settings,
                        contentDescription = "${illust.title} (${index + 1}/${urls.size})",
                        contentScale = ContentScale.Fit,
                        placeholderUrl = if (index == 0 || urls[index].isBlank()) illust.previewUrl else null,
                        backgroundColor = Color.Transparent,
                        modifier = imageModifier
                    )
                }
                LocalPtiloDanmakuController.current?.let { danmaku ->
                    PtiloDanmakuOverlay(controller = danmaku, settings = settings, isViewerScene = false)
                }
            }
        }
    }
}

/**
 * 吸收并改造自 M3 Expressive 胶囊缩略图列的多页快速跳转条：
 * - 支持自定义数字按钮位置（默认居右，符合单手操作习惯）
 * - 支持缩略图尺寸、滑动窗口数量、容器样式与形状形变
 * - 支持长按或轻点快捷按钮调出外观与细节自定义面板
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun ExpressiveDetailThumbnailStrip(
    pageUrls: List<String>,
    activePageIndex: Int,
    settings: PtiloSettings,
    onSelectPage: (Int) -> Unit,
    onOpenAllPages: (() -> Unit)? = null,
    onOpenCustomization: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (pageUrls.size <= 1) return
    val config = settings.thumbnailBar
    val listState = rememberLazyListState()
    val safeIndex = activePageIndex.coerceIn(0, pageUrls.lastIndex)

    val (displayIndices, displayUrls) = remember(pageUrls, safeIndex, config.maxVisibleThumbnails) {
        if (config.maxVisibleThumbnails in 1 until pageUrls.size) {
            val count = config.maxVisibleThumbnails
            val half = count / 2
            val start = (safeIndex - half).coerceIn(0, pageUrls.size - count)
            val subIndices = (start until (start + count)).toList()
            subIndices to subIndices.map { pageUrls[it] }
        } else {
            pageUrls.indices.toList() to pageUrls
        }
    }

    LaunchedEffect(safeIndex, displayUrls.size) {
        val targetInSub = displayIndices.indexOf(safeIndex)
        if (targetInSub >= 0) {
            listState.animateScrollToItem((targetInSub - 1).coerceAtLeast(0))
        }
    }

    val (containerShape, containerColor, containerBorder) = when (config.containerStyle) {
        ThumbnailStripContainerStyle.CAPSULE -> Triple(
            CircleShape,
            colorScheme.surfaceContainer,
            BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.22f))
        )
        ThumbnailStripContainerStyle.ROUNDED_CARD -> Triple(
            RoundedCornerShape(18.dp),
            colorScheme.surfaceContainerHigh,
            BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.15f))
        )
        ThumbnailStripContainerStyle.TRANSLUCENT_GLASS -> Triple(
            CircleShape,
            colorScheme.surfaceContainer.copy(alpha = 0.78f),
            BorderStroke(1.5.dp, colorScheme.outlineVariant.copy(alpha = 0.40f))
        )
        ThumbnailStripContainerStyle.SEAMLESS_FLAT -> Triple(
            RoundedCornerShape(12.dp),
            Color.Transparent,
            null
        )
    }

    val baseSize = config.thumbnailSizeDp.dp
    val selectedSize = (config.thumbnailSizeDp + 4).dp
    val indicatorSize = (config.thumbnailSizeDp - 2).coerceAtLeast(32).dp

    Surface(
        shape = containerShape,
        color = containerColor,
        border = containerBorder,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val indicatorSlot: @Composable () -> Unit = {
                if (config.showPageIndicator) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.primaryContainer,
                            contentColor = colorScheme.onPrimaryContainer,
                            border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.25f)),
                            modifier = Modifier
                                .size(indicatorSize)
                                .combinedClickable(
                                    onClick = { onOpenAllPages?.invoke() },
                                    onLongClick = { onOpenCustomization?.invoke() }
                                )
                                .semantics {
                                    contentDescription = "第 ${safeIndex + 1} 页，共 ${pageUrls.size} 页。点击展开全部画廊，长按自定义底栏外观"
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "${safeIndex + 1}/${pageUrls.size}",
                                    style = typography.labelSmall.copy(
                                        fontSize = ((config.thumbnailSizeDp * 0.28f).toInt().coerceIn(9, 13)).sp
                                    ),
                                    maxLines = 1
                                )
                            }
                        }

                        if (onOpenCustomization != null) {
                            IconButton(
                                onClick = onOpenCustomization,
                                modifier = Modifier
                                    .size((indicatorSize * 0.85f).coerceAtLeast(26.dp))
                                    .semantics { contentDescription = "自定义底栏外观" }
                            ) {
                                Icon(
                                    painterResource(Res.drawable.style),
                                    contentDescription = null,
                                    tint = colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                } else if (onOpenCustomization != null) {
                    IconButton(
                        onClick = onOpenCustomization,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            painterResource(Res.drawable.style),
                            contentDescription = "自定义底栏外观",
                            tint = colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // 数字按钮居左时排在最前
            if (config.indicatorPosition == ThumbnailPageIndicatorPosition.LEFT) {
                indicatorSlot()
            }

            LazyRow(
                state = listState,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f, fill = false)
            ) {
                itemsIndexed(
                    items = displayUrls,
                    key = { subIdx, url -> "${displayIndices.getOrElse(subIdx) { subIdx }}_$url" }
                ) { subIdx, url ->
                    val actualIdx = displayIndices.getOrElse(subIdx) { subIdx }
                    val selected = actualIdx == safeIndex

                    val targetCorner = when (config.itemShape) {
                        ThumbnailItemShape.EXPRESSIVE_MORPH -> if (selected) 12.dp else (baseSize / 2)
                        ThumbnailItemShape.CIRCLE -> baseSize / 2
                        ThumbnailItemShape.ROUNDED_SQUARE -> 12.dp
                    }

                    val corner by animateDpAsState(
                        targetValue = targetCorner,
                        animationSpec = if (config.enableSpringMorph) motionScheme.fastSpatialSpec()
                        else androidx.compose.animation.core.spring(dampingRatio = 1.0f, stiffness = 10000f),
                        label = "detail_thumb_corner_$actualIdx"
                    )

                    Surface(
                        onClick = { onSelectPage(actualIdx) },
                        shape = RoundedCornerShape(corner),
                        color = if (selected) colorScheme.primary else colorScheme.surfaceContainerHighest,
                        modifier = Modifier.size(if (selected) selectedSize else baseSize)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(if (selected) 2.5.dp else 0.dp)
                                .clip(RoundedCornerShape((corner - 2.dp).coerceAtLeast(6.dp)))
                        ) {
                            PtiloAsyncImage(
                                url = url,
                                settings = settings,
                                contentDescription = "第 ${actualIdx + 1} 页",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }

            // 数字按钮居右（默认推荐）排在最后
            if (config.indicatorPosition == ThumbnailPageIndicatorPosition.RIGHT) {
                indicatorSlot()
            }
        }
    }
}
