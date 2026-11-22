package org.nsh07.pomodoro.ui.motionshowcase.demos

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.motionshowcase.MotionFamily
import org.nsh07.pomodoro.ui.motionshowcase.MotionTokenLegend
import org.nsh07.pomodoro.ui.motionshowcase.ShowcaseSpeed
import org.nsh07.pomodoro.ui.motionshowcase.showcaseEffects
import org.nsh07.pomodoro.ui.motionshowcase.showcaseSpatial

/**
 * ② Container Transformation — 卡片展开时尺寸、圆角、位置、颜色协调变化，
 * 以及导航指示器随选中项滑动。多属性共用同一 transitionSpec，避免各自为政。
 */
@Composable
fun ContainerTransformationDemo(
    scheme: androidx.compose.material3.MotionScheme,
    speed: ShowcaseSpeed,
    replayKey: Int,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    var selected by remember { mutableIntStateOf(0) }
    LaunchedEffect(replayKey) {
        if (replayKey > 0) {
            expanded = !expanded
            selected = (selected + 1) % 3
        }
    }

    val width by animateDpAsState(
        targetValue = if (expanded) 280.dp else 168.dp,
        animationSpec = showcaseSpatial<androidx.compose.ui.unit.Dp>(scheme, speed),
        label = "container-width"
    )
    val height by animateDpAsState(
        targetValue = if (expanded) 188.dp else 96.dp,
        animationSpec = showcaseSpatial<androidx.compose.ui.unit.Dp>(scheme, speed),
        label = "container-height"
    )
    val corner by animateDpAsState(
        targetValue = if (expanded) 28.dp else 16.dp,
        animationSpec = showcaseSpatial<androidx.compose.ui.unit.Dp>(scheme, speed),
        label = "container-corner"
    )
    val offsetY by animateDpAsState(
        targetValue = if (expanded) 0.dp else 10.dp,
        animationSpec = showcaseSpatial<androidx.compose.ui.unit.Dp>(scheme, speed),
        label = "container-offset"
    )
    val color by animateColorAsState(
        targetValue = if (expanded) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = showcaseEffects(scheme, speed),
        label = "container-color"
    )

    val indicatorOffset by animateDpAsState(
        targetValue = (selected * 72).dp,
        animationSpec = showcaseSpatial<androidx.compose.ui.unit.Dp>(scheme, speed),
        label = "indicator-offset"
    )

    Column(
        modifier = modifier.padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("② Container Transformation · 容器变换", style = MaterialTheme.typography.titleLarge)
        Text(
            "点击卡片：宽高、圆角、位移、颜色同时过渡；下方指示器随选中项弹性滑动。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(224.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(corner),
                color = color,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shadowElevation = 2.dp,
                modifier = Modifier
                    .width(width)
                    .height(height)
                    .offset(y = offsetY)
                    .clickable { expanded = !expanded }
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        if (expanded) "展开态 Expanded" else "收起态 Collapsed",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        "宽 ${width.value.toInt()}dp · 圆角 ${corner.value.toInt()}dp",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        Box(modifier = Modifier.fillMaxWidth().height(48.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("推荐", "发现", "榜单").forEachIndexed { index, label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected == index) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .width(72.dp)
                            .clickable { selected = index }
                            .padding(12.dp)
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                modifier = Modifier
                    .offset(x = indicatorOffset + 8.dp, y = 0.dp)
                    .height(4.dp)
                    .width(72.dp)
            ) {}
        }

        MotionTokenLegend(
            text = "spatial + effects · ${speed.label} · 多属性共享 transitionSpec",
            family = MotionFamily.SPATIAL
        )
    }
}
