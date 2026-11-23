package org.nsh07.pomodoro.ui.spherical

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.DetailStyleSwitcher
import org.nsh07.pomodoro.ui.InspectorLoadStatus
import org.nsh07.pomodoro.ui.PtiloWatchLaterStore
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.WorkTagDto
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.download
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * 椭圆焦点驱动液态球冠详情页：
 * - 四角以 Material 3 Expressive 弧形箭头角楔填充（返回/回中、全屏、下载、更多评论），将整体雕琢成椭圆球冠观感；
 * - 初始焦点在主图上，主图占据绝大部分面积，周边组件（含空间内操作条）按小组件密度退化为微缩边缘胶囊；
 * - 拖动球冠或轻点边缘将任意组件拉向中心焦点，自动液态膨胀展开完整信息（如画师作品画廊、完整评论与标签译名）；
 * - 长按任意周边组件并拖拽到另一组件即可自由互换上下左右槽位，双击空白回正主图。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SphericalCapIllustInspector(
    illust: IllustSummaryDto,
    detailTags: List<WorkTagDto>,
    detailCaption: String,
    pageUrls: List<String>,
    activePageIndex: Int,
    relatedItems: List<IllustSummaryDto>,
    relatedStatus: InspectorLoadStatus,
    comments: List<IllustCommentDto>,
    commentsStatus: InspectorLoadStatus,
    bookmarked: Boolean,
    isWatchLater: Boolean,
    settings: PtiloSettings,
    isPhone: Boolean,
    showContainerControls: Boolean = true,
    presentationStyle: DetailPresentationStyle,
    sidebarSide: DetailSidebarSide,
    onChangeStyle: (DetailPresentationStyle, DetailSidebarSide) -> Unit,
    onSwitchToClassic: () -> Unit,
    onSelectPage: (Int) -> Unit,
    onOpenViewer: (List<String>, Int) -> Unit,
    onOpenArtist: () -> Unit,
    onSelectRelated: (IllustSummaryDto) -> Unit,
    onTagClick: (String) -> Unit,
    onBookmark: () -> Unit,
    onDownload: () -> Unit,
    onOpenComments: (Long?) -> Unit,
    onClose: () -> Unit
) {
    val palette = rememberSphericalExpressivePalette()

    var viewLon by remember { mutableFloatStateOf(0f) }
    var viewLat by remember { mutableFloatStateOf(0f) }
    var velLon by remember { mutableFloatStateOf(0f) }
    var velLat by remember { mutableFloatStateOf(0f) }
    var targetCam by remember { mutableStateOf<SphericalCoord?>(null) }
    var draggingSpace by remember { mutableStateOf(false) }

    val slotAssignment = remember {
        mutableStateMapOf<SphericalOrbitSlot, SphericalNodeId>().apply {
            putAll(defaultSphericalSlotAssignment())
        }
    }
    var draggingSlot by remember { mutableStateOf<SphericalOrbitSlot?>(null) }
    var dragPointerDp by remember { mutableStateOf(Offset.Zero) }
    var hoverSwapSlot by remember { mutableStateOf<SphericalOrbitSlot?>(null) }

    val nodeCoords = remember {
        mutableStateMapOf<SphericalNodeId, SphericalCoord>().apply {
            putAll(presetNodeCoords(SphericalCapPreset.ARTWORK_FIRST))
        }
    }

    fun focusOnCoord(lonRad: Float, latRad: Float) {
        velLon = 0f
        velLat = 0f
        targetCam = SphericalCoord(
            lonRad = lonRad.coerceIn(-SPHERICAL_MAX_LON_RAD, SPHERICAL_MAX_LON_RAD),
            latRad = latRad.coerceIn(-SPHERICAL_MAX_LAT_RAD, SPHERICAL_MAX_LAT_RAD)
        )
    }

    fun focusOnSlot(slot: SphericalOrbitSlot?) {
        when (slot) {
            SphericalOrbitSlot.TOP, SphericalOrbitSlot.TOP_AUX -> focusOnCoord(0f, -SPHERICAL_MAX_LAT_RAD * 0.92f)
            SphericalOrbitSlot.LEFT -> focusOnCoord(-SPHERICAL_MAX_LON_RAD * 0.92f, 0f)
            SphericalOrbitSlot.RIGHT -> focusOnCoord(SPHERICAL_MAX_LON_RAD * 0.92f, 0f)
            SphericalOrbitSlot.ACTIONS_BAR -> focusOnCoord(0f, SPHERICAL_MAX_LAT_RAD * 0.55f)
            SphericalOrbitSlot.BOTTOM_LEFT -> focusOnCoord(-SPHERICAL_MAX_LON_RAD * 0.35f, SPHERICAL_MAX_LAT_RAD * 0.94f)
            SphericalOrbitSlot.BOTTOM_RIGHT -> focusOnCoord(SPHERICAL_MAX_LON_RAD * 0.35f, SPHERICAL_MAX_LAT_RAD * 0.94f)
            null -> focusOnCoord(0f, 0f)
        }
    }

    LaunchedEffect(Unit) {
        var lastNanos = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dtMs = ((now - lastNanos) / 1_000_000f).coerceIn(4f, 48f)
            lastNanos = now
            val dtFactor = (dtMs / 16.667f).coerceIn(0.2f, 2.5f)

            val target = targetCam
            if (target != null) {
                val k = 1f - 0.82f.pow(dtFactor)
                viewLon += (target.lonRad - viewLon) * k
                viewLat += (target.latRad - viewLat) * k
                if (abs(target.lonRad - viewLon) < 0.0008f && abs(target.latRad - viewLat) < 0.0008f) {
                    viewLon = target.lonRad
                    viewLat = target.latRad
                    targetCam = null
                }
            } else if (!draggingSpace) {
                if (velLon != 0f || velLat != 0f || abs(viewLon) > SPHERICAL_MAX_LON_RAD || abs(viewLat) > SPHERICAL_MAX_LAT_RAD) {
                    val stepped = stepSphericalCameraInertia(viewLon, viewLat, velLon, velLat, dtMs)
                    viewLon = stepped[0]
                    viewLat = stepped[1]
                    velLon = stepped[2]
                    velLat = stepped[3]
                }
            }
        }
    }

    val illustAspect = remember(illust.id, illust.width, illust.height) {
        if (illust.width > 0 && illust.height > 0) illust.width.toFloat() / illust.height.toFloat()
        else 0.75f
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF100E1B), Color(0xFF05060A), Color.Black)
                )
            )
    ) {
        val vwDp = maxWidth.value
        val vhDp = maxHeight.value
        val density = LocalDensity.current
        val isCompact = isPhone || vwDp < 620f
        val cornerSizeDp = if (isCompact) 44.dp else 54.dp
        val isOffCenter = hypot(viewLon.toDouble(), viewLat.toDouble()) > 0.14

        val projected = projectSphericalCapLayout(
            specs = DefaultSphericalNodeSpecs,
            coords = nodeCoords,
            viewLonRad = viewLon,
            viewLatRad = viewLat,
            viewportWidthDp = vwDp,
            viewportHeightDp = vhDp,
            isPhone = isPhone,
            illustAspectRatio = illustAspect,
            hasMultiPage = pageUrls.size > 1,
            slotAssignment = slotAssignment.toMap()
        )
        val latestProjected by rememberUpdatedState(projected)

        // 1. 椭圆球冠经纬网格背景
        SphericalGraticuleBackdrop(
            viewLon = viewLon,
            viewLat = viewLat,
            isPhone = isPhone,
            modifier = Modifier.fillMaxSize()
        )

        // 2. 焦点驱动液态球冠主视口
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(vwDp, vhDp) {
                    detectTapGestures(onDoubleTap = { focusOnCoord(0f, 0f) })
                }
                .pointerInput(vwDp, vhDp) {
                    detectDragGestures(
                        onDragStart = {
                            draggingSpace = true
                            targetCam = null
                            velLon = 0f
                            velLat = 0f
                        },
                        onDragEnd = { draggingSpace = false },
                        onDragCancel = { draggingSpace = false },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val scaleX = (size.width * 0.48f).coerceAtLeast(260f)
                            val scaleY = (size.height * 0.48f).coerceAtLeast(260f)
                            val rx = if (abs(viewLon) > SPHERICAL_MAX_LON_RAD) 0.28f else 1f
                            val ry = if (abs(viewLat) > SPHERICAL_MAX_LAT_RAD) 0.28f else 1f
                            val dLon = -(dragAmount.x / scaleX) * rx
                            val dLat = -(dragAmount.y / scaleY) * ry
                            viewLon += dLon
                            viewLat += dLat
                            velLon = sphericalLerp(velLon, dLon, 0.55f)
                            velLat = sphericalLerp(velLat, dLat, 0.55f)
                        }
                    )
                }
        ) {
            projected.forEach { node ->
                val isHero = node.spec.id == SphericalNodeId.ARTWORK
                val nodeSlot = node.slot
                val isBeingDragged = nodeSlot != null && draggingSlot == nodeSlot
                val isSwapTarget = nodeSlot != null && hoverSwapSlot == nodeSlot && draggingSlot != nodeSlot

                val cardShape = if (isHero) {
                    RoundedCornerShape(
                        topStart = node.radii.topStart.dp,
                        topEnd = node.radii.topEnd.dp,
                        bottomEnd = node.radii.bottomEnd.dp,
                        bottomStart = node.radii.bottomStart.dp
                    )
                } else {
                    LiquidDeformedCardShape(node.radii, node.deformation)
                }

                val offsetX = (node.centerX - node.widthDp * 0.5f).dp
                val offsetY = (node.centerY - node.heightDp * 0.5f).dp

                Box(
                    modifier = Modifier
                        .offset(x = offsetX, y = offsetY)
                        .size(width = node.widthDp.dp, height = node.heightDp.dp)
                        .zIndex(if (isBeingDragged) 900f else node.zIndex)
                        .graphicsLayer {
                            val boost = if (isBeingDragged) 1.05f else 1f
                            scaleX = node.scale * boost
                            scaleY = node.scale * boost
                            rotationX = if (isBeingDragged) 0f else node.rotationXDeg
                            rotationY = if (isBeingDragged) 0f else node.rotationYDeg
                            cameraDistance = 18f * density.density
                            alpha = if (isBeingDragged) 0.94f else node.alpha
                        }
                        .clip(cardShape)
                        .then(
                            if (isSwapTarget || isBeingDragged) {
                                Modifier.border(
                                    width = 2.dp,
                                    color = if (isBeingDragged) palette.limeBright else palette.skyBright,
                                    shape = cardShape
                                )
                            } else Modifier
                        )
                        .then(
                            if (nodeSlot != null) {
                                Modifier.pointerInput(nodeSlot, vwDp, vhDp) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = { startOffset ->
                                            draggingSlot = nodeSlot
                                            dragPointerDp = Offset(
                                                x = (node.centerX - node.widthDp * 0.5f) + startOffset.x / density.density,
                                                y = (node.centerY - node.heightDp * 0.5f) + startOffset.y / density.density
                                            )
                                            hoverSwapSlot = null
                                        },
                                        onDragEnd = {
                                            val src = draggingSlot
                                            val dst = hoverSwapSlot
                                            if (src != null && dst != null && src != dst) {
                                                val srcNode = slotAssignment[src]
                                                val dstNode = slotAssignment[dst]
                                                if (srcNode != null && dstNode != null) {
                                                    slotAssignment[src] = dstNode
                                                    slotAssignment[dst] = srcNode
                                                }
                                            }
                                            draggingSlot = null
                                            hoverSwapSlot = null
                                        },
                                        onDragCancel = {
                                            draggingSlot = null
                                            hoverSwapSlot = null
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            dragPointerDp = Offset(
                                                x = dragPointerDp.x + dragAmount.x / density.density,
                                                y = dragPointerDp.y + dragAmount.y / density.density
                                            )
                                            val hit = latestProjected.firstOrNull { cand ->
                                                cand.slot != null &&
                                                    cand.slot != nodeSlot &&
                                                    abs(dragPointerDp.x - cand.centerX) <= cand.widthDp * 0.52f &&
                                                    abs(dragPointerDp.y - cand.centerY) <= cand.heightDp * 0.52f
                                            }
                                            hoverSwapSlot = hit?.slot
                                        }
                                    )
                                }
                            } else Modifier
                        )
                ) {
                    when (node.spec.id) {
                        SphericalNodeId.ARTWORK -> SphericalArtworkNode(
                            illust = illust,
                            pageUrls = pageUrls,
                            activePageIndex = activePageIndex,
                            settings = settings,
                            palette = palette,
                            isCentered = node.focus > 0.72f,
                            onCenterSelf = { focusOnCoord(0f, 0f) },
                            onOpenViewer = { onOpenViewer(pageUrls, activePageIndex) }
                        )
                        SphericalNodeId.ACTIONS -> SphericalActionsNode(
                            bookmarked = bookmarked,
                            isWatchLater = isWatchLater,
                            palette = palette,
                            onBookmark = onBookmark,
                            onToggleWatchLater = { PtiloWatchLaterStore.toggle(illust) },
                            onDownload = onDownload,
                            onOpenViewer = { onOpenViewer(pageUrls, activePageIndex) }
                        )
                        SphericalNodeId.THUMBNAILS -> SphericalThumbnailsNode(
                            pageUrls = pageUrls,
                            activePageIndex = activePageIndex,
                            settings = settings,
                            palette = palette,
                            onFocusSelf = { focusOnSlot(nodeSlot) },
                            onSelectPage = onSelectPage
                        )
                        SphericalNodeId.ARTIST -> SphericalArtistNode(
                            illust = illust,
                            relatedItems = relatedItems,
                            settings = settings,
                            palette = palette,
                            onFocusSelf = { focusOnSlot(nodeSlot) },
                            onOpenArtist = onOpenArtist,
                            onSelectRelated = onSelectRelated
                        )
                        SphericalNodeId.INFO -> SphericalInfoNode(
                            illust = illust,
                            caption = detailCaption,
                            palette = palette,
                            onFocusSelf = { focusOnSlot(nodeSlot) }
                        )
                        SphericalNodeId.TAGS -> SphericalTagsNode(
                            illust = illust,
                            detailTags = detailTags,
                            palette = palette,
                            onFocusSelf = { focusOnSlot(nodeSlot) },
                            onTagClick = onTagClick
                        )
                        SphericalNodeId.RELATED -> SphericalRelatedNode(
                            relatedItems = relatedItems,
                            status = relatedStatus,
                            settings = settings,
                            palette = palette,
                            onFocusSelf = { focusOnSlot(nodeSlot) },
                            onSelectRelated = onSelectRelated
                        )
                        SphericalNodeId.COMMENTS -> SphericalCommentsNode(
                            comments = comments,
                            status = commentsStatus,
                            palette = palette,
                            onFocusSelf = { focusOnSlot(nodeSlot) },
                            onOpenFullComments = onOpenComments
                        )
                    }
                }
            }
        }

        // 3. 四角 Expressive Arrow 弧形角楔按钮：将矩形四角雕琢成椭圆球冠观感
        // 左上角：偏离中心时回中，居中时返回/关闭
        SphericalCornerArrowButton(
            position = CornerWedgePosition.TOP_LEFT,
            containerColor = if (isOffCenter) palette.limeBright else palette.tealContainer,
            contentColor = if (isOffCenter) palette.limeOn else palette.tealBright,
            onClick = { if (isOffCenter) focusOnCoord(0f, 0f) else onClose() },
            modifier = Modifier.align(Alignment.TopStart).padding(5.dp).size(cornerSizeDp).zIndex(620f)
        ) {
            Text(if (isOffCenter) "↺" else "←", fontSize = 15.sp, fontWeight = FontWeight.Black)
        }

        // 右上角：全屏原图（或容器独立态下的经典切换）
        SphericalCornerArrowButton(
            position = CornerWedgePosition.TOP_RIGHT,
            containerColor = palette.skyContainer,
            contentColor = palette.skyBright,
            onClick = { onOpenViewer(pageUrls, activePageIndex) },
            modifier = Modifier.align(Alignment.TopEnd).padding(5.dp).size(cornerSizeDp).zIndex(620f)
        ) {
            Text("⤢", fontSize = 14.sp, fontWeight = FontWeight.Black)
        }

        // 左下角：下载原图
        SphericalCornerArrowButton(
            position = CornerWedgePosition.BOTTOM_LEFT,
            containerColor = palette.violetContainer,
            contentColor = palette.violetBright,
            onClick = onDownload,
            modifier = Modifier.align(Alignment.BottomStart).padding(5.dp).size(cornerSizeDp).zIndex(620f)
        ) {
            Icon(painterResource(Res.drawable.download), contentDescription = "下载原图", modifier = Modifier.size(15.dp))
        }

        // 右下角：更多 / 全部评论面板
        SphericalCornerArrowButton(
            position = CornerWedgePosition.BOTTOM_RIGHT,
            containerColor = palette.roseContainer,
            contentColor = palette.roseBright,
            onClick = { onOpenComments(null) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(5.dp).size(cornerSizeDp).zIndex(620f)
        ) {
            Text("⋯", fontSize = 16.sp, fontWeight = FontWeight.Black)
        }

        // 仅在容器本身未提供顶栏时保留顶部居中极简切换
        if (showContainerControls) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 8.dp)
                    .zIndex(700f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(onClick = onSwitchToClassic, shape = CircleShape, color = palette.violetContainer, contentColor = palette.violetText) {
                    Text("经典", style = typography.labelSmall.copy(fontWeight = FontWeight.Black), modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                }
                if (!isPhone) {
                    DetailStyleSwitcher(presentationStyle = presentationStyle, sidebarSide = sidebarSide, onChangeStyle = onChangeStyle)
                }
                FilledTonalIconButton(
                    onClick = onClose,
                    shapes = IconButtonDefaults.shapes(),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = palette.roseSurface, contentColor = palette.roseBright),
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(painterResource(Res.drawable.clear), contentDescription = "关闭", modifier = Modifier.size(14.dp))
                }
            }
        }
    }
}

