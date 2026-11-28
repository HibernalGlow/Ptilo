package org.nsh07.pomodoro.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.data.TopicShape
import org.nsh07.pomodoro.ui.contextmenu.ptiloPreferRightClickMenu
import org.nsh07.pomodoro.ui.contextmenu.ptiloSecondaryMenuTrigger
import org.nsh07.pomodoro.ui.theme.LocalAppFonts
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.edit
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.favorite_border
import tomato.shared.generated.resources.refresh
import tomato.shared.generated.resources.search
import tomato.shared.generated.resources.settings

/**
 * Tomato + Material 3 Expressive 独立操作按钮排布组：
 * 去除外层冗余椭圆/胶囊容器，让各独立按钮以一致间距直接并排呈现，同时完整保留按钮自身的特殊或随机形状。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloExpressiveActionGroup(
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") containerColor: Color = colorScheme.surfaceContainerHigh,
    content: @Composable RowScope.() -> Unit
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

/**
 * Tomato + 形状系统 Expressive 图标操作按钮：
 * - 默认接入 `ExpressiveShapeProvider`（`ExpressiveShapeRole.FEATURE_BADGE`），常态即按 `(morphGroupKey, morphIndex)`
 *   分配曲奇/花朵/暖阳/柔星爆/宝石等有机随机轮廓（同组相邻不重复），悬停/按压及形状轮换时自动弹簧形变；
 * - 若用户在设置中关闭了徽章/按钮随机形状，则平滑回退为 M3E 柔和方圆（13dp 圆角，按压收紧至 8dp）；
 * - 完整保留无障碍语义、触控尺寸与可选 Tooltip。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)
@Composable
fun PtiloExpressiveIconAction(
    icon: DrawableResource,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    tooltipText: String? = contentDescription,
    enabled: Boolean = true,
    selected: Boolean = false,
    size: Dp = 44.dp,
    iconSize: Dp = 20.dp,
    containerColor: Color = colorScheme.surfaceContainerHighest,
    contentColor: Color = colorScheme.onSurfaceVariant,
    selectedContainerColor: Color = colorScheme.primaryContainer,
    selectedContentColor: Color = colorScheme.onPrimaryContainer,
    morphRole: ExpressiveShapeRole? = null,
    morphGroupKey: String = "action_icon",
    morphIndex: Int = 0
) {
    val motion = motionScheme
    val provider = LocalExpressiveShapeProvider.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val resolvedRole = morphRole?.takeIf { provider.isRoleEnabled(it) }

    val cornerDp by animateDpAsState(
        targetValue = when {
            pressed -> 8.dp
            selected -> 18.dp
            else -> 13.dp
        },
        animationSpec = motion.fastSpatialSpec(),
        label = "action_corner"
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.91f else 1f,
        animationSpec = motion.fastSpatialSpec(),
        label = "action_scale"
    )
    val animatedBg by animateColorAsState(
        targetValue = when {
            !enabled -> containerColor.copy(alpha = 0.45f)
            selected -> selectedContainerColor
            else -> containerColor
        },
        animationSpec = motion.fastEffectsSpec(),
        label = "action_bg"
    )
    val animatedFg by animateColorAsState(
        targetValue = when {
            !enabled -> contentColor.copy(alpha = 0.45f)
            selected -> selectedContentColor
            else -> contentColor
        },
        animationSpec = motion.fastEffectsSpec(),
        label = "action_fg"
    )

    val buttonShape: Shape = if (resolvedRole != null && provider.isRoleEnabled(resolvedRole)) {
        rememberInteractiveRoleMorphShape(
            role = resolvedRole,
            interactionSource = interactionSource,
            groupKey = morphGroupKey,
            index = morphIndex
        )
    } else {
        RoundedCornerShape(cornerDp)
    }

    val tooltipState = rememberTooltipState()
    val secondaryAction: (() -> Unit)? = if (enabled && onLongClick != null) {
        {
            tooltipState.dismiss()
            onLongClick()
        }
    } else null
    val clickModifier = if (onLongClick != null) {
        Modifier
            .ptiloSecondaryMenuTrigger(secondaryAction)
            .combinedClickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(),
                role = Role.Button,
                onClick = onClick,
                onLongClick = {
                    tooltipState.dismiss()
                    onLongClick()
                }
            )
    } else {
        Modifier.clickable(
            enabled = enabled,
            interactionSource = interactionSource,
            indication = ripple(),
            role = Role.Button,
            onClick = onClick
        )
    }

    val buttonBody: @Composable () -> Unit = {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
                .size(size)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(buttonShape)
                .background(animatedBg)
                .then(clickModifier)
                .semantics {
                    this.contentDescription = contentDescription
                    this.role = Role.Button
                }
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = animatedFg,
                modifier = Modifier.size(iconSize)
            )
        }
    }

    if (!tooltipText.isNullOrBlank()) {
        TooltipBox(
            positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below),
            tooltip = { PlainTooltip { Text(tooltipText) } },
            state = tooltipState,
            enableUserInput = onLongClick == null || ptiloPreferRightClickMenu
        ) {
            buttonBody()
        }
    } else {
        buttonBody()
    }
}

/**
 * 作品收藏 Expressive 形状按钮：
 * - 未收藏：柔和圆角方圆（10dp），按压时弹簧收紧；
 * - 已收藏：弹簧形变为 `TopicShape.HEART`（或 `FEATURE_BADGE` 有机轮廓）+ Tomato `tertiaryContainer` 强调色！
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloExpressiveBookmarkButton(
    bookmarked: Boolean,
    onClick: () -> Unit,
    overlay: Boolean,
    modifier: Modifier = Modifier,
    heartModifier: Modifier = Modifier,
    size: Dp = 32.dp,
    iconSize: Dp = 16.dp
) {
    val motion = motionScheme
    val provider = LocalExpressiveShapeProvider.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.86f else if (bookmarked) 1.06f else 1f,
        animationSpec = motion.fastSpatialSpec(),
        label = "bookmark_scale"
    )
    val bgColor by animateColorAsState(
        targetValue = when {
            bookmarked && overlay -> colorScheme.tertiaryContainer.copy(alpha = 0.94f)
            bookmarked -> colorScheme.tertiaryContainer
            overlay -> Color.Black.copy(alpha = 0.52f)
            else -> colorScheme.secondaryContainer
        },
        animationSpec = motion.fastEffectsSpec(),
        label = "bookmark_bg"
    )
    val fgColor by animateColorAsState(
        targetValue = when {
            bookmarked -> colorScheme.onTertiaryContainer
            overlay -> Color.White
            else -> colorScheme.onSecondaryContainer
        },
        animationSpec = motion.fastEffectsSpec(),
        label = "bookmark_fg"
    )

    val cornerDp by animateDpAsState(
        targetValue = if (pressed) 7.dp else 11.dp,
        animationSpec = motion.fastSpatialSpec(),
        label = "bookmark_corner"
    )

    val shape: Shape = if (bookmarked && provider.settings.shapeApplyBadges) {
        rememberExpressiveMorphShape(
            target = TopicShape.HEART,
            morphEnabled = provider.settings.shapeMorphEnabled
        )
    } else {
        RoundedCornerShape(cornerDp)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(bgColor)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                role = Role.Button,
                onClick = onClick
            )
            .semantics {
                contentDescription = if (bookmarked) "取消收藏" else "收藏"
                role = Role.Button
            }
    ) {
        Icon(
            painter = painterResource(if (bookmarked) Res.drawable.favorite else Res.drawable.favorite_border),
            contentDescription = null,
            tint = fgColor,
            modifier = heartModifier.size(iconSize)
        )
    }
}

/**
 * 排行榜 Top 奖章徽标：
 * - 前 3 名接入 `ExpressiveShapeRole.FEATURE_BADGE`（按名次 index 相邻防重复，呈现曲奇/柔星爆/暖阳/宝石等有机奖章）；
 * - 第 4 名及以后采用柔和圆角方圆（10dp），避免千篇一律的普通胶囊。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloExpressiveRankBadge(
    rank: Int,
    modifier: Modifier = Modifier,
    groupKey: String = "ranking_top_badge"
) {
    val provider = LocalExpressiveShapeProvider.current
    val badgeBg = when (rank) {
        1 -> colorScheme.primary
        2 -> colorScheme.secondary
        3 -> colorScheme.tertiary
        else -> colorScheme.surfaceContainerHighest.copy(alpha = 0.92f)
    }
    val badgeFg = when (rank) {
        1 -> colorScheme.onPrimary
        2 -> colorScheme.onSecondary
        3 -> colorScheme.onTertiary
        else -> colorScheme.onSurface
    }
    val isTopThree = rank in 1..3 && provider.settings.shapeApplyBadges
    if (isTopThree) {
        val badgeShape = rememberRoleMorphShape(
            role = ExpressiveShapeRole.FEATURE_BADGE,
            groupKey = groupKey,
            index = rank - 1
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
                .size(34.dp)
                .clip(badgeShape)
                .background(badgeBg)
        ) {
            Text(
                text = "#$rank",
                style = typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, fontSize = 11.sp),
                color = badgeFg,
                maxLines = 1
            )
        }
    } else {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = badgeBg,
            contentColor = badgeFg,
            modifier = modifier
        ) {
            Text(
                text = "#$rank",
                style = typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 11.sp),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                maxLines = 1
            )
        }
    }
}

/**
 * Tomato 主题统一分区标题：
 * - 左侧自动挂载一枚接入形状系统的 `MEDIA_ACCENT` / `HERO_DECOR` 几何色标（随主题种子色与形状轮换联动）；
 * - 标题使用 Tomato `LocalAppFonts.current.topBarTitle` 与 `Emphasized` 排版，强化页面品牌识别度。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloTomatoSectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    style: TextStyle = typography.headlineMediumEmphasized,
    accentRole: ExpressiveShapeRole = ExpressiveShapeRole.MEDIA_ACCENT,
    accentGroupKey: String = "section_accent",
    accentIndex: Int = 0,
    accentColor: Color = colorScheme.primary,
    useBrandFont: Boolean = true
) {
    val provider = LocalExpressiveShapeProvider.current
    val showAccent = provider.isRoleEnabled(accentRole)
    val accentShape = rememberRoleMorphShape(
        role = accentRole,
        groupKey = accentGroupKey,
        index = accentIndex
    )
    val appFonts = LocalAppFonts.current

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (showAccent) {
            Box(
                modifier = Modifier
                    .size(if (style.fontSize >= 22.sp) 14.dp else 10.dp)
                    .clip(accentShape)
                    .background(accentColor)
            )
        }
        Column(
            modifier = Modifier.weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = title,
                style = if (useBrandFont) style.copy(fontFamily = appFonts.topBarTitle) else style,
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = typography.bodySmall,
                    color = colorScheme.onSurfaceVariant.copy(alpha = 0.88f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Preview
@Composable
private fun PtiloExpressiveChromeLightPreview() {
    PtiloTomatoTheme(darkTheme = false, seedColor = Color(0xFF4F8A5B), blackTheme = false) {
        Surface(color = colorScheme.surfaceContainer) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                PtiloTomatoSectionTitle(title = "发现", subtitle = "Tomato 形状系统与表达性组件预览")
                PtiloExpressiveActionGroup {
                    PtiloExpressiveIconAction(Res.drawable.edit, "排序", {}, selected = true, morphIndex = 0)
                    PtiloExpressiveIconAction(Res.drawable.search, "搜索", {}, morphIndex = 1)
                    PtiloExpressiveIconAction(Res.drawable.download, "下载", {}, morphIndex = 2)
                    PtiloExpressiveIconAction(Res.drawable.refresh, "刷新", {}, morphIndex = 3)
                    PtiloExpressiveIconAction(Res.drawable.settings, "设置", {}, morphIndex = 4)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    PtiloExpressiveRankBadge(1)
                    PtiloExpressiveRankBadge(2)
                    PtiloExpressiveRankBadge(3)
                    PtiloExpressiveRankBadge(4)
                    PtiloExpressiveBookmarkButton(bookmarked = false, onClick = {}, overlay = false)
                    PtiloExpressiveBookmarkButton(bookmarked = true, onClick = {}, overlay = false)
                }
            }
        }
    }
}

@Preview
@Composable
private fun PtiloExpressiveChromeDarkPreview() {
    PtiloTomatoTheme(darkTheme = true, seedColor = Color(0xFF4F8A5B), blackTheme = false) {
        Surface(color = colorScheme.surfaceContainer) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                PtiloTomatoSectionTitle(title = "关注动态", accentIndex = 2)
                PtiloExpressiveActionGroup {
                    PtiloExpressiveIconAction(Res.drawable.edit, "排序", {}, selected = true, morphIndex = 0)
                    PtiloExpressiveIconAction(Res.drawable.refresh, "刷新", {}, morphIndex = 1)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    PtiloExpressiveRankBadge(1)
                    PtiloExpressiveRankBadge(2)
                    PtiloExpressiveRankBadge(3)
                    PtiloExpressiveBookmarkButton(bookmarked = true, onClick = {}, overlay = true)
                }
            }
        }
    }
}
