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
 * 详情页主图的安全显示比例与尺寸范围，确保主图不会被标签、相关推荐等辅助区压缩过小。
 */
internal data class MainMediaSafeBounds(
    val minHeightDp: Float,
    val maxHeightDp: Float,
    val minWidthRatio: Float
)

/**
 * 计算主图在当前详情容器中的安全高度区间与分栏最小宽度占比：
 * - 常规竖图/方图：至少保留可用高度的 42%（常规窗口不低于 220dp），上限 72% 以保持首屏信息可见；
 * - 超宽横图：下限贴合按全宽自然渲染所需高度（1.15 倍内），避免无意义的上下大黑边。
 */
internal fun computeMainMediaSafeBounds(
    availableWidthDp: Float,
    availableHeightDp: Float,
    imageAspectRatio: Float
): MainMediaSafeBounds {
    val safeW = availableWidthDp.coerceAtLeast(240f)
    val safeH = availableHeightDp.coerceAtLeast(240f)
    val ratio = imageAspectRatio.coerceIn(0.36f, 2.5f)
    val naturalFullWidthHeight = safeW / ratio
    val proportionalMinH = (safeH * 0.42f).coerceIn(180f, 340f)
    val minHeight = min(proportionalMinH, max(160f, naturalFullWidthHeight * 1.15f))
        .coerceAtMost(safeH * 0.65f)
    val maxHeight = (safeH * 0.72f).coerceAtLeast(minHeight)
    val minWidthRatio = if (ratio >= 0.9f) 0.56f else 0.48f
    return MainMediaSafeBounds(
        minHeightDp = minHeight,
        maxHeightDp = maxHeight,
        minWidthRatio = minWidthRatio
    )
}

/**
 * 侧栏详情页「B+C 融合模块化零滚动」拓扑类型。
 */
internal enum class SidebarTopology {
    /** 上半屏左右劈开：左图按高度反算精确宽度（零黑边），右放竖排元信息与操作；下半屏全宽直出标签/单行推荐/评论条 */
    L_SPLIT_TOP,
    /** 多 P 竖图将相邻 2 页并排成双页拼幅，等效宽高比翻倍，铺满全宽几乎零黑边 */
    MULTI_SPREAD_TOP,
    /** 全宽按原图比例精确算高置顶（横图 / 方图最优），下方紧凑信息栏 + 标签/单行推荐/评论条 */
    FULL_TOP_STACK,
    /** 宽侧栏（>= 500dp 净宽）双轨展开：左轨「大竖图 + 单行相关推荐」，右轨「元信息 + 标签 + 评论条」 */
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
    val safeBounds = computeMainMediaSafeBounds(safeW, safeH, ratio)

    val sideMetaWidth = when {
        safeW >= 1100f -> (safeW * 0.27f).coerceIn(320f, 380f)
        safeW >= 820f -> (safeW * 0.31f).coerceIn(300f, 350f)
        else -> (safeW * 0.36f).coerceIn(270f, 310f)
    }
    val splitGap = 12f
    val splitMediaW = (safeW - sideMetaWidth - splitGap).coerceAtLeast(0f)
    val splitArea = fittedImageArea(splitMediaW, safeH, ratio)

    val stackedMaxHeight = when {
        isPhone -> (safeH * 0.72f).coerceIn(max(280f, safeBounds.minHeightDp), 620f)
        safeW >= 680f -> (safeH * 0.76f).coerceIn(max(340f, safeBounds.minHeightDp), 760f)
        else -> (safeH * 0.70f).coerceIn(max(280f, safeBounds.minHeightDp), 600f)
    }
    val stackedArea = fittedImageArea(safeW, stackedMaxHeight, ratio)

