package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import org.ptilo.core.domain.TopNotificationPosition
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.graphics.shapes.Morph
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.data.TopicShape
import org.nsh07.pomodoro.utils.OS
import org.nsh07.pomodoro.utils.currentOS

/**
 * 应用生命周期级勿扰状态（进程内存中存活，重启应用后自动恢复）：
 * 点击任意恢复/中断通知上的铃铛勿扰按钮后，在本次应用生命周期内不再弹出类似通知。
 */
object PtiloNotificationDndStore {
    var mutedForSession by mutableStateOf(false)
        private set

    fun muteForSession() {
        mutedForSession = true
    }

    fun unmuteForSession() {
        mutedForSession = false
    }

    internal fun resetForTest() {
        mutedForSession = false
    }
}

private val RHYTHM_EXPRESSIVE_SHAPES = listOf(
    TopicShape.COOKIE_9_SIDED,
    TopicShape.SOFT_BURST,
    TopicShape.FLOWER,
    TopicShape.CLOVER_4_LEAF,
    TopicShape.SUNNY
)

/**
 * 参考 Rhythm（cromaguy/Rhythm）Material 3 Expressive 通知徽标动画：
 * 持续在多组有机多边形（Cookie / SoftBurst / Flower / Clover / Sunny）之间做平滑几何形变，
 * 叠加轻缓旋转与呼吸缩放；开启减弱动效时自动降级为静态有机多边形。
 */
@Composable
internal fun RhythmExpressiveShapeBadge(
    icon: DrawableResource,
    contentDescription: String?,
    containerColor: Color,
    contentColor: Color,
    size: Dp = 32.dp,
    iconSize: Dp = 17.dp,
    seedIndex: Int = 0,
    animate: Boolean = true,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalPtiloReducedMotion.current || !animate
    val shapesList = RHYTHM_EXPRESSIVE_SHAPES
    val startIdx = seedIndex.mod(shapesList.size)

    if (reducedMotion) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
                .size(size)
                .clip(shapesList[startIdx].toShape())
                .background(containerColor)
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = contentDescription,
                tint = contentColor,
                modifier = Modifier.size(iconSize)
            )
        }
        return
    }

    val transition = rememberInfiniteTransition(label = "rhythm_expressive_badge")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = shapesList.size.toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = shapesList.size * 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rhythm_shape_phase"
    )
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rhythm_shape_rotation"
    )
    val breathScale by transition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400),
            repeatMode = RepeatMode.Reverse
        ),
        label = "rhythm_shape_scale"
    )

    val step = phase.toInt().mod(shapesList.size)
    val localProgress = phase - phase.toInt()
    val fromTopic = shapesList[(startIdx + step).mod(shapesList.size)]
    val toTopic = shapesList[(startIdx + step + 1).mod(shapesList.size)]
    val morph = remember(fromTopic, toTopic) {
        Morph(fromTopic.toRoundedPolygon(), toTopic.toRoundedPolygon())
    }
    val animatedShape = MorphingPolygonShape(
        morph = morph,
        progress = localProgress,
        rotationDegrees = rotation
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(size)
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .graphicsLayer {
                    scaleX = breathScale
                    scaleY = breathScale
                }
                .clip(animatedShape)
                .background(containerColor)
        )
        Icon(
            painter = painterResource(icon),
            contentDescription = contentDescription,
            tint = contentColor,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * 勿扰铃铛图标（带斜杠的矢量铃铛，免额外位图依赖，自动跟随主题色）。
 */
@Composable
internal fun ExpressiveBellDndIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val stroke = Stroke(
            width = (w * 0.11f).coerceAtLeast(1.3f),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
        // 铃铛轮廓
        val bell = Path().apply {
            moveTo(w * 0.22f, h * 0.72f)
            lineTo(w * 0.78f, h * 0.72f)
            lineTo(w * 0.72f, h * 0.62f)
            lineTo(w * 0.72f, h * 0.44f)
            cubicTo(w * 0.72f, h * 0.24f, w * 0.62f, h * 0.16f, w * 0.50f, h * 0.16f)
            cubicTo(w * 0.38f, h * 0.16f, w * 0.28f, h * 0.24f, w * 0.28f, h * 0.44f)
            lineTo(w * 0.28f, h * 0.62f)
            close()
        }
        drawPath(path = bell, color = tint, style = stroke)
        // 顶部挂环
        drawLine(
            color = tint,
            start = Offset(w * 0.50f, h * 0.10f),
            end = Offset(w * 0.50f, h * 0.16f),
            strokeWidth = stroke.width,
            cap = StrokeCap.Round
        )
        // 底部铃舌
        drawLine(
            color = tint,
            start = Offset(w * 0.43f, h * 0.84f),
            end = Offset(w * 0.57f, h * 0.84f),
            strokeWidth = stroke.width,
            cap = StrokeCap.Round
        )
        // 勿扰斜杠
        drawLine(
            color = tint,
            start = Offset(w * 0.16f, h * 0.18f),
            end = Offset(w * 0.84f, h * 0.86f),
            strokeWidth = stroke.width * 1.1f,
            cap = StrokeCap.Round
        )
    }
}

