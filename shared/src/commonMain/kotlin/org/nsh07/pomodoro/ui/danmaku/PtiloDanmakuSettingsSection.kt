package org.nsh07.pomodoro.ui.danmaku

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.DanmakuChannelConfig
import org.ptilo.core.domain.DanmakuColorMode
import org.ptilo.core.domain.DanmakuSettings
import org.ptilo.core.domain.DanmakuSourceType
import org.ptilo.core.domain.DanmakuStylePreset
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.settings

private fun previewArtwork(
    id: Long,
    title: String,
    authorName: String,
    bookmarks: Int,
): IllustSummaryDto = IllustSummaryDto(
    id = id,
    title = title,
    authorId = 1001L,
    authorName = authorName,
    width = 1200,
    height = 1600,
    pageCount = 1,
    totalBookmarks = bookmarks,
    totalViews = bookmarks * 5,
    isBookmarked = false,
    isAi = false,
    isR18 = false,
    tags = listOf("插画", "光影"),
    previewUrl = "",
)

private val previewComments: List<DanmakuItem> = listOf(
    DanmakuItem(
        id = "preview:c1",
        sourceType = DanmakuSourceType.COMMENTS,
        payload = DanmakuPayload.Comment(1L, "星野", null, "光影氛围太通透了！", isSelf = false),
    ),
    DanmakuItem(
        id = "preview:c2",
        sourceType = DanmakuSourceType.COMMENTS,
        payload = DanmakuPayload.Comment(2L, "我", null, "收藏了，配色好舒服", isSelf = true),
    ),
    DanmakuItem(
        id = "preview:c3",
        sourceType = DanmakuSourceType.COMMENTS,
        payload = DanmakuPayload.Comment(3L, "Kuro", null, "构图张力拉满，发丝细节绝了", isSelf = false),
    ),
    DanmakuItem(
        id = "preview:c4",
        sourceType = DanmakuSourceType.COMMENTS,
        payload = DanmakuPayload.Comment(4L, "青空", null, "这张当壁纸刚刚好", isSelf = false),
    ),
)

private val previewTags: List<DanmakuItem> = listOf(
    DanmakuItem(
        id = "preview:t1",
        sourceType = DanmakuSourceType.TAGS,
        payload = DanmakuPayload.Tag("オリジナル", "原创", isBookmarked = true),
    ),
    DanmakuItem(
        id = "preview:t2",
        sourceType = DanmakuSourceType.TAGS,
        payload = DanmakuPayload.Tag("背景", "氛围背景", isBookmarked = false),
    ),
    DanmakuItem(
        id = "preview:t3",
        sourceType = DanmakuSourceType.TAGS,
        payload = DanmakuPayload.Tag("透明感", "透明感", isBookmarked = true),
    ),
    DanmakuItem(
        id = "preview:t4",
        sourceType = DanmakuSourceType.TAGS,
        payload = DanmakuPayload.Tag("夕暮れ", "黄昏", isBookmarked = false),
    ),
)

private val previewArtistWorks: List<DanmakuItem> = listOf(
    DanmakuItem(
        id = "preview:a1",
        sourceType = DanmakuSourceType.ARTIST_WORKS,
        payload = DanmakuPayload.ArtworkCard(
            illust = previewArtwork(9001L, "夏夜星轨", "Mika", 12800),
            badge = "作者",
        ),
    ),
    DanmakuItem(
        id = "preview:a2",
        sourceType = DanmakuSourceType.ARTIST_WORKS,
        payload = DanmakuPayload.ArtworkCard(
            illust = previewArtwork(9002L, "雨后站台", "Mika", 8640),
            badge = "作者",
        ),
    ),
)

private val previewRelatedWorks: List<DanmakuItem> = listOf(
    DanmakuItem(
        id = "preview:r1",
        sourceType = DanmakuSourceType.RELATED_WORKS,
        payload = DanmakuPayload.ArtworkCard(
            illust = previewArtwork(9101L, "浮光深海", "Sora", 19400),
            badge = "推荐",
        ),
    ),
    DanmakuItem(
        id = "preview:r2",
        sourceType = DanmakuSourceType.RELATED_WORKS,
        payload = DanmakuPayload.ArtworkCard(
            illust = previewArtwork(9102L, "初春微风", "Nagi", 6520),
            badge = "推荐",
        ),
    ),
)

