package org.nsh07.pomodoro.ui

import kotlin.math.max
import kotlin.math.min

internal enum class DetailResponsiveMode {
    /** 左侧大画布 + 右侧紧凑元信息栏（宽屏竖图/方图或分栏面积更优时） */
    SPLIT_HORIZONTAL,
    /** 上方全宽大画布 + 下方响应式元信息区（横图面积更优、窄侧栏或手机端） */
    STACKED_HERO
}

internal data class DetailResponsivePlan(
    val mode: DetailResponsiveMode,
    /** SPLIT_HORIZONTAL 模式下右侧信息栏宽度（dp） */
    val sideMetaWidthDp: Float,
    /** STACKED_HERO 模式下上方图片区建议最大高度（dp） */
    val stackedMediaMaxHeightDp: Float,
    /** STACKED_HERO 模式下下方信息区是否采用宽屏双栏 Bento 布局 */
    val stackedTwoColumnMeta: Boolean,
    /** 多图 Carousel 建议高度（dp） */
    val carouselHeightDp: Float
)

/**
 * 侧栏详情页「B+C 融合模块化零滚动」拓扑类型。
 */
internal enum class SidebarTopology {
    /** 上半屏左右劈开：左图按高度反算精确宽度（零黑边），右放竖排元信息与操作；下半屏全宽直出标签/推荐/内滚评论 */
    L_SPLIT_TOP,
    /** 多 P 竖图将相邻 2 页并排成双页拼幅，等效宽高比翻倍，铺满全宽几乎零黑边 */
    MULTI_SPREAD_TOP,
    /** 全宽按原图比例精确算高置顶（横图 / 窄栏方图最优），下方紧凑信息栏 + 标签/推荐/内滚评论 */
    FULL_TOP_STACK,
    /** 宽侧栏（>= 510dp）双轨展开：左轨「大图 + 相关推荐」，右轨「元信息 + 标签 + 大容量内滚评论」 */
    DUAL_RAIL
}

internal data class SidebarSolverResult(
    val topology: SidebarTopology,
    val mediaSlotWidthDp: Float,
    val mediaSlotHeightDp: Float,
    val renderedImageWidthDp: Float,
    val renderedImageHeightDp: Float,
    val fillEfficiency: Float,
    val areaNorm: Float,
    val pagesVisible: Int,
    val score: Float
)

/**
 * 计算在给定盒子尺寸 `(boxW, boxH)` 中按 `ContentScale.Fit` 渲染宽高比为 `aspectRatio` 的图片时的实际渲染面积。
 */
internal fun fittedImageArea(boxW: Float, boxH: Float, aspectRatio: Float): Float {
    if (boxW <= 0f || boxH <= 0f || aspectRatio <= 0f) return 0f
    val renderedW = min(boxW, boxH * aspectRatio)
    val renderedH = renderedW / aspectRatio
    return renderedW * renderedH
}

/**
 * 详情页「图片显示面积最大化」响应式布局决策器（用于悬浮居中、圆顶展开与手机端）：
 * 综合当前容器实际尺寸、作品原始宽高比、是否为多图与手机形态，
 * 自动在「宽画布 + 紧凑侧栏」与「全宽大图置顶 + 下方响应式 Bento」之间选择图片有效面积更大的方案。
 */
internal fun computeDetailResponsivePlan(
    availableWidthDp: Float,
    availableHeightDp: Float,
    imageAspectRatio: Float,
    isPhone: Boolean,
    isMultiPage: Boolean
): DetailResponsivePlan {
    val safeW = availableWidthDp.coerceAtLeast(240f)
    val safeH = availableHeightDp.coerceAtLeast(320f)
    val ratio = imageAspectRatio.coerceIn(0.4f, 2.4f)

    val sideMetaWidth = when {
        safeW >= 1100f -> (safeW * 0.27f).coerceIn(320f, 380f)
        safeW >= 820f -> (safeW * 0.31f).coerceIn(300f, 350f)
        else -> (safeW * 0.36f).coerceIn(270f, 310f)
    }
    val splitGap = 12f
    val splitMediaW = (safeW - sideMetaWidth - splitGap).coerceAtLeast(0f)
    val splitArea = fittedImageArea(splitMediaW, safeH, ratio)

    val stackedMaxHeight = when {
        isPhone -> (safeH * 0.72f).coerceIn(280f, 620f)
        safeW >= 680f -> (safeH * 0.76f).coerceIn(340f, 760f)
        else -> (safeH * 0.70f).coerceIn(280f, 600f)
    }
    val stackedArea = fittedImageArea(safeW, stackedMaxHeight, ratio)

    val carouselHeight = if (isPhone) {
        (safeH * 0.56f).coerceIn(260f, 440f)
    } else {
        (safeH * 0.64f).coerceIn(320f, 580f)
    }

    val canSplit = !isPhone && safeW >= 640f
    val chooseSplit = canSplit && (
        (isMultiPage && safeW >= 780f && ratio <= 1.35f) ||
            splitArea >= stackedArea * 0.90f
        )

    return DetailResponsivePlan(
        mode = if (chooseSplit) DetailResponsiveMode.SPLIT_HORIZONTAL else DetailResponsiveMode.STACKED_HERO,
        sideMetaWidthDp = sideMetaWidth,
        stackedMediaMaxHeightDp = stackedMaxHeight,
        stackedTwoColumnMeta = !isPhone && safeW >= 680f,
        carouselHeightDp = carouselHeight
    )
}

