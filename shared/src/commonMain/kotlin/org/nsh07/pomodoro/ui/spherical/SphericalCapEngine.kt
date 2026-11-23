package org.nsh07.pomodoro.ui.spherical

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign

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

internal enum class SphericalOrbitSlot {
    TOP,
    LEFT,
    RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT,
    TOP_AUX
}

internal enum class CornerWedgePosition {
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT
}

internal enum class SphericalCornerAction(val label: String) {
    BACK_OR_CENTER("返回/回中"),
    SWITCH_CLASSIC("切换经典"),
    OPEN_COMMENTS("全部评论"),
    CUSTOMIZE_MORE("自定义/更多")
}

internal enum class DispersedActionKind {
    BOOKMARK,
    WATCH_LATER,
    FULLSCREEN,
    DOWNLOAD
}

internal data class ProjectedActionDroplet(
    val kind: DispersedActionKind,
    val x: Float,
    val y: Float,
    val widthDp: Float,
    val heightDp: Float
)

internal fun defaultSphericalCornerAssignment(): Map<CornerWedgePosition, SphericalCornerAction> = mapOf(
    CornerWedgePosition.TOP_LEFT to SphericalCornerAction.BACK_OR_CENTER,
    CornerWedgePosition.TOP_RIGHT to SphericalCornerAction.SWITCH_CLASSIC,
    CornerWedgePosition.BOTTOM_LEFT to SphericalCornerAction.OPEN_COMMENTS,
    CornerWedgePosition.BOTTOM_RIGHT to SphericalCornerAction.CUSTOMIZE_MORE
)

internal data class ProjectedCornerWedge(
    val position: CornerWedgePosition,
    val x: Float,
    val y: Float,
    val widthDp: Float,
    val heightDp: Float,
    val squeeze: Float
)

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
    SphericalNodeSpec(SphericalNodeId.ARTWORK, 368f, 446f, 0f, floatArrayOf(24f, 24f, 24f, 24f), floatArrayOf(30f, 30f, 30f, 30f), 0.78f),
    SphericalNodeSpec(SphericalNodeId.THUMBNAILS, 332f, 52f, 6f, floatArrayOf(26f, 26f, 26f, 26f), floatArrayOf(34f, 34f, 34f, 34f), 0.85f),
    SphericalNodeSpec(SphericalNodeId.ARTIST, 310f, 54f, 8f, floatArrayOf(28f, 28f, 28f, 28f), floatArrayOf(38f, 38f, 38f, 38f), 0.85f),
    SphericalNodeSpec(SphericalNodeId.INFO, 304f, 140f, 10f, floatArrayOf(24f, 18f, 24f, 20f), floatArrayOf(36f, 26f, 36f, 28f), 0.85f),
    SphericalNodeSpec(SphericalNodeId.TAGS, 296f, 140f, 10f, floatArrayOf(20f, 26f, 20f, 26f), floatArrayOf(30f, 38f, 30f, 38f), 0.85f),
    SphericalNodeSpec(SphericalNodeId.RELATED, 302f, 148f, 10f, floatArrayOf(26f, 20f, 20f, 26f), floatArrayOf(38f, 28f, 28f, 38f), 0.85f),
    SphericalNodeSpec(SphericalNodeId.COMMENTS, 308f, 140f, 10f, floatArrayOf(22f, 22f, 26f, 22f), floatArrayOf(34f, 34f, 38f, 34f), 0.85f)
)

internal fun presetCamera(preset: SphericalCapPreset): SphericalCoord = when (preset) {
    SphericalCapPreset.ARTWORK_FIRST -> SphericalCoord(0f, 0f)
    SphericalCapPreset.INFO_EXPLORE -> SphericalCoord(24f * SPHERICAL_DEG_TO_RAD, 16f * SPHERICAL_DEG_TO_RAD)
    SphericalCapPreset.ORBITAL_STUDIO -> SphericalCoord(-24f * SPHERICAL_DEG_TO_RAD, 0f)
}

