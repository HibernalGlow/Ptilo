package org.nsh07.pomodoro.ui.novelfeed

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.check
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

private val LensTargetSize = 48.dp
private val LensGroupPadding = 3.dp
private val LensGroupGap = 2.dp
private val LensIconSize = 16.dp
private val LensLabelGap = 5.dp
private val LensLabelPadding = 10.dp

/** [compact] omits optional counts; actual constraints decide whether labels fit. */
@Composable
fun PtiloMediaLensSelector(
    selected: PtiloMediaLens,
    onSelect: (PtiloMediaLens) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    options: List<PtiloMediaLens> = PtiloMediaLens.entries,
    counts: Map<PtiloMediaLens, Int> = emptyMap()
) {
    if (options.isEmpty()) return
    val measureText = rememberTextMeasurer(cacheSize = 24)
    val labelStyle = typography.labelMedium.copy(fontWeight = FontWeight.Bold)
    val density = LocalDensity.current
    BoxWithConstraints(modifier) {
        val presentations = remember(options, counts, compact, measureText, labelStyle, density) {
            with(density) {
                val groupChrome = LensGroupPadding.roundToPx() * 2 + LensGroupGap.roundToPx() * (options.size - 1)
                val itemChrome = LensIconSize.roundToPx() + LensLabelGap.roundToPx() + LensLabelPadding.roundToPx() * 2
                val minimum = LensTargetSize.roundToPx()
                mediaLensLabelVariants(options, counts, includeCounts = !compact).map { labels ->
                    val widths = labels.map { label ->
                        if (label == null) minimum else {
                            maxOf(minimum, measureText.measure(label, labelStyle, softWrap = false, maxLines = 1).size.width + itemChrome)
                        }
                    }
                    MediaLensPresentation(labels, widths, widths.sum() + groupChrome)
                }
            }
        }
        val presentation = selectMediaLensPresentation(presentations, constraints.maxWidth)
        val scrollState = rememberScrollState()
        val scrolling = if (presentation.width > constraints.maxWidth) Modifier.horizontalScroll(scrollState) else Modifier
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.42f))
        ) {
            Row(
                modifier = scrolling.padding(horizontal = LensGroupPadding).selectableGroup(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(LensGroupGap)
            ) {
                options.forEachIndexed { index, lens ->
                    key(lens) {
                        MediaLensOption(
                            lens = lens,
                            label = presentation.labels[index],
                            width = with(density) { presentation.itemWidths[index].toDp() },
                            count = counts[lens],
                            selected = lens == selected,
                            onClick = { onSelect(lens) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MediaLensOption(
    lens: PtiloMediaLens,
    label: String?,
    width: Dp,
    count: Int?,
    selected: Boolean,
    onClick: () -> Unit
) {
    val motion = motionScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = if (pressed) 9.dp else if (selected) 13.dp else 18.dp,
        animationSpec = motion.fastSpatialSpec(),
        label = "lens corner"
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = motion.fastSpatialSpec(),
        label = "lens scale"
    )
    val container by animateColorAsState(
        targetValue = when {
            !selected -> Color.Transparent
            lens == PtiloMediaLens.NOVELS -> colorScheme.tertiaryContainer
            else -> colorScheme.primaryContainer
        },
        animationSpec = motion.fastEffectsSpec(),
        label = "lens container"
    )
    val content by animateColorAsState(
        targetValue = when {
            !selected -> colorScheme.onSurfaceVariant
            lens == PtiloMediaLens.NOVELS -> colorScheme.onTertiaryContainer
            else -> colorScheme.onPrimaryContainer
        },
        animationSpec = motion.fastEffectsSpec(),
        label = "lens content"
    )
    val icon = mediaLensIcon(lens)
    val description = if (count != null && count > 0) "${lens.label}，$count 项" else lens.label
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below),
        tooltip = { PlainTooltip { Text(lens.label) } },
        state = rememberTooltipState(),
        enableUserInput = label != lens.label
    ) {
        Box(
            modifier = Modifier.width(width).heightIn(min = LensTargetSize)
                .clip(CircleShape)
                .selectable(
                    selected = selected,
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.Tab,
                    onClick = onClick
                )
                .semantics { contentDescription = description },
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(corner),
                color = container,
                contentColor = content,
                modifier = Modifier.clearAndSetSemantics {}.graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
            ) {
                Row(
                    modifier = Modifier.width(width).heightIn(min = 36.dp)
                        .padding(horizontal = if (label != null) LensLabelPadding else 0.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(LensLabelGap, Alignment.CenterHorizontally)
                ) {
                    Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(LensIconSize))
                    if (label != null) {
                        Text(
                            text = label,
                            style = typography.labelMedium.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

private fun mediaLensIcon(lens: PtiloMediaLens) = when (lens) {
    PtiloMediaLens.ALL -> Res.drawable.grid_view
    PtiloMediaLens.PICTURES -> Res.drawable.palette
    PtiloMediaLens.NOVELS -> Res.drawable.mobile_text
}

/** 收起态媒介透镜按钮：48dp 图标按钮 + 下拉菜单，适用于顶栏空间紧凑的页面（如推荐页）。 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloMediaLensMenuButton(
    selected: PtiloMediaLens,
    onSelect: (PtiloMediaLens) -> Unit,
    modifier: Modifier = Modifier,
    options: List<PtiloMediaLens> = PtiloMediaLens.entries,
    counts: Map<PtiloMediaLens, Int> = emptyMap()
) {
    if (options.isEmpty()) return
    var expanded by remember { mutableStateOf(false) }
    val selectedContainer = when (selected) {
        PtiloMediaLens.ALL -> colorScheme.surfaceContainerHighest
        PtiloMediaLens.PICTURES -> colorScheme.primaryContainer
        PtiloMediaLens.NOVELS -> colorScheme.tertiaryContainer
    }
    val selectedContent = when (selected) {
        PtiloMediaLens.ALL -> colorScheme.onSurfaceVariant
        PtiloMediaLens.PICTURES -> colorScheme.onPrimaryContainer
        PtiloMediaLens.NOVELS -> colorScheme.onTertiaryContainer
    }
    Box(modifier = modifier) {
        org.nsh07.pomodoro.ui.PtiloExpressiveIconAction(
            icon = mediaLensIcon(selected),
            contentDescription = "媒介筛选：${selected.label}",
            tooltipText = "媒介筛选：${selected.label}",
            onClick = { expanded = true },
            selected = selected != PtiloMediaLens.ALL,
            size = 44.dp,
            selectedContainerColor = selectedContainer,
            selectedContentColor = selectedContent,
            morphGroupKey = "media_lens_menu",
            morphIndex = selected.ordinal
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { option ->
                val isSelected = option == selected
                val count = counts[option]
                val labelText = if (count != null && count > 0) "${option.label} ($count)" else option.label
                DropdownMenuItem(
                    text = {
                        Text(
                            text = labelText,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(mediaLensIcon(option)),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = if (isSelected) {
                        {
                            Icon(
                                painter = painterResource(Res.drawable.check),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else null,
                    onClick = {
                        onSelect(option)
                        expanded = false
                    }
                )
            }
        }
    }
}
