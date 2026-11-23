package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.ptilo.core.domain.DetailPresentationStyle

/** Modal detail placements do not reflow the content behind them. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PtiloDetailOverlays(
    layout: PtiloDetailLayout?,
    isPhone: Boolean,
    motion: MotionScheme,
    onClose: () -> Unit,
    renderInspector: @Composable (DetailPresentationStyle, Boolean, Dp) -> Unit,
) {
    val modalSafeInsets = WindowInsets.safeDrawing
    // 浮层形态 0：左右悬浮侧栏（取消 Pin 时覆盖在主内容之上，不触发布局重排）
    @Composable
    fun FloatingSide(placement: PtiloDetailLayout) {
        val isRightFloatingSide = placement == PtiloDetailLayout.FLOATING_RIGHT
        AnimatedVisibility(
            visible = layout == placement,
            enter = fadeIn(motion.fastEffectsSpec()) +
                slideInHorizontally(motion.defaultSpatialSpec()) { if (isRightFloatingSide) it else -it } +
                scaleIn(motion.defaultSpatialSpec(), initialScale = 0.97f),
            exit = fadeOut(motion.fastEffectsSpec()) +
                slideOutHorizontally(motion.defaultSpatialSpec()) { if (isRightFloatingSide) it else -it } +
                scaleOut(motion.defaultSpatialSpec(), targetScale = 0.97f)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.24f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onClose() },
                contentAlignment = if (isRightFloatingSide) Alignment.CenterEnd else Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .windowInsetsPadding(modalSafeInsets)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {}
                ) {
                    renderInspector(DetailPresentationStyle.SIDE_PANEL, false, 16.dp)
                }
            }
        }
    }
    FloatingSide(PtiloDetailLayout.FLOATING_LEFT)
    FloatingSide(PtiloDetailLayout.FLOATING_RIGHT)

    // 浮层形态 1：悬浮居中模态弹窗（带背景遮罩与缩放动效）
    AnimatedVisibility(
        visible = layout == PtiloDetailLayout.CENTER,
        modifier = Modifier.zIndex(1f),
        enter = fadeIn(motion.fastEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), initialScale = 0.92f),
        exit = fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.defaultSpatialSpec(), targetScale = 0.92f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.62f))
                .clickable { onClose() }
                .windowInsetsPadding(modalSafeInsets)
                .padding(if (isPhone) 0.dp else 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(modifier = Modifier.fillMaxSize().clickable(enabled = false) {}) {
                renderInspector(DetailPresentationStyle.FLOATING_CENTER, !isPhone, 12.dp)
            }
        }
    }

    // 浮层形态 2：大圆顶自底向上滑出半屏/全屏抽屉（Dome Sheet）
    AnimatedVisibility(
        visible = layout == PtiloDetailLayout.DOME,
        modifier = Modifier.zIndex(1f),
        enter = fadeIn(motion.fastEffectsSpec()) + slideInVertically(motion.defaultSpatialSpec()) { it },
        exit = fadeOut(motion.fastEffectsSpec()) + slideOutVertically(motion.defaultSpatialSpec()) { it }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.52f))
                .clickable { onClose() },
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                color = colorScheme.surfaceContainerLow,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(if (isPhone) 0.96f else 0.94f)
                    .clickable(enabled = false) {}
            ) {
                Box(Modifier.fillMaxSize().windowInsetsPadding(modalSafeInsets)) {
                    renderInspector(DetailPresentationStyle.DOME_SHEET, !isPhone, 12.dp)
                }
            }
        }
    }
}
