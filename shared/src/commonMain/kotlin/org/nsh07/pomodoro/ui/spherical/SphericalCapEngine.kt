package org.nsh07.pomodoro.ui.spherical

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

internal const val SPHERICAL_DEG_TO_RAD: Float = (PI / 180.0).toFloat()
internal const val SPHERICAL_MAX_LON_DEG: Float = 54f
internal const val SPHERICAL_MAX_LAT_DEG: Float = 44f
internal const val SPHERICAL_MAX_LON_RAD: Float = SPHERICAL_MAX_LON_DEG * SPHERICAL_DEG_TO_RAD
internal const val SPHERICAL_MAX_LAT_RAD: Float = SPHERICAL_MAX_LAT_DEG * SPHERICAL_DEG_TO_RAD

internal enum class SphericalCapPreset(val label: String) {
    ARTWORK_FIRST("A · 图片优先"),
    INFO_EXPLORE("B · 信息探索"),
    ORBITAL_STUDIO("C · 环状均衡")
}

internal enum class SphericalNodeId(val label: String) {
    ARTWORK("主图"),
    THUMBNAILS("多图"),
    ARTIST("画师"),
    INFO("信息"),
    TAGS("标签"),
    RELATED("推荐"),
    COMMENTS("评论")
}

/**
 * 围绕主图上下左右分布的液态槽位（支持长按拖拽互换自定义）。
 */
internal enum class SphericalOrbitSlot {
    TOP,
    LEFT,
    RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT,
    TOP_AUX
}

internal fun defaultSphericalSlotAssignment(): Map<SphericalOrbitSlot, SphericalNodeId> = mapOf(
    SphericalOrbitSlot.TOP to SphericalNodeId.ARTIST,
    SphericalOrbitSlot.LEFT to SphericalNodeId.RELATED,
    SphericalOrbitSlot.RIGHT to SphericalNodeId.TAGS,
    SphericalOrbitSlot.BOTTOM_LEFT to SphericalNodeId.INFO,
    SphericalOrbitSlot.BOTTOM_RIGHT to SphericalNodeId.COMMENTS,
    SphericalOrbitSlot.TOP_AUX to SphericalNodeId.THUMBNAILS
)

internal data class SphericalCoord(
    val lonRad: Float,
    val latRad: Float
) {
    val lonDeg: Float get() = lonRad / SPHERICAL_DEG_TO_RAD
    val latDeg: Float get() = latRad / SPHERICAL_DEG_TO_RAD
}

internal data class CornerRadiiDp(
    val topStart: Float,
    val topEnd: Float,
    val bottomEnd: Float,
    val bottomStart: Float,
    val innerMediaRadius: Float
)

/**
 * 液态形变参数（单位 dp）：
 * - 负值 (< 0f) 表示向卡片内部「内凹」（被主图矩形挤压贴合）；
 * - 正值 (> 0f) 表示向外「外凸」（被挤到外缘时沿球冠弧度鼓出）。
 */
internal data class LiquidDeformationDp(
    val topBow: Float = 0f,
    val rightBow: Float = 0f,
    val bottomBow: Float = 0f,
    val leftBow: Float = 0f
)

internal data class SphericalEdgeClipDp(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 0f,
    val bottom: Float = 0f,
    val cornerRadius: Float = 0f,
    val active: Boolean = false
)

internal data class SphericalNodeSpec(
    val id: SphericalNodeId,
    val widthDp: Float,
    val heightDp: Float,
    val paddingDp: Float,
    val centerRadii: FloatArray,
    val edgeRadii: FloatArray,
    val minScale: Float
)

internal data class ProjectedSphericalNode(
    val spec: SphericalNodeSpec,
    val slot: SphericalOrbitSlot?,
    val coord: SphericalCoord,
    val widthDp: Float,
    val heightDp: Float,
    val centerX: Float,
    val centerY: Float,
    val scale: Float,
    val focus: Float,
    val rotationXDeg: Float,
    val rotationYDeg: Float,
    val alpha: Float,
    val zIndex: Float,
    val radii: CornerRadiiDp,
    val deformation: LiquidDeformationDp,
    val edgeClip: SphericalEdgeClipDp
)

