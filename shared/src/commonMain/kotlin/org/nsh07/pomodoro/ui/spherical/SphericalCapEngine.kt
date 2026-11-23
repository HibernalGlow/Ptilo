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
    val centerRadii: FloatArray, // [tl, tr, br, bl]
    val edgeRadii: FloatArray,
    val minScale: Float
)

internal data class ProjectedSphericalNode(
    val spec: SphericalNodeSpec,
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
    val edgeClip: SphericalEdgeClipDp
)

internal val DefaultSphericalNodeSpecs: List<SphericalNodeSpec> = listOf(
    SphericalNodeSpec(SphericalNodeId.ARTWORK, 368f, 446f, 0f, floatArrayOf(30f, 30f, 30f, 30f), floatArrayOf(40f, 40f, 40f, 40f), 0.84f),
    SphericalNodeSpec(SphericalNodeId.THUMBNAILS, 332f, 72f, 8f, floatArrayOf(36f, 36f, 36f, 36f), floatArrayOf(24f, 24f, 24f, 24f), 0.88f),
    SphericalNodeSpec(SphericalNodeId.ARTIST, 310f, 68f, 10f, floatArrayOf(34f, 34f, 34f, 34f), floatArrayOf(34f, 34f, 34f, 34f), 0.88f),
    SphericalNodeSpec(SphericalNodeId.INFO, 304f, 160f, 12f, floatArrayOf(28f, 18f, 28f, 22f), floatArrayOf(36f, 26f, 36f, 28f), 0.86f),
    SphericalNodeSpec(SphericalNodeId.TAGS, 296f, 140f, 12f, floatArrayOf(20f, 32f, 20f, 32f), floatArrayOf(28f, 38f, 28f, 38f), 0.86f),
    SphericalNodeSpec(SphericalNodeId.RELATED, 302f, 148f, 12f, floatArrayOf(28f, 28f, 18f, 28f), floatArrayOf(36f, 36f, 26f, 36f), 0.86f),
    SphericalNodeSpec(SphericalNodeId.COMMENTS, 308f, 156f, 12f, floatArrayOf(26f, 26f, 20f, 32f), floatArrayOf(34f, 34f, 28f, 38f), 0.86f)
)

internal fun presetCamera(preset: SphericalCapPreset): SphericalCoord = when (preset) {
    SphericalCapPreset.ARTWORK_FIRST -> SphericalCoord(0f, 0f)
    SphericalCapPreset.INFO_EXPLORE -> SphericalCoord(18f * SPHERICAL_DEG_TO_RAD, 8f * SPHERICAL_DEG_TO_RAD)
    SphericalCapPreset.ORBITAL_STUDIO -> SphericalCoord(-14f * SPHERICAL_DEG_TO_RAD, 6f * SPHERICAL_DEG_TO_RAD)
}

internal fun presetNodeCoords(preset: SphericalCapPreset): Map<SphericalNodeId, SphericalCoord> {
    fun c(lonDeg: Float, latDeg: Float) = SphericalCoord(lonDeg * SPHERICAL_DEG_TO_RAD, latDeg * SPHERICAL_DEG_TO_RAD)
    return when (preset) {
        SphericalCapPreset.ARTWORK_FIRST -> mapOf(
            SphericalNodeId.ARTWORK to c(0f, -12f),
            SphericalNodeId.THUMBNAILS to c(0f, -36f),
            SphericalNodeId.ARTIST to c(0f, 8f),
            SphericalNodeId.INFO to c(-24f, 20f),
            SphericalNodeId.TAGS to c(24f, 20f),
            SphericalNodeId.RELATED to c(-24f, 36f),
            SphericalNodeId.COMMENTS to c(24f, 36f)
        )
        SphericalCapPreset.INFO_EXPLORE -> mapOf(
            SphericalNodeId.ARTWORK to c(-6f, -8f),
            SphericalNodeId.THUMBNAILS to c(-6f, -34f),
            SphericalNodeId.ARTIST to c(22f, -18f),
            SphericalNodeId.INFO to c(22f, 2f),
            SphericalNodeId.TAGS to c(22f, 22f),
            SphericalNodeId.RELATED to c(-28f, 18f),
            SphericalNodeId.COMMENTS to c(22f, 38f)
        )
        SphericalCapPreset.ORBITAL_STUDIO -> mapOf(
            SphericalNodeId.ARTWORK to c(0f, 0f),
            SphericalNodeId.THUMBNAILS to c(28f, -26f),
            SphericalNodeId.ARTIST to c(-28f, -24f),
            SphericalNodeId.INFO to c(-28f, 2f),
            SphericalNodeId.TAGS to c(28f, 0f),
            SphericalNodeId.RELATED to c(-28f, 28f),
            SphericalNodeId.COMMENTS to c(28f, 28f)
        )
    }
}

