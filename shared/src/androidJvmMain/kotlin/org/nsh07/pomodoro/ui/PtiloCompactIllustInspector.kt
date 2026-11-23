package org.nsh07.pomodoro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.min
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.reader.FOCUSED_PAGE_FRACTION
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.favorite_border
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.nsh07.pomodoro.ui.selection.PtiloSelectionContainer

internal enum class CompactInspectorPlacement { Stacked, Beside }

/**
 * 超长图 / 超宽图在媒体容器内完整显示（Fit）后，对自然留白区进行柔性复用的浮动策略。
 */
internal enum class MediaLetterboxOverlay {
    /** 画面本身已贴合容器，无明显留白，保持标准信息排布 */
    None,
    /** 偏长竖图产生中等左右留白：仅将操作按钮浮动到右侧留白，标题仍独占下方全宽 */
    SideActionsOnly,
    /** 超长竖图产生宽裕左右留白：标题/画师浮动在左侧留白，操作按钮浮动在右侧留白 */
    SideTitleAndActions,
    /** 横图/超宽图产生上下留白：标题/画师浮动在上方留白，操作按钮浮动在下方留白 */
    TopBottomTitleAndActions
}

internal fun compactInspectorPlacement(
    widthDp: Float,
    heightDp: Float,
    isPhone: Boolean
): CompactInspectorPlacement? = when {
    widthDp >= 490f && heightDp < 360f -> CompactInspectorPlacement.Beside
    isPhone || widthDp < 440f || heightDp < 620f -> CompactInspectorPlacement.Stacked
    else -> null
}

/**
 * 根据媒体槽位实际宽高 `(slotWidthDp, slotHeightDp)` 与图片宽高比，
 * 计算 `ContentScale.Fit` 渲染后的左右/上下留白尺寸，决定哪些组件可以无遮挡地浮动到留白区。
 */
internal fun computeMediaLetterboxOverlay(
    slotWidthDp: Float,
    slotHeightDp: Float,
    imageAspectRatio: Float
): MediaLetterboxOverlay {
    if (slotWidthDp <= 0f || slotHeightDp <= 0f || imageAspectRatio <= 0f) {
        return MediaLetterboxOverlay.None
    }
    val ratio = imageAspectRatio.coerceIn(0.25f, 4.0f)
    val dispW = min(slotWidthDp, slotHeightDp * ratio)
    val dispH = dispW / ratio
    val horizontalMargin = (slotWidthDp - dispW).coerceAtLeast(0f)
    val verticalMargin = (slotHeightDp - dispH).coerceAtLeast(0f)

    return when {
        // 超长竖图：总水平留白 >= 136dp（单侧 >= 68dp），左放标题/画师、右放操作按钮
        horizontalMargin >= 136f && slotHeightDp >= 148f -> MediaLetterboxOverlay.SideTitleAndActions
        // 偏长竖图：总水平留白 >= 68dp，右侧留白浮动操作按钮，解放下方标题行全宽
        horizontalMargin >= 68f && slotHeightDp >= 140f -> MediaLetterboxOverlay.SideActionsOnly
        // 横图/超宽图：上下总留白 >= 56dp（上下各 >= 28dp），上方浮标题/画师、下方浮操作按钮
        verticalMargin >= 56f && slotWidthDp >= 180f -> MediaLetterboxOverlay.TopBottomTitleAndActions
        else -> MediaLetterboxOverlay.None
    }
}

