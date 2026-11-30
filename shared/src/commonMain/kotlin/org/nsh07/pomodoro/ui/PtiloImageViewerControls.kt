package org.nsh07.pomodoro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.danmaku.ExpressiveDanmakuIcon
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.folder
import tomato.shared.generated.resources.gavel
import tomato.shared.generated.resources.globe
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.info
import tomato.shared.generated.resources.keyboard_arrow_right
import tomato.shared.generated.resources.menu
import tomato.shared.generated.resources.pfp
import tomato.shared.generated.resources.refresh

/**
 * 多页翻页控件：与底部工具栏同材质的一枚圆角胶囊，放在画布之外、底栏上方。
 * 两侧共用同一枚箭头图标（左侧旋转 180°），避免上一页/下一页视觉风格不一致。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ViewerPageNavigation(
    pageIndex: Int,
    pageCount: Int,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Surface(
            shape = CircleShape,
            color = colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
            contentColor = colorScheme.onSurface,
            tonalElevation = 3.dp,
            shadowElevation = 6.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilledTonalIconButton(
                    onClick = onPrevious,
                    enabled = pageIndex > 0,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(40.dp).testTag("viewer_prev_page")
                ) {
                    Icon(
                        painterResource(Res.drawable.keyboard_arrow_right),
                        contentDescription = "上一页",
                        modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = 180f }
                    )
                }
                Text(
                    text = "${pageIndex + 1} / $pageCount",
                    style = typography.labelLargeEmphasized,
                    modifier = Modifier.padding(horizontal = 6.dp).testTag("viewer_page_label")
                )
                FilledTonalIconButton(
                    onClick = onNext,
                    enabled = pageIndex < pageCount - 1,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(40.dp).testTag("viewer_next_page")
                ) {
                    Icon(
                        painterResource(Res.drawable.keyboard_arrow_right),
                        contentDescription = "下一页",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

/**
 * 大图查看器底部单行 Material 3 Expressive 悬浮胶囊工具栏（独立于画布区域，零遮挡画面）：
 * 对齐 Shaft 原版 ImageDetailActivity 全部能力：收藏、下载原图、缩放/复位、90°旋转、水平镜像、
 * 多页缩略图网格快跳、沉浸切换、以及更多菜单（AI 增强 / 稍后再看 / 以图搜图 / 作品信息 / 复制链接 / 屏蔽）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun ViewerExpressiveBottomBar(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    pageIndex: Int,
    pageCount: Int,
    scale: Float,
    isBookmarked: Boolean,
    isWatchLater: Boolean,
    isMirrored: Boolean,
    rotationDeg: Float,
    isPhone: Boolean,
    onZoomOut: () -> Unit,
    onZoomIn: () -> Unit,
    onResetTransform: () -> Unit,
    onRotate90: () -> Unit,
    onToggleMirror: () -> Unit,
    onToggleBookmark: () -> Unit,
    onOpenArtist: (() -> Unit)? = null,
    onDownload: () -> Unit,
    onToggleWatchLater: () -> Unit,
    onOpenThumbsSheet: () -> Unit,
    onOpenAiEnhance: () -> Unit,
    onOpenReverseSearch: () -> Unit,
    onOpenMuteDialog: () -> Unit,
    onOpenInfoDialog: () -> Unit,
    onToggleImmersive: () -> Unit,
    danmakuEnabled: Boolean = false,
    onToggleDanmaku: () -> Unit = {},
    onOpenDanmakuConfig: () -> Unit = {},
    onSwitchToComicReader: (() -> Unit)? = null,
    onClose: () -> Unit
) {
    var showMoreMenu by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = if (isPhone) 8.dp else 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = CircleShape,
            color = colorScheme.surfaceContainerHigh.copy(alpha = 0.95f),
            contentColor = colorScheme.onSurface,
            tonalElevation = 3.dp,
            shadowElevation = 6.dp,
            modifier = Modifier.widthIn(max = 860.dp)
        ) {
            val actionSize = if (isPhone) 32.dp else 36.dp
            Row(
                modifier = Modifier.padding(horizontal = if (isPhone) 6.dp else 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (isPhone) 3.dp else 4.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (isPhone) 3.dp else 4.dp)
                ) {
                // 标题与页码胶囊（多页点击打开缩略图网格快跳，对齐 Shaft ArtworkThumbsSheet）
                if (!isPhone) {
                    Text(
                        text = illust.title.ifBlank { "无题" },
                        style = typography.labelLargeEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 180.dp).padding(start = 8.dp, end = 4.dp)
                    )
                }

                if (pageCount > 1) {
                    FilledTonalButton(
                        onClick = onOpenThumbsSheet,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = if (isPhone) 8.dp else 10.dp, vertical = 0.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Icon(painterResource(Res.drawable.grid_view), contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("${pageIndex + 1}/$pageCount", style = typography.labelMedium, maxLines = 1, softWrap = false)
                    }
                }

                // 缩放组：- / 百分比(点击一键复位 100%) / +
                ViewerCompactActionIcon(label = "缩小 (-)", size = actionSize, onClick = onZoomOut) {
                    Text("−", style = typography.titleMedium)
                }
                Surface(
                    onClick = onResetTransform,
                    shape = CircleShape,
                    color = if (scale != 1f || rotationDeg % 360f != 0f || isMirrored) {
                        colorScheme.secondaryContainer
                    } else {
                        colorScheme.surfaceContainerHighest
                    },
                    modifier = Modifier.height(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = if (isPhone) 6.dp else 8.dp)) {
                        Text(
                            text = "${(scale * 100).toInt()}%",
                            style = typography.labelMedium,
                            maxLines = 1,
                            softWrap = false,
                            color = if (scale != 1f) colorScheme.onSecondaryContainer else colorScheme.onSurface
                        )
                    }
                }
                ViewerCompactActionIcon(label = "放大 (+)", size = actionSize, onClick = onZoomIn) {
                    Text("+", style = typography.titleMedium)
                }

                // 旋转 90° 与水平镜像（桌面/平板直接外露，手机端收进更多菜单防拥挤）
                if (!isPhone) {
                    ViewerCompactActionIcon(
                        icon = Res.drawable.refresh,
                        label = "顺时针旋转 90° (R)",
                        size = actionSize,
                        active = rotationDeg % 360f != 0f,
                        onClick = onRotate90
                    )
                    ViewerCompactActionIcon(
                        label = "水平镜像翻转 (H)",
                        size = actionSize,
                        active = isMirrored,
                        onClick = onToggleMirror
                    ) {
                        Text("⇄", style = typography.labelLargeEmphasized)
                    }
                }

                // 收藏（点击收藏后在底栏正上方弹出画师快跳胶囊，不撑乱单行工具栏）
                PtiloBookmarkArtistAnchor(
                    illust = illust,
                    settings = settings,
                    bookmarked = isBookmarked,
                    sourceKey = "viewer:${illust.id}",
                    onOpenArtist = onOpenArtist,
                    placement = BookmarkArtistCuePlacement.ABOVE_CENTER,
                    overlayStyle = true
                ) { notifyBookmarkTap, heartModifier ->
                    ViewerCompactActionIcon(
                        label = if (isBookmarked) "取消收藏" else "收藏作品",
                        size = actionSize,
                        active = isBookmarked,
                        activeContainerColor = colorScheme.tertiaryContainer,
                        activeContentColor = colorScheme.onTertiaryContainer,
                        onClick = {
                            notifyBookmarkTap()
                            onToggleBookmark()
                        }
                    ) {
                        Icon(
                            painterResource(Res.drawable.favorite),
                            contentDescription = if (isBookmarked) "取消收藏" else "收藏作品",
                            modifier = heartModifier.size(18.dp)
                        )
                    }
                }

                // 下载原图
                ViewerCompactActionIcon(
                    icon = Res.drawable.download,
                    label = "下载原图",
                    size = actionSize,
                    onClick = onDownload
                )

                // 弹幕开关
                ViewerCompactActionIcon(
                    label = if (danmakuEnabled) "关闭弹幕" else "开启弹幕",
                    size = actionSize,
                    active = danmakuEnabled,
                    onClick = onToggleDanmaku
                ) {
                    ExpressiveDanmakuIcon(
                        tint = LocalContentColor.current,
                        enabled = danmakuEnabled,
                        modifier = Modifier.size(18.dp),
                    )
                }

                // 一键热切到 Shaft 漫画阅读器 V3（保持当前页码）
                if (onSwitchToComicReader != null) {
                    ViewerCompactActionIcon(
                        label = "切换到漫画阅读器 V3",
                        size = actionSize,
                        onClick = onSwitchToComicReader
                    ) {
                        Text("V3", style = typography.labelMedium)
                    }
                }

                // AI 画质增强（桌面直接外露）
                if (!isPhone) {
                    ViewerCompactActionIcon(
                        icon = Res.drawable.bolt,
                        label = "AI 画质增强 / 抠图 / 漫画翻译",
                        size = actionSize,
                        onClick = onOpenAiEnhance
                    )
                }
                }

                // Shaft 全功能更多菜单与关闭按钮固定在右侧不被挤出屏幕
                Box {
                    ViewerCompactActionIcon(
                        icon = Res.drawable.menu,
                        label = "更多功能",
                        size = actionSize,
                        onClick = { showMoreMenu = true }
                    )
                    DropdownMenu(
                        expanded = showMoreMenu,
                        onDismissRequest = { showMoreMenu = false },
                        shape = shapes.largeIncreased
                    ) {
                        if (isPhone) {
                            DropdownMenuItem(
                                text = { Text("AI 画质增强 / 翻译") },
                                leadingIcon = { Icon(painterResource(Res.drawable.bolt), null, modifier = Modifier.size(18.dp)) },
                                onClick = { showMoreMenu = false; onOpenAiEnhance() }
                            )
                            DropdownMenuItem(
                                text = { Text("顺时针旋转 90°") },
                                leadingIcon = { Icon(painterResource(Res.drawable.refresh), null, modifier = Modifier.size(18.dp)) },
                                onClick = { showMoreMenu = false; onRotate90() }
                            )
                            DropdownMenuItem(
                                text = { Text(if (isMirrored) "取消水平镜像" else "水平镜像翻转") },
                                leadingIcon = { Text("⇄", style = typography.labelLarge) },
                                onClick = { showMoreMenu = false; onToggleMirror() }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(if (isWatchLater) "移出稍后再看" else "加入稍后再看") },
                            leadingIcon = { Icon(painterResource(Res.drawable.folder), null, modifier = Modifier.size(18.dp)) },
                            onClick = { showMoreMenu = false; onToggleWatchLater() }
                        )
                        DropdownMenuItem(
                            text = { Text("以图搜图 (SauceNAO / Ascii2D)") },
                            leadingIcon = { Icon(painterResource(Res.drawable.globe), null, modifier = Modifier.size(18.dp)) },
                            onClick = { showMoreMenu = false; onOpenReverseSearch() }
                        )
                        DropdownMenuItem(
                            text = { Text("作品信息 · 复制链接与 ID") },
                            leadingIcon = { Icon(painterResource(Res.drawable.info), null, modifier = Modifier.size(18.dp)) },
                            onClick = { showMoreMenu = false; onOpenInfoDialog() }
                        )
                        DropdownMenuItem(
                            text = { Text("弹幕数据源与样式设置") },
                            leadingIcon = {
                                ExpressiveDanmakuIcon(
                                    tint = colorScheme.onSurfaceVariant,
                                    enabled = danmakuEnabled,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            onClick = { showMoreMenu = false; onOpenDanmakuConfig() }
                        )
                        DropdownMenuItem(
                            text = { Text("沉浸全屏预览 (F)") },
                            leadingIcon = { Icon(painterResource(Res.drawable.grid_view), null, modifier = Modifier.size(18.dp)) },
                            onClick = { showMoreMenu = false; onToggleImmersive() }
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("屏蔽作品 / 标签 / 画师", color = colorScheme.error) },
                            leadingIcon = { Icon(painterResource(Res.drawable.gavel), null, tint = colorScheme.error, modifier = Modifier.size(18.dp)) },
                            onClick = { showMoreMenu = false; onOpenMuteDialog() }
                        )
                    }
                }

                // 关闭
                ViewerCompactActionIcon(
                    icon = Res.drawable.clear,
                    label = "关闭 (Esc)",
                    size = actionSize,
                    onClick = onClose
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun ViewerCompactActionIcon(
    label: String,
    icon: DrawableResource? = null,
    size: Dp = 36.dp,
    active: Boolean = false,
    activeContainerColor: Color = colorScheme.primaryContainer,
    activeContentColor: Color = colorScheme.onPrimaryContainer,
    onClick: () -> Unit,
    customContent: (@Composable () -> Unit)? = null
) {
    val tooltipState = rememberTooltipState()
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = { PlainTooltip { Text(label) } },
        state = tooltipState
    ) {
        FilledTonalIconButton(
            onClick = {
                tooltipState.dismiss()
                onClick()
            },
            shapes = IconButtonDefaults.shapes(),
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = if (active) activeContainerColor else colorScheme.surfaceContainerHighest,
                contentColor = if (active) activeContentColor else colorScheme.onSurface
            ),
            modifier = Modifier.size(size)
        ) {
            if (customContent != null) {
                customContent()
            } else if (icon != null) {
                Icon(painterResource(icon), contentDescription = label, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/**
 * 对齐 Shaft `ArtworkThumbsSheet`：多页作品缩略图网格快跳面板（全屏查看器 / 详情工具条 / 缩略图计数按钮共用同一界面）。
 * - 针对多图作品最大化展示区（近全屏高占比 + 紧凑顶栏 + 自适应高密度列数），单屏同时呈现更多页面；
 * - 打开即定位到当前页，并随滚动窗口前瞻批量预热 `PtiloDesktopImageCache`，确保多页也能及时出图。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ViewerPageThumbsDialog(
    urls: List<String>,
    currentIndex: Int,
    settings: PtiloSettings,
    onSelectPage: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val safeCurrent = currentIndex.coerceIn(0, (urls.lastIndex).coerceAtLeast(0))
    val scope = rememberCoroutineScope()
    val gridState = rememberLazyGridState(
        initialFirstVisibleItemIndex = (safeCurrent - 3).coerceAtLeast(0)
    )

    // 打开即优先预热当前视口及前后缓冲页，随后跟随滚动实时前瞻预加载，避免多图空白等待
    LaunchedEffect(urls, settings, safeCurrent) {
        if (urls.isEmpty()) return@LaunchedEffect
        val initialStart = (safeCurrent - 6).coerceAtLeast(0)
        val initialEnd = (safeCurrent + 24).coerceAtMost(urls.size)
        PtiloDesktopImageCache.prefetch(urls.subList(initialStart, initialEnd), settings, maxCount = 28)
    }
    LaunchedEffect(gridState, urls, settings) {
        if (urls.isEmpty()) return@LaunchedEffect
        snapshotFlow {
            val layout = gridState.layoutInfo
            val first = layout.visibleItemsInfo.firstOrNull()?.index ?: 0
            val last = layout.visibleItemsInfo.lastOrNull()?.index ?: (first + 18)
            first to last
        }
            .distinctUntilChanged()
            .collect { (first, last) ->
                val aheadStart = (first - 6).coerceAtLeast(0)
                val aheadEnd = (last + 24).coerceAtMost(urls.size)
                if (aheadEnd > aheadStart) {
                    PtiloDesktopImageCache.prefetch(urls.subList(aheadStart, aheadEnd), settings, maxCount = 28)
                }
            }
    }

    val isLargeGallery = urls.size >= 12
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = shapes.extraLargeIncreased,
            color = colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .widthIn(max = 1240.dp)
                .fillMaxHeight(0.92f)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("全部页面 (${urls.size}P)", style = typography.titleMediumEmphasized)
                        if (urls.isNotEmpty()) {
                            Surface(
                                onClick = {
                                    scope.launch { gridState.animateScrollToItem((safeCurrent - 3).coerceAtLeast(0)) }
                                },
                                shape = CircleShape,
                                color = colorScheme.primaryContainer,
                                contentColor = colorScheme.onPrimaryContainer
                            ) {
                                Text(
                                    text = "当前 ${safeCurrent + 1}/${urls.size}",
                                    style = typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                    FilledTonalIconButton(
                        onClick = onDismiss,
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(painterResource(Res.drawable.clear), contentDescription = "关闭", modifier = Modifier.size(16.dp))
                    }
                }
                BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    // 根据可用宽度与页数自适应列宽：手机端 3~4 列，平板/桌面端 6~10+ 列，尽量多图同屏
                    val minTileWidth = when {
                        maxWidth < 440.dp -> if (isLargeGallery) 84.dp else 98.dp
                        maxWidth < 760.dp -> if (isLargeGallery) 96.dp else 112.dp
                        else -> if (isLargeGallery) 108.dp else 124.dp
                    }
                    val tileAspect = if (isLargeGallery) 0.90f else 0.84f
                    val tileCorner = if (isLargeGallery) 10.dp else 12.dp

                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Adaptive(minSize = minTileWidth),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(bottom = 8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(
                            items = urls,
                            key = { idx, url -> "${idx}_$url" },
                            contentType = { _, _ -> "page_thumb" }
                        ) { idx, url ->
                            val selected = idx == safeCurrent
                            Surface(
                                shape = RoundedCornerShape(tileCorner),
                                color = if (selected) colorScheme.primaryContainer else colorScheme.surfaceContainer,
                                border = if (selected) BorderStroke(2.dp, colorScheme.primary) else null,
                                modifier = Modifier
                                    .aspectRatio(tileAspect)
                                    .clip(RoundedCornerShape(tileCorner))
                                    .clickable { onSelectPage(idx) }
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    PtiloAsyncImage(
                                        url = url,
                                        settings = settings,
                                        contentDescription = "第 ${idx + 1} 页",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Surface(
                                        shape = CircleShape,
                                        color = if (selected) colorScheme.primary else colorScheme.scrim.copy(alpha = 0.65f),
                                        modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp)
                                    ) {
                                        Text(
                                            text = "${idx + 1}",
                                            style = typography.labelSmall,
                                            color = if (selected) colorScheme.onPrimary else Color.White,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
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
}

/**
 * 大图查看器作品信息与快捷分享/复制弹窗（对齐 Shaft 原版分享、复制链接/ID、跳转画师主页与浏览器打开）。
 */