internal val DefaultSphericalNodeSpecs: List<SphericalNodeSpec> = listOf(
    SphericalNodeSpec(SphericalNodeId.ARTWORK, 368f, 446f, 0f, floatArrayOf(26f, 26f, 26f, 26f), floatArrayOf(32f, 32f, 32f, 32f), 0.80f),
    SphericalNodeSpec(SphericalNodeId.THUMBNAILS, 332f, 64f, 6f, floatArrayOf(28f, 28f, 28f, 28f), floatArrayOf(34f, 34f, 34f, 34f), 0.85f),
    SphericalNodeSpec(SphericalNodeId.ARTIST, 310f, 68f, 8f, floatArrayOf(32f, 32f, 32f, 32f), floatArrayOf(38f, 38f, 38f, 38f), 0.85f),
    SphericalNodeSpec(SphericalNodeId.INFO, 304f, 160f, 10f, floatArrayOf(26f, 20f, 26f, 22f), floatArrayOf(36f, 26f, 36f, 28f), 0.85f),
    SphericalNodeSpec(SphericalNodeId.TAGS, 296f, 140f, 10f, floatArrayOf(22f, 28f, 22f, 28f), floatArrayOf(30f, 38f, 30f, 38f), 0.85f),
    SphericalNodeSpec(SphericalNodeId.RELATED, 302f, 148f, 10f, floatArrayOf(28f, 22f, 22f, 28f), floatArrayOf(38f, 28f, 28f, 38f), 0.85f),
    SphericalNodeSpec(SphericalNodeId.COMMENTS, 308f, 156f, 10f, floatArrayOf(24f, 24f, 28f, 24f), floatArrayOf(34f, 34f, 38f, 34f), 0.85f)
)

internal fun presetCamera(preset: SphericalCapPreset): SphericalCoord = when (preset) {
    SphericalCapPreset.ARTWORK_FIRST -> SphericalCoord(0f, 0f)
    SphericalCapPreset.INFO_EXPLORE -> SphericalCoord(20f * SPHERICAL_DEG_TO_RAD, 12f * SPHERICAL_DEG_TO_RAD)
    SphericalCapPreset.ORBITAL_STUDIO -> SphericalCoord(-18f * SPHERICAL_DEG_TO_RAD, 0f)
}

internal fun presetNodeCoords(preset: SphericalCapPreset): Map<SphericalNodeId, SphericalCoord> {
    fun c(lonDeg: Float, latDeg: Float) = SphericalCoord(lonDeg * SPHERICAL_DEG_TO_RAD, latDeg * SPHERICAL_DEG_TO_RAD)
    return when (preset) {
        SphericalCapPreset.ARTWORK_FIRST -> mapOf(
            SphericalNodeId.ARTWORK to c(0f, 0f),
            SphericalNodeId.THUMBNAILS to c(0f, -38f),
            SphericalNodeId.ARTIST to c(0f, -32f),
            SphericalNodeId.RELATED to c(-36f, 0f),
            SphericalNodeId.TAGS to c(36f, 0f),
            SphericalNodeId.INFO to c(-22f, 34f),
            SphericalNodeId.COMMENTS to c(22f, 34f)
        )
        SphericalCapPreset.INFO_EXPLORE -> mapOf(
            SphericalNodeId.ARTWORK to c(-8f, -6f),
            SphericalNodeId.THUMBNAILS to c(-8f, -36f),
            SphericalNodeId.ARTIST to c(24f, -30f),
            SphericalNodeId.RELATED to c(-38f, 4f),
            SphericalNodeId.TAGS to c(34f, 0f),
            SphericalNodeId.INFO to c(18f, 32f),
            SphericalNodeId.COMMENTS to c(36f, 34f)
        )
        SphericalCapPreset.ORBITAL_STUDIO -> mapOf(
            SphericalNodeId.ARTWORK to c(0f, 0f),
            SphericalNodeId.THUMBNAILS to c(0f, -38f),
            SphericalNodeId.ARTIST to c(0f, -32f),
            SphericalNodeId.RELATED to c(-36f, 0f),
            SphericalNodeId.TAGS to c(36f, 0f),
            SphericalNodeId.INFO to c(-24f, 34f),
            SphericalNodeId.COMMENTS to c(24f, 34f)
        )
    }
}

