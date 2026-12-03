package org.ptilo.reader

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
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

/** Focused page width as a fraction of the viewport; kept for layout callers and tests. */
const val FOCUSED_PAGE_FRACTION = 0.80f

/**
 * Material 3 Expressive 居中多图轮播条：
 * - 直接采用官方 [HorizontalCenteredHeroCarousel] + [maskClip] / [maskBorder]，让相邻页自然形变为完整的胶囊/椭圆长条，而非传统 Pager 的硬截断；
 * - 通过在首尾各插入 1 个透明虚拟占位项（`virtualIndex = 0` 与 `pages.size + 1`），让第 1 页与最后 1 页同样命中官方居中 Hero 关键线并自动回弹越界滑动，
 *   确保首页、中间页与尾页全部严格居中且相邻页完整呈现圆角长条。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)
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
    onLongClick: (() -> Unit)? = null,
    image: @Composable (index: Int, modifier: Modifier) -> Unit,
) {
    if (pages.isEmpty()) return

    val resolvedCardBg = if (itemBackground == Color.Transparent) {
        colorScheme.surfaceContainerHigh.copy(alpha = 0.55f)
    } else {
        itemBackground
    }

    if (pages.size == 1) {
        val desc = contentDescription(0)
        Surface(
            shape = itemShape,
            color = resolvedCardBg,
            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.28f)),
            modifier = modifier
                .fillMaxSize()
                .clip(itemShape)
                .testTag("media_carousel_page_0")
                .semantics { if (desc.isNotBlank()) this.contentDescription = desc }
                .combinedClickable(
                    role = Role.Button,
                    onClickLabel = "查看大图",
                    onClick = { onOpen(0) },
                    onLongClick = onLongClick
                )
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                image(0, Modifier.fillMaxSize())
            }
        }
        return
    }

    val scope = rememberCoroutineScope()
    val motion = motionScheme
    val density = LocalDensity.current
    val startPage = initialPage.coerceIn(pages.indices)
    // 首尾各插 1 个透明虚拟项，使真实首/尾页在 HorizontalCenteredHeroCarousel 中始终位于居中 Hero 槽位
    val totalVirtualCount = pages.size + 2
    val firstRealVirtual = 1
    val lastRealVirtual = pages.size
    val carouselState = rememberCarouselState(
        initialItem = startPage + 1,
        itemCount = { totalVirtualCount }
    )
    var focusedPage by remember(startPage, pages.size) { mutableIntStateOf(startPage) }

    LaunchedEffect(startPage, pages.size) {
        val targetVirtual = startPage + 1
        if (carouselState.currentItem != targetVirtual && !carouselState.isScrollInProgress) {
            carouselState.scrollToItem(targetVirtual)
            focusedPage = startPage
        }
    }

    // 监听当前聚焦项：将真实索引同步给外部，并在滑到虚拟首/尾占位项松手后自动回弹至真实首/尾页
    LaunchedEffect(carouselState, pages.size) {
        snapshotFlow { carouselState.currentItem to carouselState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { (virtualItem, scrolling) ->
                val clampedReal = (virtualItem - 1).coerceIn(0, pages.lastIndex)
                if (focusedPage != clampedReal) {
                    focusedPage = clampedReal
                    onCurrentPageChange(clampedReal)
                }
                if (!scrolling && (virtualItem < firstRealVirtual || virtualItem > lastRealVirtual)) {
                    carouselState.animateScrollToItem(
                        item = virtualItem.coerceIn(firstRealVirtual, lastRealVirtual),
                        animationSpec = motion.defaultSpatialSpec()
                    )
                }
            }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            // 低门槛轻拨助推：水平轻滑超过 22dp（且为水平主导）若底层轮播未切页，自动平滑切到上一/下一张真实页面
            .pointerInput(pages.size) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startReal = (carouselState.currentItem - 1).coerceIn(0, pages.lastIndex)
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
                    val currentReal = (carouselState.currentItem - 1).coerceIn(0, pages.lastIndex)
                    if (abs(dxDp) >= 22f && abs(dxDp) > abs(dyDp) * 1.1f && currentReal == startReal) {
                        val nextReal = if (dxDp < 0f) {
                            (startReal + 1).coerceAtMost(pages.lastIndex)
                        } else {
                            (startReal - 1).coerceAtLeast(0)
                        }
                        if (nextReal != startReal) {
                            scope.launch {
                                carouselState.animateScrollToItem(
                                    item = nextReal + 1,
                                    animationSpec = motion.defaultSpatialSpec()
                                )
                                focusedPage = nextReal
                                onCurrentPageChange(nextReal)
                            }
                        }
                    }
                }
            }
    ) {
        val cardBorder = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.28f))

        HorizontalCenteredHeroCarousel(
            state = carouselState,
            modifier = Modifier.fillMaxSize(),
            itemSpacing = itemSpacing,
            minSmallItemWidth = 36.dp,
            maxSmallItemWidth = 52.dp,
            contentPadding = PaddingValues(horizontal = 6.dp),
            flingBehavior = CarouselDefaults.singleAdvanceFlingBehavior(state = carouselState)
        ) { virtualIndex ->
            if (virtualIndex == 0 || virtualIndex == totalVirtualCount - 1) {
                // 虚拟首尾占位项：完全透明且不可交互，仅用于维持真实首尾页的居中 Hero 关键线
                Box(modifier = Modifier.fillMaxSize())
            } else {
                val pageIndex = virtualIndex - 1
                val desc = contentDescription(pageIndex)
                val isFocused = pageIndex == focusedPage

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .maskClip(itemShape)
                        .maskBorder(cardBorder, itemShape)
                        .background(resolvedCardBg)
                        .testTag("media_carousel_page_$pageIndex")
                        .semantics { if (desc.isNotBlank()) this.contentDescription = desc }
                        .combinedClickable(
                            role = Role.Button,
                            onClickLabel = if (isFocused) "查看大图" else "聚焦第 ${pageIndex + 1} 张",
                            onClick = {
                                if (isFocused) {
                                    onOpen(pageIndex)
                                } else {
                                    scope.launch {
                                        carouselState.animateScrollToItem(
                                            item = virtualIndex,
                                            animationSpec = motion.defaultSpatialSpec()
                                        )
                                        focusedPage = pageIndex
                                        onCurrentPageChange(pageIndex)
                                    }
                                }
                            },
                            onLongClick = onLongClick
                        )
                ) {
                    image(pageIndex, Modifier.fillMaxSize())
                }
            }
        }

        if (showPageDots) {
            PageDots(
                current = focusedPage,
                count = pages.size,
                onSelect = { index ->
                    scope.launch {
                        carouselState.animateScrollToItem(
                            item = index + 1,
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
