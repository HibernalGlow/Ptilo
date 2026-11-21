package org.nsh07.pomodoro.ui.novelfeed

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.mobile_text
import tomato.shared.generated.resources.palette

/**
 * 统一流媒介透镜：
 * 取代全局「插画 ⇄ 小说」切壳，让发现、动态、收藏、历史在同一界面骨架内支持混排与原位过滤。
 */
enum class PtiloMediaLens(val label: String, val compactLabel: String) {
    ALL("全部", "全部"),
    PICTURES("插画·漫画", "插画"),
    NOVELS("小说", "小说")
}

/**
 * MD3 Expressive 三态胶囊媒介透镜组：
 * - 选中态具备弹簧圆角形变（Capsule → Rounded 12.dp）与语义色平滑过渡；
 * - 小说态采用 tertiary 色阶，插画/全部态采用 primary 色阶，一眼区分媒介语境。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloMediaLensSelector(
    selected: PtiloMediaLens,
    onSelect: (PtiloMediaLens) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    options: List<PtiloMediaLens> = PtiloMediaLens.entries,
    counts: Map<PtiloMediaLens, Int> = emptyMap()
) {
    val motion = motionScheme
    Surface(
        shape = CircleShape,
        color = colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            options.forEach { lens ->
                val isSelected = lens == selected
                val interactionSource = remember(lens) { MutableInteractionSource() }
                val pressed by interactionSource.collectIsPressedAsState()

                val cornerDp by animateDpAsState(
                    targetValue = when {
                        pressed -> 9.dp
                        isSelected -> 13.dp
                        else -> 18.dp
                    },
                    animationSpec = motion.fastSpatialSpec(),
                    label = "lens_corner_${lens.name}"
                )
                val scale by animateFloatAsState(
                    targetValue = if (pressed) 0.94f else 1f,
                    animationSpec = motion.fastSpatialSpec(),
                    label = "lens_scale_${lens.name}"
                )
                val containerColor by animateColorAsState(
                    targetValue = when {
                        !isSelected -> Color.Transparent
                        lens == PtiloMediaLens.NOVELS -> colorScheme.tertiaryContainer
                        else -> colorScheme.primaryContainer
                    },
                    animationSpec = motion.fastEffectsSpec(),
                    label = "lens_bg_${lens.name}"
                )
                val contentColor by animateColorAsState(
                    targetValue = when {
                        !isSelected -> colorScheme.onSurfaceVariant
                        lens == PtiloMediaLens.NOVELS -> colorScheme.onTertiaryContainer
                        else -> colorScheme.onPrimaryContainer
                    },
                    animationSpec = motion.fastEffectsSpec(),
                    label = "lens_fg_${lens.name}"
                )

                val iconRes = when (lens) {
                    PtiloMediaLens.ALL -> Res.drawable.grid_view
                    PtiloMediaLens.PICTURES -> Res.drawable.palette
                    PtiloMediaLens.NOVELS -> Res.drawable.mobile_text
                }
                val text = if (compact) lens.compactLabel else lens.label
                val count = counts[lens]

                Surface(
                    shape = RoundedCornerShape(cornerDp),
                    color = containerColor,
                    contentColor = contentColor,
                    modifier = Modifier
                        .height(32.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .clip(RoundedCornerShape(cornerDp))
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = { onSelect(lens) }
                        )
                        .semantics { contentDescription = "媒介透镜：$text" }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = if (compact) 10.dp else 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            painter = painterResource(iconRes),
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (count != null && count > 0 && !compact) "$text $count" else text,
                            style = typography.labelMedium.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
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