internal fun sphericalLerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

internal fun sphericalSmoothstep(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

private data class PlacedLiquidBox(
    val spec: SphericalNodeSpec,
    val slot: SphericalOrbitSlot?,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float
) {
    val cx: Float get() = x + w * 0.5f
    val cy: Float get() = y + h * 0.5f
}

/**
 * 四向环绕弹性液态球冠布局引擎：
 * - 上、下、左、右全方向围绕主图无缝填满（仅 ~6dp 液态接缝），支持自定义槽位映射；
 * - 主图严格贴合真实纵横比（零黑边），四周组件按剩余间隙液态填充；
 * - 拖动球冠视角 (viewLonRad, viewLatRad) 时，朝向侧液态膨胀展开、对侧挤压贴边；
 * - 组件靠近主图矩形的边产生「内凹」包裹形变，贴近视口外缘的边产生「外凸」与大圆角贴边畸变。
 */
internal fun projectSphericalCapLayout(
    specs: List<SphericalNodeSpec>,
    coords: Map<SphericalNodeId, SphericalCoord>,
    viewLonRad: Float,
    viewLatRad: Float,
    viewportWidthDp: Float,
    viewportHeightDp: Float,
    isPhone: Boolean,
    illustAspectRatio: Float = 0.75f,
    hasMultiPage: Boolean = false,
    slotAssignment: Map<SphericalOrbitSlot, SphericalNodeId> = defaultSphericalSlotAssignment()
): List<ProjectedSphericalNode> {
    val vw = viewportWidthDp.coerceAtLeast(280f)
    val vh = viewportHeightDp.coerceAtLeast(360f)
    val pad = 6f
    val gap = 6f
    val usableW = (vw - pad * 2f).coerceAtLeast(240f)
    val usableH = (vh - pad * 2f).coerceAtLeast(300f)
    val aspect = illustAspectRatio.coerceIn(0.48f, 1.85f)
    val isCompact = isPhone || vw < 620f

    val specById = specs.associateBy { it.id }
    val heroSpec = specById[SphericalNodeId.ARTWORK] ?: return emptyList()

    // 归一化球冠旋转视角 [-1, 1]
    val nx = (viewLonRad / SPHERICAL_MAX_LON_RAD).coerceIn(-1f, 1f)
    val ny = (viewLatRad / SPHERICAL_MAX_LAT_RAD).coerceIn(-1f, 1f)

    // 1. 弹性计算上/中/下三层高度（TOP, MIDDLE[LEFT|HERO|RIGHT], BOTTOM）
    val baseTopFrac = if (isCompact) 0.11f else 0.13f
    val baseBotFrac = if (isCompact) 0.28f else 0.25f
    val topShift = (-ny * 0.16f).coerceIn(-0.06f, 0.20f)
    val botShift = (ny * 0.18f).coerceIn(-0.14f, 0.22f)

    val minTopH = 52f
    val minBotH = 88f
    var topH = ((usableH * (baseTopFrac + topShift))).coerceIn(minTopH, usableH * 0.34f)
    var botH = ((usableH * (baseBotFrac + botShift))).coerceIn(minBotH, usableH * 0.48f)
    val availMidH = (usableH - topH - botH - gap * 2f).coerceAtLeast(180f)

    // 2. 弹性计算左/中/右三列宽度，使主图严格贴合真实比例且四周无黑边
    val minSideW = if (isCompact) 42f else 96f
    val maxHeroWBySide = (usableW - minSideW * 2f - gap * 2f).coerceAtLeast(usableW * 0.42f)
    val idealHeroW = (availMidH * aspect).coerceIn(usableW * 0.46f, maxHeroWBySide)

    // 拖动球冠左右查看时：聚焦侧大幅膨胀，主图微缩让位，对侧被挤成弯月贴边条
    val sideFocusStrength = abs(nx)
    val heroW = (idealHeroW * (1f - sideFocusStrength * 0.22f)).coerceIn(usableW * 0.36f, maxHeroWBySide)
    val totalSideW = (usableW - heroW - gap * 2f).coerceAtLeast(minSideW * 2f)

    val leftShare = (0.5f - nx * 0.36f).coerceIn(0.18f, 0.82f)
    val leftW = (totalSideW * leftShare).coerceIn(minSideW, totalSideW - minSideW)
    val rightW = (totalSideW - leftW).coerceAtLeast(minSideW)

    // 根据主图宽度与真实比例微调中层高度，消除主图内部上下黑边
    val idealHeroH = (heroW / aspect).coerceIn(usableH * 0.32f, usableH - minTopH - minBotH - gap * 2f)
    val midH = sphericalLerp(availMidH, idealHeroH, 0.85f).coerceIn(170f, usableH - minTopH - minBotH - gap * 2f)
    val remVert = (usableH - midH - gap * 2f).coerceAtLeast(minTopH + minBotH)
    val topBotRatio = (topH / (topH + botH)).coerceIn(0.18f, 0.52f)
    topH = (remVert * topBotRatio).coerceIn(minTopH, remVert - minBotH)
    botH = (remVert - topH).coerceAtLeast(minBotH)

    val heroX = pad + leftW + gap
    val heroY = pad + topH + gap
    val rightX = heroX + heroW + gap
    val botY = heroY + midH + gap

    // 3. 按槽位放置所有组件（全部 4 个方向：TOP、LEFT、RIGHT、BOTTOM）
    val placed = mutableListOf<PlacedLiquidBox>()
    placed += PlacedLiquidBox(heroSpec, null, heroX, heroY, heroW, midH)

    val topId = slotAssignment[SphericalOrbitSlot.TOP] ?: SphericalNodeId.ARTIST
    val auxId = slotAssignment[SphericalOrbitSlot.TOP_AUX] ?: SphericalNodeId.THUMBNAILS
    if (hasMultiPage && auxId != topId) {
        val auxW = (usableW * 0.36f).coerceIn(112f, 220f)
        val mainTopW = (usableW - auxW - gap).coerceAtLeast(120f)
        specById[topId]?.let { placed += PlacedLiquidBox(it, SphericalOrbitSlot.TOP, pad, pad, mainTopW, topH) }
        specById[auxId]?.let { placed += PlacedLiquidBox(it, SphericalOrbitSlot.TOP_AUX, pad + mainTopW + gap, pad, auxW, topH) }
    } else {
        specById[topId]?.let { placed += PlacedLiquidBox(it, SphericalOrbitSlot.TOP, pad, pad, usableW, topH) }
    }

    val leftId = slotAssignment[SphericalOrbitSlot.LEFT] ?: SphericalNodeId.RELATED
    specById[leftId]?.let {
        placed += PlacedLiquidBox(it, SphericalOrbitSlot.LEFT, pad, heroY, leftW, midH)
    }

    val rightId = slotAssignment[SphericalOrbitSlot.RIGHT] ?: SphericalNodeId.TAGS
    specById[rightId]?.let {
        placed += PlacedLiquidBox(it, SphericalOrbitSlot.RIGHT, rightX, heroY, rightW, midH)
    }

    val botLeftId = slotAssignment[SphericalOrbitSlot.BOTTOM_LEFT] ?: SphericalNodeId.INFO
    val botRightId = slotAssignment[SphericalOrbitSlot.BOTTOM_RIGHT] ?: SphericalNodeId.COMMENTS
    val botSplit = (0.50f - nx * 0.16f).coerceIn(0.32f, 0.68f)
    val botLeftW = ((usableW - gap) * botSplit).coerceAtLeast(96f)
    val botRightW = (usableW - gap - botLeftW).coerceAtLeast(96f)
    specById[botLeftId]?.let {
        placed += PlacedLiquidBox(it, SphericalOrbitSlot.BOTTOM_LEFT, pad, botY, botLeftW, botH)
    }
    specById[botRightId]?.let {
        placed += PlacedLiquidBox(it, SphericalOrbitSlot.BOTTOM_RIGHT, pad + botLeftW + gap, botY, botRightW, botH)
    }

    // 4. 计算球冠 3D 倾角、边缘贴合大圆角、以及被主图矩形挤压产生的「内凹 / 外凸」液态畸变
    val cx = vw * 0.5f
    val cy = vh * 0.5f
    val heroLeft = heroX
    val heroRight = heroX + heroW
    val heroTop = heroY
    val heroBottom = heroY + midH

    return placed.map { box ->
        val normLon = ((box.cx - cx) / (vw * 0.5f)).coerceIn(-1f, 1f) * SPHERICAL_MAX_LON_RAD
        val normLat = ((box.cy - cy) / (vh * 0.5f)).coerceIn(-1f, 1f) * SPHERICAL_MAX_LAT_RAD
        val coord = coords[box.spec.id] ?: SphericalCoord(normLon, normLat)

        val rlon = normLon - viewLonRad
        val rlat = normLat - viewLatRad
        val cosLat = cos(rlat.toDouble()).toFloat()
        val z3 = (cos(rlon.toDouble()).toFloat() * cosLat).coerceIn(-1f, 1f)
        val angDist = acos(z3).toFloat()
        val rawFocus = (1f - angDist / 1.08f).coerceIn(0f, 1f)
        val focus = if (box.spec.id == SphericalNodeId.ARTWORK && abs(nx) < 0.18f && abs(ny) < 0.18f) {
            max(rawFocus, 0.94f)
        } else {
            rawFocus
        }

        val squeeze = (1f - focus).coerceIn(0f, 1f)
        val isHero = box.spec.id == SphericalNodeId.ARTWORK

        // 判断该卡片的 4 条边是否贴靠外缘（外凸 + 大圆角）或紧贴主图矩形（内凹包裹）
        val touchesOuterL = box.x <= pad + 2f
        val touchesOuterR = (box.x + box.w) >= vw - pad - 2f
        val touchesOuterT = box.y <= pad + 2f
        val touchesOuterB = (box.y + box.h) >= vh - pad - 2f

        val facesHeroR = !isHero && abs((box.x + box.w) - heroLeft) <= gap + 8f && box.y < heroBottom && (box.y + box.h) > heroTop
        val facesHeroL = !isHero && abs(box.x - heroRight) <= gap + 8f && box.y < heroBottom && (box.y + box.h) > heroTop
        val facesHeroB = !isHero && abs((box.y + box.h) - heroTop) <= gap + 8f && box.x < heroRight && (box.x + box.w) > heroLeft
        val facesHeroT = !isHero && abs(box.y - heroBottom) <= gap + 8f && box.x < heroRight && (box.x + box.w) > heroLeft

        // 自适应边缘圆角：贴外缘的角更大更圆润（模拟贴合设备/球冠弧边），贴主图或内缝的角更紧致
        val rimCorner = sphericalLerp(28f, 40f, squeeze)
        val innerCorner = sphericalLerp(16f, 12f, squeeze)
        val tl = if (isHero) 26f else if (touchesOuterL && touchesOuterT) rimCorner + 4f else if (touchesOuterL || touchesOuterT) rimCorner else innerCorner
        val tr = if (isHero) 26f else if (touchesOuterR && touchesOuterT) rimCorner + 4f else if (touchesOuterR || touchesOuterT) rimCorner else innerCorner
        val br = if (isHero) 26f else if (touchesOuterR && touchesOuterB) rimCorner + 4f else if (touchesOuterR || touchesOuterB) rimCorner else innerCorner
        val bl = if (isHero) 26f else if (touchesOuterL && touchesOuterB) rimCorner + 4f else if (touchesOuterL || touchesOuterB) rimCorner else innerCorner

        val radii = CornerRadiiDp(
            topStart = min(tl, min(box.w, box.h) * 0.46f),
            topEnd = min(tr, min(box.w, box.h) * 0.46f),
            bottomEnd = min(br, min(box.w, box.h) * 0.46f),
            bottomStart = min(bl, min(box.w, box.h) * 0.46f),
            innerMediaRadius = if (isHero) 24f else 14f
        )

        // 液态形变畸变：靠近主图矩形的边内凹 (<0)，贴外缘被挤压时外凸 (>0)
        val maxBowX = min(box.w * 0.16f, 14f)
        val maxBowY = min(box.h * 0.16f, 13f)
        val squeezeBoost = 0.55f + squeeze * 0.45f
        val deformation = if (isHero) {
            LiquidDeformationDp()
        } else {
            LiquidDeformationDp(
                topBow = when {
                    facesHeroT -> -(maxBowY * 0.78f * squeezeBoost)
                    touchesOuterT -> (maxBowY * 0.42f * squeezeBoost)
                    else -> 0f
                },
                rightBow = when {
                    facesHeroR -> -(maxBowX * 0.85f * squeezeBoost)
                    touchesOuterR -> (maxBowX * 0.45f * squeezeBoost)
                    else -> 0f
                },
                bottomBow = when {
                    facesHeroB -> -(maxBowY * 0.78f * squeezeBoost)
                    touchesOuterB -> (maxBowY * 0.42f * squeezeBoost)
                    else -> 0f
                },
                leftBow = when {
                    facesHeroL -> -(maxBowX * 0.85f * squeezeBoost)
                    touchesOuterL -> (maxBowX * 0.45f * squeezeBoost)
                    else -> 0f
                }
            )
        }

        val rotY = ((rlon / SPHERICAL_DEG_TO_RAD) * (if (isHero) 0.12f else 0.24f)).coerceIn(-14f, 14f)
        val rotX = (-(rlat / SPHERICAL_DEG_TO_RAD) * (if (isHero) 0.10f else 0.22f)).coerceIn(-12f, 12f)
        val alpha = (0.80f + focus * 0.20f).coerceIn(0.76f, 1f)
        val zIndex = if (isHero) 120f else focus * 100f

        ProjectedSphericalNode(
            spec = box.spec,
            slot = box.slot,
            coord = coord,
            widthDp = box.w,
            heightDp = box.h,
            centerX = box.cx,
            centerY = box.cy,
            scale = 1f,
            focus = focus,
            rotationXDeg = rotX,
            rotationYDeg = rotY,
            alpha = alpha,
            zIndex = zIndex,
            radii = radii,
            deformation = deformation,
            edgeClip = SphericalEdgeClipDp()
        )
    }
}

/**
 * 单帧球冠惯性衰减与球冠边界弹性恢复步进。
 */
internal fun stepSphericalCameraInertia(
    lonRad: Float,
    latRad: Float,
    velLon: Float,
    velLat: Float,
    dtMs: Float
): FloatArray {
    val dtFactor = (dtMs / 16.667f).coerceIn(0.2f, 2.5f)
    var nextLon = lonRad + velLon * dtFactor
    var nextLat = latRad + velLat * dtFactor
    val decay = 0.915f.pow(dtFactor)
    var nextVelLon = velLon * decay
    var nextVelLat = velLat * decay

    val elastic = 1f - 0.76f.pow(dtFactor)
    if (abs(nextLon) > SPHERICAL_MAX_LON_RAD) {
        val excess = nextLon - sign(nextLon) * SPHERICAL_MAX_LON_RAD
        nextLon -= excess * elastic
        nextVelLon *= 0.6f
    }
    if (abs(nextLat) > SPHERICAL_MAX_LAT_RAD) {
        val excess = nextLat - sign(nextLat) * SPHERICAL_MAX_LAT_RAD
        nextLat -= excess * elastic
        nextVelLat *= 0.6f
    }
    if (abs(nextVelLon) < 0.00008f) nextVelLon = 0f
    if (abs(nextVelLat) < 0.00008f) nextVelLat = 0f
    return floatArrayOf(nextLon, nextLat, nextVelLon, nextVelLat)
}
