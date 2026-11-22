package org.nsh07.pomodoro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.absoluteValue
import kotlinx.coroutines.launch

/** 聚焦页宽度占可视宽度的比例；左右各留出约 8% 给相邻页露边。 */
internal const val FOCUSED_PAGE_FRACTION = 0.84f

/**
 * Material 3 Expressive 多图浏览条：
 * - 聚焦页占 84% 宽度，左右各留约 8% 让相邻图片露出边缘，不再是单张独占；
 * - 点击露边的相邻页只聚焦该页；再点已聚焦页才打开大图查看器，避免一次点击同时完成两步；
 * - 左下角以圆点指示当前页与图片总数，不再显示右下角“查看大图”提示按钮。
 */
@Composable
internal fun ExpressiveMediaCarousel(
    urls: List<String>,
    contentDescription: (index: Int) -> String = { "" },
    onOpen: (index: Int) -> Unit,
    onCurrentPageChange: (Int) -> Unit = {},
    modifier: Modifier = Modifier,
    initialPage: Int = 0,
    itemShape: Shape = shapes.largeIncreased,
    itemBackground: Color = Color.Transparent,
    itemSpacing: Dp = 8.dp,
    image: @Composable (index: Int, modifier: Modifier) -> Unit
) {
    if (urls.isEmpty()) return

    val scope = rememberCoroutineScope()
    val motion = motionScheme
    val startPage = initialPage.coerceIn(urls.indices)
    val pagerState = rememberPagerState(initialPage = startPage) { urls.size }
    // `currentPage` can change mid-gesture or at a pager boundary; using it to decide
    // "is this the focused page" makes tapping the right peek open the viewer early.
    // Track focus explicitly instead, and only adopt settled pages (swipes or our own
    // focus animation) as the new focused page.
    var focusedPage by remember(startPage) { mutableIntStateOf(startPage) }

    LaunchedEffect(pagerState.settledPage) {
        focusedPage = pagerState.settledPage
        // Only report the settled page: reporting mid-gesture currentPage can make the
        // parent change initialPage and recreate the pager while a tap is being handled.
        onCurrentPageChange(pagerState.settledPage)
    }

    BoxWithConstraints(modifier = modifier) {
        val focusedWidth = (maxWidth * FOCUSED_PAGE_FRACTION).coerceAtLeast(160.dp)
        val peekPadding = ((maxWidth - focusedWidth) / 2f).coerceAtLeast(0.dp)

        Box(modifier = Modifier.fillMaxSize()) {
            HorizontalPager(
                state = pagerState,
                contentPadding = PaddingValues(horizontal = peekPadding),
                pageSpacing = itemSpacing,
                modifier = Modifier.fillMaxSize()
            ) { pageIndex ->
                val pageOffset = ((pagerState.currentPage - pageIndex) + pagerState.currentPageOffsetFraction)
                    .absoluteValue
                    .coerceIn(0f, 1f)
                val scale = 0.94f + 0.06f * (1f - pageOffset)
                val alpha = 0.72f + 0.28f * (1f - pageOffset)
                val desc = contentDescription(pageIndex)

                Surface(
                    shape = itemShape,
                    color = itemBackground,
                    border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.20f)),
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            this.alpha = alpha
                        }
                        .clip(itemShape)
                        .testTag("media_carousel_page_$pageIndex")
                        .semantics { if (desc.isNotBlank()) this.contentDescription = desc }
                        .clickable(
                            role = Role.Button,
                            onClickLabel = if (pageIndex == focusedPage) "查看大图" else "聚焦第 ${pageIndex + 1} 张"
                        ) {
                            if (pageIndex == focusedPage) {
                                onOpen(pageIndex)
                            } else {
                                scope.launch {
                                    pagerState.animateScrollToPage(
                                        page = pageIndex,
                                        animationSpec = motion.defaultSpatialSpec()
                                    )
                                    focusedPage = pageIndex
                                }
                            }
                        }
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        image(pageIndex, Modifier.fillMaxSize())
                    }
                }
            }

            if (urls.size > 1) {
                PageDots(
                    current = focusedPage,
                    count = urls.size,
                    onSelect = { index ->
                        scope.launch {
                            pagerState.animateScrollToPage(
                                page = index,
                                animationSpec = motion.defaultSpatialSpec()
                            )
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 12.dp, bottom = 12.dp)
                )
            }
        }
    }
}

/**
 * 图片数量进度点：当前页使用主色实心圆，其余页为低透明度小圆。
 * 点击圆点直接切到对应页；超过 10 页时改为紧凑的“当前页 / 总数”文本，避免圆点溢出。
 */
@Composable
internal fun PageDots(
    current: Int,
    count: Int,
    modifier: Modifier = Modifier,
    onSelect: ((Int) -> Unit)? = null
) {
    val description = "第 ${current + 1} 张，共 $count 张"
    Surface(
        modifier = modifier.semantics { contentDescription = description },
        shape = CircleShape,
        color = colorScheme.surfaceContainerHighest.copy(alpha = 0.85f),
        border = BorderStroke(0.5.dp, colorScheme.outlineVariant.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (count <= 10) {
                repeat(count) { index ->
                    val active = index == current
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .then(
                                if (onSelect != null) {
                                    Modifier.clickable { onSelect(index) }
                                } else Modifier
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (active) 6.dp else 5.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) colorScheme.primary
                                    else colorScheme.onSurfaceVariant.copy(alpha = 0.42f)
                                )
                        )
                    }
                }
            } else {
                Text(
                    text = "${current + 1} / $count",
                    style = typography.labelSmall,
                    color = colorScheme.onSurface,
                    modifier = if (onSelect != null) {
                        Modifier.clickable { onSelect((current + 1) % count) }
                    } else Modifier
                )
            }
        }
    }
}
