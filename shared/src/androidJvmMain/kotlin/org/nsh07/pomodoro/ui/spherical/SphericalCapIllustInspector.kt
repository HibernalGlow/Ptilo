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
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 椭圆焦点驱动液态球冠详情页：
 * - 四角以液态变形 Expressive 角楔 100% 填满极区两侧空隙（随顶部/底部展开自动拉长流动，零多余黑洞）；
 * - 鼠标悬停时外缘浮现跟随主题色与灰白珍珠光流动的「液态套索包裹膜」，明确标识当前套住的组件；
 * - 滑入新组件时以果冻流体弹簧拉向焦点放大，邻近组件产生物理排斥退让，内部移动零漂移不影响点击；
 * - 支持套索/拖拽灵敏度自定义，以及四角按钮与周边槽位长按拖拽互换或面板一键自定义。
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
    val themeAccent = colorScheme.primary

    var viewLon by remember { mutableFloatStateOf(0f) }
    var viewLat by remember { mutableFloatStateOf(0f) }
    var velLon by remember { mutableFloatStateOf(0f) }
    var velLat by remember { mutableFloatStateOf(0f) }
    var targetCam by remember { mutableStateOf<SphericalCoord?>(null) }
    var draggingSpace by remember { mutableStateOf(false) }

    // 灵敏度自定义（0.45x ~ 1.75x，同时影响鼠标套索响应与拖拽转动速度）
    var sensitivity by remember { mutableFloatStateOf(1.0f) }
    var showCustomizeSheet by remember { mutableStateOf(false) }

    // 鼠标流体套索状态 + 液态包裹膜流动相位
    var pointerActive by remember { mutableStateOf(false) }
    var pointerTargetDp by remember { mutableStateOf(Offset.Zero) }
    var lassoPosDp by remember { mutableStateOf(Offset.Zero) }
    var lassoVelX by remember { mutableFloatStateOf(0f) }
    var lassoVelY by remember { mutableFloatStateOf(0f) }
    var hoveredNodeId by remember { mutableStateOf<SphericalNodeId?>(null) }
    var hoveredProximity by remember { mutableFloatStateOf(0f) }
    var liquidPhase by remember { mutableFloatStateOf(0f) }

    val slotAssignment = remember {
        mutableStateMapOf<SphericalOrbitSlot, SphericalNodeId>().apply {
            putAll(defaultSphericalSlotAssignment())
        }
    }
    val cornerAssignment = remember {
        mutableStateMapOf<CornerWedgePosition, SphericalCornerAction>().apply {
            putAll(defaultSphericalCornerAssignment())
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
        targetCam = SphericalCoord(
            lonRad = lonRad.coerceIn(-SPHERICAL_MAX_LON_RAD, SPHERICAL_MAX_LON_RAD),
            latRad = latRad.coerceIn(-SPHERICAL_MAX_LAT_RAD, SPHERICAL_MAX_LAT_RAD)
        )
    }

    fun slotTargetCoord(slot: SphericalOrbitSlot?, strength: Float = 0.92f): SphericalCoord = when (slot) {
        SphericalOrbitSlot.TOP, SphericalOrbitSlot.TOP_AUX -> SphericalCoord(0f, -SPHERICAL_MAX_LAT_RAD * strength)
        SphericalOrbitSlot.LEFT -> SphericalCoord(-SPHERICAL_MAX_LON_RAD * strength, 0f)
        SphericalOrbitSlot.RIGHT -> SphericalCoord(SPHERICAL_MAX_LON_RAD * strength, 0f)
        SphericalOrbitSlot.ACTIONS_BAR -> SphericalCoord(0f, SPHERICAL_MAX_LAT_RAD * (strength * 0.45f))
        SphericalOrbitSlot.BOTTOM_LEFT -> SphericalCoord(-SPHERICAL_MAX_LON_RAD * 0.34f * strength, SPHERICAL_MAX_LAT_RAD * strength)
        SphericalOrbitSlot.BOTTOM_RIGHT -> SphericalCoord(SPHERICAL_MAX_LON_RAD * 0.34f * strength, SPHERICAL_MAX_LAT_RAD * strength)
        null -> SphericalCoord(0f, 0f)
    }

    fun focusOnSlot(slot: SphericalOrbitSlot?) {
        val c = slotTargetCoord(slot, 0.92f)
        focusOnCoord(c.lonRad, c.latRad)
    }

    val currentSensitivity by rememberUpdatedState(sensitivity)

    // 60fps 果冻流体弹簧 + 惯性边界回弹 + 液态包裹膜流动相位
    LaunchedEffect(Unit) {
        var lastNanos = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dtMs = ((now - lastNanos) / 1_000_000f).coerceIn(4f, 48f)
            val dtSec = dtMs / 1000f
            lastNanos = now

            if (pointerActive) {
                liquidPhase = (liquidPhase + dtSec * 2.1f) % (2f * PI.toFloat())
            }

            val sens = currentSensitivity
            // 粘滞缓慢渐变果冻流体弹簧（柔和阻尼，替代按住拖拽的连续流动手感）
            val stiffness = 42f * (0.55f + sens * 0.55f)
            val damping = 12.2f * (0.85f + sens * 0.15f)

            val target = targetCam
            if (target != null && !draggingSpace) {
                val sx = stepSphericalJellySpring(viewLon, target.lonRad, velLon, dtSec, stiffness = stiffness, damping = damping)
                val sy = stepSphericalJellySpring(viewLat, target.latRad, velLat, dtSec, stiffness = stiffness, damping = damping)
                viewLon = sx[0]
                velLon = sx[1]
                viewLat = sy[0]
                velLat = sy[1]
                if (sx[1] == 0f && sy[1] == 0f) {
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

            if (pointerActive) {
                val lx = stepSphericalJellySpring(lassoPosDp.x, pointerTargetDp.x, lassoVelX, dtSec, stiffness = 140f, damping = 17f)
                val ly = stepSphericalJellySpring(lassoPosDp.y, pointerTargetDp.y, lassoVelY, dtSec, stiffness = 140f, damping = 17f)
                lassoPosDp = Offset(lx[0], ly[0])
                lassoVelX = lx[1]
                lassoVelY = ly[1]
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
        val cornerWedges = projectSphericalCornerWedges(
            projected = projected,
            viewportWidthDp = vwDp,
            viewportHeightDp = vhDp,
            isPhone = isPhone
        )
        val latestProjected by rememberUpdatedState(projected)
        val hoveredNode = projected.firstOrNull { it.spec.id == hoveredNodeId }

        // 1. 椭圆球冠经纬网格背景
        SphericalGraticuleBackdrop(
            viewLon = viewLon,
            viewLat = viewLat,
            isPhone = isPhone,
            modifier = Modifier.fillMaxSize()
        )

        // 2. 连续渐变流体套索主视口（鼠标移动连续驱动流体焦点，内部缓动锁定不影响点击 + 保留原始拖拽）
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(vwDp, vhDp) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            when (event.type) {
                                PointerEventType.Exit -> {
                                    pointerActive = false
                                    hoveredNodeId = null
                                    hoveredProximity = 0f
                                }
                                PointerEventType.Enter, PointerEventType.Move -> {
                                    if (showCustomizeSheet) continue
                                    val change = event.changes.firstOrNull() ?: continue
                                    val posDp = Offset(change.position.x / density.density, change.position.y / density.density)
                                    val moveDeltaDp = if (pointerActive) hypot((posDp.x - pointerTargetDp.x).toDouble(), (posDp.y - pointerTargetDp.y).toDouble()).toFloat() else 0f
                                    if (!pointerActive) {
                                        lassoPosDp = posDp
                                        lassoVelX = 0f
                                        lassoVelY = 0f
                                    }
                                    pointerActive = true
                                    pointerTargetDp = posDp

                                    if (!draggingSpace && draggingSlot == null) {
                                        val hit = latestProjected.firstOrNull { n ->
                                            abs(posDp.x - n.centerX) <= n.widthDp * 0.5f &&
                                                abs(posDp.y - n.centerY) <= n.heightDp * 0.5f
                                        }
                                        if (hit != null) {
                                            val rx = (hit.widthDp * 0.5f).coerceAtLeast(16f)
                                            val ry = (hit.heightDp * 0.5f).coerceAtLeast(16f)
                                            val normDist = hypot(((posDp.x - hit.centerX) / rx).toDouble(), ((posDp.y - hit.centerY) / ry).toDouble()).toFloat()
                                            hoveredProximity = (1f - normDist).coerceIn(0f, 1f)
                                            val isNewNode = hit.spec.id != hoveredNodeId
                                            hoveredNodeId = hit.spec.id

                                            // 连续渐变的 2D 流体场：指针距中心越远、聚焦越深，告别二元跳变；
                                            // 在组件内部缓慢微动瞄准点击时保持锁定（零漂移）
                                            val nxPtr = ((posDp.x / vwDp.coerceAtLeast(1f)) * 2f - 1f).coerceIn(-1f, 1f)
                                            val nyPtr = ((posDp.y / vhDp.coerceAtLeast(1f)) * 2f - 1f).coerceIn(-1f, 1f)
                                            val radial = hypot(nxPtr.toDouble(), nyPtr.toDouble()).toFloat()
                                            val gain = sphericalSmoothstep((radial - 0.18f) / 0.78f) * currentSensitivity.coerceIn(0.55f, 1.35f)
                                            if (hit.spec.id == SphericalNodeId.ARTWORK) {
                                                if (isNewNode || moveDeltaDp > 2.5f) {
                                                    focusOnCoord(nxPtr * SPHERICAL_MAX_LON_RAD * 0.14f, nyPtr * SPHERICAL_MAX_LAT_RAD * 0.14f)
                                                }
                                            } else if (hit.spec.id != SphericalNodeId.ACTIONS) {
                                                if (isNewNode || moveDeltaDp > 3.2f) {
                                                    val fieldLon = (nxPtr * SPHERICAL_MAX_LON_RAD * gain).coerceIn(-SPHERICAL_MAX_LON_RAD, SPHERICAL_MAX_LON_RAD)
                                                    val fieldLat = (nyPtr * SPHERICAL_MAX_LAT_RAD * gain).coerceIn(-SPHERICAL_MAX_LAT_RAD, SPHERICAL_MAX_LAT_RAD)
                                                    val slotDest = slotTargetCoord(hit.slot, (0.58f + hoveredProximity * 0.34f).coerceAtMost(0.92f))
                                                    focusOnCoord(
                                                        sphericalLerp(fieldLon, slotDest.lonRad, 0.45f),
                                                        sphericalLerp(fieldLat, slotDest.latRad, 0.45f)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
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
                            val sens = currentSensitivity
                            val scaleX = ((size.width * 0.48f) / sens).coerceAtLeast(180f)
                            val scaleY = ((size.height * 0.48f) / sens).coerceAtLeast(180f)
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
                val isHovered = pointerActive && !draggingSpace && !showCustomizeSheet && hoveredNodeId == node.spec.id

                var repulseX = 0f
                var repulseY = 0f
                var jellyScale = 1f
                if (pointerActive && !draggingSpace && draggingSlot == null && hoveredNode != null) {
                    if (isHovered) {
                        jellyScale = 1f + hoveredProximity * 0.016f
                    } else {
                        val dx = node.centerX - hoveredNode.centerX
                        val dy = node.centerY - hoveredNode.centerY
                        val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1f)
                        val falloff = (1f - dist / (min(vwDp, vhDp) * 0.95f)).coerceIn(0f, 1f)
                        val pushDp = falloff * (3.2f + hoveredProximity * 2.2f) * currentSensitivity.coerceIn(0.6f, 1.4f)
                        repulseX = (dx / dist) * pushDp
                        repulseY = (dy / dist) * pushDp
                        jellyScale = 1f - falloff * 0.011f
                    }
                }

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

                val offsetX = (node.centerX - node.widthDp * 0.5f + repulseX).dp
                val offsetY = (node.centerY - node.heightDp * 0.5f + repulseY).dp

                Box(
                    modifier = Modifier
                        .offset(x = offsetX, y = offsetY)
                        .size(width = node.widthDp.dp, height = node.heightDp.dp)
                        .zIndex(if (isBeingDragged) 900f else if (isHovered) node.zIndex + 25f else node.zIndex)
                        .graphicsLayer {
                            val boost = if (isBeingDragged) 1.05f else jellyScale
                            scaleX = node.scale * boost
                            scaleY = node.scale * boost
                            rotationX = if (isBeingDragged || isHovered) 0f else node.rotationXDeg
                            rotationY = if (isBeingDragged || isHovered) 0f else node.rotationYDeg
                            cameraDistance = 18f * density.density
                            alpha = if (isBeingDragged) 0.94f else node.alpha
                        }
                        // 悬停套索液态包裹膜：灰白珍珠光 + 主题色流光，紧贴组件变形轮廓流动包裹
                        .drawWithContent {
                            drawContent()
                            if (isHovered) {
                                val outline = cardShape.createOutline(size, layoutDirection, this)
                                val cx = size.width * 0.5f
                                val cy = size.height * 0.5f
                                val orbitR = min(size.width, size.height) * 0.42f
                                val startOff = Offset(
                                    cx + cos(liquidPhase.toDouble()).toFloat() * orbitR,
                                    cy + sin(liquidPhase.toDouble()).toFloat() * orbitR
                                )
                                val endOff = Offset(
                                    cx - cos(liquidPhase.toDouble()).toFloat() * orbitR,
                                    cy - sin(liquidPhase.toDouble()).toFloat() * orbitR
                                )
                                val liquidBrush = Brush.linearGradient(
                                    colors = listOf(
                                        Color(0xD8F1F4FA),
                                        themeAccent.copy(alpha = 0.88f),
                                        Color(0x55DCE2EC),
                                        Color(0xE0FFFFFF)
                                    ),
                                    start = startOff,
                                    end = endOff
                                )
                                drawOutline(
                                    outline = outline,
                                    brush = liquidBrush,
                                    style = Stroke(width = (5.5f + hoveredProximity * 2.5f) * density.density),
                                    alpha = 0.28f
                                )
                                drawOutline(
                                    outline = outline,
                                    brush = liquidBrush,
                                    style = Stroke(width = (2.2f + hoveredProximity * 0.8f) * density.density),
                                    alpha = 0.92f
                                )
                            }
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

            // 3. 随极区高度液态伸展填充的 4 个 Expressive 角楔按钮（零空隙、支持功能自定义）
            cornerWedges.forEach { wedge ->
                val action = cornerAssignment[wedge.position] ?: SphericalCornerAction.CUSTOMIZE_MORE
                val (bg, fg) = when (action) {
                    SphericalCornerAction.BACK_OR_CENTER ->
                        if (isOffCenter) palette.limeBright to palette.limeOn else palette.tealContainer to palette.tealBright
                    SphericalCornerAction.FULLSCREEN -> palette.skyContainer to palette.skyBright
                    SphericalCornerAction.DOWNLOAD -> palette.violetContainer to palette.violetBright
                    SphericalCornerAction.CUSTOMIZE_MORE -> palette.roseContainer to palette.roseBright
                }
                val shape = ExpressiveCornerArrowShape(wedge.position, wedge.squeeze)
                Box(
                    modifier = Modifier
                        .offset(x = wedge.x.dp, y = wedge.y.dp)
                        .size(width = wedge.widthDp.dp, height = wedge.heightDp.dp)
                        .zIndex(620f)
                        .clip(shape)
                        .background(bg)
                        .clickable {
                            when (action) {
                                SphericalCornerAction.BACK_OR_CENTER -> if (isOffCenter) focusOnCoord(0f, 0f) else onClose()
                                SphericalCornerAction.FULLSCREEN -> onOpenViewer(pageUrls, activePageIndex)
                                SphericalCornerAction.DOWNLOAD -> onDownload()
                                SphericalCornerAction.CUSTOMIZE_MORE -> showCustomizeSheet = !showCustomizeSheet
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides fg) {
                        when (action) {
                            SphericalCornerAction.BACK_OR_CENTER -> Text(if (isOffCenter) "↺" else "←", fontSize = 15.sp, fontWeight = FontWeight.Black)
                            SphericalCornerAction.FULLSCREEN -> Text("⤢", fontSize = 14.sp, fontWeight = FontWeight.Black)
                            SphericalCornerAction.DOWNLOAD -> Icon(painterResource(Res.drawable.download), contentDescription = "下载原图", modifier = Modifier.size(16.dp))
                            SphericalCornerAction.CUSTOMIZE_MORE -> Text("⋯", fontSize = 16.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
        }

        // 4. 灵敏度 & 四角/槽位自定义轻浮层（点击「⋯」角楔展开）
        if (showCustomizeSheet) {
            SphericalCustomizeOverlay(
                sensitivity = sensitivity,
                cornerAssignment = cornerAssignment,
                palette = palette,
                onSensitivityChange = { sensitivity = it },
                onRotateCorners = {
                    val tl = cornerAssignment[CornerWedgePosition.TOP_LEFT] ?: SphericalCornerAction.BACK_OR_CENTER
                    val tr = cornerAssignment[CornerWedgePosition.TOP_RIGHT] ?: SphericalCornerAction.FULLSCREEN
                    val br = cornerAssignment[CornerWedgePosition.BOTTOM_RIGHT] ?: SphericalCornerAction.CUSTOMIZE_MORE
                    val bl = cornerAssignment[CornerWedgePosition.BOTTOM_LEFT] ?: SphericalCornerAction.DOWNLOAD
                    cornerAssignment[CornerWedgePosition.TOP_LEFT] = bl
                    cornerAssignment[CornerWedgePosition.TOP_RIGHT] = tl
                    cornerAssignment[CornerWedgePosition.BOTTOM_RIGHT] = tr
                    cornerAssignment[CornerWedgePosition.BOTTOM_LEFT] = br
                },
                onResetAll = {
                    sensitivity = 1.0f
                    slotAssignment.clear()
                    slotAssignment.putAll(defaultSphericalSlotAssignment())
                    cornerAssignment.clear()
                    cornerAssignment.putAll(defaultSphericalCornerAssignment())
                    focusOnCoord(0f, 0f)
                },
                onOpenFullComments = {
                    showCustomizeSheet = false
                    onOpenComments(null)
                },
                onDismiss = { showCustomizeSheet = false },
                modifier = Modifier.align(Alignment.Center).zIndex(850f)
            )
        }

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
private fun SphericalCustomizeOverlay(
    sensitivity: Float,
    cornerAssignment: Map<CornerWedgePosition, SphericalCornerAction>,
    palette: SphericalExpressivePalette,
    onSensitivityChange: (Float) -> Unit,
    onRotateCorners: () -> Unit,
    onResetAll: () -> Unit,
    onOpenFullComments: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = Color(0xF2151323),
        tonalElevation = 8.dp,
        modifier = modifier
            .widthIn(max = 310.dp)
            .fillMaxWidth(0.86f)
            .border(1.5.dp, palette.violetContainer, RoundedCornerShape(28.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("球冠空间自定义", style = typography.titleSmall.copy(fontWeight = FontWeight.Black), color = palette.violetText)
                Surface(onClick = onDismiss, shape = CircleShape, color = palette.roseSurface, contentColor = palette.roseBright) {
                    Text("完成", style = typography.labelSmall.copy(fontWeight = FontWeight.Black), modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("套索 / 拖拽灵敏度", style = typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = palette.skyText)
                    Text("${(sensitivity * 100).roundToInt()}%", style = typography.labelMedium.copy(fontWeight = FontWeight.Black), color = palette.skyBright)
                }
                Slider(
                    value = sensitivity,
                    onValueChange = onSensitivityChange,
                    valueRange = 0.45f..1.75f
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("柔和" to 0.65f, "标准" to 1.0f, "灵敏" to 1.45f).forEach { (label, value) ->
                        val active = abs(sensitivity - value) < 0.08f
                        Surface(
                            onClick = { onSensitivityChange(value) },
                            shape = CircleShape,
                            color = if (active) palette.skyBright else palette.skySurface,
                            contentColor = if (active) palette.skyOn else palette.skyText
                        ) {
                            Text(label, style = typography.labelSmall.copy(fontWeight = FontWeight.Black), modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "四角按键：左上 ${cornerAssignment[CornerWedgePosition.TOP_LEFT]?.label} · 右上 ${cornerAssignment[CornerWedgePosition.TOP_RIGHT]?.label}",
                    style = typography.labelSmall,
                    color = palette.tealText.copy(alpha = 0.85f)
                )
                Text(
                    text = "长按任意周边模块可拖拽互换上下左右位置",
                    style = typography.labelSmall,
                    color = palette.violetText.copy(alpha = 0.72f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(onClick = onRotateCorners, shape = CircleShape, color = palette.tealContainer, contentColor = palette.tealBright) {
                        Text("顺时针轮换四角", style = typography.labelSmall.copy(fontWeight = FontWeight.Black), modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                    }
                    Surface(onClick = onResetAll, shape = CircleShape, color = palette.cocoaContainer, contentColor = palette.cocoaBright) {
                        Text("恢复默认", style = typography.labelSmall.copy(fontWeight = FontWeight.Black), modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                    }
                }
            }

            Surface(
                onClick = onOpenFullComments,
                shape = CircleShape,
                color = palette.violetContainer,
                contentColor = palette.violetText,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(modifier = Modifier.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                    Text("打开全部评论面板 →", style = typography.labelMedium.copy(fontWeight = FontWeight.Black))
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
            color = Color(0x22D6BAFF),
            topLeft = Offset((size.width - rimW) * 0.5f, (size.height - rimH) * 0.5f),
            size = Size(rimW, rimH),
            style = Stroke(width = 1.6f)
        )
    }
}
