package org.nsh07.pomodoro.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/** 单个自适应分段项：图标始终显示，文字在空间不足时自动隐藏。 */
data class PtiloSegmentedTab(
    val label: String,
    val icon: DrawableResource,
    val selected: Boolean,
    val onClick: () -> Unit
)

/**
 * Tomato + Material 3 Expressive 自适应分段 Tab：
 * - 取代旧版描边感生硬的 MD3 `SingleChoiceSegmentedButtonRow`，改为 Tomato 柔光填充轨道 + 弹簧形变激活块；
 * - 宽度足够时显示「图标 + 文字」，窄屏自动退化为「纯图标」，避免文字被裁成「推…」。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloAdaptiveSegmentedTabs(
    tabs: List<PtiloSegmentedTab>,
    modifier: Modifier = Modifier,
    fillWidth: Boolean = false,
    forceIconOnly: Boolean = false
) {
    if (tabs.isEmpty()) return
    val textMeasurer = rememberTextMeasurer()
    val textStyle = typography.labelLarge
    val density = LocalDensity.current
    val iconSize = 18.dp
    val gap = ButtonDefaults.IconSpacing
    val horizontalPadding = 24.dp

    BoxWithConstraints(modifier) {
        val availablePx = with(density) { maxWidth.toPx() }
        val maxLabelWidthPx = tabs.maxOf { tab ->
            textMeasurer.measure(tab.label, textStyle).size.width.toFloat()
        }
        val showLabels = ptiloShowTabLabels(
            availableWidthPx = availablePx,
            tabCount = tabs.size,
            maxLabelWidthPx = maxLabelWidthPx,
            iconWidthPx = with(density) { iconSize.toPx() },
            gapPx = with(density) { gap.toPx() },
            horizontalPaddingPx = with(density) { horizontalPadding.toPx() },
            forceIconOnly = forceIconOnly
        )

        Surface(
            shape = shapes.large,
            color = colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.35f)),
            tonalElevation = 1.dp,
            modifier = if (fillWidth) Modifier.fillMaxWidth() else Modifier
        ) {
            Row(
                modifier = Modifier
                    .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
                    .padding(4.dp)
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEach { tab ->
                    val interactionSource = remember { MutableInteractionSource() }
                    val pressed by interactionSource.collectIsPressedAsState()
                    val motion = motionScheme
                    val itemCorner by animateDpAsState(
                        targetValue = when {
                            pressed -> 8.dp
                            tab.selected -> 16.dp
                            else -> 12.dp
                        },
                        animationSpec = motion.fastSpatialSpec(),
                        label = "seg_tab_corner"
                    )
                    val itemScale by animateFloatAsState(
                        targetValue = if (pressed) 0.95f else 1f,
                        animationSpec = motion.fastSpatialSpec(),
                        label = "seg_tab_scale"
                    )
                    val bg by animateColorAsState(
                        targetValue = if (tab.selected) colorScheme.primaryContainer else Color.Transparent,
                        animationSpec = motion.fastEffectsSpec(),
                        label = "seg_tab_bg"
                    )
                    val fg by animateColorAsState(
                        targetValue = if (tab.selected) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                        animationSpec = motion.fastEffectsSpec(),
                        label = "seg_tab_fg"
                    )
                    val itemShape = RoundedCornerShape(itemCorner)

                    Surface(
                        shape = itemShape,
                        color = bg,
                        contentColor = fg,
                        modifier = (if (fillWidth) Modifier.weight(1f) else Modifier)
                            .heightIn(min = 40.dp)
                            .graphicsLayer {
                                scaleX = itemScale
                                scaleY = itemScale
                            }
                            .clip(itemShape)
                            .selectable(
                                selected = tab.selected,
                                interactionSource = interactionSource,
                                indication = LocalIndication.current,
                                role = Role.Tab,
                                onClick = tab.onClick
                            )
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(
                                horizontal = if (showLabels) 12.dp else 10.dp,
                                vertical = 8.dp
                            )
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally)
                            ) {
                                Icon(
                                    painter = painterResource(tab.icon),
                                    contentDescription = if (showLabels) null else tab.label,
                                    modifier = Modifier.size(iconSize)
                                )
                                if (showLabels) {
                                    Text(
                                        text = tab.label,
                                        style = textStyle.copy(
                                            fontWeight = if (tab.selected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 纯函数：给定可用宽度、Tab 数量与最长文字宽度，判断是否显示文字。
 * 供单元测试锁定"窄屏自动退化为图标"的行为。
 */
internal fun ptiloShowTabLabels(
    availableWidthPx: Float,
    tabCount: Int,
    maxLabelWidthPx: Float,
    iconWidthPx: Float,
    gapPx: Float,
    horizontalPaddingPx: Float,
    forceIconOnly: Boolean
): Boolean {
    if (forceIconOnly || tabCount <= 0 || availableWidthPx <= 0f) return false
    val perTabAvailable = availableWidthPx / tabCount
    val requiredPerTab = iconWidthPx + gapPx + maxLabelWidthPx + horizontalPaddingPx
    return perTabAvailable >= requiredPerTab
}
