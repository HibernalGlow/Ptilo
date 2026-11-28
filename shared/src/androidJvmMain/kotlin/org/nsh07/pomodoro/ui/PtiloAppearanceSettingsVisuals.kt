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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.data.TopicShape
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.check

/**
 * 外观与详情顶部常驻实时预览舞台：
 * 实时反映作品详情展开方式（左右侧栏停靠/悬浮/宽度、悬浮居中、圆顶展开）、界面语言与 Expressive 形状动效。
 */
@Composable
internal fun AppearanceLivePreviewStage(
    settings: PtiloSettings,
    appLanguage: String,
    modifier: Modifier = Modifier
) {
    val heroDecorShape = rememberRoleMorphShape(ExpressiveShapeRole.HERO_DECOR, groupKey = "appearance_stage", index = 0)
    val langLabel = when {
        appLanguage.equals("en", ignoreCase = true) -> "English"
        appLanguage.equals("ja", ignoreCase = true) -> "日本語"
        else -> "简体中文"
    }
    val sidebarFraction = ((settings.detailSidebarWidthDp - DETAIL_SIDEBAR_MIN_WIDTH_DP).toFloat() /
        (DETAIL_SIDEBAR_MAX_WIDTH_DP - DETAIL_SIDEBAR_MIN_WIDTH_DP).coerceAtLeast(1))
        .coerceIn(0f, 1f)
        .let { 0.30f + it * 0.24f }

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
                Text(
                    text = "实时详情与形状预览",
                    style = typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.primary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = CircleShape, color = colorScheme.secondaryContainer) {
                        Text(
                            text = "${settings.detailPresentationStyle.displayName} · $langLabel",
                            style = typography.labelSmall,
                            color = colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(heroDecorShape)
                            .background(colorScheme.tertiaryContainer)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(98.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(colorScheme.surfaceContainer)
                    .padding(8.dp)
            ) {
                // 底层微缩画廊网格
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    repeat(3) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(10.dp))
                                .background(colorScheme.surfaceContainerHigh)
                        )
                    }
                }

                // 实时详情面板叠加层
                when (settings.detailPresentationStyle) {
                    DetailPresentationStyle.SIDE_PANEL -> {
                        val isLeft = settings.detailSidebarSide == DetailSidebarSide.LEFT
                        val panelShape = RoundedCornerShape(12.dp)
                        Surface(
                            shape = panelShape,
                            color = colorScheme.primaryContainer,
                            shadowElevation = if (settings.detailSidebarPinned) 0.dp else 4.dp,
                            border = if (settings.detailSidebarPinned) null else BorderStroke(1.5.dp, colorScheme.primary),
                            modifier = Modifier
                                .align(if (isLeft) Alignment.CenterStart else Alignment.CenterEnd)
                                .fillMaxHeight()
                                .fillMaxWidth(sidebarFraction)
                        ) {
                            Column(
                                verticalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxSize().padding(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(colorScheme.primary.copy(alpha = 0.72f))
                                )
                                Text(
                                    text = if (settings.detailSidebarPinned) "停靠 ${settings.detailSidebarWidthDp}dp" else "悬浮覆盖",
                                    fontSize = 8.sp,
                                    lineHeight = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        }
                    }

                    DetailPresentationStyle.FLOATING_CENTER -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colorScheme.primaryContainer,
                            shadowElevation = 4.dp,
                            border = BorderStroke(1.5.dp, colorScheme.primary),
                            modifier = Modifier
                                .align(Alignment.Center)
                                .fillMaxWidth(0.64f)
                                .fillMaxHeight(0.84f)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxSize().padding(7.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1.1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(colorScheme.primary.copy(alpha = 0.76f))
                                )
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.weight(0.9f).fillMaxHeight()
                                ) {
                                    Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(colorScheme.onPrimaryContainer.copy(alpha = 0.55f)))
                                    Box(Modifier.fillMaxWidth(0.7f).height(6.dp).clip(CircleShape).background(colorScheme.onPrimaryContainer.copy(alpha = 0.35f)))
                                }
                            }
                        }
                    }

                    DetailPresentationStyle.DOME_SHEET -> {
                        Surface(
                            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 8.dp, bottomEnd = 8.dp),
                            color = colorScheme.primaryContainer,
                            border = BorderStroke(1.5.dp, colorScheme.primary),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth(0.92f)
                                .fillMaxHeight(0.72f)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Box(Modifier.width(28.dp).height(3.dp).clip(CircleShape).background(colorScheme.onPrimaryContainer.copy(alpha = 0.45f)))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colorScheme.primary.copy(alpha = 0.72f))
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 作品详情展开方式横向露边图文轮播（Peek Carousel）
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DetailStylePeekCarousel(
    selectedStyle: DetailPresentationStyle,
    onSelectStyle: (DetailPresentationStyle) -> Unit
) {
    val items = remember {
        listOf(
            Triple(DetailPresentationStyle.SIDE_PANEL, "侧栏停靠", "宽屏与平板首选，看图同时保留主列表"),
            Triple(DetailPresentationStyle.FLOATING_CENTER, "悬浮居中", "聚焦居中大画幅弹窗，边缘轻点即退出"),
            Triple(DetailPresentationStyle.DOME_SHEET, "圆顶展开", "自底部圆弧拉起，最贴合单手下滑手势")
        )
    }
    val listState = rememberLazyListState()
    val snapBehavior = rememberSnapFlingBehavior(lazyListState = listState)

    LazyRow(
        state = listState,
        flingBehavior = snapBehavior,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(horizontal = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        items(items, key = { it.first.name }) { (style, title, desc) ->
            val isSelected = selectedStyle == style
            val bg by animateColorAsState(
                targetValue = if (isSelected) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
                label = "detailStyleBg"
            )
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = bg,
                border = if (isSelected) BorderStroke(2.dp, colorScheme.primary) else null,
                modifier = Modifier
                    .width(206.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .clickable { onSelectStyle(style) }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(12.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(colorScheme.surfaceContainerLow)
                            .padding(6.dp)
                    ) {
                        val accent = if (isSelected) colorScheme.primary else colorScheme.secondary
                        when (style) {
                            DetailPresentationStyle.SIDE_PANEL -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxSize()) {
                                    Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(7.dp)).background(colorScheme.surfaceContainerHighest))
                                    Box(Modifier.weight(0.78f).fillMaxHeight().clip(RoundedCornerShape(7.dp)).background(accent))
                                }
                            }
                            DetailPresentationStyle.FLOATING_CENTER -> {
                                Box(
                                    Modifier
                                        .align(Alignment.Center)
                                        .fillMaxWidth(0.68f)
                                        .fillMaxHeight(0.84f)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(accent)
                                )
                            }
                            DetailPresentationStyle.DOME_SHEET -> {
                                Box(
                                    Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth(0.9f)
                                        .fillMaxHeight(0.72f)
                                        .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                                        .background(accent)
                                )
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
