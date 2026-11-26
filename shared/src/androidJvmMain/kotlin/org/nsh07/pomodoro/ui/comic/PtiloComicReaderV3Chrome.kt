package org.nsh07.pomodoro.ui.comic

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import ceui.pixiv.ui.comic.reader.ComicReaderSettings
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.BookmarkArtistCuePlacement
import org.nsh07.pomodoro.ui.ExpressiveShapeRole
import org.nsh07.pomodoro.ui.PtiloBookmarkArtistAnchor
import org.nsh07.pomodoro.ui.ptiloNeedsMacTrafficLightInset
import org.nsh07.pomodoro.ui.rememberRoleMorphShape
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.reader.ComicReaderBookmark
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.bookmark
import tomato.shared.generated.resources.bookmark_border
import tomato.shared.generated.resources.dark_mode
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.favorite_border
import tomato.shared.generated.resources.folder
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.info
import tomato.shared.generated.resources.light_mode
import tomato.shared.generated.resources.palette

/**
 * Material 3 Expressive 紧凑左上角返回与标题浮岛（对齐小说阅读器 V3 ReaderFloatingHeaderPill）：
 * 非通栏顶栏，按内容自适应收缩；附带一键热切回原生默认查看器胶囊。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ComicFloatingHeaderPill(
    title: String,
    subtitle: String,
    isPhone: Boolean,
    onInteract: () -> Unit,
    onClose: () -> Unit,
    onSwitchToNativeViewer: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val startInset = if (ptiloNeedsMacTrafficLightInset) 74.dp else 16.dp
    val topInset = if (ptiloNeedsMacTrafficLightInset) 10.dp else 12.dp
    val backBadgeShape = rememberRoleMorphShape(
        role = ExpressiveShapeRole.FEATURE_BADGE,
        groupKey = "comic_back_badge",
        index = 0
    )

    Row(
        modifier = modifier
            .safeDrawingPadding()
            .padding(start = startInset, end = 16.dp, top = topInset)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 注意：backBadgeShape 为非凸多边形 Path（Cookie/Flower 等），在 macOS Skia Metal 下
        // 传 shadowElevation > 0 会触发 SkShadowUtils 凹多边形三角剖分死循环卡死渲染线程；改用 tonalElevation + 细描边。
        Surface(
            onClick = { onInteract(); onClose() },
            shape = backBadgeShape,
            color = colorScheme.primaryContainer,
            contentColor = colorScheme.onPrimaryContainer,
            tonalElevation = 6.dp,
            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.28f)),
            modifier = Modifier.size(44.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(painterResource(Res.drawable.arrow_back), contentDescription = "返回", modifier = Modifier.size(20.dp))
            }
        }

        Surface(
            shape = CircleShape,
            color = colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
            contentColor = colorScheme.onSurface,
            tonalElevation = 6.dp,
            shadowElevation = 10.dp,
            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.32f)),
            modifier = Modifier.weight(1f, fill = false).widthIn(max = 360.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(
                    text = title.ifBlank { "无题" },
                    style = typography.titleSmallEmphasized,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (onSwitchToNativeViewer != null) {
            Surface(
                onClick = { onInteract(); onSwitchToNativeViewer() },
                shape = CircleShape,
                color = colorScheme.secondaryContainer.copy(alpha = 0.96f),
                contentColor = colorScheme.onSecondaryContainer,
                tonalElevation = 6.dp,
                shadowElevation = 10.dp,
                border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.28f))
            ) {
                Text(
                    text = if (isPhone) "原生" else "切回原生",
                    style = typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }
        }
    }
}

/**
 * 宽屏（桌面 / 平板）右侧悬浮 Expressive 纵向工具岛 + 独立变形主 FAB（对齐小说阅读器 V3 ReaderFloatingSideRail）：
 * 悬停于右侧留白区，彻底告别上下通栏三明治结构，零遮挡漫画画布。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ComicFloatingSideRail(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    isBookmarked: Boolean,
    bookmarkCount: Int,
    currentPageBookmarked: Boolean,
    hasSeries: Boolean,
    backgroundDark: Boolean,
    onInteract: () -> Unit,
    onToggleBookmark: () -> Unit,
    onOpenArtist: (() -> Unit)?,
    onDownload: () -> Unit,
    onOpenThumbs: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenSeries: () -> Unit,
    onToggleTheme: () -> Unit,
    onOpenMore: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fabShape = rememberRoleMorphShape(
        role = ExpressiveShapeRole.FEATURE_BADGE,
        groupKey = "comic_palette_fab",
        index = 1
    )

    Column(
        modifier = modifier
            .safeDrawingPadding()
            .padding(end = 16.dp, top = 16.dp, bottom = 16.dp)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = colorScheme.surfaceContainerHigh.copy(alpha = 0.95f),
            contentColor = colorScheme.onSurface,
            tonalElevation = 8.dp,
            shadowElevation = 14.dp,
            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.30f))
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PtiloBookmarkArtistAnchor(
                    illust = illust,
                    settings = settings,
                    bookmarked = isBookmarked,
                    sourceKey = "comicv3:${illust.id}",
                    onOpenArtist = onOpenArtist,
                    placement = BookmarkArtistCuePlacement.ABOVE_CENTER,
                    overlayStyle = true
                ) { notifyTap, heartModifier ->
                    ComicRailToggleIcon(
                        tooltip = if (isBookmarked) "取消收藏" else "收藏作品",
                        checked = isBookmarked,
                        icon = if (isBookmarked) Res.drawable.favorite else Res.drawable.favorite_border,
                        checkedContainer = colorScheme.tertiaryContainer,
                        checkedContent = colorScheme.onTertiaryContainer,
                        iconModifier = heartModifier,
                        onToggle = {
                            onInteract()
                            notifyTap()
                            onToggleBookmark()
                        }
                    )
                }

                ComicRailToggleIcon(
                    tooltip = if (bookmarkCount > 0) "页内书签 ($bookmarkCount)" else "页内书签",
                    checked = currentPageBookmarked || bookmarkCount > 0,
                    icon = if (currentPageBookmarked) Res.drawable.bookmark else Res.drawable.bookmark_border,
                    checkedContainer = colorScheme.primaryContainer,
                    checkedContent = colorScheme.onPrimaryContainer,
                    onToggle = { onInteract(); onOpenBookmarks() }
                )

                HorizontalDivider(
                    modifier = Modifier.width(24.dp).padding(vertical = 2.dp),
                    color = colorScheme.outlineVariant.copy(alpha = 0.35f)
                )

                ComicRailIcon("页面总览", Res.drawable.grid_view) { onInteract(); onOpenThumbs() }
                if (hasSeries) {
                    ComicRailIcon("系列目录", Res.drawable.folder) { onInteract(); onOpenSeries() }
                }
                ComicRailIcon("下载原图", Res.drawable.download) { onInteract(); onDownload() }
                ComicRailIcon(
                    tooltip = if (backgroundDark) "切换浅色底布" else "切换深色底布",
                    icon = if (backgroundDark) Res.drawable.light_mode else Res.drawable.dark_mode
                ) { onInteract(); onToggleTheme() }
                ComicRailIcon("更多操作", Res.drawable.info) { onInteract(); onOpenMore() }
            }
        }

        TooltipBox(
            positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Start),
            tooltip = { PlainTooltip { Text("阅读设置与外观") } },
            state = rememberTooltipState()
        ) {
            // 非凸多边形 FAB 禁用 shadowElevation，规避 macOS Skia Metal _nDrawPicture 阴影剖分卡死
            Surface(
                onClick = { onInteract(); onOpenSettings() },
                shape = fabShape,
                color = colorScheme.primary,
                contentColor = colorScheme.onPrimary,
                tonalElevation = 6.dp,
                border = BorderStroke(1.dp, colorScheme.onPrimary.copy(alpha = 0.16f)),
                modifier = Modifier.size(54.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(painterResource(Res.drawable.palette), contentDescription = "阅读设置", modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ComicRailIcon(
    tooltip: String,
    icon: DrawableResource,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Start),
        tooltip = { PlainTooltip { Text(tooltip) } },
        state = rememberTooltipState()
    ) {
        FilledTonalIconButton(
            onClick = onClick,
            shapes = IconButtonDefaults.shapes(),
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = if (highlighted) colorScheme.secondaryContainer else Color.Transparent,
                contentColor = if (highlighted) colorScheme.onSecondaryContainer else colorScheme.onSurfaceVariant
            ),
            modifier = Modifier.size(40.dp)
        ) {
            Icon(painterResource(icon), contentDescription = tooltip, modifier = Modifier.size(20.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ComicRailToggleIcon(
    tooltip: String,
    checked: Boolean,
    icon: DrawableResource,
    checkedContainer: Color,
    checkedContent: Color,
    iconModifier: Modifier = Modifier,
    onToggle: () -> Unit
) {
    val bg by animateColorAsState(
        targetValue = if (checked) checkedContainer else Color.Transparent,
        animationSpec = motionScheme.fastEffectsSpec()
    )
    val fg by animateColorAsState(
        targetValue = if (checked) checkedContent else colorScheme.onSurfaceVariant,
        animationSpec = motionScheme.fastEffectsSpec()
    )
    val corner by animateDpAsState(
        targetValue = if (checked) 12.dp else 20.dp,
        animationSpec = motionScheme.fastSpatialSpec()
    )

    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Start),
        tooltip = { PlainTooltip { Text(tooltip) } },
        state = rememberTooltipState()
    ) {
        Surface(
            onClick = onToggle,
            shape = RoundedCornerShape(corner),
            color = bg,
            contentColor = fg,
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(painterResource(icon), contentDescription = tooltip, modifier = iconModifier.size(20.dp))
            }
        }
    }
}

/**
 * 底部精简悬浮进度胶囊（对齐小说阅读器 V3 ReaderFloatingScrubberCapsule）：
 * 仅承载书签节点轨 + 进度滑块 + 页码胶囊，不占满底部屏幕宽度。
 */
