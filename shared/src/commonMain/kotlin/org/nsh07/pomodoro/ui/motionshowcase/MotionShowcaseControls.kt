package org.nsh07.pomodoro.ui.motionshowcase

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** 全局动效规范切换：Expressive（弹簧主导）与 Standard（更克制的规格）。 */
enum class ShowcaseScheme(val label: String) {
    EXPRESSIVE("Expressive"),
    STANDARD("Standard")
}

/** 三档规格，对应 MotionScheme 的 fast / default / slow。 */
enum class ShowcaseSpeed(val label: String) {
    FAST("Fast"),
    DEFAULT("Default"),
    SLOW("Slow")
}

/** 按属性族（空间 / 视觉）与档位解析 MotionScheme 规格，供所有 demo 复用。 */
fun <T> showcaseSpatial(scheme: MotionScheme, speed: ShowcaseSpeed): FiniteAnimationSpec<T> =
    when (speed) {
        ShowcaseSpeed.FAST -> scheme.fastSpatialSpec()
        ShowcaseSpeed.DEFAULT -> scheme.defaultSpatialSpec()
        ShowcaseSpeed.SLOW -> scheme.slowSpatialSpec()
    }

fun <T> showcaseEffects(scheme: MotionScheme, speed: ShowcaseSpeed): FiniteAnimationSpec<T> =
    when (speed) {
        ShowcaseSpeed.FAST -> scheme.fastEffectsSpec()
        ShowcaseSpeed.DEFAULT -> scheme.defaultEffectsSpec()
        ShowcaseSpeed.SLOW -> scheme.slowEffectsSpec()
    }

/** 构建当前档位对应的 MotionScheme 实例。 */
fun showcaseMotionScheme(scheme: ShowcaseScheme): MotionScheme =
    when (scheme) {
        ShowcaseScheme.EXPRESSIVE -> MotionScheme.expressive()
        ShowcaseScheme.STANDARD -> MotionScheme.standard()
    }

/**
 * 共享控制条：切换规范（Expressive/Standard）、档位（Fast/Default/Slow）与重播。
 * 这些状态由 [MotionShowcaseScreen] 持有，再显式传给每个 demo，使规格差异可见。
 */
@Composable
fun MotionShowcaseControls(
    scheme: ShowcaseScheme,
    onSchemeChange: (ShowcaseScheme) -> Unit,
    speed: ShowcaseSpeed,
    onSpeedChange: (ShowcaseSpeed) -> Unit,
    onReplay: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "规范",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 4.dp)
                )
                ShowcaseScheme.entries.forEach { option ->
                    FilterChip(
                        selected = scheme == option,
                        onClick = { onSchemeChange(option) },
                        label = { Text(option.label) },
                        modifier = Modifier.testTag("scheme_${option.name}")
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "档位",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 4.dp)
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ShowcaseSpeed.entries.forEach { option ->
                        FilterChip(
                            selected = speed == option,
                            onClick = { onSpeedChange(option) },
                            label = { Text(option.label) },
                            modifier = Modifier.testTag("speed_${option.name}")
                        )
                    }
                }
            }
            FilledTonalButton(
                onClick = onReplay,
                modifier = Modifier
                    .align(Alignment.End)
                    .semantics { contentDescription = "重播动效" }
            ) {
                Text("重播")
            }
        }
    }
}

/** 在 demo 内展示当前使用的运动令牌，让此页面同时充当设计规范速查表。 */
@Composable
fun MotionTokenLegend(
    text: String,
    family: MotionFamily,
    modifier: Modifier = Modifier
) {
    val dot = when (family) {
        MotionFamily.SPATIAL -> MaterialTheme.colorScheme.primary
        MotionFamily.EFFECTS -> MaterialTheme.colorScheme.tertiary
        MotionFamily.PHYSICS -> MaterialTheme.colorScheme.secondary
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            modifier = Modifier.size(12.dp),
            shape = MaterialTheme.shapes.extraSmall,
            color = dot
        ) {}
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("motion-token-legend")
        )
    }
}

enum class MotionFamily { SPATIAL, EFFECTS, PHYSICS }
