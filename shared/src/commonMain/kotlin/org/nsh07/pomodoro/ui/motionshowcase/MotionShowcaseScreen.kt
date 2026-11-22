package org.nsh07.pomodoro.ui.motionshowcase

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.PtiloAdaptiveSegmentedTabs
import org.nsh07.pomodoro.ui.PtiloSegmentedTab
import org.nsh07.pomodoro.ui.expressiveSharedAxisTransition
import org.nsh07.pomodoro.ui.motionshowcase.demos.AdaptiveComponentsDemo
import org.nsh07.pomodoro.ui.motionshowcase.demos.ContainerTransformationDemo
import org.nsh07.pomodoro.ui.motionshowcase.demos.GestureDrivenMotionDemo
import org.nsh07.pomodoro.ui.motionshowcase.demos.MicroInteractionsDemo
import org.nsh07.pomodoro.ui.motionshowcase.demos.ShapeMorphingDemo
import org.nsh07.pomodoro.ui.motionshowcase.demos.SpatialTransitionDemo
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.airwave
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.arrow_forward_big
import tomato.shared.generated.resources.brightness_auto
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.query_stats
import tomato.shared.generated.resources.style

/**
 * CMP Expressive Motion Showcase — 长期设计规范页面。
 *
 * 六个独立演示页覆盖 M3 Expressive 的核心动效类型；顶部控制条可切换
 * Expressive/Standard 规范与 Fast/Default/Slow 档位，差异会实时作用到当前 demo。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MotionShowcaseScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selected by remember { mutableIntStateOf(0) }
    var scheme by remember { mutableStateOf(ShowcaseScheme.EXPRESSIVE) }
    var speed by remember { mutableStateOf(ShowcaseSpeed.DEFAULT) }
    var replayKey by remember { mutableIntStateOf(0) }
    val motionScheme = remember(scheme) { showcaseMotionScheme(scheme) }

    val categories = remember {
        listOf(
            "形变" to Res.drawable.style,
            "容器" to Res.drawable.grid_view,
            "手势" to Res.drawable.airwave,
            "转场" to Res.drawable.arrow_forward_big,
            "自适应" to Res.drawable.brightness_auto,
            "微交互" to Res.drawable.query_stats
        )
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Expressive Motion Showcase") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(Res.drawable.arrow_back),
                            contentDescription = "返回"
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            PtiloAdaptiveSegmentedTabs(
                tabs = categories.mapIndexed { index, (label, icon) ->
                    PtiloSegmentedTab(
                        label = label,
                        icon = icon,
                        selected = selected == index,
                        onClick = { selected = index }
                    )
                },
                fillWidth = true
            )

            MotionShowcaseControls(
                scheme = scheme,
                onSchemeChange = { scheme = it },
                speed = speed,
                onSpeedChange = { speed = it },
                onReplay = { replayKey++ }
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            ) {
                AnimatedContent(
                    targetState = selected,
                    transitionSpec = {
                        expressiveSharedAxisTransition(
                            isForward = targetState > initialState,
                            motion = motionScheme
                        )
                    },
                    label = "showcase-page"
                ) { index ->
                    val demoModifier = Modifier
                        .fillMaxSize()
                        .padding(vertical = 4.dp)
                        .testTag("showcase_demo_$index")
                    when (index) {
                        0 -> ShapeMorphingDemo(motionScheme, speed, replayKey, demoModifier)
                        1 -> ContainerTransformationDemo(motionScheme, speed, replayKey, demoModifier)
                        2 -> GestureDrivenMotionDemo(motionScheme, speed, replayKey, demoModifier)
                        3 -> SpatialTransitionDemo(motionScheme, speed, replayKey, demoModifier)
                        4 -> AdaptiveComponentsDemo(motionScheme, speed, replayKey, demoModifier)
                        5 -> MicroInteractionsDemo(motionScheme, speed, replayKey, demoModifier)
                    }
                }
            }
        }
    }
}