/**
 * 统一的独立悬浮通知宿主：
 * - 完全由独立的 [PtiloNotificationCenter] 驱动，关闭任何脉搏中枢或底栏都不会影响此层展示；
 * - 仅当用户开启「中枢可见时自动收起重复弹窗」且有当前可见的中枢宿主认领通道时才暂避，中枢隐藏后立刻自动恢复。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BoxScope.PtiloTopNotificationOverlayHost(
    notificationCenter: org.nsh07.pomodoro.ui.notification.PtiloNotificationCenter,
    startInset: Dp = 0.dp
) {
    val nav = notificationCenter.settings.navigation
    val controller = notificationCenter.activeProgressController
    val visible = notificationCenter.shouldShowStandaloneOverlay() && controller != null
    val updateSettings = LocalPtiloUpdateSettings.current
    val scrollToTopDispatcher = LocalScrollToTopDispatcher.current

    PtiloStatusBarDoubleTapOverlay(
        enabled = currentOS == OS.ANDROID && scrollToTopDispatcher != null,
        onDoubleTap = { scrollToTopDispatcher?.trigger() }
    )

    LaunchedEffect(visible, controller, controller?.targetCheckpoint, nav.topNotificationDurationSeconds) {
        val durationSec = nav.topNotificationDurationSeconds
        if (visible && controller != null && controller.shouldShowBanner && !controller.isLocating && !controller.showUndoTop && durationSec > 0) {
            delay(durationSec.coerceIn(3, 30) * 1000L)
            if (controller.shouldShowBanner && !controller.isLocating) {
                controller.dismissBanner()
            }
        }
    }

    val (overlayAlignment, topOffset, endOffset) = when (nav.topNotificationPosition) {
        TopNotificationPosition.TOP_BAR_OVERLAY -> Triple(Alignment.TopCenter, 8.dp, 0.dp)
        TopNotificationPosition.BELOW_TOP_BAR -> Triple(Alignment.TopCenter, 60.dp, 0.dp)
        TopNotificationPosition.TOP_END -> Triple(Alignment.TopEnd, 8.dp, 8.dp)
    }

    Box(
        modifier = Modifier
            .align(overlayAlignment)
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = startInset, top = topOffset, end = endOffset)
            .zIndex(16f),
        contentAlignment = overlayAlignment
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically(
                animationSpec = motionScheme.defaultSpatialSpec(),
                initialOffsetY = { -it - it / 3 }
            ) + scaleIn(
                animationSpec = motionScheme.defaultSpatialSpec(),
                initialScale = 0.90f
            ) + fadeIn(animationSpec = motionScheme.fastEffectsSpec()),
            exit = slideOutVertically(
                animationSpec = motionScheme.defaultSpatialSpec(),
                targetOffsetY = { -it - it / 3 }
            ) + scaleOut(
                animationSpec = motionScheme.fastSpatialSpec(),
                targetScale = 0.92f
            ) + fadeOut(animationSpec = motionScheme.fastEffectsSpec())
        ) {
            if (controller != null) {
                PtiloResumeProgressBannerContent(
                    targetCheckpoint = controller.targetCheckpoint,
                    currentDeviceId = controller.currentDeviceId,
                    isLocating = controller.isLocating,
                    locatingPage = controller.locatingPage,
                    showUndoTop = controller.showUndoTop,
                    onResume = { controller.resume() },
                    onEnableAutoResume = { controller.enableAutoResume(updateSettings) },
                    onCancelLocating = { controller.cancelLocating() },
                    onUndoToTop = { controller.undoToTop() },
                    onMuteForSession = { controller.muteForSession() },
                    onDismiss = {
                        if (controller.showUndoTop) {
                            controller.dismissUndo()
                        } else {
                            controller.dismissBanner()
                        }
                    }
                )
            }
        }
    }
}
