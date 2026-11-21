package org.nsh07.pomodoro.ui

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Material 3 Expressive 共享轴 + 容器深度页面转场：
 * - 前进（如「我的」-> 收藏/小说/下载/设置）：新页面从右侧 16% 弹性滑入并伴随轻缩放与淡入，旧页面轻幅左退并沉降。
 * - 返回（子页 ->「我的」）：根页面从左侧轻幅回弹浮起，子页面向右弹性滑出淡出。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
fun expressiveSharedAxisTransition(
    isForward: Boolean,
    motion: MotionScheme
): ContentTransform {
    return if (isForward) {
        (slideInHorizontally(motion.defaultSpatialSpec()) { (it * 0.16f).toInt() } +
            fadeIn(motion.defaultEffectsSpec()) +
            scaleIn(motion.defaultSpatialSpec(), initialScale = 0.965f))
            .togetherWith(
                slideOutHorizontally(motion.defaultSpatialSpec()) { -(it * 0.06f).toInt() } +
                    fadeOut(motion.fastEffectsSpec()) +
                    scaleOut(motion.defaultSpatialSpec(), targetScale = 0.965f)
            ).apply {
                targetContentZIndex = 1f
            }
    } else {
        (slideInHorizontally(motion.defaultSpatialSpec()) { -(it * 0.08f).toInt() } +
            fadeIn(motion.defaultEffectsSpec()) +
            scaleIn(motion.defaultSpatialSpec(), initialScale = 0.965f))
            .togetherWith(
                slideOutHorizontally(motion.defaultSpatialSpec()) { (it * 0.16f).toInt() } +
                    fadeOut(motion.fastEffectsSpec()) +
                    scaleOut(motion.defaultSpatialSpec(), targetScale = 0.955f)
            ).apply {
                targetContentZIndex = 0f
            }
    }
}

/**
 * Material 3 Expressive 交错入场微动效：
 * 仅作用于图形层（alpha / translationY / scale），不触发布局重算，适合 Bento 卡片与分区入场。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
fun Modifier.expressiveStaggeredEntrance(
    index: Int,
    initialOffsetYDp: Float = 16f,
    stepDelayMs: Long = 36L
): Modifier = composed {
    val spatial = motionScheme.defaultSpatialSpec<Float>()
    val effects = motionScheme.fastEffectsSpec<Float>()
    val offsetPx = with(LocalDensity.current) { initialOffsetYDp.dp.toPx() }
    val spatialProgress = remember { Animatable(0f) }
    val alphaProgress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        val waitMs = (index * stepDelayMs).coerceIn(0L, 180L)
        if (waitMs > 0L) delay(waitMs)
        launch { spatialProgress.animateTo(1f, animationSpec = spatial) }
        launch { alphaProgress.animateTo(1f, animationSpec = effects) }
    }

    graphicsLayer {
        val p = spatialProgress.value
        alpha = alphaProgress.value.coerceIn(0f, 1f)
        translationY = (1f - p) * offsetPx
        val s = 0.975f + 0.025f * p
        scaleX = s
        scaleY = s
    }
}

/**
 * Material 3 Expressive 弹窗弹性入场动效：
 * 配合 Dialog / AlertDialog 根容器使用，使从「我的」打开的个人主页、关注画师、卡片/Dock 定制与账号管理弹窗具备丝滑弹性浮现质感。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
fun Modifier.expressiveDialogEntrance(
    initialScale: Float = 0.92f,
    initialOffsetYDp: Float = 18f
): Modifier = composed {
    val spatial = motionScheme.defaultSpatialSpec<Float>()
    val effects = motionScheme.fastEffectsSpec<Float>()
    val offsetPx = with(LocalDensity.current) { initialOffsetYDp.dp.toPx() }
    val spatialProgress = remember { Animatable(0f) }
    val alphaProgress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        launch { spatialProgress.animateTo(1f, animationSpec = spatial) }
        launch { alphaProgress.animateTo(1f, animationSpec = effects) }
    }

    graphicsLayer {
        val p = spatialProgress.value
        alpha = alphaProgress.value.coerceIn(0f, 1f)
        val s = initialScale + (1f - initialScale) * p
        scaleX = s
        scaleY = s
        translationY = (1f - p) * offsetPx
    }
}
