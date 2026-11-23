package org.nsh07.pomodoro.ui.spherical

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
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
import kotlin.math.sin

/**
 * 真实 Ptilo 作品详情页的「球冠空间（Spherical Cap Interface）」实现：
 * 液态无缝填满视口，主图大面积居中展示，去除多余 HUD 遮挡（双击空白可回正视角）。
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

    val nodeCoords = remember {
        mutableStateMapOf<SphericalNodeId, SphericalCoord>().apply {
            putAll(presetNodeCoords(SphericalCapPreset.ARTWORK_FIRST))
        }
    }

    fun focusOnNode(id: SphericalNodeId) {
        val c = nodeCoords[id] ?: return
        velLon = 0f
        velLat = 0f
        targetCam = SphericalCoord(
            lonRad = c.lonRad.coerceIn(-SPHERICAL_MAX_LON_RAD, SPHERICAL_MAX_LON_RAD),
            latRad = c.latRad.coerceIn(-SPHERICAL_MAX_LAT_RAD, SPHERICAL_MAX_LAT_RAD)
        )
    }

    // 60fps 惯性衰减与球冠弹性回弹循环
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
        else 0.78f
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
            hasMultiPage = pageUrls.size > 1
        )

        // 1. 极微弱球冠经纬线背景（仅在接缝与边缘可见，作为空间暗示）
        SphericalGraticuleBackdrop(
            viewLon = viewLon,
            viewLat = viewLat,
            isPhone = isPhone,
            modifier = Modifier.fillMaxSize()
        )

        // 2. 液态球冠主视口（拖动转动球冠视角、双击空白平滑回正）
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(vwDp, vhDp) {
                    detectTapGestures(
                        onDoubleTap = {
                            velLon = 0f
                            velLat = 0f
                            targetCam = SphericalCoord(0f, 0f)
                        }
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
                            val scaleX = (size.width * 0.56f).coerceAtLeast(320f)
                            val scaleY = (size.height * 0.56f).coerceAtLeast(280f)
                            val rx = if (abs(viewLon) > SPHERICAL_MAX_LON_RAD) 0.32f else 1f
                            val ry = if (abs(viewLat) > SPHERICAL_MAX_LAT_RAD) 0.32f else 1f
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
                val outerShape = RoundedCornerShape(
                    topStart = node.radii.topStart.dp,
                    topEnd = node.radii.topEnd.dp,
                    bottomEnd = node.radii.bottomEnd.dp,
                    bottomStart = node.radii.bottomStart.dp
                )
                val edgeClipShape = SphericalEdgeClipShape(node.edgeClip)
                val offsetX = (node.centerX - node.widthDp * 0.5f).dp
                val offsetY = (node.centerY - node.heightDp * 0.5f).dp

                Box(
                    modifier = Modifier
                        .offset(x = offsetX, y = offsetY)
                        .size(width = node.widthDp.dp, height = node.heightDp.dp)
                        .zIndex(node.zIndex)
                        .graphicsLayer {
                            scaleX = node.scale
                            scaleY = node.scale
                            rotationX = node.rotationXDeg
                            rotationY = node.rotationYDeg
                            cameraDistance = 18f * density.density
                            alpha = node.alpha
                        }
                        .clip(edgeClipShape)
                ) {
                    val contentModifier = if (node.spec.id == SphericalNodeId.ARTIST) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier.fillMaxSize().clip(outerShape)
                    }
                    Box(modifier = contentModifier) {
                        when (node.spec.id) {
                            SphericalNodeId.ARTWORK -> SphericalArtworkNode(
                                illust = illust,
                                pageUrls = pageUrls,
                                activePageIndex = activePageIndex,
                                bookmarked = bookmarked,
                                isWatchLater = isWatchLater,
                                settings = settings,
                                radii = node.radii,
                                palette = palette,
                                isCentered = node.focus > 0.72f,
                                onCenterSelf = { focusOnNode(SphericalNodeId.ARTWORK) },
                                onOpenViewer = { onOpenViewer(pageUrls, activePageIndex) },
                                onBookmark = onBookmark,
                                onToggleWatchLater = { PtiloWatchLaterStore.toggle(illust) },
                                onDownload = onDownload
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
                                onCenterOrExpand = { if (node.focus < 0.72f) focusOnNode(SphericalNodeId.INFO) }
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
        }

        // 仅在容器本身未提供顶栏时（如圆顶展开独立态）保留右上角极简切换/关闭控制
        if (showContainerControls) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .zIndex(500f),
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
        val gridColor = Color(0x10B5E8FF)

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
            color = Color(0x1FD6BAFF),
            topLeft = Offset((size.width - rimW) * 0.5f, (size.height - rimH) * 0.5f),
            size = Size(rimW, rimH),
            style = Stroke(width = 1.5f)
        )
    }
}