/**
 * 侧栏详情页「无黑边最大面积约束求解器」（Constrained Guillotine Packing）：
 * 在保证零外层滚动、硬性保留「作品标签 + 相关推荐 + 评论内滚槽」可视预算的前提下，
 * 解析求解各候选模块化拓扑的精确槽位宽高，使图片按原比例有效显示面积最大化、周围黑边/空余趋近于 0。
 */
internal fun solveZeroScrollSidebarLayout(
    availableWidthDp: Float,
    availableHeightDp: Float,
    imageAspectRatio: Float,
    pageCount: Int,
    hasTags: Boolean = true,
    hasRelated: Boolean = true,
    userTopHeightRatio: Float? = null,
    preferMultiSpread: Boolean = true
): SidebarSolverResult {
    val innerW = availableWidthDp.coerceAtLeast(300f)
    val innerH = availableHeightDp.coerceAtLeast(480f)
    val r = imageAspectRatio.coerceIn(0.36f, 2.5f)
    val gap = 8f

    // 为下区固定模块保留最小高度预算（保障不被画作挤出首屏）
    val tagsBudget = if (hasTags) 72f else 0f
    val relatedBudget = if (hasRelated) 104f else 0f
    val minCommentsBudget = 104f
    val dividerBudget = 16f
    val lowerMinBase = tagsBudget + relatedBudget + minCommentsBudget + dividerBudget + 16f
    val compactMetaBudget = 106f

    val candidates = mutableListOf<SidebarSolverResult>()

    // 1. L_SPLIT_TOP (B+C 融合：左图按高度精确算宽 + 右元信息)
    run {
        val minMetaW = 162f
        val maxMediaW = (innerW - minMetaW - gap).coerceAtLeast(100f)
        val minMediaW = max(118f, innerW * 0.30f)
        val maxTopH = max(205f, innerH - lowerMinBase)
        val targetTopH = if (userTopHeightRatio != null) {
            (innerH * userTopHeightRatio).coerceIn(170f, maxTopH)
        } else {
            (innerH * 0.43f).coerceIn(205f, maxTopH)
        }

        val idealW = targetTopH * r
        val slotW = idealW.coerceIn(minMediaW, maxMediaW)
        val slotH = min(targetTopH, slotW / r).coerceAtLeast(min(targetTopH, 170f))

        val dispW = min(slotW, slotH * r)
        val dispH = dispW / r
        val fillEfficiency = ((dispW * dispH) / (slotW * slotH)).coerceIn(0f, 1f)
        val areaNorm = (dispW * dispH) / (innerW * innerH)
        val metaW = innerW - slotW - gap
        val feasible = metaW >= minMetaW && r <= 1.25f

        val score = if (feasible) {
            areaNorm * 1.45f + fillEfficiency * 0.65f + (if (r < 0.90f) 0.16f else 0f)
        } else -1f

        candidates += SidebarSolverResult(
            topology = SidebarTopology.L_SPLIT_TOP,
            mediaSlotWidthDp = slotW,
            mediaSlotHeightDp = slotH,
            renderedImageWidthDp = dispW,
            renderedImageHeightDp = dispH,
            fillEfficiency = fillEfficiency,
            areaNorm = areaNorm,
            pagesVisible = 1,
            score = score
        )
    }

    // 2. MULTI_SPREAD_TOP (多 P 竖图双页并排拼幅)
    run {
        val allowSpread = preferMultiSpread && pageCount >= 2 && r < 1.05f
        val spreadGap = 5f
        val effectiveR = 2f * r
        val maxTopH = max(150f, innerH - lowerMinBase - compactMetaBudget)
        val exactFullH = (innerW - spreadGap) / effectiveR
        val slotH = if (userTopHeightRatio != null) {
            (innerH * userTopHeightRatio).coerceIn(145f, maxTopH)
        } else {
            exactFullH.coerceIn(150f, maxTopH)
        }
        val slotW = innerW
        val tileMaxW = (slotW - spreadGap) / 2f
        val dispTileW = min(tileMaxW, slotH * r)
        val dispTileH = dispTileW / r
        val totalImgArea = 2f * dispTileW * dispTileH
        val fillEfficiency = (totalImgArea / (slotW * slotH)).coerceIn(0f, 1f)
        val areaNorm = totalImgArea / (innerW * innerH)
        val feasible = allowSpread && slotH >= 145f

        val score = if (feasible) {
            areaNorm * 1.45f + fillEfficiency * 0.70f + 0.12f
        } else -1f

        candidates += SidebarSolverResult(
            topology = SidebarTopology.MULTI_SPREAD_TOP,
            mediaSlotWidthDp = slotW,
            mediaSlotHeightDp = slotH,
            renderedImageWidthDp = dispTileW * 2f,
            renderedImageHeightDp = dispTileH,
            fillEfficiency = fillEfficiency,
            areaNorm = areaNorm,
            pagesVisible = 2,
            score = score
        )
    }

    // 3. FULL_TOP_STACK (全宽等比画幅置顶)
    run {
        val maxTopH = max(145f, innerH - lowerMinBase - compactMetaBudget)
        val exactH = innerW / r
        val slotH = if (userTopHeightRatio != null) {
            (innerH * userTopHeightRatio).coerceIn(140f, maxTopH)
        } else {
            exactH.coerceIn(145f, maxTopH)
        }
        val slotW = innerW
        val dispW = min(slotW, slotH * r)
        val dispH = dispW / r
        val fillEfficiency = ((dispW * dispH) / (slotW * slotH)).coerceIn(0f, 1f)
        val areaNorm = (dispW * dispH) / (innerW * innerH)

        val score = areaNorm * 1.45f + fillEfficiency * 0.65f + (if (r >= 1.15f) 0.15f else 0f)

        candidates += SidebarSolverResult(
            topology = SidebarTopology.FULL_TOP_STACK,
            mediaSlotWidthDp = slotW,
            mediaSlotHeightDp = slotH,
            renderedImageWidthDp = dispW,
            renderedImageHeightDp = dispH,
            fillEfficiency = fillEfficiency,
            areaNorm = areaNorm,
            pagesVisible = 1,
            score = score
        )
    }

    // 4. DUAL_RAIL (宽侧栏 >= 500dp 净宽双轨展开)
    run {
        val feasible = innerW >= 500f
        val rightMinW = 225f
        val maxLeftW = (innerW - rightMinW - gap).coerceAtLeast(180f)
        val availMediaH = max(200f, innerH - if (hasRelated) 112f else 0f)
        val idealLeftW = availMediaH * r
        val minLeftW = (innerW * 0.44f).coerceAtMost(maxLeftW)
        val leftW = idealLeftW.coerceIn(minLeftW, maxLeftW)
        val slotH = min(availMediaH, leftW / r)

        val dispW = min(leftW, slotH * r)
        val dispH = dispW / r
        val fillEfficiency = ((dispW * dispH) / (leftW * slotH)).coerceIn(0f, 1f)
        val areaNorm = (dispW * dispH) / (innerW * innerH)

        val score = if (feasible) {
            areaNorm * 1.50f + fillEfficiency * 0.65f + 0.10f
        } else -1f

        candidates += SidebarSolverResult(
            topology = SidebarTopology.DUAL_RAIL,
            mediaSlotWidthDp = leftW,
            mediaSlotHeightDp = slotH,
            renderedImageWidthDp = dispW,
            renderedImageHeightDp = dispH,
            fillEfficiency = fillEfficiency,
            areaNorm = areaNorm,
            pagesVisible = 1,
            score = score
        )
    }

    return candidates.maxBy { it.score }
}
