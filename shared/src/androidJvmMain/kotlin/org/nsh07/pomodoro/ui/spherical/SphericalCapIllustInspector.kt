package org.nsh07.pomodoro.ui.spherical

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 真实 Ptilo 作品详情页的「液态球冠空间（Spherical Cap Interface）」实现：
 * - 上下左右全方向环绕主图无缝液态填充，主图按真实比例大面积呈现（零黑边）；
 * - 周边组件贴近主图矩形时自动「内凹」包裹、贴近外缘时自动「外凸」并自适应边缘圆角；
 * - 收藏/稍后再看/下载/全屏作为独立浮动操作岛悬浮且可自由拖动；
 * - 长按任意周边组件并拖拽到另一组件上即可自由互换上下左右位置，双击空白平滑回正视角。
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

    // 支持用户长按拖拽互换上下左右任意组件的槽位
    val slotAssignment = remember {
        mutableStateMapOf<SphericalOrbitSlot, SphericalNodeId>().apply {
            putAll(defaultSphericalSlotAssignment())
        }
    }
    var draggingSlot by remember { mutableStateOf<SphericalOrbitSlot?>(null) }
    var dragPointerDp by remember { mutableStateOf(Offset.Zero) }
    var hoverSwapSlot by remember { mutableStateOf<SphericalOrbitSlot?>(null) }

    // 独立浮动操作岛的可自由拖动偏移量
    var dockOffsetX by remember { mutableFloatStateOf(0f) }
    var dockOffsetY by remember { mutableFloatStateOf(0f) }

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

    // 60fps 惯性衰减与球冠边界弹性回弹循环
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

        // 1. 极微弱球冠经纬网格（仅在液态接缝处隐约透出）
        SphericalGraticuleBackdrop(
            viewLon = viewLon,
            viewLat = viewLat,
            isPhone = isPhone,
            modifier = Modifier.fillMaxSize()
        )

        // 2. 四向液态球冠交互画布（拖动旋转视角、双击回正）
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(vwDp, vhDp) {
                    detectTapGestures(
                        onDoubleTap = { focusOnCoord(0f, 0f) }
                    )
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
                            val scaleX = (size.width * 0.56f).coerceAtLeast(300f)
                            val scaleY = (size.height * 0.56f).coerceAtLeast(280f)
                            val rx = if (abs(viewLon) > SPHERICAL_MAX_LON_RAD) 0.30f else 1f
                            val ry = if (abs(viewLat) > SPHERICAL_MAX_LAT_RAD) 0.30f else 1f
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
                                            val startDp = Offset(
                                                x = (node.centerX - node.widthDp * 0.5f) + startOffset.x / density.density,
                                                y = (node.centerY - node.heightDp * 0.5f) + startOffset.y / density.density
                                            )
                                            dragPointerDp = startDp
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
                        SphericalNodeId.THUMBNAILS -> SphericalThumbnailsNode(
                            pageUrls = pageUrls,
                            activePageIndex = activePageIndex,
                            settings = settings,
                            palette = palette,
                            onSelectPage = onSelectPage
                        )
                        SphericalNodeId.ARTIST -> SphericalArtistNode(
                            illust = illust,
                            settings = settings,
                            palette = palette,
                            onOpenArtist = onOpenArtist
                        )
                        SphericalNodeId.INFO -> SphericalInfoNode(
                            illust = illust,
                            caption = detailCaption,
                            palette = palette,
                            onCenterOrExpand = {
                                if (node.focus < 0.72f) focusOnCoord(node.coord.lonRad, node.coord.latRad)
                            }
                        )
                        SphericalNodeId.TAGS -> SphericalTagsNode(
                            illust = illust,
                            detailTags = detailTags,
                            palette = palette,
                            onTagClick = onTagClick
                        )
                        SphericalNodeId.RELATED -> SphericalRelatedNode(
                            relatedItems = relatedItems,
                            status = relatedStatus,
                            settings = settings,
                            palette = palette,
                            onSelectRelated = onSelectRelated
                        )
                        SphericalNodeId.COMMENTS -> SphericalCommentsNode(
                            comments = comments,
                            status = commentsStatus,
                            palette = palette,
                            onOpenFullComments = onOpenComments
                        )
                    }
                }
            }
        }

        // 3. 独立浮动操作岛（收藏 / 稍后再看 / 下载 / 全屏），默认悬浮于主图下缘且可自由拖动
        val heroNode = projected.firstOrNull { it.spec.id == SphericalNodeId.ARTWORK }
        val defaultDockYDp = if (heroNode != null) {
            (heroNode.centerY + heroNode.heightDp * 0.5f - 28f).coerceIn(56f, vhDp - 58f)
        } else {
            vhDp * 0.62f
        }
        val maxDragX = with(density) { (vwDp * 0.36f).dp.toPx() }
        val maxDragY = with(density) { (vhDp * 0.40f).dp.toPx() }

        SphericalFloatingActionDock(
            bookmarked = bookmarked,
            isWatchLater = isWatchLater,
            palette = palette,
            onBookmark = onBookmark,
            onToggleWatchLater = { PtiloWatchLaterStore.toggle(illust) },
            onDownload = onDownload,
            onOpenViewer = { onOpenViewer(pageUrls, activePageIndex) },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = defaultDockYDp.dp)
                .offset { IntOffset(dockOffsetX.roundToInt(), dockOffsetY.roundToInt()) }
                .zIndex(650f)
                .pointerInput(vwDp, vhDp) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        dockOffsetX = (dockOffsetX + dragAmount.x).coerceIn(-maxDragX, maxDragX)
                        dockOffsetY = (dockOffsetY + dragAmount.y).coerceIn(-maxDragY, maxDragY)
                    }
                }
        )

        // 4. 仅在容器本身未提供顶栏时保留右上角极简控制
        if (showContainerControls) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .zIndex(700f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onSwitchToClassic,
                    shape = CircleShape,
                    color = palette.violetContainer,
                    contentColor = palette.violetText
                ) {
                    Text(
                        text = "经典",
                        style = typography.labelSmall.copy(fontWeight = FontWeight.Black),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
                if (!isPhone) {
                    DetailStyleSwitcher(
                        presentationStyle = presentationStyle,
                        sidebarSide = sidebarSide,
                        onChangeStyle = onChangeStyle
                    )
                }
                FilledTonalIconButton(
                    onClick = onClose,
                    shapes = IconButtonDefaults.shapes(),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = palette.roseSurface,
                        contentColor = palette.roseBright
                    ),
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(painterResource(Res.drawable.clear), contentDescription = "关闭", modifier = Modifier.size(15.dp))
                }
            }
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
            color = Color(0x1BD6BAFF),
            topLeft = Offset((size.width - rimW) * 0.5f, (size.height - rimH) * 0.5f),
            size = Size(rimW, rimH),
            style = Stroke(width = 1.5f)
        )
    }
}
