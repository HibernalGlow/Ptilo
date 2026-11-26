package org.nsh07.pomodoro.ui.workspace

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.PtiloAsyncImage
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.mobile_text
import tomato.shared.generated.resources.play
import tomato.shared.generated.resources.recommend
import tomato.shared.generated.resources.search
import tomato.shared.generated.resources.settings
import tomato.shared.generated.resources.view_day

/**
 * 展开气泡栏中的单个工作区气泡：头像 + 类型/数量角标。
 * 关闭操作统一通过拖拽气泡到删除区完成。
 */
@Composable
internal fun BubbleItemTile(
    workspace: ArtistWorkspace,
    settings: PtiloSettings,
    selected: Boolean,
    showInstanceBadge: Boolean,
    onClick: () -> Unit
) {
    Box(modifier = Modifier.size(46.dp)) {
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .clickable(onClick = onClick)
                .semantics { contentDescription = "${workspace.displayTitle} 工作区 ${workspace.workspaceId}" }
        ) {
            BubbleAvatarImage(workspace = workspace, settings = settings, selected = selected, sizeDp = 42.dp)
        }

        if (workspace.kind == WorkspaceKind.NOVEL) {
            Surface(
                shape = CircleShape,
                color = colorScheme.tertiary,
                contentColor = colorScheme.onTertiary,
                modifier = Modifier.align(Alignment.BottomEnd)
            ) {
                Text(
                    text = "${(workspace.novelProgress * 100).toInt().coerceIn(0, 100)}%",
                    style = typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        } else if (workspace.kind == WorkspaceKind.NOVEL_SERIES) {
            Surface(
                shape = CircleShape,
                color = colorScheme.primary,
                contentColor = colorScheme.onPrimary,
                modifier = Modifier.align(Alignment.BottomEnd)
            ) {
                Text(
                    text = if (workspace.novelSeriesChapterCount > 0) "${workspace.novelSeriesChapterCount}章" else "系",
                    style = typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        } else if (workspace.kind == WorkspaceKind.SPECIAL_PANEL) {
            Surface(
                shape = CircleShape,
                color = colorScheme.secondary,
                contentColor = colorScheme.onSecondary,
                modifier = Modifier.align(Alignment.BottomEnd)
            ) {
                Text(
                    text = if (showInstanceBadge) workspace.workspaceId.removePrefix("ws-") else "特",
                    style = typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        } else if (workspace.artworkTabs.isNotEmpty()) {
            Surface(
                shape = CircleShape,
                color = colorScheme.tertiary,
                contentColor = colorScheme.onTertiary,
                modifier = Modifier.align(Alignment.BottomEnd)
            ) {
                Text(
                    text = "${workspace.artworkTabs.size}",
                    style = typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        } else if (showInstanceBadge) {
            Surface(
                shape = CircleShape,
                color = colorScheme.secondaryContainer,
                contentColor = colorScheme.onSecondaryContainer,
                modifier = Modifier.align(Alignment.BottomEnd)
            ) {
                Text(
                    text = workspace.workspaceId.removePrefix("ws-"),
                    style = typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }
    }
}

@Composable
internal fun BubbleAvatarImage(
    workspace: ArtistWorkspace,
    settings: PtiloSettings,
    selected: Boolean,
    sizeDp: Dp
) {
    val isNovel = workspace.kind == WorkspaceKind.NOVEL
    val isNovelSeries = workspace.kind == WorkspaceKind.NOVEL_SERIES
    val isSpecial = workspace.kind == WorkspaceKind.SPECIAL_PANEL
    val cornerRadius by animateDpAsState(
        targetValue = when {
            isNovel -> 10.dp
            isNovelSeries -> 12.dp
            selected -> 14.dp
            else -> sizeDp / 2
        }
    )
    val shape = if (isSpecial) {
        RoundedCornerShape(
            topStart = sizeDp * 0.38f,
            topEnd = sizeDp * 0.16f,
            bottomStart = sizeDp * 0.16f,
            bottomEnd = sizeDp * 0.38f
        )
    } else {
        RoundedCornerShape(cornerRadius)
    }
    val borderColor by animateColorAsState(
        targetValue = when {
            selected && isNovel -> colorScheme.tertiary
            selected && isNovelSeries -> colorScheme.primary
            selected && isSpecial -> colorScheme.secondary
            selected -> colorScheme.primary
            else -> colorScheme.surfaceContainerLowest
        }
    )
    val trackColor = colorScheme.tertiary.copy(alpha = 0.22f)
    val progressColor = colorScheme.tertiary

    Box(modifier = Modifier.size(sizeDp).alpha(if (workspace.dormant) 0.58f else 1f)) {
        Surface(
            shape = shape,
            color = when {
                isNovel -> colorScheme.tertiaryContainer
                isNovelSeries -> colorScheme.primaryContainer
                isSpecial -> colorScheme.secondaryContainer
                else -> colorScheme.primaryContainer
            },
            border = BorderStroke(if (selected) 2.5.dp else 1.5.dp, borderColor),
            modifier = Modifier.fillMaxSize()
        ) {
            if (isSpecial) {
                val iconRes = when (workspace.specialPanelKind) {
                    SpecialPanelKind.RECOMMENDED_ARTISTS -> Res.drawable.recommend
                    SpecialPanelKind.QUICK_REVIEW -> Res.drawable.play
                    SpecialPanelKind.SEARCH -> Res.drawable.search
                    SpecialPanelKind.LOCAL_RANKING -> Res.drawable.view_day
                    SpecialPanelKind.SETTINGS -> Res.drawable.settings
                    null -> Res.drawable.recommend
                }
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = workspace.displayTitle,
                        tint = colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(sizeDp * 0.5f)
                    )
                }
            } else if (isNovel || isNovelSeries) {
                val cover = if (isNovelSeries) workspace.novelSeriesCoverUrl else workspace.novelCoverUrl
                if (cover.isNotBlank()) {
                    PtiloAsyncImage(
                        url = cover,
                        settings = settings,
                        contentDescription = workspace.displayTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().clip(shape)
                    )
                } else {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            painter = painterResource(Res.drawable.mobile_text),
                            contentDescription = workspace.displayTitle,
                            tint = if (isNovelSeries) colorScheme.onPrimaryContainer else colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(sizeDp * 0.48f)
                        )
                    }
                }
            } else if (workspace.avatarUrl.isNotBlank()) {
                PtiloAsyncImage(
                    url = workspace.avatarUrl,
                    settings = settings,
                    contentDescription = workspace.artistName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(shape)
                )
            } else {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Text(
                        text = workspace.artistName.take(2).ifBlank { "P" },
                        style = typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        if (isNovel) {
            val pct = workspace.novelProgress.coerceIn(0f, 1f)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeWidth = 2.5.dp.toPx()
                val inset = strokeWidth / 2f
                val w = size.width - strokeWidth
                val h = size.height - strokeWidth
                val r = 10.dp.toPx()
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(inset, inset),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(r, r),
                    style = Stroke(width = strokeWidth)
                )
                if (pct > 0.005f) {
                    drawArc(
                        color = progressColor,
                        startAngle = -90f,
                        sweepAngle = 360f * pct,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = Size(w, h),
                        style = Stroke(width = strokeWidth)
                    )
                }
            }
        }
    }
}
