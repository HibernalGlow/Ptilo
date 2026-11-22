package org.nsh07.pomodoro.ui.motionshowcase.demos

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.expressiveSharedAxisTransition
import org.nsh07.pomodoro.ui.motionshowcase.MotionFamily
import org.nsh07.pomodoro.ui.motionshowcase.MotionTokenLegend
import org.nsh07.pomodoro.ui.motionshowcase.ShowcaseSpeed
import org.nsh07.pomodoro.ui.motionshowcase.showcaseSpatial

/**
 * ④ Spatial Transition — 列表↔详情的连续空间关系：共享轴页面转场 + 共享元素边界。
 * 转场复用 [expressiveSharedAxisTransition]，共享边界使用运动令牌而非固定时长。
 */
@Composable
fun SpatialTransitionDemo(
    scheme: androidx.compose.material3.MotionScheme,
    speed: ShowcaseSpeed,
    replayKey: Int,
    modifier: Modifier = Modifier
) {
    var showDetail by remember { mutableStateOf(false) }
    LaunchedEffect(replayKey) {
        if (replayKey > 0) showDetail = !showDetail
    }

    Column(
        modifier = modifier.padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("④ Spatial Transition · 空间转场", style = MaterialTheme.typography.titleLarge)
        Text(
            "点击卡片：列表态与详情态共享同一个 Hero 元素，边界连续变化；页面沿共享轴滑入。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        SharedTransitionLayout(
            modifier = Modifier
                .fillMaxWidth()
                .height(280.dp)
        ) {
            AnimatedContent(
                targetState = showDetail,
                transitionSpec = {
                    expressiveSharedAxisTransition(
                        isForward = targetState,
                        motion = scheme
                    )
                },
                label = "spatial-transition"
            ) { detail ->
                val scope = this
                val sharedScope = this@SharedTransitionLayout
                val hero = with(sharedScope) {
                    Modifier.sharedBounds(
                        sharedContentState = rememberSharedContentState("showcase-hero"),
                        animatedVisibilityScope = scope,
                        boundsTransform = { _, _ -> showcaseSpatial<Rect>(scheme, speed) }
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (detail) {
                        Surface(
                            shape = RoundedCornerShape(28.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            shadowElevation = 3.dp,
                            modifier = hero
                                .height(220.dp)
                                .clickable { showDetail = false }
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("详情页 Detail", style = MaterialTheme.typography.headlineSmall)
                                Text("共享元素与页面一起连续位移、缩放、淡入淡出", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = hero
                                .fillMaxWidth()
                                .height(120.dp)
                                .clickable { showDetail = true }
                        ) {
                            Box(Modifier.padding(20.dp), contentAlignment = Alignment.CenterStart) {
                                Text("列表卡片 List → 点击展开详情", style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                }
            }
        }

        MotionTokenLegend(
            text = "spatial + effects · ${speed.label} · sharedBounds + shared-axis",
            family = MotionFamily.SPATIAL
        )
    }
}
