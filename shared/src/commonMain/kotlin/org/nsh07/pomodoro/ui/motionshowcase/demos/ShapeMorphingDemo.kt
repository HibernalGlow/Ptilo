package org.nsh07.pomodoro.ui.motionshowcase.demos

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.ExpressiveShapeRole
import org.nsh07.pomodoro.ui.motionshowcase.MotionFamily
import org.nsh07.pomodoro.ui.motionshowcase.MotionTokenLegend
import org.nsh07.pomodoro.ui.motionshowcase.ShowcaseSpeed
import org.nsh07.pomodoro.ui.motionshowcase.showcaseSpatial
import org.nsh07.pomodoro.ui.rememberInteractiveRoleMorphShape
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.person

/**
 * ① Shape Morphing — 按钮/头像/选中态之间的形状形变。
 * 按下 = fastSpatialSpec（即时形变）；点击切换 = 当前档位的 spatial 规格。
 */
@Composable
fun ShapeMorphingDemo(
    scheme: androidx.compose.material3.MotionScheme,
    speed: ShowcaseSpeed,
    replayKey: Int,
    modifier: Modifier = Modifier
) {
    var pill by remember { mutableStateOf(false) }
    LaunchedEffect(replayKey) {
        if (replayKey > 0) pill = !pill
    }

    val cornerPercent by animateFloatAsState(
        targetValue = if (pill) 50f else 16f,
        animationSpec = showcaseSpatial(scheme, speed),
        label = "morph-corner"
    )

    val roles = remember {
        listOf<Triple<ExpressiveShapeRole, DrawableResource, String>>(
            Triple(ExpressiveShapeRole.AVATAR, Res.drawable.person, "画师头像"),
            Triple(ExpressiveShapeRole.FEATURE_BADGE, Res.drawable.bolt, "焦点徽章"),
            Triple(ExpressiveShapeRole.HERO_DECOR, Res.drawable.favorite, "Hero 装饰")
        )
    }

    Column(
        modifier = modifier.padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("① Shape Morphing · 形状形变", style = MaterialTheme.typography.titleLarge)
        Text(
            "按下任意图形会从基础形状弹性形变到强调形状；整块区域在圆角矩形与胶囊之间过渡。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            roles.forEach { (role, icon, label) ->
                val interactionSource = remember(role) { MutableInteractionSource() }
                val shape = rememberInteractiveRoleMorphShape(
                    role = role,
                    interactionSource = interactionSource,
                    groupKey = "showcase-shape"
                )
                Surface(
                    shape = shape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier
                        .size(88.dp)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = {}
                        )
                ) {
                    Icon(
                        painter = painterResource(icon),
                        contentDescription = label,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            }
        }

        Surface(
            shape = androidx.compose.foundation.shape.RoundedCornerShape(cornerPercent.roundToInt()),
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .clickable { pill = !pill }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(if (pill) "胶囊 Pill（点击回到圆角矩形）" else "圆角矩形 Rounded（点击变胶囊）")
            }
        }

        MotionTokenLegend(
            text = "spatial · ${speed.label} · 弹性形变（press = fastSpatialSpec）",
            family = MotionFamily.SPATIAL
        )
    }
}
