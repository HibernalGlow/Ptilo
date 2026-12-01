package org.nsh07.pomodoro.ui.danmaku

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.nsh07.pomodoro.ui.PtiloAsyncImage
import org.nsh07.pomodoro.ui.PtiloAuthorAvatar
import org.ptilo.core.domain.DanmakuChannelConfig
import org.ptilo.core.domain.DanmakuColorMode
import org.ptilo.core.domain.DanmakuSettings
import org.ptilo.core.domain.DanmakuSourceType
import org.ptilo.core.domain.DanmakuStylePreset
import org.ptilo.core.domain.PtiloSettings

@Composable
fun PtiloDanmakuOverlay(
    controller: PtiloDanmakuController,
    settings: PtiloSettings,
    isViewerScene: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val danmaku = controller.settings
    val sceneEnabled = danmaku.enabled && if (isViewerScene) danmaku.showInViewer else danmaku.showInDetail
    if (!sceneEnabled) return

    val density = LocalDensity.current.density
    val isActive = org.nsh07.pomodoro.ui.workspace.LocalWorkspaceActive.current

    LaunchedEffect(controller, sceneEnabled, isActive) {
        if (!isActive) return@LaunchedEffect
        var lastFrameNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastFrameNanos != 0L) {
                    val delta = frameNanos - lastFrameNanos
                    controller.stepFrame(delta)
                }
                lastFrameNanos = frameNanos
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { size ->
                controller.scheduler.updateViewport(
                    widthPx = size.width.toFloat(),
                    heightPx = size.height.toFloat(),
                    density = density,
                )
            }
    ) {
        val entries = controller.activeItems
        for (entry in entries) {
            key(entry.item.id) {
                DanmakuItemNode(
                    entry = entry,
                    danmakuSettings = danmaku,
                    ptiloSettings = settings,
                    onMeasureWidth = { widthPx ->
                        controller.scheduler.registerMeasuredWidth(entry.item.id, widthPx)
                    },
                    onPausedChange = { paused ->
                        controller.scheduler.setItemPaused(entry.item.id, paused)
                    },
                    onClick = {
                        when (val payload = entry.item.payload) {
                            is DanmakuPayload.Comment -> controller.dispatchAction(DanmakuAction.OpenComment(payload.commentId))
                            is DanmakuPayload.Tag -> controller.dispatchAction(DanmakuAction.SearchTag(payload.rawTag))
                            is DanmakuPayload.ArtworkCard -> controller.dispatchAction(DanmakuAction.OpenArtwork(payload.illust))
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun DanmakuItemNode(
    entry: ActiveDanmaku,
    danmakuSettings: DanmakuSettings,
    ptiloSettings: PtiloSettings,
    onMeasureWidth: (Float) -> Unit,
    onPausedChange: (Boolean) -> Unit,
    onClick: () -> Unit,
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
                    },
                    onTap = { onClick() }
                )
            }
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .drawWithContent {
                if (entry.regionRightPx.isFinite()) {
                    val clipLeft = (entry.regionLeftPx - entry.xPx).coerceAtLeast(0f)
                    val clipRight = (entry.regionRightPx - entry.xPx).coerceAtMost(size.width)
                    if (clipRight > clipLeft) {
                        clipRect(left = clipLeft, right = clipRight) {
                            this@drawWithContent.drawContent()
                        }
                    }
                } else {
                    drawContent()
                }
            }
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
            is DanmakuPayload.Comment -> CommentDanmakuContent(
                payload = payload,
                cfg = cfg,
                ptiloSettings = ptiloSettings,
                isPaused = entry.isPaused,
            )
            is DanmakuPayload.Tag -> TagDanmakuContent(
                payload = payload,
                cfg = cfg,
                isPaused = entry.isPaused,
            )
            is DanmakuPayload.ArtworkCard -> ArtworkCardDanmakuContent(
                payload = payload,
                sourceType = entry.item.sourceType,
                cfg = cfg,
                ptiloSettings = ptiloSettings,
                isPaused = entry.isPaused,
            )
        }
    }
}

@Composable
private fun resolveSourceColors(
    sourceType: DanmakuSourceType,
    cfg: DanmakuChannelConfig,
): Pair<Color, Color> {
    return when (cfg.colorMode) {
        DanmakuColorMode.THEME -> colorScheme.surfaceContainerHigh to colorScheme.onSurface
        DanmakuColorMode.SOURCE_ACCENT -> when (sourceType) {
            DanmakuSourceType.COMMENTS -> colorScheme.surfaceContainerHigh to colorScheme.onSurface
            DanmakuSourceType.TAGS -> colorScheme.secondaryContainer to colorScheme.onSecondaryContainer
            DanmakuSourceType.ARTIST_WORKS -> colorScheme.tertiaryContainer to colorScheme.onTertiaryContainer
            DanmakuSourceType.RELATED_WORKS -> colorScheme.primaryContainer to colorScheme.onPrimaryContainer
        }
        DanmakuColorMode.CUSTOM -> {
            val custom = Color(cfg.customColorArgb.toInt())
            colorScheme.surfaceContainerHigh to custom
        }
    }
}

@Composable
private fun CommentDanmakuContent(
    payload: DanmakuPayload.Comment,
    cfg: DanmakuChannelConfig,
    ptiloSettings: PtiloSettings,
    isPaused: Boolean,
) {
    val (container, content) = resolveSourceColors(DanmakuSourceType.COMMENTS, cfg)
    val fontSize = (13f * cfg.fontScale.coerceIn(0.75f, 1.6f)).sp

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
                modifier = Modifier.widthIn(max = 360.dp).padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        DanmakuStylePreset.TRANSLUCENT_PILL -> {
            Surface(
                shape = CircleShape,
                color = container.copy(alpha = if (isPaused) 0.96f else 0.84f),
                contentColor = content,
                border = BorderStroke(
                    width = if (payload.isSelf || isPaused) 1.2.dp else 0.8.dp,
                    color = if (payload.isSelf || isPaused) colorScheme.primary.copy(alpha = 0.72f)
                    else colorScheme.outlineVariant.copy(alpha = 0.35f),
                ),
                tonalElevation = 2.dp,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = payload.text,
                        fontSize = fontSize,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 320.dp),
                    )
                }
            }
        }
        DanmakuStylePreset.COMPACT_CARD -> {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = container.copy(alpha = if (isPaused) 0.96f else 0.88f),
                contentColor = content,
                border = BorderStroke(
                    width = if (isPaused) 1.2.dp else 0.8.dp,
                    color = if (isPaused) colorScheme.primary.copy(alpha = 0.7f)
                    else colorScheme.outlineVariant.copy(alpha = 0.32f),
                ),
                tonalElevation = 3.dp,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    PtiloAuthorAvatar(
                        avatarUrl = payload.avatarUrl.orEmpty(),
                        authorName = payload.userName,
                        settings = ptiloSettings,
                        size = 20.dp,
                    )
                    Text(
                        text = "${payload.userName}: ${payload.text}",
                        fontSize = fontSize,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 320.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun TagDanmakuContent(
    payload: DanmakuPayload.Tag,
    cfg: DanmakuChannelConfig,
    isPaused: Boolean,
) {
    val (container, content) = resolveSourceColors(DanmakuSourceType.TAGS, cfg)
    val label = buildString {
        append('#')
        append(payload.translatedTag ?: payload.rawTag)
    }
    val fontSize = (12.5f * cfg.fontScale.coerceIn(0.75f, 1.6f)).sp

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
            color = container.copy(alpha = if (isPaused) 0.96f else 0.85f),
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
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 200.dp).padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun ArtworkCardDanmakuContent(
    payload: DanmakuPayload.ArtworkCard,
    sourceType: DanmakuSourceType,
    cfg: DanmakuChannelConfig,
    ptiloSettings: PtiloSettings,
    isPaused: Boolean,
) {
    val (container, content) = resolveSourceColors(sourceType, cfg)
    val fontSize = (12f * cfg.fontScale.coerceIn(0.75f, 1.5f)).sp

    if (cfg.stylePreset == DanmakuStylePreset.OUTLINED_TEXT) {
        Surface(
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.62f),
            contentColor = Color.White,
        ) {
            Text(
                text = "${payload.badge} · ${payload.illust.title.ifBlank { "#${payload.illust.id}" }}",
                fontSize = fontSize,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 220.dp).padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    } else {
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
            shadowElevation = if (isPaused) 6.dp else 2.dp,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(6.dp).widthIn(max = 220.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                ) {
                    PtiloAsyncImage(
                        url = payload.illust.previewUrl,
                        settings = ptiloSettings,
                        contentDescription = payload.illust.title,
                        contentScale = ContentScale.Crop,
                        showProgress = false,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f, fill = false),
                ) {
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
                        if (payload.illust.totalBookmarks > 0) {
                            Text(
                                text = "★${payload.illust.totalBookmarks}",
                                style = typography.labelSmall,
                                color = content.copy(alpha = 0.72f),
                                maxLines = 1,
                            )
                        }
                    }
                    Text(
                        text = payload.illust.title.ifBlank { "#${payload.illust.id}" },
                        fontSize = fontSize,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** 轻量级 MD3E 弹幕图标（两条错位圆角胶囊条），跨平台零图标资源依赖。 */
@Composable
fun ExpressiveDanmakuIcon(
    tint: Color,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = (w * 0.11f).coerceAtLeast(1.4f), cap = StrokeCap.Round)
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.10f, h * 0.16f),
            size = Size(w * 0.80f, h * 0.68f),
            cornerRadius = CornerRadius(w * 0.18f, w * 0.18f),
            style = stroke,
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.24f, h * 0.40f),
            end = Offset(w * 0.66f, h * 0.40f),
            strokeWidth = (w * 0.11f).coerceAtLeast(1.4f),
            cap = StrokeCap.Round,
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.36f, h * 0.60f),
            end = Offset(w * 0.76f, h * 0.60f),
            strokeWidth = (w * 0.11f).coerceAtLeast(1.4f),
            cap = StrokeCap.Round,
        )
        if (!enabled) {
            drawLine(
                color = tint,
                start = Offset(w * 0.16f, h * 0.84f),
                end = Offset(w * 0.84f, h * 0.16f),
                strokeWidth = (w * 0.12f).coerceAtLeast(1.5f),
                cap = StrokeCap.Round,
            )
        }
    }
}
