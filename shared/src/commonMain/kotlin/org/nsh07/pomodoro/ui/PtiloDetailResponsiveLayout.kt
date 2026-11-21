package org.nsh07.pomodoro.ui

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
 * 计算在给定盒子尺寸 `(boxW, boxH)` 中按 `ContentScale.Fit` 渲染宽高比为 `aspectRatio` 的图片时的实际渲染面积。
 */
internal fun fittedImageArea(boxW: Float, boxH: Float, aspectRatio: Float): Float {
    if (boxW <= 0f || boxH <= 0f || aspectRatio <= 0f) return 0f
    val renderedW = min(boxW, boxH * aspectRatio)
    val renderedH = renderedW / aspectRatio
    return renderedW * renderedH
}

/**
 * 详情页「图片显示面积最大化」响应式布局决策器：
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

    // 侧信息栏采用紧凑宽度，把 68%~74% 的水平空间留给图片画布
    val sideMetaWidth = when {
        safeW >= 1100f -> (safeW * 0.27f).coerceIn(320f, 380f)
        safeW >= 820f -> (safeW * 0.31f).coerceIn(300f, 350f)
        else -> (safeW * 0.36f).coerceIn(270f, 310f)
    }
    val splitGap = 12f
    val splitMediaW = (safeW - sideMetaWidth - splitGap).coerceAtLeast(0f)
    val splitArea = fittedImageArea(splitMediaW, safeH, ratio)

    // 上下模式：图片占满内容区全宽，高度撑满视口 70%~76%（首屏底部自然露出一截精致标题与操作入口）
    val stackedMaxHeight = when {
        isPhone -> (safeH * 0.72f).coerceIn(280f, 620f)
        safeW >= 680f -> (safeH * 0.76f).coerceIn(340f, 760f)
        else -> (safeH * 0.70f).coerceIn(280f, 600f)
    }
    val stackedArea = fittedImageArea(safeW, stackedMaxHeight, ratio)

    // 多图横滑 Carousel 高度随容器高度动态放大
    val carouselHeight = if (isPhone) {
        (safeH * 0.56f).coerceIn(260f, 440f)
    } else {
        (safeH * 0.64f).coerceIn(320f, 580f)
    }

    val canSplit = !isPhone && safeW >= 640f
    // 当上下全宽模式能让图片面积显著更大（> 1.11 倍，典型为横图）时优先全宽大图置顶；
    // 否则在宽容器下采用左大图 + 右紧凑栏，免去滚动且竖图/方图面积最大。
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
