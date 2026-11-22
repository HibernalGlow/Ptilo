package org.nsh07.pomodoro.ui.motionshowcase.demos

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.nsh07.pomodoro.ui.expressiveDialogEntrance
import org.nsh07.pomodoro.ui.motionshowcase.MotionFamily
import org.nsh07.pomodoro.ui.motionshowcase.MotionTokenLegend
import org.nsh07.pomodoro.ui.motionshowcase.ShowcaseSpeed

/**
 * ⑥ Micro Interactions — 开关、选择反馈、Snackbar 弹出与勾选弹跳。
 * 颜色/透明度走 effects 规格；尺寸/位移走 spatial 规格；反馈用 fast 档。
 */
@Composable
fun MicroInteractionsDemo(
    scheme: androidx.compose.material3.MotionScheme,
    speed: ShowcaseSpeed,
    replayKey: Int,
    modifier: Modifier = Modifier
) {
    var switched by remember { mutableStateOf(true) }
    var checked by remember { mutableStateOf(false) }
    var selected by remember { mutableIntStateOf(0) }
    var showToast by remember { mutableStateOf(false) }
    var popped by remember { mutableStateOf(false) }

    LaunchedEffect(replayKey) {
        if (replayKey > 0) {
            showToast = true
            popped = !popped
            switched = !switched
        }
    }
    LaunchedEffect(showToast) {
        if (showToast) {
            delay(1800)
            showToast = false
        }
    }

    val popScale by animateFloatAsState(
        targetValue = if (popped) 1.28f else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 1400f),
        label = "check-pop"
    )

    Column(
        modifier = modifier.padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("⑥ Micro Interactions · 微交互", style = MaterialTheme.typography.titleLarge)
        Text(
            "开关、分段选择、勾选弹跳与 Snackbar 浮现。小控件默认用 fast 档，空间反馈用 spatial 规格。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = checked, onCheckedChange = { checked = it })
                Text("勾选反馈")
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("开关")
                Switch(checked = switched, onCheckedChange = { switched = it })
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ToggleButton(
                checked = selected == 0,
                onCheckedChange = { selected = 0 },
                shapes = ToggleButtonShapes(CircleShape, CircleShape, CircleShape),
                modifier = Modifier.size(48.dp)
            ) { Text("A") }
            ToggleButton(
                checked = selected == 1,
                onCheckedChange = { selected = 1 },
                shapes = ToggleButtonShapes(CircleShape, CircleShape, CircleShape),
                modifier = Modifier.size(48.dp)
            ) { Text("B") }
            ToggleButton(
                checked = selected == 2,
                onCheckedChange = { selected = 2 },
                shapes = ToggleButtonShapes(CircleShape, CircleShape, CircleShape),
                modifier = Modifier.size(48.dp)
            ) { Text("C") }

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier
                    .size(48.dp)
                    .graphicsLayer {
                        scaleX = popScale
                        scaleY = popScale
                    }
            ) {
                Text(
                    "✓",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(top = 8.dp, start = 14.dp)
                )
            }
        }

        if (showToast) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                shadowElevation = 3.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .expressiveDialogEntrance()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("已保存 · 弹性浮现 Snackbar", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        MotionTokenLegend(
            text = "effects + spatial · fast（默认）/$speed.label · 颜色/透明度与尺寸分离",
            family = MotionFamily.EFFECTS
        )
    }
}
