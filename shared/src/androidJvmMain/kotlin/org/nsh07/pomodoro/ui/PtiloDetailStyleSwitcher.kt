package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.domain.DetailContentLayout
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.detail_dock_bottom
import tomato.shared.generated.resources.detail_dock_center
import tomato.shared.generated.resources.detail_dock_left
import tomato.shared.generated.resources.detail_dock_right

private data class DetailStyleOption(
    val label: String,
    val description: String,
    val style: DetailPresentationStyle,
    val side: DetailSidebarSide,
    val icon: DrawableResource
)

private val detailStyleOptions = listOf(
    DetailStyleOption("左侧栏", "在内容左侧展开（支持固定 / 悬浮）", DetailPresentationStyle.SIDE_PANEL, DetailSidebarSide.LEFT, Res.drawable.detail_dock_left),
    DetailStyleOption("右侧栏", "在内容右侧展开（支持固定 / 悬浮）", DetailPresentationStyle.SIDE_PANEL, DetailSidebarSide.RIGHT, Res.drawable.detail_dock_right),
    DetailStyleOption("悬浮居中", "居中浮层，宽屏双栏展示", DetailPresentationStyle.FLOATING_CENTER, DetailSidebarSide.RIGHT, Res.drawable.detail_dock_center),
    DetailStyleOption("圆顶展开", "从底部圆顶面板展开", DetailPresentationStyle.DOME_SHEET, DetailSidebarSide.RIGHT, Res.drawable.detail_dock_bottom)
)

/**
 * 作品详情形态切换器：默认折叠为「当前形态」图标，点击展开菜单选择其他形态，
 * 取代原先占位的四段式分段按钮，避免在窄侧栏里挤压标题栏。
 */
@Composable
internal fun DetailStyleSwitcher(
    presentationStyle: DetailPresentationStyle,
    sidebarSide: DetailSidebarSide,
    onChangeStyle: (DetailPresentationStyle, DetailSidebarSide) -> Unit
) {
    val activeIndex = when (presentationStyle) {
        DetailPresentationStyle.SIDE_PANEL -> if (sidebarSide == DetailSidebarSide.LEFT) 0 else 1
        DetailPresentationStyle.FLOATING_CENTER -> 2
        DetailPresentationStyle.DOME_SHEET -> 3
    }
    val active = detailStyleOptions[activeIndex]
    var expanded by remember { mutableStateOf(false) }

    Box {
        FilledTonalIconButton(
            onClick = { expanded = true },
            shapes = IconButtonDefaults.shapes(),
            modifier = Modifier.size(34.dp)
        ) {
            Icon(
                painter = painterResource(active.icon),
                contentDescription = "详情面板布局：${active.label}",
                modifier = Modifier.size(17.dp)
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            detailStyleOptions.forEachIndexed { index, option ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(option.label, style = typography.labelLarge)
                            Text(option.description, style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
                        }
                    },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(option.icon),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = if (index == activeIndex) colorScheme.primary else colorScheme.onSurfaceVariant
                        )
                    },
                    trailingIcon = {
                        if (index == activeIndex) {
                            Icon(
                                painter = painterResource(Res.drawable.check),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = colorScheme.primary
                            )
                        }
                    },
                    onClick = {
                        onChangeStyle(option.style, option.side)
                        expanded = false
                    }
                )
            }
        }
    }
}

/**
 * 详情内部排布一键切换按钮：在任意外层容器（左侧栏 / 右侧栏 / 悬浮居中 / 圆顶展开）内，
 * 一键切换「经典布局」与「球冠空间」，二者完全正交共存。
 */
@Composable
internal fun DetailContentLayoutToggleButton(
    contentLayout: DetailContentLayout,
    onChangeContentLayout: (DetailContentLayout) -> Unit,
    modifier: Modifier = Modifier
) {
    val isSpherical = contentLayout == DetailContentLayout.SPHERICAL_CAP
    Surface(
        onClick = {
            onChangeContentLayout(
                if (isSpherical) DetailContentLayout.CLASSIC else DetailContentLayout.SPHERICAL_CAP
            )
        },
        shape = CircleShape,
        color = if (isSpherical) colorScheme.tertiaryContainer else colorScheme.surfaceContainerHigh,
        contentColor = if (isSpherical) colorScheme.onTertiaryContainer else colorScheme.onSurfaceVariant,
        modifier = modifier
    ) {
        Text(
            text = if (isSpherical) "经典" else "球冠",
            style = typography.labelMedium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}