@Composable
private fun SphericalCornerArrowButton(
    position: CornerWedgePosition,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val shape = remember(position) { ExpressiveCornerArrowShape(position) }
    val innerAlign = when (position) {
        CornerWedgePosition.TOP_LEFT -> Alignment.TopStart
        CornerWedgePosition.TOP_RIGHT -> Alignment.TopEnd
        CornerWedgePosition.BOTTOM_LEFT -> Alignment.BottomStart
        CornerWedgePosition.BOTTOM_RIGHT -> Alignment.BottomEnd
    }
    val innerPad = PaddingValues(
        start = if (position == CornerWedgePosition.TOP_LEFT || position == CornerWedgePosition.BOTTOM_LEFT) 8.dp else 0.dp,
        end = if (position == CornerWedgePosition.TOP_RIGHT || position == CornerWedgePosition.BOTTOM_RIGHT) 8.dp else 0.dp,
        top = if (position == CornerWedgePosition.TOP_LEFT || position == CornerWedgePosition.TOP_RIGHT) 7.dp else 0.dp,
        bottom = if (position == CornerWedgePosition.BOTTOM_LEFT || position == CornerWedgePosition.BOTTOM_RIGHT) 7.dp else 0.dp
    )
    Box(
        modifier = modifier
            .clip(shape)
            .background(containerColor)
            .clickable(onClick = onClick)
            .padding(innerPad),
        contentAlignment = innerAlign
    ) {
        CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides contentColor) {
            content()
        }
    }
}