@Composable
internal fun ViewerArtworkInfoDialog(
    illust: IllustSummaryDto,
    pageIndex: Int,
    pageCount: Int,
    onOpenArtist: (() -> Unit)?,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current
    val pixivUrl = "https://www.pixiv.net/artworks/${illust.id}"

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = shapes.extraLargeIncreased,
        title = { Text(illust.title.ifBlank { "无题" }, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "PID #${illust.id} · ${illust.width}×${illust.height} · 第 ${pageIndex + 1}/$pageCount 页 · 收藏 ${illust.totalBookmarks}",
                    style = typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )
                if (onOpenArtist != null && illust.authorId != 0L) {
                    Surface(
                        onClick = { onDismiss(); onOpenArtist() },
                        shape = CircleShape,
                        color = colorScheme.surfaceContainerHigh
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(painterResource(Res.drawable.pfp), contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(illust.authorName.ifBlank { "画师 #${illust.authorId}" }, style = typography.labelLarge, color = colorScheme.primary)
                            Text("进入主页 ›", style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(pixivUrl))
                            onShowMessage("已复制作品链接：$pixivUrl")
                        },
                        shape = CircleShape
                    ) { Text("复制链接") }
                    FilledTonalButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(illust.id.toString()))
                            onShowMessage("已复制 PID：${illust.id}")
                        },
                        shape = CircleShape
                    ) { Text("复制 PID") }
                    FilledTonalButton(
                        onClick = { runCatching { uriHandler.openUri(pixivUrl) } },
                        shape = CircleShape
                    ) { Text("浏览器打开") }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
    )
}
