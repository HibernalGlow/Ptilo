package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.danmaku.ExpressiveDanmakuIcon
import org.nsh07.pomodoro.ui.danmaku.PtiloDanmakuConfigDialog
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.DetailSpotlightToolbarDock
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.archive_filled
import tomato.shared.generated.resources.archive_outline
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.bookmark
import tomato.shared.generated.resources.bookmark_border
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.favorite_border
import tomato.shared.generated.resources.gavel
import tomato.shared.generated.resources.globe
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.info
import tomato.shared.generated.resources.menu
import tomato.shared.generated.resources.pfp

/**
 * 将快捷小工具条直接挂载到图片容器（安全区）内部的 CompositionLocal，
 * 确保工具条与图片紧密相连且位于恢复详情区域之前，避免鼠标经过恢复区。
 */
internal val LocalDetailSpotlightToolbarOverlay =
    compositionLocalOf<(@Composable BoxScope.() -> Unit)?> { null }

internal val LocalDetailSpotlightToolbarBar =
    compositionLocalOf<(@Composable () -> Unit)?> { null }

internal val LocalDetailSpotlightToolbarAtBottom =
    compositionLocalOf { false }

@Composable
internal fun ProvideDetailSpotlightToolbar(
    visible: Boolean,
    illust: IllustSummaryDto,
    pageUrls: List<String>,
    activePageIndex: Int,
    bookmarked: Boolean,
    isWatchLater: Boolean,
    settings: PtiloSettings,
    spotlightState: DetailMediaSpotlightState,
    onChangeDock: (DetailSpotlightToolbarDock) -> Unit,
    onSelectPage: (Int) -> Unit,
    onBookmark: () -> Unit,
    onDownload: () -> Unit,
    onOpenArtist: () -> Unit,
    onOpenViewer: () -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit = {},
    onMessage: (String?) -> Unit,
    content: @Composable () -> Unit
) {
    val toolbarDock = settings.artworkDetail.currentSpotlightProfile.toolbarDock
    val isSideDock = toolbarDock != DetailSpotlightToolbarDock.ABOVE_RESTORE
    val attachedToolbarOverlay: (@Composable BoxScope.() -> Unit)? = if (isSideDock) {
        {
            val toolbarModifier = when (toolbarDock) {
                DetailSpotlightToolbarDock.LEFT -> Modifier.align(Alignment.CenterStart).padding(start = 8.dp)
                DetailSpotlightToolbarDock.RIGHT -> Modifier.align(Alignment.CenterEnd).padding(end = 8.dp)
                DetailSpotlightToolbarDock.ABOVE_RESTORE -> Modifier
            }
            DetailSpotlightQuickToolbar(
                visible = visible,
                illust = illust,
                pageUrls = pageUrls,
                activePageIndex = activePageIndex,
                bookmarked = bookmarked,
                isWatchLater = isWatchLater,
                settings = settings,
                spotlightState = spotlightState,
                dock = toolbarDock,
                onChangeDock = onChangeDock,
                onSelectPage = onSelectPage,
                onBookmark = onBookmark,
                onDownload = onDownload,
                onOpenArtist = onOpenArtist,
                onOpenViewer = onOpenViewer,
                onUpdateSettings = onUpdateSettings,
                onMessage = onMessage,
                modifier = toolbarModifier
            )
        }
    } else null

    val belowMediaToolbarBar: (@Composable () -> Unit)? = if (!isSideDock && visible) {
        {
            Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                contentAlignment = Alignment.Center
            ) {
                DetailSpotlightQuickToolbar(
                    visible = true,
                    illust = illust,
                    pageUrls = pageUrls,
                    activePageIndex = activePageIndex,
                    bookmarked = bookmarked,
                    isWatchLater = isWatchLater,
                    settings = settings,
                    spotlightState = spotlightState,
                    dock = toolbarDock,
                    onChangeDock = onChangeDock,
                    onSelectPage = onSelectPage,
                    onBookmark = onBookmark,
                    onDownload = onDownload,
                    onOpenArtist = onOpenArtist,
                    onOpenViewer = onOpenViewer,
                    onUpdateSettings = onUpdateSettings,
                    onMessage = onMessage
                )
            }
        }
    } else null

    androidx.compose.runtime.CompositionLocalProvider(
        LocalDetailSpotlightToolbarOverlay provides attachedToolbarOverlay,
        LocalDetailSpotlightToolbarBar provides belowMediaToolbarBar,
        LocalDetailSpotlightToolbarAtBottom provides false,
        content = content
    )
}