@Composable
private fun SphericalGraticuleBackdrop(
    viewLon: Float,
    viewLat: Float,
    isPhone: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val capRx = min(size.width * (if (isPhone) 0.96f else 0.68f), 820f * density)
        val capRy = min(size.height * (if (isPhone) 0.72f else 0.62f), 540f * density)
        val gridColor = Color(0x0FB5E8FF)

        for (lonDeg in -60..60 step 15) {
            val path = Path()
            var started = false
            for (latDeg in -52..52 step 6) {
                val rlon = lonDeg * SPHERICAL_DEG_TO_RAD - viewLon
                val rlat = latDeg * SPHERICAL_DEG_TO_RAD - viewLat
                val z3 = cos(rlon.toDouble()).toFloat() * cos(rlat.toDouble()).toFloat()
                if (z3 < 0.05f) continue
                val p = 1.72f / (1.72f + (1f - z3) * 1.18f)
                val x = cx + sin(rlon.toDouble()).toFloat() * cos(rlat.toDouble()).toFloat() * capRx * p
                val y = cy + sin(rlat.toDouble()).toFloat() * capRy * p
                if (!started) { path.moveTo(x, y); started = true } else path.lineTo(x, y)
            }
            drawPath(path, color = gridColor, style = Stroke(width = 1f))
        }
        for (latDeg in -45..45 step 15) {
            val path = Path()
            var started = false
            for (lonDeg in -64..64 step 6) {
                val rlon = lonDeg * SPHERICAL_DEG_TO_RAD - viewLon
                val rlat = latDeg * SPHERICAL_DEG_TO_RAD - viewLat
                val z3 = cos(rlon.toDouble()).toFloat() * cos(rlat.toDouble()).toFloat()
                if (z3 < 0.05f) continue
                val p = 1.72f / (1.72f + (1f - z3) * 1.18f)
                val x = cx + sin(rlon.toDouble()).toFloat() * cos(rlat.toDouble()).toFloat() * capRx * p
                val y = cy + sin(rlat.toDouble()).toFloat() * capRy * p
                if (!started) { path.moveTo(x, y); started = true } else path.lineTo(x, y)
            }
            drawPath(path, color = gridColor, style = Stroke(width = 1f))
        }

        val rimW = size.width * 0.96f
        val rimH = size.height * 0.92f
        drawOval(
            color = Color(0x22D6BAFF),
            topLeft = Offset((size.width - rimW) * 0.5f, (size.height - rimH) * 0.5f),
            size = Size(rimW, rimH),
            style = Stroke(width = 1.6f)
        )
    }
}
