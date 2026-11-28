package org.nsh07.pomodoro.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.data.TopicShape
import org.ptilo.core.domain.CardAspectMode
import org.ptilo.core.domain.FeedLayoutMode
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.check

/**
 * 画框与卡片顶部常驻实时预览舞台：
 * 直接内嵌真实的 [CardFrameLivePreview]，并支持一键切换预览「瀑布流 / 社交信息流」以及恢复默认，
 * 彻底取代原有的「打开卡片预览弹窗」。
 */
@Composable
internal fun CardsLivePreviewStage(
    settings: PtiloSettings,
    previewLayout: FeedLayoutMode,
    onPreviewLayoutChange: (FeedLayoutMode) -> Unit,
    onResetDefaults: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "实时画框预览",
                        style = typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.primary
                    )
                    Surface(shape = CircleShape, color = colorScheme.secondaryContainer) {
                        Text(
                            text = "${settings.cardCornerRadiusDp}dp · ${settings.cardAspectMode.displayName}",
                            style = typography.labelSmall,
                            color = colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                TextButton(
                    onClick = onResetDefaults,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text("恢复默认", style = typography.labelMedium)
                }
            }

            PtiloConnectedTabGroup(
                items = FeedLayoutMode.entries,
                selectedItem = previewLayout,
                label = { "预览 · ${it.displayName}" },
                onSelect = onPreviewLayoutChange,
                fillWidth = true,
                compact = true,
                modifier = Modifier.fillMaxWidth()
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(146.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(colorScheme.surfaceContainer)
                    .padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                CardFrameLivePreview(settings = settings, layout = previewLayout)
            }
        }
    }
}

/**
 * 图片裁剪比例横向露边图文轮播（Peek Carousel）：
 * 用微缩双栏画框示意 4 种裁剪比例，左右滑动或轻点立即生效。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CardAspectPeekCarousel(
    selectedMode: CardAspectMode,
    cornerRadiusDp: Int,
    onSelectMode: (CardAspectMode) -> Unit
) {
    val entries = remember {
        listOf(
            Triple(CardAspectMode.MASONRY, "瀑布流原比例", "完整保留作品原画幅，不裁剪构图"),
            Triple(CardAspectMode.SQUARE, "1:1 方形", "整齐划一的方块画廊，浏览节奏均衡"),
            Triple(CardAspectMode.PORTRAIT, "3:4 竖图", "贴合插画与立绘的竖版黄金比例"),
            Triple(CardAspectMode.LANDSCAPE, "4:3 横图", "适合场景壁纸与横向多图快速扫览")
        )
    }
    val listState = rememberLazyListState()
    val snapBehavior = rememberSnapFlingBehavior(lazyListState = listState)
    val miniRadius = (cornerRadiusDp * 0.45f).coerceIn(3f, 12f).dp

    LazyRow(
        state = listState,
        flingBehavior = snapBehavior,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(horizontal = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        items(entries, key = { it.first.name }) { (mode, title, desc) ->
            val isSelected = selectedMode == mode
            val bg by animateColorAsState(
                targetValue = if (isSelected) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
                label = "cardAspectBg"
            )
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = bg,
                border = if (isSelected) BorderStroke(2.dp, colorScheme.primary) else null,
                modifier = Modifier
                    .width(204.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .clickable { onSelectMode(mode) }
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(12.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(62.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(colorScheme.surfaceContainerLow)
                            .padding(6.dp)
                    ) {
                        val primaryGrad = Brush.linearGradient(
                            listOf(
                                if (isSelected) colorScheme.primary else colorScheme.secondary,
                                if (isSelected) colorScheme.tertiary else colorScheme.secondaryContainer
                            )
                        )
                        val secondaryGrad = Brush.linearGradient(
                            listOf(
                                colorScheme.tertiaryContainer,
                                if (isSelected) colorScheme.primary.copy(alpha = 0.72f) else colorScheme.surfaceContainerHighest
                            )
                        )
                        when (mode) {
                            CardAspectMode.MASONRY -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxSize()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                                        Box(Modifier.fillMaxWidth().weight(1.3f).clip(RoundedCornerShape(miniRadius)).background(primaryGrad))
                                        Box(Modifier.fillMaxWidth().weight(0.7f).clip(RoundedCornerShape(miniRadius)).background(secondaryGrad))
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                                        Box(Modifier.fillMaxWidth().weight(0.75f).clip(RoundedCornerShape(miniRadius)).background(secondaryGrad))
                                        Box(Modifier.fillMaxWidth().weight(1.25f).clip(RoundedCornerShape(miniRadius)).background(primaryGrad))
                                    }
                                }
                            }
                            CardAspectMode.SQUARE -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.fillMaxHeight().aspectRatio(1f).clip(RoundedCornerShape(miniRadius)).background(primaryGrad))
                                    Box(Modifier.fillMaxHeight().aspectRatio(1f).clip(RoundedCornerShape(miniRadius)).background(secondaryGrad))
                                }
                            }
                            CardAspectMode.PORTRAIT -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.fillMaxHeight().aspectRatio(0.75f).clip(RoundedCornerShape(miniRadius)).background(primaryGrad))
                                    Box(Modifier.fillMaxHeight().aspectRatio(0.75f).clip(RoundedCornerShape(miniRadius)).background(secondaryGrad))
                                    Box(Modifier.fillMaxHeight().aspectRatio(0.75f).clip(RoundedCornerShape(miniRadius)).background(primaryGrad))
                                }
                            }
                            CardAspectMode.LANDSCAPE -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.fillMaxHeight(0.86f).aspectRatio(1.33f).clip(RoundedCornerShape(miniRadius)).background(primaryGrad))
                                    Box(Modifier.fillMaxHeight(0.86f).aspectRatio(1.33f).clip(RoundedCornerShape(miniRadius)).background(secondaryGrad))
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = title,
                            style = typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) colorScheme.onPrimaryContainer else colorScheme.onSurface,
                            maxLines = 1
                        )
                        if (isSelected) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(TopicShape.COOKIE_9_SIDED.toShape())
                                    .background(colorScheme.primary)
                            ) {
                                Icon(
                                    painterResource(Res.drawable.check),
                                    contentDescription = null,
                                    tint = colorScheme.onPrimary,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = desc,
                        style = typography.labelSmall,
                        color = if (isSelected) colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
