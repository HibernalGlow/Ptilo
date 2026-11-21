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
    accentColor: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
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
                color = colorScheme.onSurface
            )
        }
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
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DetailExpressiveTagChip(
    tag: String,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val bgColor by animateColorAsState(
        targetValue = if (isHovered) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "detail_tag_bg"
    )
    val fgColor by animateColorAsState(
        targetValue = if (isHovered) colorScheme.onPrimaryContainer else colorScheme.onSurface,
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "detail_tag_fg"
    )

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = CircleShape,
        color = bgColor,
        contentColor = fgColor
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
        ) {
            Text(
                text = "#",
                style = typography.labelSmall,
                color = if (isHovered) fgColor else colorScheme.primary
            )
            Text(
                text = tag,
                style = typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DetailRelatedThumbCard(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.95f
            isHovered -> 1.035f
            else -> 1f
        },
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "detail_related_scale"
    )

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = shapes.largeIncreased,
        color = colorScheme.surfaceContainer,
        border = BorderStroke(
            width = 1.dp,
            color = if (isHovered) colorScheme.primary.copy(alpha = 0.55f) else colorScheme.outlineVariant.copy(alpha = 0.24f)
        ),
        modifier = Modifier
            .size(110.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            PtiloAsyncImage(
                url = illust.previewUrl,
                settings = settings,
                contentDescription = illust.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (illust.pageCount > 1) {
                Surface(
                    shape = CircleShape,
                    color = colorScheme.surfaceContainerHighest.copy(alpha = 0.88f),
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                ) {
                    Text(
                        text = "${illust.pageCount}P",
                        style = typography.labelSmall,
                        color = colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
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
    isPhone: Boolean = false,
    maxHeightDp: Dp = 540.dp,
    carouselHeightDp: Dp = 420.dp,
    onOpenViewer: (List<String>, Int) -> Unit,
    onCurrentPageChange: (Int) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val urls = remember(illust.id, pageUrls) {
        pageUrls.ifEmpty { listOf(illust.previewUrl) }
    }
    val naturalRatio = remember(illust.id, illust.width, illust.height) {
        if (illust.width > 0 && illust.height > 0) {
            (illust.width.toFloat() / illust.height.toFloat()).coerceIn(0.42f, 2.35f)
        } else 0.85f
    }

    if (urls.size <= 1) {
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
            shape = shapes.extraLarge,
            color = colorScheme.surfaceContainerLowest.copy(alpha = 0.65f),
            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.20f)),
            modifier = modifier
                .then(boxModifier)
                .clip(shapes.extraLarge)
                .clickable { onOpenViewer(urls, 0) }
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                PtiloAsyncImage(
                    url = urls.first(),
                    settings = settings,
                    contentDescription = illust.title,
                    contentScale = ContentScale.Fit,
                    placeholderUrl = illust.previewUrl,
                    backgroundColor = Color.Transparent,
                    modifier = Modifier.fillMaxSize()
                )
                Surface(
                    modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp),
                    shape = CircleShape,
                    color = colorScheme.surfaceContainerHighest.copy(alpha = 0.88f)
                ) {
                    Text(
                        text = "查看大图",
                        style = typography.labelSmall,
                        color = colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                    )
                }
            }
        }
    } else if (isPhone) {
        LaunchedEffect(illust.id) { onCurrentPageChange(0) }
        // 手机档多图改用 2×2 四宫格缩略图，贴合移动端浏览习惯。
        PageThumbnailGrid(
            illust = illust,
            urls = urls,
            settings = settings,
            onOpenViewer = onOpenViewer
        )
    } else {
        val scope = rememberCoroutineScope()
        val motion = MaterialTheme.motionScheme
        val carouselState = rememberCarouselState(initialItem = 0) { urls.size }
        LaunchedEffect(carouselState.currentItem) {
            onCurrentPageChange(carouselState.currentItem)
        }
        BoxWithConstraints(
            modifier = if (fillAvailableHeight) modifier.fillMaxSize() else modifier.fillMaxWidth()
        ) {
            val carouselHeight = if (fillAvailableHeight) maxHeight else carouselHeightDp
            // 留出约 16% 宽度给相邻图片露边预览，最大化当前聚焦页的画面面积
            val preferredItemWidth = (maxWidth * 0.84f).coerceAtLeast(200.dp)

            Box(modifier = Modifier.fillMaxWidth().height(carouselHeight)) {
                HorizontalMultiBrowseCarousel(
                    state = carouselState,
                    preferredItemWidth = preferredItemWidth,
                    itemSpacing = 8.dp,
                    contentPadding = PaddingValues(horizontal = 2.dp),
                    modifier = Modifier.fillMaxSize()
                ) { index ->
                    val pageUrl = urls[index]
                    val isFocused = index == carouselState.currentItem
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .maskClip(shapes.extraLarge)
                            .background(colorScheme.surfaceContainerLowest.copy(alpha = 0.65f))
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
                            backgroundColor = Color.Transparent,
                            modifier = Modifier.fillMaxSize()
                        )
                        Surface(
                            shape = CircleShape,
                            color = if (isFocused) {
                                colorScheme.primaryContainer.copy(alpha = 0.90f)
                            } else {
                                colorScheme.surfaceContainerHighest.copy(alpha = 0.82f)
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
                    color = colorScheme.surfaceContainerHighest.copy(alpha = 0.88f)
                ) {
                    Text(
                        text = "查看大图 (${carouselState.currentItem + 1}/${urls.size})",
                        style = typography.labelSmall,
                        color = colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}

/**
 * 移动端多图缩略格：2 列 × 2 行最多展示 4 张，超出部分在最后一格以 +N 遮罩提示。
 * 点击任意缩略图直接进入对应页码的全屏查看器。
 */
@Composable
internal fun PageThumbnailGrid(
    illust: IllustSummaryDto,
    urls: List<String>,
    settings: PtiloSettings,
    onOpenViewer: (List<String>, Int) -> Unit
) {
    val shown = urls.take(4)
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        shown.chunked(2).forEachIndexed { rowIndex, row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row.forEachIndexed { columnIndex, url ->
                    val index = rowIndex * 2 + columnIndex
                    val showOverflow = index == shown.lastIndex && urls.size > shown.size
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(shapes.largeIncreased)
                            .background(colorScheme.surfaceContainer)
                            .clickable { onOpenViewer(urls, index) }
                    ) {
                        PtiloAsyncImage(
                            url = url,
                            settings = settings,
                            contentDescription = "${illust.title} (${index + 1}/${urls.size})",
                            contentScale = ContentScale.Crop,
                            placeholderUrl = if (index == 0) illust.previewUrl else null,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (showOverflow) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.55f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "+${urls.size - shown.size}",
                                    style = typography.titleLarge,
                                    color = Color.White
                                )
                            }
                        } else {
                            Surface(
                                shape = CircleShape,
                                color = colorScheme.surfaceContainerHighest.copy(alpha = 0.88f),
                                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                            ) {
                                Text(
                                    text = "${index + 1}",
                                    style = typography.labelSmall,
                                    color = colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
                if (row.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
        Surface(
            shape = CircleShape,
            color = colorScheme.surfaceContainerHigh
        ) {
            Text(
                text = "共 ${urls.size} 页 · 点击缩略图查看大图",
                style = typography.labelSmall,
                color = colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
    }
}
