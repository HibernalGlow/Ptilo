package org.nsh07.pomodoro.ui.rhythm

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.contextmenu.ptiloSecondaryMenuTrigger

/**
 * 移植自 Rhythm (`RhythmButtonGroup.kt`) 的 Compose Multiplatform 连接式按钮组：
 * - 两端按钮使用全圆角胶囊端帽（`height / 2`），中间按钮使用紧凑内角（`height * 0.25f`）；
 * - 按压或轻点时触发 100ms 弹性锁定，当前段宽度按 `weight * 1.25f` 弹簧扩张，外端圆角同步收紧至 `height * 0.30f`；
 * - 适用于全屏气泡工作区底栏（对齐 Rhythm Expressive Player 底部 5 段连接操作条）。
 */
@Composable
fun PtiloRhythmButtonGroup(
    modifier: Modifier = Modifier,
    spacing: Dp = 3.dp,
    fillMaxWidth: Boolean = false,
    content: @Composable RowScope.() -> Unit
) {
    Row(
        modifier = modifier
            .then(if (fillMaxWidth) Modifier.fillMaxWidth() else Modifier)
            .animateContentSize(
                spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessLow
                )
            ),
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

/**
 * 移植自 Rhythm (`RhythmDetailActionButton`) 的连接式分段按钮：
 * 支持图标、可选文字标签、选中态高亮、长按回调与按压弹性权重扩张。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RowScope.PtiloRhythmActionSegment(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: DrawableResource? = null,
    text: String? = null,
    contentDescription: String? = text,
    weight: Float = 1f,
    useWeight: Boolean = true,
    height: Dp = 44.dp,
    iconSize: Dp = 20.dp,
    enabled: Boolean = true,
    selected: Boolean = false,
    isFirst: Boolean = false,
    isLast: Boolean = false,
    containerColor: Color = if (selected) colorScheme.primaryContainer else colorScheme.surfaceContainerHighest,
    contentColor: Color = if (selected) colorScheme.onPrimaryContainer else colorScheme.onSurface,
    contentPadding: PaddingValues = PaddingValues(horizontal = if (text != null) 14.dp else 12.dp),
    onLongClick: (() -> Unit)? = null,
    customContent: (@Composable RowScope.() -> Unit)? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var isTapped by remember { mutableStateOf(false) }
    val visualActive = isPressed || isTapped

    val animWeight by animateFloatAsState(
        targetValue = when {
            visualActive -> weight * 1.25f
            selected -> weight * 1.08f
            else -> weight
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "rhythm_segment_weight"
    )

    val halfR = height / 2
    val innerR = height * 0.25f
    val pressedR = height * 0.30f
    val outerCorner by animateDpAsState(
        targetValue = if (visualActive) pressedR else halfR,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "rhythm_segment_outer_corner"
    )

    val shape = RoundedCornerShape(
        topStart = if (isFirst) outerCorner else innerR,
        bottomStart = if (isFirst) outerCorner else innerR,
        topEnd = if (isLast) outerCorner else innerR,
        bottomEnd = if (isLast) outerCorner else innerR
    )

    val animatedBg by animateColorAsState(
        targetValue = if (enabled) containerColor else containerColor.copy(alpha = 0.45f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "rhythm_segment_bg"
    )
    val animatedFg by animateColorAsState(
        targetValue = if (enabled) contentColor else contentColor.copy(alpha = 0.45f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "rhythm_segment_fg"
    )

    val triggerClick: () -> Unit = {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        scope.launch {
            isTapped = true
            delay(100)
            isTapped = false
        }
        onClick()
    }

    Surface(
        modifier = modifier
            .then(if (useWeight) Modifier.weight(animWeight) else Modifier)
            .height(height)
            .clip(shape)
            .ptiloSecondaryMenuTrigger(if (enabled) onLongClick else null)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                enabled = enabled,
                onClick = triggerClick,
                onLongClick = onLongClick?.let { longAction ->
                    {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        longAction()
                    }
                }
            )
            .semantics {
                role = Role.Button
                if (!contentDescription.isNullOrBlank()) {
                    this.contentDescription = contentDescription
                }
            },
        shape = shape,
        color = animatedBg,
        contentColor = animatedFg
    ) {
        ProvideTextStyle(value = typography.labelLarge) {
            Box(
                modifier = Modifier
                    .then(if (useWeight) Modifier.fillMaxSize() else Modifier)
                    .padding(contentPadding),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (customContent != null) {
                        customContent()
                    } else {
                        if (icon != null) {
                            Icon(
                                painter = painterResource(icon),
                                contentDescription = null,
                                modifier = Modifier.size(iconSize)
                            )
                            if (text != null) Spacer(Modifier.width(6.dp))
                        }
                        if (text != null) {
                            Text(
                                text = text,
                                style = typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