/** Fit the media around measured information, reclaiming dead letterbox margins for floating controls. */
@Composable
internal fun CompactIllustInspector(
    placement: CompactInspectorPlacement,
    naturalMediaHeight: Dp,
    imageAspectRatio: Float = 1f,
    spotlightState: DetailMediaSpotlightState? = null,
    hoverToRestore: Boolean = false,
    hoverRestoreDelayMs: Int = 450,
    seamlessExit: Boolean = true,
    isPhone: Boolean = false,
    media: @Composable (MediaLetterboxOverlay) -> Unit,
    information: @Composable (MediaLetterboxOverlay) -> Unit
) {
    val viewport = Modifier.clipToBounds()
    val spacing = Arrangement.spacedBy(6.dp)
    val frame = Modifier.fillMaxSize().clipToBounds().padding(horizontal = 10.dp, vertical = 6.dp)
    val informationScroll = rememberScrollState()
    val spotlightProgress = spotlightState?.let { animateSpotlightProgress(it) } ?: 0f

    BoxWithConstraints(frame) {
        val innerW = maxWidth.value
        val innerH = maxHeight.value
        val safeBounds = computeMainMediaSafeBounds(innerW, innerH, imageAspectRatio)
        val overlay = when (placement) {
            CompactInspectorPlacement.Beside -> {
                val mediaSlotW = ((innerW - 10f) / 2f).coerceAtLeast(0f)
                computeMediaLetterboxOverlay(mediaSlotW, innerH, imageAspectRatio)
            }
            CompactInspectorPlacement.Stacked -> {
                val estimatedInfoH = 210f
                val estimatedMediaH = min(
                    naturalMediaHeight.value,
                    (innerH - 6f - estimatedInfoH).coerceAtLeast(safeBounds.minHeightDp)
                )
                computeMediaLetterboxOverlay(innerW, estimatedMediaH, imageAspectRatio)
            }
        }
        val effectiveOverlay = if (spotlightProgress > 0.25f) MediaLetterboxOverlay.None else overlay
        val mediaHoverModifier = if (spotlightState != null) {
            Modifier.detailSpotlightHoverTarget(spotlightState, enableSwipeToExpand = isPhone)
        } else Modifier

        when (placement) {
            CompactInspectorPlacement.Stacked -> {
                val bottomMetrics = computeDetailSpotlightMetrics(
                    containerWidthDp = innerW,
                    containerHeightDp = innerH,
                    imageAspectRatio = imageAspectRatio,
                    normalMediaSizeDp = safeBounds.minHeightDp,
                    edge = DetailSpotlightEdge.BOTTOM,
                    gapDp = 6f
                )
                Layout(
                    modifier = Modifier.fillMaxSize(),
                    content = {
                        Column(Modifier.fillMaxSize()) {
                            Box(Modifier.weight(1f).fillMaxWidth().then(viewport).then(mediaHoverModifier)) {
                                media(effectiveOverlay)
                                LocalDetailSpotlightToolbarOverlay.current?.invoke(this)
                            }
                            LocalDetailSpotlightToolbarBar.current?.invoke()
                        }
                        Box(Modifier.fillMaxWidth().clipToBounds()) {
                            Column(
                                Modifier.fillMaxWidth().verticalScroll(informationScroll),
                                verticalArrangement = spacing
                            ) {
                                information(effectiveOverlay)
                            }
                            if (spotlightState != null) {
                                DetailSpotlightEdgeOverlay(
                                    progress = spotlightProgress,
                                    edge = DetailSpotlightEdge.BOTTOM,
                                    onCollapse = { spotlightState.collapseFromEdge() },
                                    hoverToRestore = hoverToRestore,
                                    hoverRestoreDelayMs = hoverRestoreDelayMs,
                                    isPhone = isPhone,
                                    suppressHover = spotlightState.anyHovered,
                                    seamlessExit = seamlessExit
                                )
                            }
                        }
                    }
                ) { children, constraints ->
                    val width = constraints.maxWidth
                    val height = constraints.maxHeight
                    val gap = 6.dp.roundToPx().coerceAtMost(height)
                    val safeMinMediaPx = minOf(
                        naturalMediaHeight.roundToPx().coerceAtLeast(120.dp.roundToPx()),
                        safeBounds.minHeightDp.dp.roundToPx(),
                        (height * 0.62f).toInt()
                    ).coerceAtMost((height - gap).coerceAtLeast(0))
                    val baseInfoMaxH = (height - gap - safeMinMediaPx).coerceAtLeast(0)
                    val measuredInfo = children[1].measure(
                        Constraints.fixedWidth(width).copy(maxHeight = baseInfoMaxH)
                    )
                    // 为加载中的推荐/评论区预留稳定最小高度，避免刚进入时信息区偏矮导致图片区被撑成「伪弹开态」再回弹
                    val stableMinInfoPx = minOf(baseInfoMaxH, 210.dp.roundToPx())
                    val effectiveInfoHeight = maxOf(measuredInfo.height, stableMinInfoPx)
                    val normalMediaHeight = minOf(
                        naturalMediaHeight.roundToPx(),
                        (height - gap - effectiveInfoHeight).coerceAtLeast(safeMinMediaPx)
                    ).coerceIn(0, (height - gap).coerceAtLeast(0))
                    val expandedMediaPx = bottomMetrics.expandedMediaSizeDp.dp.roundToPx()
                        .coerceIn(normalMediaHeight, (height - gap - bottomMetrics.edgePeekDp.dp.roundToPx()).coerceAtLeast(normalMediaHeight))
                    val mediaHeight = lerpFloat(normalMediaHeight.toFloat(), expandedMediaPx.toFloat(), spotlightProgress)
                        .toInt().coerceIn(0, (height - gap).coerceAtLeast(0))
                    val finalInfoHeight = (height - gap - mediaHeight).coerceAtLeast(0)
                    val artwork = children[0].measure(Constraints.fixed(width, mediaHeight))
                    val info = if (spotlightProgress > 0.01f) {
                        children[1].measure(Constraints.fixed(width, finalInfoHeight))
                    } else measuredInfo
                    layout(width, height) {
                        artwork.placeRelative(0, 0)
                        info.placeRelative(0, mediaHeight + gap)
                    }
                }
            }
            CompactInspectorPlacement.Beside -> {
                val normalHalfW = ((innerW - 10f) / 2f).coerceAtLeast(120f)
                val endMetrics = computeDetailSpotlightMetrics(
                    containerWidthDp = innerW,
                    containerHeightDp = innerH,
                    imageAspectRatio = imageAspectRatio,
                    normalMediaSizeDp = normalHalfW,
                    edge = DetailSpotlightEdge.END,
                    gapDp = 10f
                )
                val infoWidthDp = lerpFloat(normalHalfW, endMetrics.edgePeekDp, spotlightProgress).dp
                Row(
                    Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        Box(Modifier.weight(1f).fillMaxWidth().then(viewport).then(mediaHoverModifier)) {
                            media(effectiveOverlay)
                            LocalDetailSpotlightToolbarOverlay.current?.invoke(this)
                        }
                        LocalDetailSpotlightToolbarBar.current?.invoke()
                    }
                    Box(Modifier.width(infoWidthDp).fillMaxHeight().clipToBounds()) {
                        Column(
                            modifier = Modifier.fillMaxSize().verticalScroll(informationScroll),
                            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
                        ) { information(effectiveOverlay) }
                        if (spotlightState != null) {
                            DetailSpotlightEdgeOverlay(
                                progress = spotlightProgress,
                                edge = DetailSpotlightEdge.END,
                                onCollapse = { spotlightState.collapseFromEdge() },
                                hoverToRestore = hoverToRestore,
                                hoverRestoreDelayMs = hoverRestoreDelayMs,
                                isPhone = isPhone,
                                suppressHover = spotlightState.anyHovered,
                                seamlessExit = seamlessExit
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CompactInspectorMedia(
    illust: IllustSummaryDto,
    pageUrls: List<String>,
    activePageIndex: Int,
    onSelectPage: (Int) -> Unit,
    onOpenViewer: (List<String>, Int) -> Unit,
    overlay: MediaLetterboxOverlay = MediaLetterboxOverlay.None,
    spotlightExpanded: Boolean = false,
    imageReaderMode: org.ptilo.core.domain.ImageReaderMode = org.ptilo.core.domain.ImageReaderMode.PAGED,
    bindingPreset: org.ptilo.core.domain.ReaderBindingPreset = org.ptilo.core.domain.ReaderBindingPreset.DEFAULT,
    readingDirection: Int = 1,
    floatingTitle: @Composable () -> Unit = {},
    floatingActions: @Composable (vertical: Boolean) -> Unit = {},
    image: @Composable (url: String, modifier: Modifier, pageIndex: Int) -> Unit
) {
    val isMultiPage = illust.pageCount > 1 || pageUrls.size > 1
    val totalCount = maxOf(illust.pageCount, pageUrls.size, 1)
    val urls = remember(pageUrls, illust.previewUrl, totalCount) {
        if (pageUrls.size >= totalCount) {
            pageUrls
        } else {
            List(totalCount) { index ->
                pageUrls.getOrNull(index)?.takeIf(String::isNotBlank)
                    ?: if (index == 0) illust.previewUrl else illust.pageUrls.getOrNull(index)?.takeIf(String::isNotBlank) ?: illust.previewUrl
            }
        }
    }
    val imageRatio = if (illust.width > 0 && illust.height > 0) {
        (illust.width.toFloat() / illust.height.toFloat()).coerceIn(0.25f, 4.0f)
    } else 1f

    Surface(
        modifier = Modifier.fillMaxSize(),
        shape = shapes.medium,
        color = if (spotlightExpanded) Color.Transparent else colorScheme.surfaceContainerLowest
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val slotW = maxWidth.value
            val slotH = maxHeight.value
            // 单图铺满整个媒体槽；多图聚焦页缩到 84%，留出相邻页露边的空间。
            val contentW = if (isMultiPage) slotW * FOCUSED_PAGE_FRACTION else slotW
            val dispW = min(contentW, slotH * imageRatio)
            val dispH = dispW / imageRatio
            val sideBandDp = ((contentW - dispW) / 2f).coerceAtLeast(0f).dp
            val verticalBandDp = ((slotH - dispH) / 2f).coerceAtLeast(0f).dp

            if (!isMultiPage) {
                Surface(
                    shape = shapes.largeIncreased,
                    color = Color.Transparent,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(shapes.largeIncreased)
                        .clickable(
                            role = Role.Button,
                            onClickLabel = if (illust.isUgoira) "打开动图" else "查看大图"
                        ) {
                            onOpenViewer(urls, 0)
                        }
                ) {
                    image(urls.first(), Modifier.fillMaxSize(), 0)
                }
            } else if (spotlightExpanded) {
                DetailSpotlightFullWidthPager(
                    pageCount = urls.size,
                    activePageIndex = activePageIndex,
                    onSelectPage = onSelectPage,
                    onOpenViewer = { index -> onOpenViewer(urls, index) },
                    modifier = Modifier.fillMaxSize().clip(shapes.largeIncreased)
                ) { index, imageModifier ->
                    image(urls[index], imageModifier, index)
                }
            } else {
                ExpressiveMediaCarousel(
                    urls = urls,
                    contentDescription = { index -> "${illust.title} (${index + 1}/${urls.size})" },
                    onOpen = { index -> onOpenViewer(urls, index) },
                    onCurrentPageChange = onSelectPage,
                    initialPage = activePageIndex,
                    modifier = Modifier.fillMaxSize(),
                    itemShape = shapes.largeIncreased,
                    itemSpacing = 8.dp,
                    mode = imageReaderMode.toReaderMode(),
                    bindingPreset = bindingPreset,
                    readingDirection = readingDirection,
                ) { index, imageModifier ->
                    image(urls[index], imageModifier, index)
                }
            }

            // 浮动标题/操作按钮仅在单图且留白充足时浮动，多图轮播绝不叠加浮层避免干扰手势与点击
            if (!isMultiPage && overlay != MediaLetterboxOverlay.None) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .width(contentW.dp)
                        .fillMaxHeight()
                ) {
                    when (overlay) {
                        MediaLetterboxOverlay.SideTitleAndActions -> {
                            if (sideBandDp >= 52.dp) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .width(sideBandDp)
                                        .fillMaxHeight()
                                        .padding(horizontal = 6.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    floatingTitle()
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .width(sideBandDp)
                                        .fillMaxHeight()
                                        .padding(horizontal = 4.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    floatingActions(true)
                                }
                            }
                        }

                        MediaLetterboxOverlay.SideActionsOnly -> {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(end = 6.dp, top = 8.dp, bottom = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                floatingActions(true)
                            }
                        }

                        MediaLetterboxOverlay.TopBottomTitleAndActions -> {
                            val bandHeight = verticalBandDp.coerceAtLeast(30.dp)
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxWidth()
                                    .heightIn(min = 30.dp, max = bandHeight.coerceAtLeast(44.dp))
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                floatingTitle()
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .heightIn(min = 30.dp, max = bandHeight.coerceAtLeast(44.dp))
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                floatingActions(false)
                            }
                        }

                        MediaLetterboxOverlay.None -> Unit
                    }
                }
            }
        }
    }
}

/**
 * 浮动在左右或上下留白区上的紧凑标题与画师胶囊。
 */
@Composable
internal fun CompactFloatingTitle(
    illust: IllustSummaryDto,
    singleLineRow: Boolean,
    onOpenArtist: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onOpenArtist,
        shape = if (singleLineRow) CircleShape else shapes.large,
        color = colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.24f)),
        modifier = modifier
    ) {
        PtiloSelectionContainer {
            if (singleLineRow) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = illust.title.ifBlank { "无题" },
                        style = typography.labelLarge,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = "· ${illust.authorName.ifBlank { "画师 #${illust.authorId}" }}",
                        style = typography.labelSmall,
                        color = colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Column(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = illust.title.ifBlank { "无题" },
                        style = typography.labelLarge,
                        color = colorScheme.onSurface,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = illust.authorName.ifBlank { "画师 #${illust.authorId}" },
                        style = typography.labelSmall,
                        color = colorScheme.primary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * 浮动在右侧留白（竖排）或下方留白（横排）的快捷操作按钮组。
 */
@Composable
internal fun CompactFloatingActions(
    illust: IllustSummaryDto,
    bookmarked: Boolean,
    vertical: Boolean,
    onDownload: () -> Unit,
    onBookmark: () -> Unit,
    settings: PtiloSettings = PtiloSettings(),
    onOpenArtist: (() -> Unit)? = null,
    extraActions: @Composable () -> Unit = {}
) {
    val buttonSize = if (vertical) 42.dp else 32.dp
    val iconSize = if (vertical) 19.dp else 16.dp
    val buttons: @Composable () -> Unit = {
        PtiloDisableSelection {
            FilledTonalIconButton(onClick = onDownload, modifier = Modifier.size(buttonSize)) {
                Icon(
                    painterResource(Res.drawable.download),
                    contentDescription = if (illust.isUgoira) "下载动图" else "下载原图",
                    modifier = Modifier.size(iconSize)
                )
            }
            PtiloBookmarkArtistAnchor(
                illust = illust,
                settings = settings,
                bookmarked = bookmarked,
                sourceKey = "detail_float:${illust.id}",
                onOpenArtist = onOpenArtist,
                placement = if (vertical) BookmarkArtistCuePlacement.START_ATTACHED else BookmarkArtistCuePlacement.ABOVE_CENTER,
                compact = true
            ) { notifyBookmarkTap, heartModifier ->
                FilledTonalIconToggleButton(
                    checked = bookmarked,
                    onCheckedChange = {
                        notifyBookmarkTap()
                        onBookmark()
                    },
                    modifier = Modifier.size(buttonSize)
                ) {
                    Icon(
                        painterResource(if (bookmarked) Res.drawable.favorite else Res.drawable.favorite_border),
                        contentDescription = "收藏",
                        modifier = heartModifier.size(iconSize)
                    )
                }
            }
            extraActions()
        }
    }

    if (vertical) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) { buttons() }
    } else {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) { buttons() }
    }
}

@Composable
internal fun FitInspectorArtwork(
    url: String,
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    modifier: Modifier,
    placeholderUrl: String? = null,
    pageIndex: Int = 0
) {
    // 仅有第 1 页参与共享元素：瀑布流卡片只持有封面，翻到后续页时不再强行匹配。
    val sharedModifier = if (pageIndex == 0) {
        modifier.ptiloSharedArtwork(
            artworkId = illust.id,
            clipShape = shapes.largeIncreased
        )
    } else {
        modifier
    }
    PtiloAsyncImage(
        url = url.ifBlank { placeholderUrl ?: illust.previewUrl },
        settings = settings,
        contentDescription = illust.title.ifBlank { "作品画面" },
        contentScale = ContentScale.Fit,
        // previewUrl 是第 1 页的缩略图；仅首页或 URL 为空占位时用作占位
        placeholderUrl = placeholderUrl ?: if (url.isBlank()) illust.previewUrl else null,
        backgroundColor = Color.Transparent,
        modifier = sharedModifier
    )
}

@Composable
internal fun CompactInspectorHeading(
    illust: IllustSummaryDto,
    bookmarked: Boolean,
    onOpenArtist: () -> Unit,
    onDownload: () -> Unit,
    onBookmark: () -> Unit,
    settings: PtiloSettings = PtiloSettings(),
    showActions: Boolean = true,
    extraActions: @Composable () -> Unit = {}
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            Modifier.weight(1f).heightIn(min = 44.dp)
                .clickable(role = Role.Button, onClickLabel = "查看画师", onClick = onOpenArtist)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalArrangement = Arrangement.Center
        ) {
            PtiloSelectionContainer {
                Column {
                    Text(
                        illust.title.ifBlank { "无题" },
                        style = typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        illust.authorName.ifBlank { "画师 #${illust.authorId}" },
                        style = typography.labelMedium,
                        color = colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (showActions) {
            PtiloDisableSelection {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalIconButton(onClick = onDownload, modifier = Modifier.size(48.dp)) {
                        Icon(painterResource(Res.drawable.download), contentDescription = if (illust.isUgoira) "下载动图" else "下载原图")
                    }
                    PtiloBookmarkArtistAnchor(
                        illust = illust,
                        settings = settings,
                        bookmarked = bookmarked,
                        sourceKey = "detail_compact:${illust.id}",
                        onOpenArtist = onOpenArtist,
                        placement = BookmarkArtistCuePlacement.START_ATTACHED
                    ) { notifyBookmarkTap, heartModifier ->
                        FilledTonalIconToggleButton(
                            checked = bookmarked,
                            onCheckedChange = {
                                notifyBookmarkTap()
                                onBookmark()
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                painterResource(if (bookmarked) Res.drawable.favorite else Res.drawable.favorite_border),
                                contentDescription = "收藏",
                                modifier = heartModifier
                            )
                        }
                    }
                    extraActions()
                }
            }
        }
    }
}

@Composable
internal fun InspectorCompactExtraActions(
    illust: IllustSummaryDto,
    pageUrls: List<String>,
    activePageIndex: Int,
    resolvedSeries: Pair<Long, String>?,
    isWatchLater: Boolean,
    settings: PtiloSettings,
    onOpenSeries: (Long, String) -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onMessage: (String?) -> Unit
) {
    PtiloDisableSelection {
        InspectorExternalOpenButton(illust, pageUrls, activePageIndex, settings, onUpdateSettings, onMessage) { dismiss ->
            DropdownMenuItem(
                text = { Text(if (isWatchLater) "移出稍后再看" else "加入稍后再看") },
                onClick = { dismiss(); PtiloWatchLaterStore.toggle(illust) }
            )
            resolvedSeries?.let { (id, title) ->
                DropdownMenuItem(
                    text = { Text("系列 · $title", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    onClick = { dismiss(); onOpenSeries(id, title) }
                )
            }
        }
    }
}
