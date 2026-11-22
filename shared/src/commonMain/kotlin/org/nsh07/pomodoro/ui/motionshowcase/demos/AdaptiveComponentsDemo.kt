package org.nsh07.pomodoro.ui.motionshowcase.demos

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.motionshowcase.MotionFamily
import org.nsh07.pomodoro.ui.motionshowcase.MotionTokenLegend
import org.nsh07.pomodoro.ui.motionshowcase.ShowcaseSpeed
import org.nsh07.pomodoro.ui.motionshowcase.showcaseSpatial
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.add

/**
 * ⑤ Adaptive Components — FAB 延展/收缩、底栏与侧栏随窗口尺寸自适应、工具栏响应滚动。
 * 这些是 M3E 中"组件自身随上下文改变形态"的动效，而非页面转场。
 */
@Composable
fun AdaptiveComponentsDemo(
    scheme: androidx.compose.material3.MotionScheme,
    speed: ShowcaseSpeed,
    replayKey: Int,
    modifier: Modifier = Modifier
) {
    var fabExpanded by remember { mutableStateOf(false) }
    var selected by remember { mutableIntStateOf(0) }
    var toolbarY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(replayKey) {
        if (replayKey > 0) {
            fabExpanded = !fabExpanded
            selected = (selected + 1) % 3
        }
    }

    val fabWidth by animateDpAsState(
        targetValue = if (fabExpanded) 184.dp else 60.dp,
        animationSpec = showcaseSpatial(scheme, speed),
        label = "fab-width"
    )
    val fabRotation by animateFloatAsState(
        targetValue = if (fabExpanded) 225f else 0f,
        animationSpec = showcaseSpatial(scheme, speed),
        label = "fab-rotation"
    )

    val nestedScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                toolbarY = (toolbarY + available.y).coerceIn(-72f, 0f)
                return Offset.Zero
            }
        }
    }

    Column(
        modifier = modifier.padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("⑤ Adaptive Components · 自适应组件", style = MaterialTheme.typography.titleLarge)
        Text(
            "点击 FAB 在图标/扩展态间弹性伸缩；窗口变宽时底栏自动切成侧栏；列表滚动时工具栏跟随收起。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // FAB 延展 / 收缩
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            shadowElevation = 3.dp,
            modifier = Modifier
                .width(fabWidth)
                .height(60.dp)
                .clickable { fabExpanded = !fabExpanded }
                .testTag("adaptive-fab")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    painter = painterResource(Res.drawable.add),
                    contentDescription = null,
                    modifier = Modifier.graphicsLayer { rotationZ = fabRotation }
                )
                AnimatedVisibility(visible = fabExpanded) {
                    Row {
                        Spacer(Modifier.size(12.dp))
                        Text("新建", maxLines = 1)
                    }
                }
            }
        }

        // 响应式底栏 / 侧栏
        BoxWithConstraints(modifier = Modifier.fillMaxWidth().height(140.dp)) {
            val rail = maxWidth >= 600.dp
            val labels = listOf("首页", "发现", "我的")
            if (rail) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    labels.forEachIndexed { index, label ->
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = if (selected == index) MaterialTheme.colorScheme.secondaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { selected = index }
                        ) {
                            Text(label, modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp))
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    labels.forEachIndexed { index, label ->
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = if (selected == index) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.clickable { selected = index }
                        ) {
                            Text(label, modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp))
                        }
                    }
                }
            }
        }

        // 滚动响应工具栏
        Column(modifier = Modifier.fillMaxWidth().height(180.dp)) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { translationY = toolbarY }
            ) {
                Text(
                    "滚动列表 ↓ 工具栏跟随收起",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(14.dp)
                )
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .nestedScroll(nestedScroll)
            ) {
                items((1..12).map { "条目 $it" }) { item ->
                    Text(
                        item,
                        modifier = Modifier.padding(vertical = 6.dp),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        MotionTokenLegend(
            text = "spatial · ${speed.label} · 组件尺寸/位置随状态与窗口变化",
            family = MotionFamily.SPATIAL
        )
    }
}