/**
 * 详情页大图弹开态悬浮快捷小工具条：
 * 与全屏查看器底部 Expressive 胶囊栏保持一致的能力（多页网格快跳、收藏+画师快跳、
 * 下载原图、稍后再看、AI 画质增强、以图搜图、作品信息/复制链接与屏蔽），减少一次全屏点击。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun DetailSpotlightQuickToolbar(
    visible: Boolean,
    illust: IllustSummaryDto,
    pageUrls: List<String>,
    activePageIndex: Int,
    bookmarked: Boolean,
    isWatchLater: Boolean,
    settings: PtiloSettings,
    spotlightState: DetailMediaSpotlightState,
    dock: DetailSpotlightToolbarDock = DetailSpotlightToolbarDock.ABOVE_RESTORE,
    onChangeDock: (DetailSpotlightToolbarDock) -> Unit = {},
    onSelectPage: (Int) -> Unit,
    onBookmark: () -> Unit,
    onDownload: () -> Unit,
    onOpenArtist: () -> Unit,
    onOpenViewer: () -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit = {},
    onMessage: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val urls = remember(illust.id, pageUrls) { pageUrls.ifEmpty { listOf(illust.previewUrl) } }
    var showMoreMenu by remember(illust.id) { mutableStateOf(false) }
    var showThumbsDialog by remember(illust.id) { mutableStateOf(false) }
    var showInfoDialog by remember(illust.id) { mutableStateOf(false) }
    var showAiEnhanceDialog by remember(illust.id) { mutableStateOf(false) }
    var showReverseSearchDialog by remember(illust.id) { mutableStateOf(false) }
    var showMuteDialog by remember(illust.id) { mutableStateOf(false) }
    var showDanmakuConfig by remember(illust.id) { mutableStateOf(false) }
    val danmaku = settings.artworkDetail.danmaku

    val isVertical = dock != DetailSpotlightToolbarDock.ABOVE_RESTORE
    val tooltipPosition = when (dock) {
        DetailSpotlightToolbarDock.ABOVE_RESTORE -> TooltipAnchorPosition.Above
        DetailSpotlightToolbarDock.LEFT -> TooltipAnchorPosition.Right
        DetailSpotlightToolbarDock.RIGHT -> TooltipAnchorPosition.Left
    }
    val nextDock = when (dock) {
        DetailSpotlightToolbarDock.ABOVE_RESTORE -> DetailSpotlightToolbarDock.LEFT
        DetailSpotlightToolbarDock.LEFT -> DetailSpotlightToolbarDock.RIGHT
        DetailSpotlightToolbarDock.RIGHT -> DetailSpotlightToolbarDock.ABOVE_RESTORE
    }
    val itemsContent: @Composable () -> Unit = {
        if (urls.size > 1) {
            FilledTonalButton(
                onClick = { showThumbsDialog = true },
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = if (isVertical) 6.dp else 9.dp, vertical = 0.dp),
                modifier = Modifier.height(30.dp)
            ) {
                if (!isVertical) {
                    Icon(painterResource(Res.drawable.grid_view), contentDescription = "全部页面", modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                }
                Text("${activePageIndex + 1}/${urls.size}", style = typography.labelSmall)
            }
        }

        PtiloBookmarkArtistAnchor(
            illust = illust,
            settings = settings,
            bookmarked = bookmarked,
            sourceKey = "spotlight_bar:${illust.id}",
            onOpenArtist = onOpenArtist,
            placement = BookmarkArtistCuePlacement.ABOVE_CENTER,
            overlayStyle = true,
            compact = true
        ) { notifyBookmarkTap, heartModifier ->
            SpotlightToolbarIconButton(
                label = if (bookmarked) "取消收藏" else "收藏作品",
                active = bookmarked,
                useTertiaryActive = true,
                tooltipPosition = tooltipPosition,
                onClick = {
                    notifyBookmarkTap()
                    onBookmark()
                }
            ) {
                Icon(
                    painterResource(if (bookmarked) Res.drawable.favorite else Res.drawable.favorite_border),
                    contentDescription = if (bookmarked) "取消收藏" else "收藏作品",
                    modifier = heartModifier.size(17.dp)
                )
            }
        }

        SpotlightToolbarIconButton(
            label = "下载原图",
            icon = Res.drawable.download,
            tooltipPosition = tooltipPosition,
            onClick = onDownload
        )

        SpotlightToolbarIconButton(
            label = if (isWatchLater) "移出稍后再看" else "加入稍后再看",
            icon = if (isWatchLater) Res.drawable.bookmark else Res.drawable.bookmark_border,
            active = isWatchLater,
            tooltipPosition = tooltipPosition,
            onClick = {
                PtiloWatchLaterStore.toggle(illust)
                onMessage(if (isWatchLater) "已移出稍后再看" else "已加入稍后再看")
            }
        )

        val keptIds by PtiloKeepStore.keptIds.collectAsState()
        val isKept = keptIds.contains(illust.id)
        SpotlightToolbarIconButton(
            label = if (isKept) "取消留存" else "加入留存",
            icon = if (isKept) Res.drawable.archive_filled else Res.drawable.archive_outline,
            active = isKept,
            tooltipPosition = tooltipPosition,
            onClick = {
                val next = PtiloKeepStore.toggle(illust)
                onMessage(if (next) "已加入本地留存" else "已取消本地留存")
            }
        )

        SpotlightToolbarIconButton(
            label = if (danmaku.enabled) "关闭弹幕" else "开启弹幕",
            active = danmaku.enabled,
            tooltipPosition = tooltipPosition,
            onClick = {
                val next = !danmaku.enabled
                onUpdateSettings(settings.copy(artworkDetail = settings.artworkDetail.copy(danmaku = danmaku.copy(enabled = next))))
            }
        ) {
            ExpressiveDanmakuIcon(
                tint = androidx.compose.material3.LocalContentColor.current,
                enabled = danmaku.enabled,
                modifier = Modifier.size(17.dp),
            )
        }

        SpotlightToolbarIconButton(
            label = "AI 画质增强 / 抠图 / 漫画翻译",
            icon = Res.drawable.bolt,
            tooltipPosition = tooltipPosition,
            onClick = { showAiEnhanceDialog = true }
        )

        Box {
            SpotlightToolbarIconButton(
                label = "更多功能",
                icon = Res.drawable.menu,
                tooltipPosition = tooltipPosition,
                onClick = { showMoreMenu = true }
            )
            DropdownMenu(
                expanded = showMoreMenu,
                onDismissRequest = { showMoreMenu = false },
                shape = shapes.largeIncreased
            ) {
                DropdownMenuItem(
                    text = { Text("停靠位置：${dock.displayName} → ${nextDock.displayName}") },
                    leadingIcon = { Icon(painterResource(Res.drawable.grid_view), null, modifier = Modifier.size(18.dp)) },
                    onClick = { showMoreMenu = false; onChangeDock(nextDock) }
                )
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("进入全屏查看器") },
                    leadingIcon = { Icon(painterResource(Res.drawable.grid_view), null, modifier = Modifier.size(18.dp)) },
                    onClick = { showMoreMenu = false; onOpenViewer() }
                )
                if (illust.authorId > 0L) {
                    DropdownMenuItem(
                        text = { Text("进入画师主页") },
                        leadingIcon = { Icon(painterResource(Res.drawable.pfp), null, modifier = Modifier.size(18.dp)) },
                        onClick = { showMoreMenu = false; onOpenArtist() }
                    )
                }
                DropdownMenuItem(
                    text = { Text("弹幕数据源与样式设置") },
                    leadingIcon = {
                        ExpressiveDanmakuIcon(
                            tint = colorScheme.onSurfaceVariant,
                            enabled = danmaku.enabled,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    onClick = { showMoreMenu = false; showDanmakuConfig = true }
                )
                DropdownMenuItem(
                    text = { Text("以图搜图 (SauceNAO / Ascii2D)") },
                    leadingIcon = { Icon(painterResource(Res.drawable.globe), null, modifier = Modifier.size(18.dp)) },
                    onClick = { showMoreMenu = false; showReverseSearchDialog = true }
                )
                DropdownMenuItem(
                    text = { Text("作品信息 · 复制链接与 PID") },
                    leadingIcon = { Icon(painterResource(Res.drawable.info), null, modifier = Modifier.size(18.dp)) },
                    onClick = { showMoreMenu = false; showInfoDialog = true }
                )
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("屏蔽作品 / 标签 / 画师", color = colorScheme.error) },
                    leadingIcon = { Icon(painterResource(Res.drawable.gavel), null, tint = colorScheme.error, modifier = Modifier.size(18.dp)) },
                    onClick = { showMoreMenu = false; showMuteDialog = true }
                )
            }
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(motionScheme.fastEffectsSpec()) + slideInVertically(motionScheme.fastSpatialSpec()) { it / 2 },
        exit = fadeOut(motionScheme.fastEffectsSpec()) + slideOutVertically(motionScheme.fastSpatialSpec()) { it / 2 },
        modifier = modifier
    ) {
        Surface(
            shape = CircleShape,
            color = colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
            contentColor = colorScheme.onSurface,
            tonalElevation = 4.dp,
            shadowElevation = 8.dp,
            modifier = Modifier.detailSpotlightToolbarHoverKeeper(spotlightState)
        ) {
            if (isVertical) {
                Column(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) { itemsContent() }
            } else {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) { itemsContent() }
            }
        }
    }

    if (showThumbsDialog) {
        ViewerPageThumbsDialog(
            urls = urls,
            currentIndex = activePageIndex,
            settings = settings,
            onSelectPage = { idx -> onSelectPage(idx); showThumbsDialog = false },
            onDismiss = { showThumbsDialog = false }
        )
    }
    if (showInfoDialog) {
        ViewerArtworkInfoDialog(
            illust = illust,
            pageIndex = activePageIndex,
            pageCount = urls.size,
            onOpenArtist = if (illust.authorId > 0L) onOpenArtist else null,
            onShowMessage = { onMessage(it) },
            onDismiss = { showInfoDialog = false }
        )
    }
    if (showMuteDialog) {
        PtiloMuteDialog(illust = illust, settings = settings, onDismiss = { showMuteDialog = false })
    }
    if (showReverseSearchDialog) {
        PtiloReverseSearchDialog(illust = illust, settings = settings, onDismiss = { showReverseSearchDialog = false })
    }
    if (showAiEnhanceDialog) {
        val pageRes = PtiloArtworkImageManager.getSequenceSnapshot(illust.id)?.pages?.getOrNull(activePageIndex)
        val originalReady = (pageRes?.originalStatus as? PageOriginalImageStatus.Success)?.bitmap
        val activeUrl = pageRes?.originalUrl ?: urls.getOrNull(activePageIndex) ?: illust.previewUrl
        val currentPreviewBitmap = originalReady ?: PtiloDesktopImageCache.peek(activeUrl) ?: PtiloDesktopImageCache.peek(illust.previewUrl)
        PtiloAiEnhanceDialog(
            illust = illust,
            settings = settings,
            previewBitmap = currentPreviewBitmap,
            pageIndex = activePageIndex,
            sourceImageUrl = activeUrl,
            onOpenCompareViewer = {
                showAiEnhanceDialog = false
                onOpenViewer()
            },
            onDismiss = { showAiEnhanceDialog = false }
        )
    }
    if (showDanmakuConfig) {
        PtiloDanmakuConfigDialog(
            danmaku = danmaku,
            onUpdate = { next ->
                onUpdateSettings(settings.copy(artworkDetail = settings.artworkDetail.copy(danmaku = next)))
            },
            onDismiss = { showDanmakuConfig = false }
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun SpotlightToolbarIconButton(
    label: String,
    icon: DrawableResource? = null,
    active: Boolean = false,
    useTertiaryActive: Boolean = false,
    tooltipPosition: TooltipAnchorPosition = TooltipAnchorPosition.Above,
    onClick: () -> Unit,
    content: (@Composable () -> Unit)? = null
) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(tooltipPosition),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState()
    ) {
        FilledTonalIconButton(
            onClick = onClick,
            shapes = IconButtonDefaults.shapes(),
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = when {
                    active && useTertiaryActive -> colorScheme.tertiaryContainer
                    active -> colorScheme.primaryContainer
                    else -> colorScheme.surfaceContainerHighest
                },
                contentColor = when {
                    active && useTertiaryActive -> colorScheme.onTertiaryContainer
                    active -> colorScheme.onPrimaryContainer
                    else -> colorScheme.onSurface
                }
            ),
            modifier = Modifier.size(34.dp)
        ) {
            if (content != null) {
                content()
            } else if (icon != null) {
                Icon(painterResource(icon), contentDescription = label, modifier = Modifier.size(17.dp))
            }
        }
    }
}
