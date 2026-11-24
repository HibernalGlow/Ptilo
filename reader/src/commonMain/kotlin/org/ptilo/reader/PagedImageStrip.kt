package org.ptilo.reader

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.absoluteValue

/** Focused page width as a fraction of the viewport; the rest peeks symmetrically on both sides. */
const val FOCUSED_PAGE_FRACTION = 0.80f

/**
 * Material 3 Expressive 居中多图轮播条：
 * 使用 [HorizontalPager] + [PageSize.Fixed] + 对称 [contentPadding]，确保当前聚焦页始终在视口水平正中，
 * 第一页、中间页与最后一页两侧空间完全对称，两侧自然露出相邻卡片并配合焦点缩放与透明度渐变（0.94x ~ 1.0x）。
 * 同时支持原生滑动、点击快速聚焦、以及低门槛轻拨翻页助推。
 */
@Composable
internal fun PagedImageStrip(
    pages: List<ReaderPage>,
    onOpen: (index: Int) -> Unit,
    modifier: Modifier = Modifier,
    initialPage: Int = 0,
    contentDescription: (index: Int) -> String = { "" },
    onCurrentPageChange: (Int) -> Unit = {},
    itemShape: Shape = RoundedCornerShape(28.dp),
    itemBackground: Color = Color.Transparent,
    itemSpacing: Dp = 10.dp,
    showPageDots: Boolean = true,
    image: @Composable (index: Int, modifier: Modifier) -> Unit,
) {
    if (pages.isEmpty()) return

    val scope = rememberCoroutineScope()
    val motion = motionScheme
    val density = LocalDensity.current
    val startPage = initialPage.coerceIn(pages.indices)
    val pagerState = rememberPagerState(
        initialPage = startPage,
        pageCount = { pages.size }
    )
    var focusedPage by remember(startPage) { mutableIntStateOf(startPage) }

    LaunchedEffect(startPage) {
        if (pagerState.currentPage != startPage && !pagerState.isScrollInProgress) {
            pagerState.scrollToPage(startPage)
            focusedPage = startPage
        }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collect { page ->
                focusedPage = page
                onCurrentPageChange(page)
            }
    }

    val resolvedCardBg = if (itemBackground == Color.Transparent) {
        colorScheme.surfaceContainerHigh.copy(alpha = 0.55f)
    } else {
        itemBackground
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            // 低门槛轻拨助推：水平轻滑超过 22dp（且为水平主导）若底层轮播未切页，自动平滑切到上一/下一张
            .pointerInput(pages.size) {
                if (pages.size <= 1) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startItem = pagerState.currentPage
                    var totalDx = 0f
                    var totalDy = 0f
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Final)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        val delta = change.positionChange()
                        totalDx += delta.x
                        totalDy += delta.y
                    }
                    val dxDp = totalDx / density.density
                    val dyDp = totalDy / density.density
                    if (abs(dxDp) >= 22f && abs(dxDp) > abs(dyDp) * 1.1f && pagerState.currentPage == startItem) {
                        val nextPage = if (dxDp < 0f) {
                            (startItem + 1).coerceAtMost(pages.lastIndex)
                        } else {
                            (startItem - 1).coerceAtLeast(0)
                        }
                        if (nextPage != startItem) {
                            scope.launch {
                                pagerState.animateScrollToPage(
                                    page = nextPage,
                                    animationSpec = motion.defaultSpatialSpec()
                                )
                                focusedPage = nextPage
                                onCurrentPageChange(nextPage)
                            }
                        }
                    }
                }
            }
    ) {
        val focusedWidth = if (pages.size == 1) {
            maxWidth
        } else {
            (maxWidth * FOCUSED_PAGE_FRACTION).coerceAtLeast(180.dp)
        }
        val horizontalPadding = if (pages.size == 1) {
            0.dp
        } else {
            ((maxWidth - focusedWidth) / 2f).coerceAtLeast(0.dp)
        }

        Box(modifier = Modifier.fillMaxSize()) {
            HorizontalPager(
                state = pagerState,
                pageSize = PageSize.Fixed(focusedWidth),
                contentPadding = PaddingValues(horizontal = horizontalPadding),
                pageSpacing = itemSpacing,
                modifier = Modifier.fillMaxSize()
            ) { pageIndex ->
                val pageOffset = ((pagerState.currentPage - pageIndex) + pagerState.currentPageOffsetFraction)
                    .absoluteValue
                    .coerceIn(0f, 1f)
                val scale = 0.94f + 0.06f * (1f - pageOffset)
                val alpha = 0.82f + 0.18f * (1f - pageOffset)
                val desc = contentDescription(pageIndex)
                val isFocused = pageIndex == focusedPage

                Surface(
                    shape = itemShape,
                    color = resolvedCardBg,
                    border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.28f)),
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
                            onClickLabel = if (isFocused) "查看大图" else "聚焦第 ${pageIndex + 1} 张"
                        ) {
                            if (isFocused) {
                                onOpen(pageIndex)
                            } else {
                                scope.launch {
                                    pagerState.animateScrollToPage(
                                        page = pageIndex,
                                        animationSpec = motion.defaultSpatialSpec()
                                    )
                                    focusedPage = pageIndex
                                    onCurrentPageChange(pageIndex)
                                }
                            }
                        }
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        image(pageIndex, Modifier.fillMaxSize())
                    }
                }
            }

            if (showPageDots && pages.size > 1) {
                PageDots(
                    current = focusedPage,
                    count = pages.size,
                    onSelect = { index ->
                        scope.launch {
                            pagerState.animateScrollToPage(
                                page = index,
                                animationSpec = motion.defaultSpatialSpec()
                            )
                            focusedPage = index
                            onCurrentPageChange(index)
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 20.dp, bottom = 12.dp)
                )
            }
        }
    }
}

/** Page progress dots. Active page is a filled primary dot; others are faint. */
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
                            .then(if (onSelect != null) Modifier.clickable { onSelect(index) } else Modifier),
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