    val carouselHeight = if (isPhone) {
        (safeH * 0.56f).coerceIn(max(260f, safeBounds.minHeightDp), 440f)
    } else {
        (safeH * 0.64f).coerceIn(max(320f, safeBounds.minHeightDp), 580f)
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
 * 在保障主图处于安全比例范围、同时首屏可见「作品标签 + 单行相关推荐 + 评论预览条」的前提下，
 * 解析求解各候选模块化拓扑的精确槽位宽高，使图片有效显示面积最大化。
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
    val innerH = availableHeightDp.coerceAtLeast(400f)
    val r = imageAspectRatio.coerceIn(0.36f, 2.5f)
    val gap = 8f
    val safeBounds = computeMainMediaSafeBounds(innerW, innerH, r)

    // 单行标签 + 单行相关推荐 + 单行评论条的真实首屏高度预算
    val tagsBudget = if (hasTags) 56f else 0f
    val relatedBudget = if (hasRelated) 88f else 0f
    val minCommentsBudget = 52f
    val dividerBudget = 14f
    val lowerMinBase = tagsBudget + relatedBudget + minCommentsBudget + dividerBudget + 18f
    val compactMetaBudget = 96f

    val candidates = mutableListOf<SidebarSolverResult>()

    // 1. L_SPLIT_TOP (B+C 融合：左图按高度精确算宽 + 右元信息)
    run {
        val minMetaW = 156f
        val maxMediaW = (innerW - minMetaW - gap).coerceAtLeast(100f)
        val minMediaW = max(124f, innerW * 0.34f).coerceAtMost(maxMediaW)
        val maxTopH = max(safeBounds.minHeightDp, innerH - lowerMinBase).coerceAtMost(safeBounds.maxHeightDp)
        val targetTopH = if (userTopHeightRatio != null) {
            (innerH * userTopHeightRatio).coerceIn(safeBounds.minHeightDp * 0.85f, maxTopH)
        } else {
            (innerH * 0.50f).coerceIn(safeBounds.minHeightDp, maxTopH)
        }

        val idealW = targetTopH * r
        val slotW = idealW.coerceIn(minMediaW, maxMediaW)
        val slotH = min(targetTopH, slotW / r).coerceAtLeast(min(targetTopH, safeBounds.minHeightDp * 0.85f))

        val dispW = min(slotW, slotH * r)
        val dispH = dispW / r
        val fillEfficiency = ((dispW * dispH) / (slotW * slotH)).coerceIn(0f, 1f)
        val areaNorm = (dispW * dispH) / (innerW * innerH)
        val metaW = innerW - slotW - gap
        val feasible = metaW >= minMetaW && r <= 1.25f

        val score = if (feasible) {
            areaNorm * 1.65f + fillEfficiency * 0.55f + (if (r < 0.90f) 0.20f else 0f)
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
        val maxTopH = max(safeBounds.minHeightDp, innerH - lowerMinBase - compactMetaBudget)
            .coerceAtMost(safeBounds.maxHeightDp)
        val exactFullH = (innerW - spreadGap) / effectiveR
        // 双页拼幅的单页高度可小于常规单图最小高度（feasible 只要 slotH >= 145），
        // 若强行用 safeBounds.minHeightDp 撑高会拉低填充率，故用更小下界。
        val minSpreadH = min(145f, maxTopH)
        val slotH = if (userTopHeightRatio != null) {
            (innerH * userTopHeightRatio).coerceIn(minSpreadH, maxTopH)
        } else {
            exactFullH.coerceIn(minSpreadH, maxTopH)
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
            areaNorm * 1.65f + fillEfficiency * 0.60f + 0.16f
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

    // 3. FULL_TOP_STACK (全宽等比画幅置顶：方图与横图优先，主图面积最大化)
    run {
        val maxTopH = max(safeBounds.minHeightDp, innerH - lowerMinBase - compactMetaBudget)
            .coerceAtMost(safeBounds.maxHeightDp)
        val exactH = innerW / r
        // 全宽置顶按原图精确比例算高；下界不得用最小可视高度把 slot 撑得比精确高度还高，
        // 否则会拉伸出黑边、拉低填充率（横图/方图尤为明显）。
        val minTopH = min(safeBounds.minHeightDp, min(exactH, maxTopH))
        val slotH = if (userTopHeightRatio != null) {
            (innerH * userTopHeightRatio).coerceIn(minTopH, maxTopH)
        } else {
            exactH.coerceIn(minTopH, maxTopH)
        }
        val slotW = innerW
        val dispW = min(slotW, slotH * r)
        val dispH = dispW / r
        val fillEfficiency = ((dispW * dispH) / (slotW * slotH)).coerceIn(0f, 1f)
        val areaNorm = (dispW * dispH) / (innerW * innerH)

        val score = areaNorm * 1.65f + fillEfficiency * 0.55f + (if (r >= 1.15f) 0.15f else 0f)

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

    // 4. DUAL_RAIL (宽侧栏 >= 500dp 净宽双轨展开：适合竖图获得超高画幅；相关推荐固定单行不挤占主图)
    run {
        val feasible = innerW >= 500f
        val rightMinW = 216f
        val maxLeftW = (innerW - rightMinW - gap).coerceAtLeast(200f)
        val availMediaH = max(safeBounds.minHeightDp, innerH - if (hasRelated) 96f else 0f)
        val idealLeftW = availMediaH * r
        val minLeftW = (innerW * safeBounds.minWidthRatio).coerceAtMost(maxLeftW)
        val leftW = idealLeftW.coerceIn(minLeftW, maxLeftW)
        val slotH = min(availMediaH, leftW / r)

        val dispW = min(leftW, slotH * r)
        val dispH = dispW / r
        val fillEfficiency = ((dispW * dispH) / (leftW * slotH)).coerceIn(0f, 1f)
        val areaNorm = (dispW * dispH) / (innerW * innerH)

        val score = if (feasible) {
            areaNorm * 1.65f + fillEfficiency * 0.55f + 0.08f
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
