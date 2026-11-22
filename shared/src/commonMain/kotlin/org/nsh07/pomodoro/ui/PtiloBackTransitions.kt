package org.nsh07.pomodoro.ui

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.PathEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.unveilIn
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEvent

/**
 * 预测性返回的导航转场规格，移植自 Flare 的 AndroidNavigationTransitions。
 * 常量与曲线保持 Flare 真机校准值，不替换为 MotionScheme token。
 */
internal const val PTILO_BACK_DURATION_MILLIS = 450
private const val PTILO_BACK_ENTER_FADE_START_MILLIS = 50
private const val PTILO_BACK_ENTER_FADE_END_MILLIS = 133
private const val PTILO_BACK_EXIT_FADE_START_MILLIS = 35
private const val PTILO_BACK_EXIT_FADE_END_MILLIS = 118
internal const val PTILO_BACK_TARGET_SCALE = 0.85f

// 固定进入起始缩放；圆角高度上限需用真机窗口边界校准。
internal const val PTILO_BACK_ENTERING_START_SCALE = 0.95f
internal const val PTILO_BACK_SCRIM_ALPHA_LIGHT = 0.2f
internal const val PTILO_BACK_SCRIM_ALPHA_DARK = 0.8f
internal val ptiloBackSlideDistance = 96.dp
internal val ptiloBackDisplayMargin = 8.dp
internal val ptiloBackEnteringStartOffset = 96.dp

// PathEasing 依赖 Skia Path；延迟到首次进入转场时初始化，避免纯 JUnit（无 Compose/Skia）加载类时崩溃。
internal val ptiloBackSpatialEasing: androidx.compose.animation.core.Easing by lazy {
    PathEasing(
        Path().apply {
            moveTo(0f, 0f)
            cubicTo(0.05f, 0f, 0.133333f, 0.06f, 0.166666f, 0.4f)
            cubicTo(0.208333f, 0.82f, 0.25f, 1f, 1f, 1f)
        },
    )
}

internal val ptiloBackEasing = CubicBezierEasing(0.1f, 0.1f, 0f, 1f)

// Navigation3 在预览期间采样此 easing；背景只在提交后移动。
private val stationaryPreview = Easing { 0f }

internal fun ptiloBackOpenTransition(slideDistance: Int): ContentTransform =
    (
        slideInHorizontally(
            animationSpec =
                tween(
                    durationMillis = PTILO_BACK_DURATION_MILLIS,
                    easing = ptiloBackSpatialEasing,
                ),
            initialOffsetX = { slideDistance },
        ) +
            fadeIn(
                animationSpec =
                    keyframes {
                        durationMillis = PTILO_BACK_DURATION_MILLIS
                        0f at 0
                        0f at PTILO_BACK_ENTER_FADE_START_MILLIS using LinearEasing
                        1f at PTILO_BACK_ENTER_FADE_END_MILLIS
                    },
            )
    ) togetherWith
        slideOutHorizontally(
            animationSpec =
                tween(
                    durationMillis = PTILO_BACK_DURATION_MILLIS,
                    easing = ptiloBackSpatialEasing,
                ),
            targetOffsetX = { -slideDistance },
        )

internal fun ptiloBackCloseTransition(slideDistance: Int): ContentTransform =
    slideInHorizontally(
        animationSpec =
            tween(
                durationMillis = PTILO_BACK_DURATION_MILLIS,
                easing = ptiloBackSpatialEasing,
            ),
        initialOffsetX = { -slideDistance },
    ) togetherWith
        (
            slideOutHorizontally(
                animationSpec =
                    tween(
                        durationMillis = PTILO_BACK_DURATION_MILLIS,
                        easing = ptiloBackSpatialEasing,
                    ),
                targetOffsetX = { slideDistance },
            ) +
                fadeOut(
                    animationSpec =
                        keyframes {
                            durationMillis = PTILO_BACK_DURATION_MILLIS
                            1f at 0
                            1f at PTILO_BACK_EXIT_FADE_START_MILLIS using LinearEasing
                            0f at PTILO_BACK_EXIT_FADE_END_MILLIS
                        },
                )
        )

@OptIn(ExperimentalAnimationApi::class)
internal fun ptiloBackPredictivePopTransition(
    swipeEdge: Int,
    displayMargin: Int,
    enteringStartOffset: Int,
    scrimColor: Color,
): ContentTransform =
    (
        unveilIn(
            initialColor = scrimColor,
            matchParentSize = true,
            animationSpec = tween(easing = stationaryPreview),
        ) +
            slideInHorizontally(
                animationSpec =
                    tween(
                        durationMillis = PTILO_BACK_DURATION_MILLIS,
                        easing = stationaryPreview,
                    ),
                initialOffsetX = { fullWidth ->
                    -maxOf(
                        enteringStartOffset,
                        (
                            fullWidth * PTILO_BACK_ENTERING_START_SCALE *
                                (1f - PTILO_BACK_TARGET_SCALE)
                        ).toInt(),
                    )
                },
            )
    ) togetherWith
        (
            scaleOut(
                animationSpec =
                    tween(
                        durationMillis = PTILO_BACK_DURATION_MILLIS,
                        easing = ptiloBackEasing,
                    ),
                targetScale = PTILO_BACK_TARGET_SCALE,
            ) +
                slideOutHorizontally(
                    animationSpec =
                        tween(
                            durationMillis = PTILO_BACK_DURATION_MILLIS,
                            easing = ptiloBackEasing,
                        ),
                    targetOffsetX = { fullWidth ->
                        if (swipeEdge == NavigationEvent.EDGE_LEFT) {
                            (
                                fullWidth *
                                    (1f - PTILO_BACK_TARGET_SCALE) / 2f
                            ).toInt() - displayMargin
                        } else {
                            0
                        }
                    },
                )
        )

@OptIn(ExperimentalAnimationApi::class)
internal fun ptiloBackPredictiveCommitTransition(
    progress: Float,
    swipeEdge: Int,
    displayMargin: Int,
    enteringStartOffset: Int,
    scrimColor: Color,
): ContentTransform =
    (
        slideInHorizontally(
            animationSpec = tween(PTILO_BACK_DURATION_MILLIS, easing = ptiloBackSpatialEasing),
            initialOffsetX = { -enteringStartOffset },
        ) +
            unveilIn(
                initialColor = scrimColor,
                matchParentSize = true,
                animationSpec = tween(PTILO_BACK_DURATION_MILLIS, easing = LinearEasing),
            )
    ) togetherWith
        (
            scaleOut(
                targetScale = 1f,
                animationSpec = tween(PTILO_BACK_DURATION_MILLIS, easing = ptiloBackSpatialEasing),
            ) +
                slideOutHorizontally(
                    animationSpec = tween(PTILO_BACK_DURATION_MILLIS, easing = ptiloBackSpatialEasing),
                    targetOffsetX = { width ->
                        val inset = width * (1f - PTILO_BACK_TARGET_SCALE) / 2f
                        val left = (inset + if (swipeEdge == NavigationEvent.EDGE_LEFT) inset - displayMargin else 0f) * progress
                        left.toInt() + enteringStartOffset
                    },
                ) + fadeOut(animationSpec = tween(90, easing = LinearEasing))
        )
