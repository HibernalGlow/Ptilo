package org.nsh07.pomodoro.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 手机端顶栏品牌元素（左侧 Logo 图标与「Ptilo」应用标题）的自适应让位决策结果。
 *
 * @property showLogo 是否展示最左侧的 PtiloExpressiveLogo 图标。
 * @property showTitle 是否展示「Ptilo」应用标题。
 */
data class MobileTopBarBrandVisibility(
    val showLogo: Boolean,
    val showTitle: Boolean
)

/**
 * 顶栏布局尺寸常数与让位阈值（基于移动端基准与 Material 3 Expressive 设计规范）。
 */
internal object PtiloTopBarLayoutTokens {
    val LogoSizePhone: Dp = 30.dp
    val LogoSizeDesktop: Dp = 32.dp
    val ItemSpacing: Dp = 8.dp
    val ActionIconSize: Dp = 36.dp
    val ActionGroupSpacing: Dp = 6.dp
    val AccountButtonWidthPhone: Dp = 40.dp
    val BackButtonWidth: Dp = 40.dp
    val WorkspaceBubbleWidthPhone: Dp = 44.dp
    val ScreenHorizontalPaddingPhone: Dp = 12.dp

    /**
     * 搜索框舒适宽度阈值 (130dp)：
     * 保证搜索图标 (28dp) + 内衬边距 (20dp) + 提示文字「搜索插画...」有舒适呼吸空间。
     * 当分配给搜索的宽度低于此值时，应用名称标题应让位。
     */
    val MinComfortableSearchWidth: Dp = 130.dp

    /**
     * 搜索框紧凑最小可用宽度阈值 (96dp)：
     * 低于此值时搜索文字将被严重截断。此时最左侧的 Logo 图标也隐藏让位，全力保全搜索与快捷操作。
     */
    val MinCompactSearchWidth: Dp = 96.dp

    /** 品牌区完整占位估算：Logo 30dp + 间距 8dp + 标题 ~56dp + 与右侧组件间距 8dp */
    val FullBrandWidthPhone: Dp = 102.dp

    /** 仅 Logo 占位估算：Logo 30dp + 与右侧组件间距 8dp */
    val LogoOnlyWidthPhone: Dp = 38.dp
}

/**
 * 计算移动端顶栏在有限水平空间下的品牌元素自适应让位逻辑：
 * 1. 移动端应用标题即应用名称（Ptilo），功能优先级低于搜索栏和各类操作按钮；
 * 2. 当空间不够容纳完整舒适搜索框或右侧交互项时，应用标题优先让位隐藏；
 * 3. 当空间依然实在不够（如 360dp 窄屏多快捷操作或搜索框被挤压到极限）时，最左侧的 Logo 图标也隐藏让位，
 *    确保搜索框与右侧高频交互组件（下载/设置/同步/头像等）完整可用且不溢出。
 */
fun computeMobileTopBarBrandVisibility(
    totalWidth: Dp,
    isPhone: Boolean,
    effectiveSidebar: Boolean,
    showBackButton: Boolean,
    subPageTitle: String?,
    showTopSearch: Boolean,
    showAccount: Boolean,
    actionCount: Int,
    hasWorkspaceBubble: Boolean = false
): MobileTopBarBrandVisibility {
    // 侧栏存在或处于子页面（带返回按钮）时，顶栏品牌 Logo 本身不展示，子页标题走独立契约
    if (effectiveSidebar) {
        return MobileTopBarBrandVisibility(showLogo = false, showTitle = subPageTitle != null)
    }
    if (showBackButton) {
        return MobileTopBarBrandVisibility(showLogo = false, showTitle = true)
    }
    // 非手机端或未获得有效约束宽度时，保持常规展开展示
    if (!isPhone || totalWidth <= 0.dp || totalWidth == Dp.Unspecified) {
        return MobileTopBarBrandVisibility(showLogo = true, showTitle = true)
    }

    // 计算右侧与固定交互组件所需宽度
    val screenPaddings = PtiloTopBarLayoutTokens.ScreenHorizontalPaddingPhone * 2
    val actionsWidth = if (actionCount > 0) {
        PtiloTopBarLayoutTokens.ActionIconSize * actionCount +
            PtiloTopBarLayoutTokens.ActionGroupSpacing * (actionCount - 1) +
            PtiloTopBarLayoutTokens.ItemSpacing
    } else 0.dp
    val bubbleWidth = if (hasWorkspaceBubble) {
        PtiloTopBarLayoutTokens.WorkspaceBubbleWidthPhone + PtiloTopBarLayoutTokens.ItemSpacing
    } else 0.dp
    val accountWidth = if (showAccount) {
        PtiloTopBarLayoutTokens.AccountButtonWidthPhone + PtiloTopBarLayoutTokens.ItemSpacing
    } else 0.dp

    val fixedOtherWidth = screenPaddings + actionsWidth + bubbleWidth + accountWidth
    val spaceForBrandAndSearch = totalWidth - fixedOtherWidth

    return if (showTopSearch) {
        when {
            // 空间充足：Logo + 标题 + 舒适搜索框 (>=130dp)
            spaceForBrandAndSearch >= PtiloTopBarLayoutTokens.FullBrandWidthPhone + PtiloTopBarLayoutTokens.MinComfortableSearchWidth -> {
                MobileTopBarBrandVisibility(showLogo = true, showTitle = true)
            }
            // 空间不够：标题让位，保留 Logo，搜索框仍有紧凑空间 (>=96dp)
            spaceForBrandAndSearch >= PtiloTopBarLayoutTokens.LogoOnlyWidthPhone + PtiloTopBarLayoutTokens.MinCompactSearchWidth -> {
                MobileTopBarBrandVisibility(showLogo = true, showTitle = false)
            }
            // 空间还是实在不够：Logo 也隐藏让位，所有可用空间全力保搜索栏与操作按钮
            else -> {
                MobileTopBarBrandVisibility(showLogo = false, showTitle = false)
            }
        }
    } else {
        // 无顶栏搜索框时（纯靠 Spacer 弹性占位）：按固定组件是否能容纳完整品牌排布
        when {
            spaceForBrandAndSearch >= PtiloTopBarLayoutTokens.FullBrandWidthPhone -> {
                MobileTopBarBrandVisibility(showLogo = true, showTitle = true)
            }
            spaceForBrandAndSearch >= PtiloTopBarLayoutTokens.LogoOnlyWidthPhone -> {
                MobileTopBarBrandVisibility(showLogo = true, showTitle = false)
            }
            else -> {
                MobileTopBarBrandVisibility(showLogo = false, showTitle = false)
            }
        }
    }
}

/**
 * 判断主顶栏当前是否包含任意需要展示的交互元素或标题。
 * 当全部元素均隐藏时（如桌面端启用侧边栏且搜索在侧栏内、处于一级根页面），
 * 顶栏不再占据空行高度，仅保留轻量安全呼吸边距以省出顶部内容空间。
 */
fun hasVisibleMainTopBarContent(
    isPhone: Boolean,
    effectiveSidebar: Boolean,
    showBackButton: Boolean,
    showBrandInTopBar: Boolean,
    showHostBadge: Boolean,
    showTopSearch: Boolean,
    showMobilePulsePill: Boolean,
    hasGroupedActions: Boolean,
    hasWorkspaceBubble: Boolean,
    showAccount: Boolean
): Boolean = showBackButton ||
    showBrandInTopBar ||
    (showHostBadge && !isPhone) ||
    showTopSearch ||
    showMobilePulsePill ||
    (hasGroupedActions && !effectiveSidebar) ||
    hasWorkspaceBubble ||
    showAccount
