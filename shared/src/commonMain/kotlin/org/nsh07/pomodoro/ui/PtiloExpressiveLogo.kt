package org.nsh07.pomodoro.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.painterResource
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.palette

/**
 * 跨平台 Ptilo Material 3 Expressive 品牌徽标：
 * - Desktop 通过 Skia SVGDOM 实时着色渲染 `ptilo_icon.svg`；
 * - Android 回退至矢量图标 + Expressive Hero 动态形变容器；
 * - 双端均接入 `ExpressiveShapeProvider` 的 `HERO_DECOR` 角色形状与悬停形变。
 */
@Composable
fun PtiloExpressiveLogo(
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    useDynamicColors: Boolean = true,
    groupKey: String = "ptilo_hero_logo",
    index: Int = 0
) {
    val density = LocalDensity.current
    val pxSize = with(density) { (size.toPx() * 2f).roundToInt().coerceAtLeast(64) }
    val primaryRgb = if (useDynamicColors) colorScheme.primary.toArgb() else null
    val tertiaryRgb = if (useDynamicColors) colorScheme.tertiary.toArgb() else null
    val starRgb = if (useDynamicColors) colorScheme.tertiaryContainer.toArgb() else null

    val bitmap = rememberPtiloBrandBitmap(
        pxSize = pxSize,
        primaryRgb = primaryRgb,
        tertiaryRgb = tertiaryRgb,
        starRgb = starRgb
    )

    val interactionSource = remember { MutableInteractionSource() }
    val provider = LocalExpressiveShapeProvider.current
    val heroShape = rememberInteractiveRoleMorphShape(
        role = ExpressiveShapeRole.HERO_DECOR,
        interactionSource = interactionSource,
        groupKey = groupKey,
        index = index
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .then(
                if (provider.settings.shapeApplyHero) {
                    Modifier
                        .clip(heroShape)
                        .background(colorScheme.primaryContainer.copy(alpha = 0.28f))
                        .hoverable(interactionSource)
                } else {
                    Modifier
                }
            )
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = "Ptilo Logo",
                modifier = Modifier.size(if (provider.settings.shapeApplyHero) size * 0.86f else size)
            )
        } else {
            Icon(
                painter = painterResource(Res.drawable.palette),
                contentDescription = "Ptilo Logo",
                tint = colorScheme.primary,
                modifier = Modifier.size(size * 0.56f)
            )
        }
    }
}