@Composable
internal fun ComicFloatingScrubberCapsule(
    currentPage: Int,
    pageCount: Int,
    bookmarks: List<ComicReaderBookmark>,
    onInteract: () -> Unit,
    onJumpPage: (Int) -> Unit
) {
    if (pageCount <= 1) return

    Surface(
        shape = CircleShape,
        color = colorScheme.surfaceContainerHigh.copy(alpha = 0.95f),
        contentColor = colorScheme.onSurface,
        tonalElevation = 8.dp,
        shadowElevation = 12.dp,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.30f)),
        modifier = Modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                if (bookmarks.isNotEmpty()) {
                    ComicBookmarkMarkerLane(
                        bookmarks = bookmarks,
                        currentPage = currentPage,
                        pageCount = pageCount,
                        onSelectPage = { idx ->
                            onInteract()
                            onJumpPage(idx)
                        }
                    )
                }
                Slider(
                    value = currentPage.toFloat(),
                    onValueChange = { value ->
                        onInteract()
                        onJumpPage(value.roundToInt())
                    },
                    valueRange = 0f..(pageCount - 1).toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = colorScheme.primary,
                        activeTrackColor = colorScheme.primary,
                        inactiveTrackColor = colorScheme.surfaceVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Surface(
                shape = CircleShape,
                color = colorScheme.secondaryContainer
            ) {
                Text(
                    text = "${currentPage + 1} / $pageCount",
                    style = typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun ComicBookmarkMarkerLane(
    bookmarks: List<ComicReaderBookmark>,
    currentPage: Int,
    pageCount: Int,
    onSelectPage: (Int) -> Unit
) {
    val density = LocalDensity.current
    val maxIndex = (pageCount - 1).coerceAtLeast(1)
    val distinctPages = remember(bookmarks, maxIndex) {
        bookmarks.map { it.pageIndex.coerceIn(0, maxIndex) }.distinct().sorted()
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(16.dp)
    ) {
        val insetPx = with(density) { 10.dp.toPx() }
        val usableWidthPx = (constraints.maxWidth.toFloat() - insetPx * 2f).coerceAtLeast(1f)
        val hitHalfPx = with(density) { 10.dp.toPx() }

        distinctPages.forEach { page ->
            val fraction = page.toFloat() / maxIndex.toFloat()
            val centerX = insetPx + usableWidthPx * fraction
            val active = page == currentPage
            Box(
                modifier = Modifier
                    .offset { IntOffset((centerX - hitHalfPx).roundToInt(), 0) }
                    .size(width = 20.dp, height = 16.dp)
                    .clickable { onSelectPage(page) },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(if (active) 9.dp else 7.dp)
                        .clip(CircleShape)
                        .background(if (active) colorScheme.primary else colorScheme.tertiary)
                        .border(1.5.dp, colorScheme.surfaceContainerHigh, CircleShape)
                )
            }
        }
    }
}

/**
 * 窄屏（手机）底部 M3E Floating Toolbar + 右侧独立变形主 FAB（对齐小说阅读器 V3 ReaderCompactFloatingToolbar）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ComicCompactFloatingToolbar(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    isBookmarked: Boolean,
    currentPageBookmarked: Boolean,
    hasSeries: Boolean,
    backgroundDark: Boolean,
    onInteract: () -> Unit,
    onOpenThumbs: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenSeries: () -> Unit,
    onToggleBookmark: () -> Unit,
    onOpenArtist: (() -> Unit)?,
    onToggleTheme: () -> Unit,
    onOpenMore: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val fabShape = rememberRoleMorphShape(
        role = ExpressiveShapeRole.FEATURE_BADGE,
        groupKey = "comic_compact_fab",
        index = 2
    )

    Row(
        modifier = Modifier
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = colorScheme.secondaryContainer.copy(alpha = 0.96f),
            contentColor = colorScheme.onSecondaryContainer,
            tonalElevation = 8.dp,
            shadowElevation = 12.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                IconButton(onClick = { onInteract(); onOpenThumbs() }, modifier = Modifier.size(40.dp)) {
                    Icon(painterResource(Res.drawable.grid_view), contentDescription = "页览", modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = { onInteract(); onOpenBookmarks() }, modifier = Modifier.size(40.dp)) {
                    Icon(
                        painterResource(if (currentPageBookmarked) Res.drawable.bookmark else Res.drawable.bookmark_border),
                        contentDescription = "书签",
                        modifier = Modifier.size(20.dp)
                    )
                }
                if (hasSeries) {
                    IconButton(onClick = { onInteract(); onOpenSeries() }, modifier = Modifier.size(40.dp)) {
                        Icon(painterResource(Res.drawable.folder), contentDescription = "系列", modifier = Modifier.size(20.dp))
                    }
                }
                PtiloBookmarkArtistAnchor(
                    illust = illust,
                    settings = settings,
                    bookmarked = isBookmarked,
                    sourceKey = "comicv3_compact:${illust.id}",
                    onOpenArtist = onOpenArtist,
                    placement = BookmarkArtistCuePlacement.ABOVE_CENTER,
                    overlayStyle = true
                ) { notifyTap, heartModifier ->
                    IconButton(
                        onClick = { onInteract(); notifyTap(); onToggleBookmark() },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            painterResource(if (isBookmarked) Res.drawable.favorite else Res.drawable.favorite_border),
                            contentDescription = "收藏",
                            modifier = heartModifier.size(20.dp)
                        )
                    }
                }
                IconButton(onClick = { onInteract(); onToggleTheme() }, modifier = Modifier.size(40.dp)) {
                    Icon(
                        painterResource(if (backgroundDark) Res.drawable.light_mode else Res.drawable.dark_mode),
                        contentDescription = "深浅底布切换",
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = { onInteract(); onOpenMore() }, modifier = Modifier.size(40.dp)) {
                    Icon(painterResource(Res.drawable.info), contentDescription = "更多", modifier = Modifier.size(20.dp))
                }
            }
        }

        // 非凸多边形 FAB 禁用 shadowElevation，规避 macOS Skia Metal _nDrawPicture 阴影剖分卡死
        Surface(
            onClick = { onInteract(); onOpenSettings() },
            shape = fabShape,
            color = colorScheme.primary,
            contentColor = colorScheme.onPrimary,
            tonalElevation = 6.dp,
            border = BorderStroke(1.dp, colorScheme.onPrimary.copy(alpha = 0.16f)),
            modifier = Modifier.size(52.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(painterResource(Res.drawable.palette), contentDescription = "阅读设置", modifier = Modifier.size(22.dp))
            }
        }
    }
}

/** 忠实复刻上游 Shaft `ComicPageTransformers` 的 4 种翻页视觉变换。 */
internal fun GraphicsLayerScope.applyComicFlipAnimation(
    anim: ComicReaderSettings.FlipAnim,
    position: Float,
    pageWidth: Float
) {
    when (anim) {
        ComicReaderSettings.FlipAnim.Slide -> Unit
        ComicReaderSettings.FlipAnim.Cover -> {
            if (position > 0f) {
                translationX = -position * pageWidth
            }
        }
        ComicReaderSettings.FlipAnim.Depth -> {
            when {
                position < -1f || position > 1f -> alpha = 0f
                position <= 0f -> {
                    alpha = 1f
                    translationX = 0f
                    scaleX = 1f
                    scaleY = 1f
                }
                else -> {
                    alpha = 1f - position
                    translationX = -pageWidth * position
                    val scale = 0.75f + 0.25f * (1f - abs(position))
                    scaleX = scale
                    scaleY = scale
                }
            }
        }
        ComicReaderSettings.FlipAnim.FlipBook -> {
            cameraDistance = 12f * density
            when {
                position < -1f || position > 1f -> alpha = 0f
                position <= 0f -> {
                    alpha = 1f
                    rotationY = 0f
                    translationX = 0f
                }
                else -> {
                    alpha = max(0f, 1f - position)
                    rotationY = -90f * position
                    transformOrigin = TransformOrigin(1f, 0.5f)
                    translationX = -pageWidth * position
                }
            }
        }
    }
}

internal suspend fun PointerInputScope.detectComicTransformGestures(
    canPan: () -> Boolean,
    onTransform: (pan: Offset, zoom: Float) -> Unit
) {
    awaitEachGesture {
        var zoom = 1f
        var pan = Offset.Zero
        var pastTouchSlop = false
        val touchSlop = viewConfiguration.touchSlop

        awaitFirstDown(requireUnconsumed = false)
        do {
            val event = awaitPointerEvent()
            val canceled = event.changes.any { it.isConsumed }
            if (!canceled) {
                val activePointers = event.changes.filter { it.pressed }
                val isMultiTouch = activePointers.size >= 2
                if (isMultiTouch || canPan()) {
                    val zoomChange = if (isMultiTouch) event.calculateZoom() else 1f
                    val panChange = event.calculatePan()
                    if (!pastTouchSlop) {
                        zoom *= zoomChange
                        pan += panChange
                        val centroidSize = event.calculateCentroidSize(useCurrent = false)
                        if (abs(1f - zoom) * centroidSize > touchSlop || pan.getDistance() > touchSlop) {
                            pastTouchSlop = true
                        }
                    }
                    if (pastTouchSlop) {
                        if (zoomChange != 1f || panChange != Offset.Zero) {
                            onTransform(panChange, zoomChange)
                        }
                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                    }
                }
            }
        } while (!canceled && event.changes.any { it.pressed })
    }
}
