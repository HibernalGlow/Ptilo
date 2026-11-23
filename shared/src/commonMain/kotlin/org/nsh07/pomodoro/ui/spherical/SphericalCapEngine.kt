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

/**
 * 围绕主图上下左右分布的液态槽位（支持长按拖拽互换自定义）。
 */
internal enum class SphericalOrbitSlot {
    TOP,
    LEFT,
    RIGHT,
    ACTIONS_BAR,
    BOTTOM_LEFT,
    BOTTOM_RIGHT,
    TOP_AUX
}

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
    SphericalNodeSpec(SphericalNodeId.ARTWORK, 368f, 446f, 0f, floatArrayOf(24f, 24f, 24f, 24f), floatArrayOf(30f, 30f, 30f, 30f), 0.78f),
    SphericalNodeSpec(SphericalNodeId.ACTIONS, 300f, 48f, 4f, floatArrayOf(26f, 26f, 26f, 26f), floatArrayOf(32f, 32f, 32f, 32f), 0.85f),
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
 * 焦点驱动的液态鱼眼球冠布局引擎（Focus-Driven Liquid Fisheye）：
 * - 初始焦点落在主图上：主图占据绝大部分视口面积（严格贴合画作比例、零黑边），
 *   画师/相关/标签/操作/信息/评论全部被自然挤压收缩到上下左右四条边缘，仅露精炼预览；
 * - 拖动球冠将任意边缘组件拉向中心焦点时：该侧自适应大幅膨胀展开展示完整内容，
 *   主图与对侧组件则顺滑让位并收缩至边缘；
 * - 按钮组（ACTIONS）是空间内的一等液态节点，同样参与挤压、形变与自定义换位。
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
    val aspect = illustAspectRatio.coerceIn(0.48f, 1.85f)
    val isCompact = isPhone || vw < 620f

    val specById = specs.associateBy { it.id }
    val heroSpec = specById[SphericalNodeId.ARTWORK] ?: return emptyList()

    // 归一化视角偏移 [-1, 1]：0 表示焦点在主图，±1 表示焦点完全拖向对应边缘
    val nx = (viewLonRad / SPHERICAL_MAX_LON_RAD).coerceIn(-1f, 1f)
    val ny = (viewLatRad / SPHERICAL_MAX_LAT_RAD).coerceIn(-1f, 1f)
    val leftPull = (-nx).coerceIn(0f, 1f)
    val rightPull = nx.coerceIn(0f, 1f)
    val topPull = (-ny).coerceIn(0f, 1f)
    val botPull = ny.coerceIn(0f, 1f)

    // 1. 水平焦点鱼眼权重（LEFT | HERO | RIGHT）
    // 静止时左右边缘高度压缩，把 80%+ 宽度让给主图；拖向哪一侧，哪一侧就膨胀到 60%+ 宽度
    val restSideW = if (isCompact) 30f else 56f
    val minSqueezedSideW = if (isCompact) 22f else 38f
    val maxExpandedSideW = usableW * (if (isCompact) 0.68f else 0.56f)

    var leftW = when {
        leftPull > 0f -> sphericalLerp(restSideW, maxExpandedSideW, sphericalSmoothstep(leftPull))
        rightPull > 0f -> sphericalLerp(restSideW, minSqueezedSideW, sphericalSmoothstep(rightPull))
        else -> restSideW
    }
    var rightW = when {
        rightPull > 0f -> sphericalLerp(restSideW, maxExpandedSideW, sphericalSmoothstep(rightPull))
        leftPull > 0f -> sphericalLerp(restSideW, minSqueezedSideW, sphericalSmoothstep(leftPull))
        else -> restSideW
    }
    val minHeroW = usableW * 0.24f
    var heroW = (usableW - leftW - rightW - gap * 2f).coerceAtLeast(minHeroW)
    val excessW = (leftW + heroW + rightW + gap * 2f) - usableW
    if (excessW > 0f) {
        val totalSide = (leftW + rightW).coerceAtLeast(1f)
        leftW = (leftW - excessW * (leftW / totalSide)).coerceAtLeast(minSqueezedSideW)
        rightW = (rightW - excessW * (rightW / totalSide)).coerceAtLeast(minSqueezedSideW)
        heroW = (usableW - leftW - rightW - gap * 2f).coerceAtLeast(minHeroW)
    }

    // 2. 垂直焦点鱼眼权重（TOP | HERO | ACTIONS_BAR | BOTTOM）
    // 静止时顶部/操作条/底部均高度收缩贴边，主图面积最大化；拖向上或下时对应区大幅展开
    val restTopH = 44f
    val minSqueezedTopH = 32f
    val maxExpandedTopH = usableH * 0.44f

    val restActionsH = 46f
    val minSqueezedActionsH = 34f
    val maxExpandedActionsH = 60f

    val restBotH = 56f
    val minSqueezedBotH = 38f
    val maxExpandedBotH = usableH * 0.56f

    var topH = when {
        topPull > 0f -> sphericalLerp(restTopH, maxExpandedTopH, sphericalSmoothstep(topPull))
        botPull > 0f -> sphericalLerp(restTopH, minSqueezedTopH, sphericalSmoothstep(botPull))
        else -> restTopH
    }
    var actionsH = when {
        botPull > 0f -> sphericalLerp(restActionsH, maxExpandedActionsH, sphericalSmoothstep((botPull * 1.4f).coerceIn(0f, 1f)))
        topPull > 0f -> sphericalLerp(restActionsH, minSqueezedActionsH, sphericalSmoothstep(topPull))
        else -> restActionsH
    }
    var botH = when {
        botPull > 0f -> sphericalLerp(restBotH, maxExpandedBotH, sphericalSmoothstep(botPull))
        topPull > 0f -> sphericalLerp(restBotH, minSqueezedBotH, sphericalSmoothstep(topPull))
        else -> restBotH
    }

    // 在焦点位于主图附近时，优先让主图按真实纵横比撑满可用高度，避免内部黑边与浪费空间
    val maxMidH = (usableH - topH - actionsH - botH - gap * 3f).coerceAtLeast(120f)
    val heroFocusWeight = (1f - max(abs(nx), abs(ny))).coerceIn(0f, 1f)
    val naturalHeroH = (heroW / aspect).coerceIn(130f, usableH * 0.78f)
    val midH = if (heroFocusWeight > 0.5f && naturalHeroH < maxMidH) {
        // 横图或偏方图在竖屏中自然高度低于 maxMidH：把多余垂直空间柔和回填给上下边缘组件，确保零黑边
        val extra = (maxMidH - naturalHeroH) * heroFocusWeight
        topH += extra * 0.22f
        botH += extra * 0.78f
        naturalHeroH
    } else if (heroFocusWeight > 0.5f && naturalHeroH > maxMidH) {
        // 竖图在宽屏中自然高度偏高：适当收窄 heroW 贴合比例，把宽出的水平空间回填给左右侧翼，零黑边！
        val fitHeroW = (maxMidH * aspect).coerceIn(minHeroW, heroW)
        val freedW = (heroW - fitHeroW).coerceAtLeast(0f)
        heroW = fitHeroW
        leftW += freedW * 0.5f
        rightW += freedW * 0.5f
        maxMidH
    } else {
        maxMidH
    }

    // 归一化垂直总和严格等于 usableH
    val sumV = topH + midH + actionsH + botH + gap * 3f
    if (abs(sumV - usableH) > 0.5f) {
        val diff = usableH - sumV
        botH = (botH + diff).coerceAtLeast(minSqueezedBotH)
    }

    val heroX = pad + leftW + gap
    val heroY = pad + topH + gap
    val rightX = heroX + heroW + gap
    val actionsY = heroY + midH + gap
    val botY = actionsY + actionsH + gap

    // 椭圆球冠轮廓收口：顶部与底部两侧为 4 个 Expressive Arrow 角钮预留对称弧角，
    // 使整体外轮廓呈现真正的椭圆球面（赤道最宽、南北两极自然收窄）
    val cornerInset = if (isCompact) 48f else 58f
    val poleX = pad + cornerInset
    val poleW = (usableW - cornerInset * 2f).coerceAtLeast(160f)
    val actionsInset = cornerInset * 0.36f
    val actionsX = pad + actionsInset
    val actionsW = (usableW - actionsInset * 2f).coerceAtLeast(180f)

    // 3. 放置全部 4 方向 + 空间内操作条节点（遵循椭圆球冠收口）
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
        placed += PlacedLiquidBox(it, SphericalOrbitSlot.ACTIONS_BAR, actionsX, actionsY, actionsW, actionsH)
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

    // 4. 计算球冠 3D 倾角、边缘大圆角贴合与被主图矩形挤压的内凹/外凸形变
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

        // 被挤压到边缘时内凹/外凸形变更加鲜明；拉回中心焦点后自动舒展平直
        val maxBowX = min(box.w * 0.18f, 14f)
        val maxBowY = min(box.h * 0.18f, 13f)
        val squeezeBoost = 0.45f + squeeze * 0.55f
        val deformation = if (isHero) {
            LiquidDeformationDp()
        } else {
            LiquidDeformationDp(
                topBow = when {
                    facesHeroT -> -(maxBowY * 0.85f * squeezeBoost)
                    touchesOuterT -> (maxBowY * 0.48f * squeezeBoost)
                    else -> 0f
                },
                rightBow = when {
                    facesHeroR -> -(maxBowX * 0.90f * squeezeBoost)
                    touchesOuterR -> (maxBowX * 0.50f * squeezeBoost)
                    else -> 0f
                },
                bottomBow = when {
                    facesHeroB -> -(maxBowY * 0.85f * squeezeBoost)
                    touchesOuterB -> (maxBowY * 0.48f * squeezeBoost)
                    else -> 0f
                },
                leftBow = when {
                    facesHeroL -> -(maxBowX * 0.90f * squeezeBoost)
                    touchesOuterL -> (maxBowX * 0.50f * squeezeBoost)
                    else -> 0f
                }
            )
        }

        val rotY = ((rlon / SPHERICAL_DEG_TO_RAD) * (if (isHero) 0.10f else 0.24f)).coerceIn(-14f, 14f)
        val rotX = (-(rlat / SPHERICAL_DEG_TO_RAD) * (if (isHero) 0.08f else 0.22f)).coerceIn(-12f, 12f)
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

/**
 * 欠阻尼果冻流体弹簧步进（用于鼠标套索引力聚焦与回弹）：
 * 具有自然的流体过冲与柔和收敛，无高频抖动。
 */
internal fun stepSphericalJellySpring(
    current: Float,
    target: Float,
    velocity: Float,
    dtSec: Float,
    stiffness: Float = 135f,
    damping: Float = 16.5f
): FloatArray {
    val dt = dtSec.coerceIn(0.004f, 0.040f)
    val accel = (target - current) * stiffness - velocity * damping
    val nextVel = velocity + accel * dt
    val nextVal = current + nextVel * dt
    return if (abs(target - nextVal) < 0.0006f && abs(nextVel) < 0.0008f) {
        floatArrayOf(target, 0f)
    } else {
        floatArrayOf(nextVal, nextVel)
    }
}

