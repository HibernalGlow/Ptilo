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
    ACTIONS("操作"),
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
    ACTIONS_BAR,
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
    FULLSCREEN("全屏原图"),
    DOWNLOAD("下载原图"),
    CUSTOMIZE_MORE("自定义/更多")
}

internal fun defaultSphericalCornerAssignment(): Map<CornerWedgePosition, SphericalCornerAction> = mapOf(
    CornerWedgePosition.TOP_LEFT to SphericalCornerAction.BACK_OR_CENTER,
    CornerWedgePosition.TOP_RIGHT to SphericalCornerAction.FULLSCREEN,
    CornerWedgePosition.BOTTOM_LEFT to SphericalCornerAction.DOWNLOAD,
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
    SphericalOrbitSlot.ACTIONS_BAR to SphericalNodeId.ACTIONS,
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
    SphericalNodeSpec(SphericalNodeId.ACTIONS, 300f, 46f, 4f, floatArrayOf(24f, 24f, 24f, 24f), floatArrayOf(32f, 32f, 32f, 32f), 0.85f),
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
        SphericalNodeId.ACTIONS to c(0f, 24f),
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
 * 最小空隙液态球冠求解算法（Minimum-Gap Continuous Liquid Packing）：
 * 1. 任意连续视角 (viewLonRad, viewLatRad) 下，主图严格贴合真实纵横比（零上下/左右黑边）；
 * 2. 一旦某侧膨胀导致主图宽度或高度收缩，主图按真实比例同步收紧，并将释放的垂直或水平余隙
 *    立即液态回填给相邻的上下/左右组件，彻底消除黑洞空隙；
 * 3. 四角由动态伸展的液态 Expressive 角楔 100% 填满，组件靠主图侧内凹包裹、靠外缘侧外凸贴边。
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
    val pad = 5f
    val gap = 5f
    val usableW = (vw - pad * 2f).coerceAtLeast(240f)
    val usableH = (vh - pad * 2f).coerceAtLeast(300f)
    val aspect = illustAspectRatio.coerceIn(0.45f, 1.90f)
    val isCompact = isPhone || vw < 620f

    val specById = specs.associateBy { it.id }
    val heroSpec = specById[SphericalNodeId.ARTWORK] ?: return emptyList()

    // 连续平滑的 2D 流体焦点分量 [-1, 1]
    val nx = (viewLonRad / SPHERICAL_MAX_LON_RAD).coerceIn(-1f, 1f)
    val ny = (viewLatRad / SPHERICAL_MAX_LAT_RAD).coerceIn(-1f, 1f)
    val leftPull = (-nx).coerceIn(0f, 1f)
    val rightPull = nx.coerceIn(0f, 1f)
    val topPull = (-ny).coerceIn(0f, 1f)
    val botPull = ny.coerceIn(0f, 1f)

    // 1. 初始水平流体分配（LEFT | HERO | RIGHT）
    val restSideW = if (isCompact) 30f else 54f
    val minSideW = if (isCompact) 22f else 36f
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

    // 2. 初始垂直流体分配（TOP | HERO | ACTIONS_BAR | BOTTOM）
    val restTopH = 44f
    val minTopH = 34f
    val maxTopH = usableH * 0.44f

    val restActionsH = 44f
    val minActionsH = 36f
    val maxActionsH = 56f

    val restBotH = 54f
    val minBotH = 38f
    val maxBotH = usableH * 0.54f

    var topH = when {
        topPull > 0f -> sphericalLerp(restTopH, maxTopH, sphericalSmoothstep(topPull))
        botPull > 0f -> sphericalLerp(restTopH, minTopH, sphericalSmoothstep(botPull))
        else -> restTopH
    }
    var actionsH = when {
        botPull > 0f -> sphericalLerp(restActionsH, maxActionsH, sphericalSmoothstep((botPull * 1.3f).coerceIn(0f, 1f)))
        topPull > 0f -> sphericalLerp(restActionsH, minActionsH, sphericalSmoothstep(topPull))
        else -> restActionsH
    }
    var botH = when {
        botPull > 0f -> sphericalLerp(restBotH, maxBotH, sphericalSmoothstep(botPull))
        topPull > 0f -> sphericalLerp(restBotH, minBotH, sphericalSmoothstep(topPull))
        else -> restBotH
    }

    // 3. 最小空隙耦合求解：始终让主图严格贴合真实纵横比，并将余隙液态回填给相邻模块（零黑边、零黑洞）
    val availMidH = (usableH - topH - actionsH - botH - gap * 3f).coerceAtLeast(110f)
    val naturalHeroH = heroW / aspect
    val midH: Float
    if (naturalHeroH < availMidH * 0.96f) {
        // 横图或侧翼拉宽导致主图偏矮：主图高度收紧至真实比例，释放的垂直空间立即回填给 TOP 与 BOTTOM
        midH = naturalHeroH.coerceIn(108f, availMidH)
        val freedV = (availMidH - midH).coerceAtLeast(0f)
        val topWeight = (0.36f + topPull * 0.28f - botPull * 0.16f).coerceIn(0.20f, 0.72f)
        topH += freedV * topWeight
        botH += freedV * (1f - topWeight)
    } else if (naturalHeroH > availMidH * 1.04f) {
        // 竖图在宽屏或上下展开后偏高：主图宽度收紧至 availMidH * aspect，释放的水平空间立即回填给 LEFT 与 RIGHT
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

    // 严格归一化垂直总高度 == usableH
    val sumV = topH + midH + actionsH + botH + gap * 3f
    if (abs(sumV - usableH) > 0.5f) {
        botH = (botH + (usableH - sumV)).coerceAtLeast(minBotH)
    }

    val heroX = pad + leftW + gap
    val heroY = pad + topH + gap
    val rightX = heroX + heroW + gap
    val actionsY = heroY + midH + gap
    val botY = actionsY + actionsH + gap

    // 液态四角填充宽度：与顶部/底部极区高度无缝齐平，彻底消除固定角钮带来的黑洞空隙
    val cornerW = if (isCompact) 42f else 52f
    val poleX = pad + cornerW + gap
    val poleW = (usableW - (cornerW + gap) * 2f).coerceAtLeast(160f)

    // 4. 放置全部 4 方向 + 满宽液态操作条节点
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
        placed += PlacedLiquidBox(it, SphericalOrbitSlot.LEFT, pad, heroY, leftW, midH)
    }

    val rightId = slotAssignment[SphericalOrbitSlot.RIGHT] ?: SphericalNodeId.TAGS
    specById[rightId]?.let {
        placed += PlacedLiquidBox(it, SphericalOrbitSlot.RIGHT, rightX, heroY, rightW, midH)
    }

    val actionsId = slotAssignment[SphericalOrbitSlot.ACTIONS_BAR] ?: SphericalNodeId.ACTIONS
    specById[actionsId]?.let {
        placed += PlacedLiquidBox(it, SphericalOrbitSlot.ACTIONS_BAR, pad, actionsY, usableW, actionsH)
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

    // 5. 计算球冠 3D 倾角、贴边大圆角与被主图矩形挤压的内凹/外凸液态形变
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

        val rimCorner = sphericalLerp(26f, 40f, squeeze)
        val innerCorner = sphericalLerp(16f, 11f, squeeze)
        val tl = if (isHero) 24f else if (touchesOuterL && touchesOuterT) rimCorner + 4f else if (touchesOuterL || touchesOuterT) rimCorner else innerCorner
        val tr = if (isHero) 24f else if (touchesOuterR && touchesOuterT) rimCorner + 4f else if (touchesOuterR || touchesOuterT) rimCorner else innerCorner
        val br = if (isHero) 24f else if (touchesOuterR && touchesOuterB) rimCorner + 4f else if (touchesOuterR || touchesOuterB) rimCorner else innerCorner
        val bl = if (isHero) 24f else if (touchesOuterL && touchesOuterB) rimCorner + 4f else if (touchesOuterL || touchesOuterB) rimCorner else innerCorner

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
                    touchesOuterT -> (maxBowY * 0.46f * squeezeBoost)
                    else -> 0f
                },
                rightBow = when {
                    facesHeroR -> -(maxBowX * 0.88f * squeezeBoost)
                    touchesOuterR -> (maxBowX * 0.48f * squeezeBoost)
                    else -> 0f
                },
                bottomBow = when {
                    facesHeroB -> -(maxBowY * 0.82f * squeezeBoost)
                    touchesOuterB -> (maxBowY * 0.46f * squeezeBoost)
                    else -> 0f
                },
                leftBow = when {
                    facesHeroL -> -(maxBowX * 0.88f * squeezeBoost)
                    touchesOuterL -> (maxBowX * 0.48f * squeezeBoost)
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
 * 实时计算 4 个液态角楔的精确贴合位置与尺寸，随 TOP/BOTTOM 极区高度自动拉长流动，100% 填充四角空隙。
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
    val cornerW = if (isCompact) 42f else 52f
    val topNode = projected.firstOrNull { it.slot == SphericalOrbitSlot.TOP }
    val botNode = projected.firstOrNull { it.slot == SphericalOrbitSlot.BOTTOM_LEFT || it.slot == SphericalOrbitSlot.BOTTOM_RIGHT }
    val topY = topNode?.let { it.centerY - it.heightDp * 0.5f } ?: pad
    val topH = (topNode?.heightDp ?: 44f).coerceAtLeast(32f)
    val botY = botNode?.let { it.centerY - it.heightDp * 0.5f } ?: (vh - pad - 56f)
    val botH = (botNode?.heightDp ?: 56f).coerceAtLeast(38f)
    val topSqueeze = (1f - (topH / 160f).coerceIn(0f, 1f))
    val botSqueeze = (1f - (botH / 180f).coerceIn(0f, 1f))
    return listOf(
        ProjectedCornerWedge(CornerWedgePosition.TOP_LEFT, pad, topY, cornerW, topH, topSqueeze),
        ProjectedCornerWedge(CornerWedgePosition.TOP_RIGHT, vw - pad - cornerW, topY, cornerW, topH, topSqueeze),
        ProjectedCornerWedge(CornerWedgePosition.BOTTOM_LEFT, pad, botY, cornerW, botH, botSqueeze),
        ProjectedCornerWedge(CornerWedgePosition.BOTTOM_RIGHT, vw - pad - cornerW, botY, cornerW, botH, botSqueeze)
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

/**
 * 粘滞果冻流体弹簧步进：缓慢渐变流动，具有柔和过冲与平滑收敛。
 */
internal fun stepSphericalJellySpring(
    current: Float,
    target: Float,
    velocity: Float,
    dtSec: Float,
    stiffness: Float = 54f,
    damping: Float = 13.5f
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