internal fun presetNodeCoords(preset: SphericalCapPreset): Map<SphericalNodeId, SphericalCoord> {
    fun c(lonDeg: Float, latDeg: Float) = SphericalCoord(lonDeg * SPHERICAL_DEG_TO_RAD, latDeg * SPHERICAL_DEG_TO_RAD)
    return mapOf(
        SphericalNodeId.ARTWORK to c(0f, 0f),
        SphericalNodeId.THUMBNAILS to c(18f, -38f),
        SphericalNodeId.ARTIST to c(0f, -38f),
        SphericalNodeId.RELATED to c(-44f, 0f),
        SphericalNodeId.TAGS to c(44f, 0f),
        SphericalNodeId.INFO to c(-24f, 38f),
        SphericalNodeId.COMMENTS to c(24f, 38f)
    )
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
 * 最小空隙液态球冠求解算法：
 * - 取消横贯底部的长条操作栏，把收藏/稍后再看/全屏/下载拆散为独立液态水滴，直接流进左右边缘余隙；
 * - 主图严格贴合真实纵横比（零黑边），余隙自动回填给相邻模块；
 * - 支持四角 Expressive Arrow 开关：开启时南北两极自动向内收口，配合球冠超椭圆畸变形成鲜明球体观感。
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
    slotAssignment: Map<SphericalOrbitSlot, SphericalNodeId> = defaultSphericalSlotAssignment(),
    cornerArrowsEnabled: Boolean = true
): List<ProjectedSphericalNode> {
    val vw = viewportWidthDp.coerceAtLeast(280f)
    val vh = viewportHeightDp.coerceAtLeast(360f)
    val pad = 5f
    val gap = 5f
    val usableW = (vw - pad * 2f).coerceAtLeast(240f)
    val usableH = (vh - pad * 2f).coerceAtLeast(300f)
    val aspect = illustAspectRatio.coerceIn(0.45f, 1.90f)
    val isCompact = isPhone || vw < 620f

    val specById = specs.associateBy { it.id }
    val heroSpec = specById[SphericalNodeId.ARTWORK] ?: return emptyList()

    val nx = (viewLonRad / SPHERICAL_MAX_LON_RAD).coerceIn(-1f, 1f)
    val ny = (viewLatRad / SPHERICAL_MAX_LAT_RAD).coerceIn(-1f, 1f)
    val leftPull = (-nx).coerceIn(0f, 1f)
    val rightPull = nx.coerceIn(0f, 1f)
    val topPull = (-ny).coerceIn(0f, 1f)
    val botPull = ny.coerceIn(0f, 1f)

    // 1. 水平流体分配（LEFT | HERO | RIGHT）
    val restSideW = if (isCompact) 38f else 56f
    val minSideW = if (isCompact) 28f else 40f
    val maxExpandedSideW = usableW * (if (isCompact) 0.62f else 0.52f)

    var leftW = when {
        leftPull > 0f -> sphericalLerp(restSideW, maxExpandedSideW, sphericalSmoothstep(leftPull))
        rightPull > 0f -> sphericalLerp(restSideW, minSideW, sphericalSmoothstep(rightPull))
        else -> restSideW
    }
    var rightW = when {
        rightPull > 0f -> sphericalLerp(restSideW, maxExpandedSideW, sphericalSmoothstep(rightPull))
        leftPull > 0f -> sphericalLerp(restSideW, minSideW, sphericalSmoothstep(leftPull))
        else -> restSideW
    }
    val minHeroW = usableW * 0.26f
    var heroW = (usableW - leftW - rightW - gap * 2f).coerceAtLeast(minHeroW)
    val overW = (leftW + heroW + rightW + gap * 2f) - usableW
    if (overW > 0f) {
        val sideSum = (leftW + rightW).coerceAtLeast(1f)
        leftW = (leftW - overW * (leftW / sideSum)).coerceAtLeast(minSideW)
        rightW = (rightW - overW * (rightW / sideSum)).coerceAtLeast(minSideW)
        heroW = (usableW - leftW - rightW - gap * 2f).coerceAtLeast(minHeroW)
    }

    // 2. 垂直流体分配（TOP | HERO | BOTTOM — 不再被长条操作栏截断！）
    val restTopH = 46f
    val minTopH = 36f
    val maxTopH = usableH * 0.44f

    val restBotH = 62f
    val minBotH = 42f
    val maxBotH = usableH * 0.54f

    var topH = when {
        topPull > 0f -> sphericalLerp(restTopH, maxTopH, sphericalSmoothstep(topPull))
        botPull > 0f -> sphericalLerp(restTopH, minTopH, sphericalSmoothstep(botPull))
        else -> restTopH
    }
    var botH = when {
        botPull > 0f -> sphericalLerp(restBotH, maxBotH, sphericalSmoothstep(botPull))
        topPull > 0f -> sphericalLerp(restBotH, minBotH, sphericalSmoothstep(topPull))
        else -> restBotH
    }

    // 3. 最小空隙耦合求解：主图严格贴合真实纵横比，余隙液态回填给相邻模块
    val availMidH = (usableH - topH - botH - gap * 2f).coerceAtLeast(120f)
    val naturalHeroH = heroW / aspect
    val midH: Float
    if (naturalHeroH < availMidH * 0.96f) {
        midH = naturalHeroH.coerceIn(112f, availMidH)
        val freedV = (availMidH - midH).coerceAtLeast(0f)
        val topWeight = (0.36f + topPull * 0.28f - botPull * 0.16f).coerceIn(0.20f, 0.72f)
        topH += freedV * topWeight
        botH += freedV * (1f - topWeight)
    } else if (naturalHeroH > availMidH * 1.04f) {
        midH = availMidH
        val fitHeroW = (midH * aspect).coerceIn(minHeroW, heroW)
        val freedW = (heroW - fitHeroW).coerceAtLeast(0f)
        heroW = fitHeroW
        val leftShare = (0.50f + (leftPull - rightPull) * 0.32f).coerceIn(0.18f, 0.82f)
        leftW += freedW * leftShare
        rightW += freedW * (1f - leftShare)
    } else {
        midH = availMidH
    }

    val sumV = topH + midH + botH + gap * 2f
    if (abs(sumV - usableH) > 0.5f) {
        botH = (botH + (usableH - sumV)).coerceAtLeast(minBotH)
    }

    val heroX = pad + leftW + gap
    val heroY = pad + topH + gap
    val rightX = heroX + heroW + gap
    val botY = heroY + midH + gap

    // 若开启四角 Expressive Arrow，南北极水平收口为四角弧形箭头腾出球冠弧面
    val cornerInset = if (cornerArrowsEnabled) (if (isCompact) 48f else 58f) else 0f
    val poleX = pad + cornerInset
    val poleW = (usableW - cornerInset * 2f).coerceAtLeast(160f)

    // 当左右侧翼处于窄边压缩态时，顶部腾出空间给分散的液态操作水滴（收藏/稍看在左，全屏/下载在右），
    // 消除左侧/右侧边缘组件用不完整个高度造成的空余！
    val leftReserveTop = if (leftW < 105f && midH > 220f) 92f else 0f
    val rightReserveTop = if (rightW < 105f && midH > 220f) 92f else 0f

    val placed = mutableListOf<PlacedLiquidBox>()
    placed += PlacedLiquidBox(heroSpec, null, heroX, heroY, heroW, midH)

    val topId = slotAssignment[SphericalOrbitSlot.TOP] ?: SphericalNodeId.ARTIST
    val auxId = slotAssignment[SphericalOrbitSlot.TOP_AUX] ?: SphericalNodeId.THUMBNAILS
    if (hasMultiPage && auxId != topId) {
        val auxW = (poleW * 0.36f).coerceIn(88f, 180f)
        val mainTopW = (poleW - auxW - gap).coerceAtLeast(96f)
        specById[topId]?.let { placed += PlacedLiquidBox(it, SphericalOrbitSlot.TOP, poleX, pad, mainTopW, topH) }
        specById[auxId]?.let { placed += PlacedLiquidBox(it, SphericalOrbitSlot.TOP_AUX, poleX + mainTopW + gap, pad, auxW, topH) }
    } else {
        specById[topId]?.let { placed += PlacedLiquidBox(it, SphericalOrbitSlot.TOP, poleX, pad, poleW, topH) }
    }

    val leftId = slotAssignment[SphericalOrbitSlot.LEFT] ?: SphericalNodeId.RELATED
    specById[leftId]?.let {
        placed += PlacedLiquidBox(it, SphericalOrbitSlot.LEFT, pad, heroY + leftReserveTop, leftW, (midH - leftReserveTop).coerceAtLeast(80f))
    }

    val rightId = slotAssignment[SphericalOrbitSlot.RIGHT] ?: SphericalNodeId.TAGS
    specById[rightId]?.let {
        placed += PlacedLiquidBox(it, SphericalOrbitSlot.RIGHT, rightX, heroY + rightReserveTop, rightW, (midH - rightReserveTop).coerceAtLeast(80f))
    }

    val botLeftId = slotAssignment[SphericalOrbitSlot.BOTTOM_LEFT] ?: SphericalNodeId.INFO
    val botRightId = slotAssignment[SphericalOrbitSlot.BOTTOM_RIGHT] ?: SphericalNodeId.COMMENTS
    val botSplit = (0.50f - nx * 0.24f).coerceIn(0.28f, 0.72f)
    val botLeftW = ((poleW - gap) * botSplit).coerceAtLeast(68f)
    val botRightW = (poleW - gap - botLeftW).coerceAtLeast(68f)
    specById[botLeftId]?.let {
        placed += PlacedLiquidBox(it, SphericalOrbitSlot.BOTTOM_LEFT, poleX, botY, botLeftW, botH)
    }
    specById[botRightId]?.let {
        placed += PlacedLiquidBox(it, SphericalOrbitSlot.BOTTOM_RIGHT, poleX + botLeftW + gap, botY, botRightW, botH)
    }

    // 4. 球冠 3D 倾角、球形边缘大圆角与内凹/外凸液态形变
    val cx = vw * 0.5f
    val cy = vh * 0.5f
    val heroLeft = heroX
    val heroRight = heroX + heroW
    val heroTop = heroY
    val heroBottom = heroY + midH
    val heroFocusWeight = (1f - max(abs(nx), abs(ny))).coerceIn(0f, 1f)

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
        val isHero = box.spec.id == SphericalNodeId.ARTWORK
        val focus = if (isHero && heroFocusWeight > 0.75f) max(rawFocus, 0.95f) else rawFocus
        val squeeze = (1f - focus).coerceIn(0f, 1f)

        val touchesOuterL = box.x <= pad + 2f
        val touchesOuterR = (box.x + box.w) >= vw - pad - 2f
        val touchesOuterT = box.y <= pad + 2f
        val touchesOuterB = (box.y + box.h) >= vh - pad - 2f

        val facesHeroR = !isHero && abs((box.x + box.w) - heroLeft) <= gap + 8f && box.y < heroBottom && (box.y + box.h) > heroTop
        val facesHeroL = !isHero && abs(box.x - heroRight) <= gap + 8f && box.y < heroBottom && (box.y + box.h) > heroTop
        val facesHeroB = !isHero && abs((box.y + box.h) - heroTop) <= gap + 8f && box.x < heroRight && (box.x + box.w) > heroLeft
        val facesHeroT = !isHero && abs(box.y - heroBottom) <= gap + 8f && box.x < heroRight && (box.x + box.w) > heroLeft

        val rimCorner = sphericalLerp(28f, 44f, squeeze)
        val innerCorner = sphericalLerp(16f, 11f, squeeze)
        val tl = if (isHero) 24f else if (touchesOuterL && touchesOuterT) rimCorner + 6f else if (touchesOuterL || touchesOuterT) rimCorner else innerCorner
        val tr = if (isHero) 24f else if (touchesOuterR && touchesOuterT) rimCorner + 6f else if (touchesOuterR || touchesOuterT) rimCorner else innerCorner
        val br = if (isHero) 24f else if (touchesOuterR && touchesOuterB) rimCorner + 6f else if (touchesOuterR || touchesOuterB) rimCorner else innerCorner
        val bl = if (isHero) 24f else if (touchesOuterL && touchesOuterB) rimCorner + 6f else if (touchesOuterL || touchesOuterB) rimCorner else innerCorner

        val radii = CornerRadiiDp(
            topStart = min(tl, min(box.w, box.h) * 0.48f),
            topEnd = min(tr, min(box.w, box.h) * 0.48f),
            bottomEnd = min(br, min(box.w, box.h) * 0.48f),
            bottomStart = min(bl, min(box.w, box.h) * 0.48f),
            innerMediaRadius = if (isHero) 22f else 12f
        )

        val maxBowX = min(box.w * 0.16f, 13f)
        val maxBowY = min(box.h * 0.16f, 12f)
        val squeezeBoost = 0.45f + squeeze * 0.55f
        val deformation = if (isHero) {
            LiquidDeformationDp()
        } else {
            LiquidDeformationDp(
                topBow = when {
                    facesHeroT -> -(maxBowY * 0.82f * squeezeBoost)
                    touchesOuterT -> (maxBowY * 0.48f * squeezeBoost)
                    else -> 0f
                },
                rightBow = when {
                    facesHeroR -> -(maxBowX * 0.88f * squeezeBoost)
                    touchesOuterR -> (maxBowX * 0.50f * squeezeBoost)
                    else -> 0f
                },
                bottomBow = when {
                    facesHeroB -> -(maxBowY * 0.82f * squeezeBoost)
                    touchesOuterB -> (maxBowY * 0.48f * squeezeBoost)
                    else -> 0f
                },
                leftBow = when {
                    facesHeroL -> -(maxBowX * 0.88f * squeezeBoost)
                    touchesOuterL -> (maxBowX * 0.50f * squeezeBoost)
                    else -> 0f
                }
            )
        }

        val rotY = ((rlon / SPHERICAL_DEG_TO_RAD) * (if (isHero) 0.10f else 0.22f)).coerceIn(-14f, 14f)
        val rotX = (-(rlat / SPHERICAL_DEG_TO_RAD) * (if (isHero) 0.08f else 0.20f)).coerceIn(-12f, 12f)
        val alpha = (0.82f + focus * 0.18f).coerceIn(0.78f, 1f)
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
 * 计算分散在左右边缘余隙中的 4 个独立液态操作水滴（收藏 / 稍后再看 / 全屏 / 下载），
 * 告别一整根空白长条；当某侧翼展开时，该侧水滴优雅隐藏/让位给展开内容。
 */
internal fun projectDispersedActionDroplets(
    projected: List<ProjectedSphericalNode>
): List<ProjectedActionDroplet> {
    val hero = projected.firstOrNull { it.spec.id == SphericalNodeId.ARTWORK } ?: return emptyList()
    val left = projected.firstOrNull { it.slot == SphericalOrbitSlot.LEFT }
    val right = projected.firstOrNull { it.slot == SphericalOrbitSlot.RIGHT }
    val heroTop = hero.centerY - hero.heightDp * 0.5f
    val result = mutableListOf<ProjectedActionDroplet>()

    if (left != null && left.widthDp < 105f && hero.heightDp > 220f) {
        val lx = left.centerX - left.widthDp * 0.5f
        val w = left.widthDp
        result += ProjectedActionDroplet(DispersedActionKind.BOOKMARK, lx, heroTop, w, 42f)
        result += ProjectedActionDroplet(DispersedActionKind.WATCH_LATER, lx, heroTop + 46f, w, 40f)
    }
    if (right != null && right.widthDp < 105f && hero.heightDp > 220f) {
        val rx = right.centerX - right.widthDp * 0.5f
        val w = right.widthDp
        result += ProjectedActionDroplet(DispersedActionKind.FULLSCREEN, rx, heroTop, w, 42f)
        result += ProjectedActionDroplet(DispersedActionKind.DOWNLOAD, rx, heroTop + 46f, w, 40f)
    }
    return result
}

/**
 * 计算 4 个弧形 Expressive Arrow 角楔的位置与尺寸，贴合南北极两侧雕琢出椭圆球冠轮廓。
 */
internal fun projectSphericalCornerWedges(
    projected: List<ProjectedSphericalNode>,
    viewportWidthDp: Float,
    viewportHeightDp: Float,
    isPhone: Boolean
): List<ProjectedCornerWedge> {
    val vw = viewportWidthDp.coerceAtLeast(280f)
    val vh = viewportHeightDp.coerceAtLeast(360f)
    val pad = 5f
    val isCompact = isPhone || vw < 620f
    val cornerW = if (isCompact) 44f else 54f
    val topNode = projected.firstOrNull { it.slot == SphericalOrbitSlot.TOP }
    val botNode = projected.firstOrNull { it.slot == SphericalOrbitSlot.BOTTOM_LEFT || it.slot == SphericalOrbitSlot.BOTTOM_RIGHT }
    val topY = topNode?.let { it.centerY - it.heightDp * 0.5f } ?: pad
    val topH = (topNode?.heightDp ?: 46f).coerceIn(36f, 84f)
    val botH = (botNode?.heightDp ?: 62f).coerceIn(40f, 84f)
    val botBottom = botNode?.let { it.centerY + it.heightDp * 0.5f } ?: (vh - pad)
    val botY = (botBottom - botH).coerceAtLeast(pad)
    return listOf(
        ProjectedCornerWedge(CornerWedgePosition.TOP_LEFT, pad, topY, cornerW, topH, 0.6f),
        ProjectedCornerWedge(CornerWedgePosition.TOP_RIGHT, vw - pad - cornerW, topY, cornerW, topH, 0.6f),
        ProjectedCornerWedge(CornerWedgePosition.BOTTOM_LEFT, pad, botY, cornerW, botH, 0.6f),
        ProjectedCornerWedge(CornerWedgePosition.BOTTOM_RIGHT, vw - pad - cornerW, botY, cornerW, botH, 0.6f)
    )
}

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

internal fun stepSphericalJellySpring(
    current: Float,
    target: Float,
    velocity: Float,
    dtSec: Float,
    stiffness: Float = 48f,
    damping: Float = 13.0f
): FloatArray {
    val dt = dtSec.coerceIn(0.004f, 0.040f)
    val accel = (target - current) * stiffness - velocity * damping
    val nextVel = velocity + accel * dt
    val nextVal = current + nextVel * dt
    return if (abs(target - nextVal) < 0.0005f && abs(nextVel) < 0.0006f) {
        floatArrayOf(target, 0f)
    } else {
        floatArrayOf(nextVal, nextVel)
    }
}
