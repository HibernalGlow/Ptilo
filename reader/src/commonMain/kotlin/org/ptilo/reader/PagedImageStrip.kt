package org.ptilo.reader

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.CarouselDefaults
import androidx.compose.material3.carousel.HorizontalCenteredHeroCarousel
import androidx.compose.material3.carousel.rememberCarouselState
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

/** Focused page width as a fraction of the viewport; the rest peeks on both sides. */
const val FOCUSED_PAGE_FRACTION = 0.84f

/**
 * Material 3 Expressive Centered Hero Carousel:
 * 主图居中占大画幅并带 28.dp 大圆角遮罩（maskClip），左右相邻页以紧凑间距（8.dp）缩成窄圆角胶囊露边，
 * 滑动时按 M3E 弹簧物理特性平滑伸缩形变；并降低单页切换门槛，轻轻一拨即可翻页。
 */
@OptIn(ExperimentalMaterial3Api::class)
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
    itemSpacing: Dp = 8.dp,
    image: @Composable (index: Int, modifier: Modifier) -> Unit,
) {
    if (pages.isEmpty()) return

    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val startPage = initialPage.coerceIn(pages.indices)
    val carouselState = rememberCarouselState(
        initialItem = startPage,
        itemCount = { pages.size }
    )
    var focusedPage by remember(startPage) { mutableIntStateOf(startPage) }

    LaunchedEffect(startPage) {
        if (carouselState.currentItem != startPage && !carouselState.isScrollInProgress) {
            carouselState.scrollToItem(startPage)
            focusedPage = startPage
        }
    }

    LaunchedEffect(carouselState) {
        snapshotFlow { carouselState.currentItem }
            .distinctUntilChanged()
            .collect { page ->
                focusedPage = page
                onCurrentPageChange(page)
            }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            // 轻量级翻页助推：不消费底层 Carousel 拖拽，只在松手时若水平位移超过 32dp 且尚未切页则自动平滑切到上一/下一张
            .pointerInput(pages.size) {
                if (pages.size <= 1) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startItem = carouselState.currentItem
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
                    if (abs(dxDp) >= 32f && abs(dxDp) > abs(dyDp) * 1.15f && carouselState.currentItem == startItem) {
                        val nextPage = if (dxDp < 0f) {
                            (startItem + 1).coerceAtMost(pages.lastIndex)
                        } else {
                            (startItem - 1).coerceAtLeast(0)
                        }
                        if (nextPage != startItem) {
                            scope.launch {
                                carouselState.animateScrollToItem(nextPage)
                                focusedPage = nextPage
                                onCurrentPageChange(nextPage)
                            }
                        }
                    }
                }
            }
    ) {
        HorizontalCenteredHeroCarousel(
            state = carouselState,
            modifier = Modifier.fillMaxSize(),
            itemSpacing = itemSpacing,
            flingBehavior = CarouselDefaults.singleAdvanceFlingBehavior(carouselState),
            contentPadding = PaddingValues(0.dp),
        ) { pageIndex ->
            val desc = contentDescription(pageIndex)
            val isFocused = pageIndex == focusedPage

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .maskClip(itemShape)
                    .maskBorder(BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.20f)), itemShape)
                    .background(itemBackground)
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
                                carouselState.animateScrollToItem(pageIndex)
                                focusedPage = pageIndex
                                onCurrentPageChange(pageIndex)
                            }
                        }
                    }
            ) {
                image(pageIndex, Modifier.fillMaxSize())
            }
        }

        if (pages.size > 1) {
            PageDots(
                current = focusedPage,
                count = pages.size,
                onSelect = { index ->
                    scope.launch {
                        carouselState.animateScrollToItem(index)
                        focusedPage = index
                        onCurrentPageChange(index)
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 12.dp, bottom = 12.dp)
            )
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