/**
 * 作品弹幕实时滚动预览条：
 * 复用真实的 [DanmakuScheduler] 与 `withFrameNanos` 帧循环，使用本地离线示例数据，
 * 实时呈现当前数据源开关、显示区域、外观形态、色彩策略、字号、速度与不透明度效果。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloDanmakuLivePreviewStrip(
    danmaku: DanmakuSettings,
    modifier: Modifier = Modifier,
    height: Dp = 144.dp,
    editableArea: Boolean = false,
    onUpdate: ((DanmakuSettings) -> Unit)? = null,
) {
    val density = LocalDensity.current.density
    var previewPaused by remember { mutableStateOf(false) }
    val previewSettings = remember(danmaku) { danmaku.copy(loopPlayback = true) }
    val scheduler = remember {
        DanmakuScheduler().apply {
            setSourceItems(DanmakuSourceType.COMMENTS, previewComments)
            setSourceItems(DanmakuSourceType.TAGS, previewTags)
            setSourceItems(DanmakuSourceType.ARTIST_WORKS, previewArtistWorks)
            setSourceItems(DanmakuSourceType.RELATED_WORKS, previewRelatedWorks)
        }
    }
    var activeItems by remember { mutableStateOf<List<ActiveDanmaku>>(emptyList()) }

    LaunchedEffect(previewSettings) {
        scheduler.updateSettings(previewSettings)
        activeItems = scheduler.activeItems.toList()
    }

    LaunchedEffect(previewPaused) {
        scheduler.setGlobalPaused(previewPaused)
    }

    val anySourceEnabled = DanmakuSourceType.entries.any { danmaku.channelConfig(it).enabled }
    val shouldAnimate = danmaku.enabled && anySourceEnabled

    LaunchedEffect(scheduler, shouldAnimate) {
        if (!shouldAnimate) {
            activeItems = emptyList()
            return@LaunchedEffect
        }
        var lastFrameNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastFrameNanos != 0L) {
                    val delta = frameNanos - lastFrameNanos
                    activeItems = scheduler.advanceFrame(delta).toList()
                }
                lastFrameNanos = frameNanos
            }
        }
    }

    val backdropBrush = remember {
        Brush.linearGradient(
            colors = listOf(
                Color(0xFF171C2B),
                Color(0xFF232942),
                Color(0xFF1C2733),
            )
        )
    }

    Surface(
        shape = shapes.extraLarge,
        color = Color(0xFF171C2B),
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shapes.extraLarge),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backdropBrush)
                .clipToBounds()
                .onSizeChanged { size ->
                    scheduler.updateViewport(
                        widthPx = size.width.toFloat(),
                        heightPx = size.height.toFloat(),
                        density = density,
                    )
                }
        ) {
            // 模拟画作柔光背景点缀，提升描边纯字与半透胶囊的视觉对比度
            Box(
                modifier = Modifier
                    .size(160.dp)
                    .align(Alignment.BottomEnd)
                    .offset(x = 28.dp, y = 42.dp)
                    .clip(CircleShape)
                    .background(colorScheme.primary.copy(alpha = 0.22f))
            )
            Box(
                modifier = Modifier
                    .size(120.dp)
                    .align(Alignment.TopStart)
                    .offset(x = (-24).dp, y = (-32).dp)
                    .clip(CircleShape)
                    .background(colorScheme.tertiary.copy(alpha = 0.18f))
            )

            if (shouldAnimate) {
                for (entry in activeItems) {
                    key(entry.item.id) {
                        PreviewDanmakuNode(
                            entry = entry,
                            danmakuSettings = previewSettings,
                            onMeasureWidth = { w -> scheduler.registerMeasuredWidth(entry.item.id, w) },
                            onPausedChange = { paused -> scheduler.setItemPaused(entry.item.id, paused) },
                        )
                    }
                }
            } else {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.45f),
                    contentColor = Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.align(Alignment.Center),
                ) {
                    Text(
                        text = if (!danmaku.enabled) "弹幕总开关已关闭" else "请至少启用一个数据源以预览滚动效果",
                        style = typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }

            if (editableArea && onUpdate != null && danmaku.displayArea == org.ptilo.core.domain.DanmakuDisplayArea.CUSTOM) {
                DanmakuCustomRegionEditorOverlay(
                    danmaku = danmaku,
                    onUpdate = onUpdate,
                )
            }

            // 左下角显示区域提示
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.38f),
                contentColor = Color.White.copy(alpha = 0.82f),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp),
            ) {
                Text(
                    text = "区域：${danmaku.resolvedAreaSummary()}",
                    style = typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }

            // 右下角实时预览状态与暂停切换
            PtiloDisableSelection {
                Surface(
                    onClick = { previewPaused = !previewPaused },
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.44f),
                    contentColor = Color.White.copy(alpha = 0.90f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp),
                ) {
                    Text(
                        text = if (previewPaused) "已暂停 · 点击继续" else "实时预览 · 点击暂停",
                        style = typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewDanmakuNode(
    entry: ActiveDanmaku,
    danmakuSettings: DanmakuSettings,
    onMeasureWidth: (Float) -> Unit,
    onPausedChange: (Boolean) -> Unit,
) {
    val cfg = danmakuSettings.channelConfig(entry.item.sourceType)
    val itemAlpha = (cfg.alphaOverride ?: danmakuSettings.globalAlpha).coerceIn(0.15f, 1f)
    val interactive = danmakuSettings.allowInteraction

    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    LaunchedEffect(hovered, interactive) {
        if (interactive) onPausedChange(hovered)
    }

    val interactiveModifier = if (interactive) {
        Modifier
            .hoverable(interactionSource)
            .pointerInput(entry.item.id) {
                detectTapGestures(
                    onPress = {
                        onPausedChange(true)
                        tryAwaitRelease()
                        onPausedChange(false)
                    }
                )
            }
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .graphicsLayer {
                translationX = entry.xPx
                translationY = entry.yOffsetPx
                alpha = if (entry.isPaused) 1f else itemAlpha
            }
            .onSizeChanged { size ->
                if (size.width > 0) onMeasureWidth(size.width.toFloat())
            }
            .then(interactiveModifier)
    ) {
        when (val payload = entry.item.payload) {
            is DanmakuPayload.Comment -> PreviewCommentItem(payload, cfg, entry.isPaused)
            is DanmakuPayload.Tag -> PreviewTagItem(payload, cfg, entry.isPaused)
            is DanmakuPayload.ArtworkCard -> PreviewArtworkCardItem(payload, entry.item.sourceType, cfg, entry.isPaused)
        }
    }
}

@Composable
private fun resolvePreviewColors(
    sourceType: DanmakuSourceType,
    cfg: DanmakuChannelConfig,
): Pair<Color, Color> = when (cfg.colorMode) {
    DanmakuColorMode.THEME -> colorScheme.surfaceContainerHigh to colorScheme.onSurface
    DanmakuColorMode.SOURCE_ACCENT -> when (sourceType) {
        DanmakuSourceType.COMMENTS -> colorScheme.surfaceContainerHigh to colorScheme.onSurface
        DanmakuSourceType.TAGS -> colorScheme.secondaryContainer to colorScheme.onSecondaryContainer
        DanmakuSourceType.ARTIST_WORKS -> colorScheme.tertiaryContainer to colorScheme.onTertiaryContainer
        DanmakuSourceType.RELATED_WORKS -> colorScheme.primaryContainer to colorScheme.onPrimaryContainer
    }
    DanmakuColorMode.CUSTOM -> colorScheme.surfaceContainerHigh to Color(cfg.customColorArgb.toInt())
}

@Composable
private fun PreviewCommentItem(
    payload: DanmakuPayload.Comment,
    cfg: DanmakuChannelConfig,
    isPaused: Boolean,
) {
    val (container, content) = resolvePreviewColors(DanmakuSourceType.COMMENTS, cfg)
    val fontSize = (13f * cfg.fontScale.coerceIn(0.75f, 1.5f)).sp

    when (cfg.stylePreset) {
        DanmakuStylePreset.OUTLINED_TEXT -> {
            val textColor = when (cfg.colorMode) {
                DanmakuColorMode.CUSTOM -> Color(cfg.customColorArgb.toInt())
                else -> if (payload.isSelf) colorScheme.primary else Color.White
            }
            Text(
                text = payload.text,
                color = textColor,
                fontSize = fontSize,
                fontWeight = if (payload.isSelf) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = typography.bodyMedium.copy(
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.85f),
                        offset = Offset(1.5f, 1.5f),
                        blurRadius = 4f,
                    )
                ),
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        DanmakuStylePreset.TRANSLUCENT_PILL -> {
            Surface(
                shape = CircleShape,
                color = container.copy(alpha = if (isPaused) 0.96f else 0.86f),
                contentColor = content,
                border = BorderStroke(
                    width = if (payload.isSelf || isPaused) 1.2.dp else 0.8.dp,
                    color = if (payload.isSelf || isPaused) colorScheme.primary.copy(alpha = 0.72f)
                    else colorScheme.outlineVariant.copy(alpha = 0.35f),
                ),
            ) {
                Text(
                    text = payload.text,
                    fontSize = fontSize,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        DanmakuStylePreset.COMPACT_CARD -> {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = container.copy(alpha = if (isPaused) 0.96f else 0.90f),
                contentColor = content,
                border = BorderStroke(
                    width = if (isPaused) 1.2.dp else 0.8.dp,
                    color = if (isPaused) colorScheme.primary.copy(alpha = 0.7f)
                    else colorScheme.outlineVariant.copy(alpha = 0.32f),
                ),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(colorScheme.primary.copy(alpha = 0.24f)),
                    ) {
                        Text(
                            text = payload.userName.take(1),
                            style = typography.labelSmall,
                            color = colorScheme.primary,
                        )
                    }
                    Text(
                        text = "${payload.userName}: ${payload.text}",
                        fontSize = fontSize,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewTagItem(
    payload: DanmakuPayload.Tag,
    cfg: DanmakuChannelConfig,
    isPaused: Boolean,
) {
    val (container, content) = resolvePreviewColors(DanmakuSourceType.TAGS, cfg)
    val label = "#${payload.translatedTag ?: payload.rawTag}"
    val fontSize = (12.5f * cfg.fontScale.coerceIn(0.75f, 1.5f)).sp

    if (cfg.stylePreset == DanmakuStylePreset.OUTLINED_TEXT) {
        Text(
            text = label,
            color = if (payload.isBookmarked) colorScheme.tertiaryContainer else Color.White,
            fontSize = fontSize,
            maxLines = 1,
            style = typography.labelMedium.copy(
                shadow = Shadow(
                    color = Color.Black.copy(alpha = 0.85f),
                    offset = Offset(1.5f, 1.5f),
                    blurRadius = 4f,
                )
            ),
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    } else {
        Surface(
            shape = CircleShape,
            color = container.copy(alpha = if (isPaused) 0.96f else 0.86f),
            contentColor = content,
            border = BorderStroke(
                width = if (payload.isBookmarked || isPaused) 1.2.dp else 0.8.dp,
                color = if (payload.isBookmarked) colorScheme.primary.copy(alpha = 0.65f)
                else colorScheme.outlineVariant.copy(alpha = 0.30f),
            ),
        ) {
            Text(
                text = label,
                fontSize = fontSize,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun PreviewArtworkCardItem(
    payload: DanmakuPayload.ArtworkCard,
    sourceType: DanmakuSourceType,
    cfg: DanmakuChannelConfig,
    isPaused: Boolean,
) {
    val (container, content) = resolvePreviewColors(sourceType, cfg)
    val fontSize = (12f * cfg.fontScale.coerceIn(0.75f, 1.5f)).sp

    if (cfg.stylePreset == DanmakuStylePreset.OUTLINED_TEXT) {
        Surface(
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.62f),
            contentColor = Color.White,
        ) {
            Text(
                text = "${payload.badge} · ${payload.illust.title}",
                fontSize = fontSize,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    } else {
        val thumbBrush = if (sourceType == DanmakuSourceType.ARTIST_WORKS) {
            Brush.linearGradient(listOf(colorScheme.tertiary, colorScheme.primary))
        } else {
            Brush.linearGradient(listOf(colorScheme.primary, colorScheme.secondary))
        }
        Surface(
            shape = shapes.large,
            color = container.copy(alpha = if (isPaused) 0.97f else 0.90f),
            contentColor = content,
            border = BorderStroke(
                width = if (isPaused) 1.4.dp else 0.8.dp,
                color = if (isPaused) colorScheme.primary.copy(alpha = 0.78f)
                else colorScheme.outlineVariant.copy(alpha = 0.35f),
            ),
            tonalElevation = 4.dp,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(6.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(thumbBrush),
                ) {
                    Text(
                        text = payload.badge.take(1),
                        style = typography.labelMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.primary.copy(alpha = 0.16f),
                            contentColor = colorScheme.primary,
                        ) {
                            Text(
                                text = payload.badge,
                                style = typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                        Text(
                            text = "★${payload.illust.totalBookmarks}",
                            style = typography.labelSmall,
                            color = content.copy(alpha = 0.74f),
                        )
                    }
                    Text(
                        text = payload.illust.title,
                        fontSize = fontSize,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * 挂载在「外观与详情」设置页中的作品弹幕数据源与样式设置区：
 * 包含实时滚动预览条、总开关、4 类数据源快切胶囊、场景开关以及完整样式配置弹窗入口。
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
fun LazyListScope.danmakuSettingsSection(
    settings: PtiloSettings,
    onUpdateSettings: (PtiloSettings) -> Unit,
) {
    item { Spacer(Modifier.height(16.dp)) }
    item {
        Text(
            text = "作品弹幕与多源样式",
            style = typography.titleMediumEmphasized,
            color = colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        )
    }
    item {
        val danmaku = settings.artworkDetail.danmaku
        var showConfigDialog by remember { mutableStateOf(false) }
        val enabledSourceCount = DanmakuSourceType.entries.count { danmaku.channelConfig(it).enabled }
        val updateDanmaku: (DanmakuSettings) -> Unit = { next ->
            onUpdateSettings(settings.copy(artworkDetail = settings.artworkDetail.copy(danmaku = next)))
        }

        Surface(
            shape = shapes.extraLargeIncreased,
            color = colorScheme.surfaceBright,
            tonalElevation = 1.dp,
            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.24f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ExpressiveDanmakuIcon(
                        tint = if (danmaku.enabled) colorScheme.primary else colorScheme.onSurfaceVariant,
                        enabled = danmaku.enabled,
                        modifier = Modifier.size(22.dp),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text("作品弹幕数据源与样式", style = typography.titleSmallEmphasized)
                        val scenes = buildList {
                            if (danmaku.showInDetail) add("详情页")
                            if (danmaku.showInViewer) add("全屏看图")
                        }.ifEmpty { listOf("未勾选场景") }.joinToString(" / ")
                        Text(
                            text = if (danmaku.enabled) {
                                "已启用 $enabledSourceCount/${DanmakuSourceType.entries.size} 个数据源 · $scenes"
                            } else {
                                "已关闭 · 开启后可在详情页与全屏看图叠加评论、标签与作品浮卡"
                            },
                            style = typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                        )
                    }
                    PtiloDisableSelection {
                        Switch(
                            checked = danmaku.enabled,
                            onCheckedChange = { updateDanmaku(danmaku.copy(enabled = it)) },
                        )
                    }
                }

                // 实时滚动预览条（选中「自定义」区域时可直接拖拽绘制多块显示区域）
                PtiloDanmakuLivePreviewStrip(
                    danmaku = danmaku,
                    height = 148.dp,
                    editableArea = true,
                    onUpdate = updateDanmaku,
                )

                if (danmaku.displayArea == org.ptilo.core.domain.DanmakuDisplayArea.CUSTOM) {
                    DanmakuCustomRegionToolbar(
                        danmaku = danmaku,
                        onUpdate = updateDanmaku,
                    )
                }

                // 显示区域快切（含多块自定义绘制模式）
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "显示区域",
                        style = typography.labelMedium,
                        color = colorScheme.onSurfaceVariant,
                    )
                    PtiloDisableSelection {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            org.ptilo.core.domain.DanmakuDisplayArea.entries.forEach { area ->
                                FilterChip(
                                    selected = danmaku.displayArea == area,
                                    onClick = { updateDanmaku(danmaku.copy(displayArea = area)) },
                                    label = { Text(area.displayName, style = typography.labelMedium) },
                                )
                            }
                        }
                    }
                }

                // 数据源快捷独立开关
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "数据源快捷开关",
                        style = typography.labelMedium,
                        color = colorScheme.onSurfaceVariant,
                    )
                    PtiloDisableSelection {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            DanmakuSourceType.entries.forEach { source ->
                                val enabled = danmaku.channelConfig(source).enabled
                                FilterChip(
                                    selected = enabled,
                                    onClick = {
                                        updateDanmaku(danmaku.withChannel(source) { it.copy(enabled = !enabled) })
                                    },
                                    label = { Text(source.displayName, style = typography.labelMedium) },
                                    leadingIcon = if (enabled) {
                                        {
                                            Icon(
                                                painterResource(Res.drawable.check),
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp),
                                            )
                                        }
                                    } else null,
                                )
                            }
                        }
                    }
                }

                // 评论过滤与自动翻译
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "评论过滤与自动翻译",
                        style = typography.labelMedium,
                        color = colorScheme.onSurfaceVariant,
                    )
                    PtiloDisableSelection {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            FilterChip(
                                selected = danmaku.filterSpamComments,
                                onClick = {
                                    updateDanmaku(danmaku.copy(filterSpamComments = !danmaku.filterSpamComments))
                                },
                                label = { Text("过滤垃圾评论", style = typography.labelMedium) },
                                leadingIcon = if (danmaku.filterSpamComments) {
                                    {
                                        Icon(
                                            painterResource(Res.drawable.check),
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp),
                                        )
                                    }
                                } else null,
                            )
                            FilterChip(
                                selected = danmaku.filterEmptyComments,
                                onClick = {
                                    updateDanmaku(danmaku.copy(filterEmptyComments = !danmaku.filterEmptyComments))
                                },
                                label = { Text("过滤无文字内容（含图片）", style = typography.labelMedium) },
                                leadingIcon = if (danmaku.filterEmptyComments) {
                                    {
                                        Icon(
                                            painterResource(Res.drawable.check),
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp),
                                        )
                                    }
                                } else null,
                            )
                            FilterChip(
                                selected = danmaku.autoTranslateComments,
                                onClick = {
                                    updateDanmaku(danmaku.copy(autoTranslateComments = !danmaku.autoTranslateComments))
                                },
                                label = { Text("自动翻译非目标语言评论", style = typography.labelMedium) },
                                leadingIcon = if (danmaku.autoTranslateComments) {
                                    {
                                        Icon(
                                            painterResource(Res.drawable.check),
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp),
                                        )
                                    }
                                } else null,
                            )
                        }
                    }
                }

                // 场景快切与完整样式配置入口
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    PtiloDisableSelection {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            FilterChip(
                                selected = danmaku.showInDetail,
                                onClick = { updateDanmaku(danmaku.copy(showInDetail = !danmaku.showInDetail)) },
                                label = { Text("详情页", style = typography.labelSmall) },
                            )
                            FilterChip(
                                selected = danmaku.showInViewer,
                                onClick = { updateDanmaku(danmaku.copy(showInViewer = !danmaku.showInViewer)) },
                                label = { Text("全屏看图", style = typography.labelSmall) },
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    PtiloDisableSelection {
                        FilledTonalButton(
                            onClick = { showConfigDialog = true },
                            shape = CircleShape,
                        ) {
                            Icon(
                                painterResource(Res.drawable.settings),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("配置数据源与样式")
                        }
                    }
                }
            }
        }

        if (showConfigDialog) {
            PtiloDanmakuConfigDialog(
                danmaku = danmaku,
                onUpdate = updateDanmaku,
                onDismiss = { showConfigDialog = false },
            )
        }
    }
}