internal fun sphericalLerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

internal fun sphericalSmoothstep(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

private data class LiquidRect(
    val spec: SphericalNodeSpec,
    var x: Float,
    var y: Float,
    var w: Float,
    var h: Float
) {
    val cx: Float get() = x + w * 0.5f
    val cy: Float get() = y + h * 0.5f
}

/**
 * 液态球冠空间布局引擎：
 * 1. 基于视口与画作真实纵横比自适应铺满全部空间（~6dp 液态接缝，零大面积黑边、零卡片遮挡）；
 * 2. 结合 2.5D 球冠旋转视角（拖动产生 3D 倾角、焦点液态膨胀与邻接分离松弛）；
 * 3. 保持 M3E 邻接圆角耦合与球冠边缘贴合圆角。
 */
internal fun projectSphericalCapLayout(
    specs: List<SphericalNodeSpec>,
    coords: Map<SphericalNodeId, SphericalCoord>,
    viewLonRad: Float,
    viewLatRad: Float,
    viewportWidthDp: Float,
    viewportHeightDp: Float,
    isPhone: Boolean,
    illustAspectRatio: Float = 0.78f,
    hasMultiPage: Boolean = true
): List<ProjectedSphericalNode> {
    val vw = viewportWidthDp.coerceAtLeast(280f)
    val vh = viewportHeightDp.coerceAtLeast(360f)
    val isCompact = isPhone || vw < 560f
    val pad = 6f
    val gap = 6f
    val usableW = (vw - pad * 2f).coerceAtLeast(240f)
    val usableH = (vh - pad * 2f).coerceAtLeast(300f)
    val aspect = illustAspectRatio.coerceIn(0.55f, 1.75f)

    val specById = specs.associateBy { it.id }
    val activeSpecs = specs.filter { it.id != SphericalNodeId.THUMBNAILS || hasMultiPage }

    // 1. 构造零间隙液态基础拼图（按横/竖屏分别优化主图面积与四周信息密度）
    val baseRects = mutableListOf<LiquidRect>()
    if (isCompact) {
        val thumbH = if (hasMultiPage) 58f else 0f
        val thumbGap = if (hasMultiPage) gap else 0f
        val maxHeroH = (usableH - thumbH - thumbGap) * 0.56f
        val idealHeroH = usableW / aspect
        val heroH = idealHeroH.coerceIn(usableH * 0.34f, maxHeroH)
        val heroW = usableW

        var cursorY = pad
        if (hasMultiPage) {
            specById[SphericalNodeId.THUMBNAILS]?.let {
                baseRects += LiquidRect(it, pad, cursorY, usableW, thumbH)
            }
            cursorY += thumbH + gap
        }

        specById[SphericalNodeId.ARTWORK]?.let {
            baseRects += LiquidRect(it, pad, cursorY, heroW, heroH)
        }
        cursorY += heroH + gap

        val belowH = (vh - pad - cursorY).coerceAtLeast(180f)
        val artistH = (belowH * 0.22f).coerceIn(58f, 70f)
        specById[SphericalNodeId.ARTIST]?.let {
            baseRects += LiquidRect(it, pad, cursorY, usableW, artistH)
        }
        cursorY += artistH + gap

        val remH = (vh - pad - cursorY).coerceAtLeast(110f)
        val row2H = ((remH - gap) * 0.48f).coerceAtLeast(52f)
        val row3H = (remH - gap - row2H).coerceAtLeast(52f)
        val colLeftW = ((usableW - gap) * 0.52f)
        val colRightW = usableW - gap - colLeftW

        specById[SphericalNodeId.INFO]?.let {
            baseRects += LiquidRect(it, pad, cursorY, colLeftW, row2H)
        }
        specById[SphericalNodeId.TAGS]?.let {
            baseRects += LiquidRect(it, pad + colLeftW + gap, cursorY, colRightW, row2H)
        }
        cursorY += row2H + gap

        val col3LeftW = ((usableW - gap) * 0.48f)
        val col3RightW = usableW - gap - col3LeftW
        specById[SphericalNodeId.RELATED]?.let {
            baseRects += LiquidRect(it, pad, cursorY, col3LeftW, row3H)
        }
        specById[SphericalNodeId.COMMENTS]?.let {
            baseRects += LiquidRect(it, pad + col3LeftW + gap, cursorY, col3RightW, row3H)
        }
    } else {
        // 宽屏（Floating Center / 侧栏较宽时）：左翼 + 中央主图列 + 右翼 100% 液态填满
        val sideMinW = 210f
        val maxHeroW = (usableW - sideMinW * 2f - gap * 2f).coerceAtLeast(usableW * 0.36f)
        val heroW = (usableH * aspect).coerceIn(usableW * 0.34f, maxHeroW)
        val leftW = ((usableW - heroW - gap * 2f) * 0.49f).coerceAtLeast(160f)
        val rightW = (usableW - heroW - gap * 2f - leftW).coerceAtLeast(160f)
        val centerX = pad + leftW + gap
        val rightX = centerX + heroW + gap

        // 中央列：若横图导致 heroH 矮于 usableH，则在下方补齐 THUMBNAILS（如有），避免垂直空洞
        val centerThumbH = if (hasMultiPage && heroW / aspect < usableH - 76f) 66f else 0f
        val heroH = if (centerThumbH > 0f) usableH - centerThumbH - gap else usableH
        specById[SphericalNodeId.ARTWORK]?.let {
            baseRects += LiquidRect(it, centerX, pad, heroW, heroH)
        }
        if (centerThumbH > 0f) {
            specById[SphericalNodeId.THUMBNAILS]?.let {
                baseRects += LiquidRect(it, centerX, pad + heroH + gap, heroW, centerThumbH)
            }
        }

        // 左翼列：画师 + 信息 + 相关推荐
        val artistH = 72f
        val leftRem = (usableH - artistH - gap * 2f).coerceAtLeast(140f)
        val infoH = leftRem * 0.48f
        val relatedH = leftRem - infoH
        specById[SphericalNodeId.ARTIST]?.let {
            baseRects += LiquidRect(it, pad, pad, leftW, artistH)
        }
        specById[SphericalNodeId.INFO]?.let {
            baseRects += LiquidRect(it, pad, pad + artistH + gap, leftW, infoH)
        }
        specById[SphericalNodeId.RELATED]?.let {
            baseRects += LiquidRect(it, pad, pad + artistH + gap + infoH + gap, leftW, relatedH)
        }

        // 右翼列：多图（若未放中央）+ 标签 + 评论
        var rY = pad
        if (hasMultiPage && centerThumbH == 0f) {
            val rThumbH = 68f
            specById[SphericalNodeId.THUMBNAILS]?.let {
                baseRects += LiquidRect(it, rightX, rY, rightW, rThumbH)
            }
            rY += rThumbH + gap
        }
        val rightRem = (vh - pad - rY - gap).coerceAtLeast(120f)
        val tagsH = rightRem * 0.44f
        val commentsH = rightRem - tagsH
        specById[SphericalNodeId.TAGS]?.let {
            baseRects += LiquidRect(it, rightX, rY, rightW, tagsH)
        }
        specById[SphericalNodeId.COMMENTS]?.let {
            baseRects += LiquidRect(it, rightX, rY + tagsH + gap, rightW, commentsH)
        }
    }

    // 2. 结合球冠相机旋转 (viewLonRad, viewLatRad) 施加液态焦点形变与 3D 球面倾角
    val camMag = hypot(viewLonRad.toDouble(), viewLatRad.toDouble()).toFloat()
    val camActive = (camMag / 0.18f).coerceIn(0f, 1f)
    val cx = vw * 0.5f
    val cy = vh * 0.5f

    data class LiquidNodeState(
        val rect: LiquidRect,
        val coord: SphericalCoord,
        val focus: Float,
        val rotX: Float,
        val rotY: Float,
        val alpha: Float,
        val zIndex: Float
    )

    val states = activeSpecs.mapNotNull { spec ->
        val base = baseRects.firstOrNull { it.spec.id == spec.id } ?: return@mapNotNull null
        val normLon = ((base.cx - cx) / (vw * 0.5f)).coerceIn(-1f, 1f) * SPHERICAL_MAX_LON_RAD
        val normLat = ((base.cy - cy) / (vh * 0.5f)).coerceIn(-1f, 1f) * SPHERICAL_MAX_LAT_RAD
        val coord = coords[spec.id] ?: SphericalCoord(normLon, normLat)

        val rlon = normLon - viewLonRad
        val rlat = normLat - viewLatRad
        val cosLat = cos(rlat.toDouble()).toFloat()
        val z3 = (cos(rlon.toDouble()).toFloat() * cosLat).coerceIn(-1f, 1f)
        val angDist = acos(z3).toFloat()
        val rawFocus = (1f - angDist / 1.05f).coerceIn(0f, 1f)
        val focus = if (spec.id == SphericalNodeId.ARTWORK && camActive < 0.15f) {
            max(rawFocus, 0.94f)
        } else {
            rawFocus
        }

        // 拖动球冠时：向视角方向平滑偏移，焦点块轻微膨胀、边缘块柔和让位
        val shiftX = -viewLonRad * vw * 0.14f
        val shiftY = -viewLatRad * vh * 0.14f
        val swell = 1f + (focus - 0.65f) * 0.16f * camActive
        val newW = (base.w * swell).coerceIn(84f, usableW)
        val newH = (base.h * swell).coerceIn(48f, usableH)
        val newCx = (base.cx + shiftX).coerceIn(pad + newW * 0.5f, vw - pad - newW * 0.5f)
        val newCy = (base.cy + shiftY).coerceIn(pad + newH * 0.5f, vh - pad - newH * 0.5f)
        val movedRect = LiquidRect(spec, newCx - newW * 0.5f, newCy - newH * 0.5f, newW, newH)

        val rotY = ((rlon / SPHERICAL_DEG_TO_RAD) * 0.16f * (0.35f + 0.65f * camActive)).coerceIn(-12f, 12f)
        val rotX = (-(rlat / SPHERICAL_DEG_TO_RAD) * 0.14f * (0.35f + 0.65f * camActive)).coerceIn(-10f, 10f)
        val alpha = (0.76f + focus * 0.24f).coerceIn(0.72f, 1f)
        val zIndex = focus * 100f + if (spec.id == SphericalNodeId.ARTWORK) 12f else 0f

        LiquidNodeState(movedRect, coord, focus, rotX, rotY, alpha, zIndex)
    }

    // 3. 轻量液态防重叠松弛（保证任何视角下卡片互不遮挡、紧贴 ~6dp 接缝）
    if (camActive > 0.01f) {
        repeat(6) {
            for (i in states.indices) {
                for (j in i + 1 until states.size) {
                    val a = states[i].rect
                    val b = states[j].rect
                    val dx = b.cx - a.cx
                    val dy = b.cy - a.cy
                    val reqX = (a.w + b.w) * 0.5f + gap
                    val reqY = (a.h + b.h) * 0.5f + gap
                    val overlapX = reqX - abs(dx)
                    val overlapY = reqY - abs(dy)
                    if (overlapX > 0f && overlapY > 0f) {
                        if (overlapX < overlapY) {
                            val push = overlapX * 0.5f * if (dx >= 0f) 1f else -1f
                            a.x -= push
                            b.x += push
                        } else {
                            val push = overlapY * 0.5f * if (dy >= 0f) 1f else -1f
                            a.y -= push
                            b.y += push
                        }
                    }
                }
            }
            for (s in states) {
                val r = s.rect
                r.x = r.x.coerceIn(pad, (vw - pad - r.w).coerceAtLeast(pad))
                r.y = r.y.coerceIn(pad, (vh - pad - r.h).coerceAtLeast(pad))
            }
        }
    }

    // 4. M3E 邻接圆角耦合 + 球冠边缘贴合圆角
    val rx = (vw * 0.48f).coerceAtLeast(1f)
    val ry = (vh * 0.45f).coerceAtLeast(1f)
    return states.map { s ->
        val r = s.rect
        val t = sphericalSmoothstep(s.focus)
        val radii = FloatArray(4) { i ->
            sphericalLerp(s.rect.spec.edgeRadii[i], s.rect.spec.centerRadii[i], t)
        }
        val halfW = r.w * 0.5f
        val halfH = r.h * 0.5f
        for (other in states) {
            if (other.rect.spec.id == s.rect.spec.id) continue
            val o = other.rect
            val dx = o.cx - r.cx
            val dy = o.cy - r.cy
            val gapX = abs(dx) - (halfW + o.w * 0.5f)
            val gapY = abs(dy) - (halfH + o.h * 0.5f)
            if (gapX < 28f && gapY < 28f) {
                val proximity = (1f - max(gapX, gapY) / 28f).coerceIn(0f, 1f) * 0.45f
                if (abs(dx) > abs(dy)) {
                    if (dx > 0f) {
                        radii[1] = sphericalLerp(radii[1], 14f, proximity)
                        radii[2] = sphericalLerp(radii[2], 14f, proximity)
                    } else {
                        radii[0] = sphericalLerp(radii[0], 14f, proximity)
                        radii[3] = sphericalLerp(radii[3], 14f, proximity)
                    }
                } else {
                    if (dy > 0f) {
                        radii[2] = sphericalLerp(radii[2], 14f, proximity)
                        radii[3] = sphericalLerp(radii[3], 14f, proximity)
                    } else {
                        radii[0] = sphericalLerp(radii[0], 14f, proximity)
                        radii[1] = sphericalLerp(radii[1], 14f, proximity)
                    }
                }
            }
        }
        val avgR = (radii[0] + radii[1] + radii[2] + radii[3]) * 0.25f
        val expressiveRadii = CornerRadiiDp(
            topStart = radii[0],
            topEnd = radii[1],
            bottomEnd = radii[2],
            bottomStart = radii[3],
            innerMediaRadius = max(14f, avgR - s.rect.spec.paddingDp)
        )

        val clipL = max(0f, pad - r.x)
        val clipR = max(0f, (r.x + r.w) - (vw - pad))
        val clipT = max(0f, pad - r.y)
        val clipB = max(0f, (r.y + r.h) - (vh - pad))
        val rNorm = hypot(((r.cx - cx) / rx).toDouble(), ((r.cy - cy) / ry).toDouble()).toFloat()
        val hasClip = clipL > 0.5f || clipR > 0.5f || clipT > 0.5f || clipB > 0.5f || rNorm > 0.92f
        val edgeClip = if (hasClip) {
            val maxOver = max(max(clipL, clipR), max(clipT, clipB))
            SphericalEdgeClipDp(
                left = min(clipL, r.w * 0.72f),
                top = min(clipT, r.h * 0.72f),
                right = min(clipR, r.w * 0.72f),
                bottom = min(clipB, r.h * 0.72f),
                cornerRadius = (28f + maxOver * 0.18f + max(0f, rNorm - 0.88f) * 24f).coerceIn(26f, 52f),
                active = true
            )
        } else {
            SphericalEdgeClipDp()
        }

        ProjectedSphericalNode(
            spec = s.rect.spec,
            coord = s.coord,
            widthDp = r.w,
            heightDp = r.h,
            centerX = r.cx,
            centerY = r.cy,
            scale = 1f,
            focus = s.focus,
            rotationXDeg = s.rotX,
            rotationYDeg = s.rotY,
            alpha = s.alpha,
            zIndex = s.zIndex,
            radii = expressiveRadii,
            edgeClip = edgeClip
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
