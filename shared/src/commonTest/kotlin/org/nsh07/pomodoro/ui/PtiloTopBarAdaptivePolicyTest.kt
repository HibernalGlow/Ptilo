package org.nsh07.pomodoro.ui

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PtiloTopBarAdaptivePolicyTest {

    @Test
    fun ampleSpaceShowsBothLogoAndTitleOnPhone() {
        // 400dp 主力手机：搜索栏开启，1 个设置动作，账号按钮开启
        val visibility = computeMobileTopBarBrandVisibility(
            totalWidth = 400.dp,
            isPhone = true,
            effectiveSidebar = false,
            showBackButton = false,
            subPageTitle = null,
            showTopSearch = true,
            showAccount = true,
            actionCount = 1,
            hasWorkspaceBubble = false
        )
        assertTrue(visibility.showLogo, "空间充足时应展示 Logo 图标")
        assertTrue(visibility.showTitle, "空间充足时应展示 Ptilo 应用标题")
    }

    @Test
    fun constrainedSpaceHidesTitleFirstToMakeWayForSearchAndActions() {
        // 400dp 手机：搜索栏开启，3 个动作（同步/下载/设置），账号按钮开启
        // 剩余宽度不足以同时承载完整品牌区与舒适搜索框，此时标题让位
        val visibility = computeMobileTopBarBrandVisibility(
            totalWidth = 400.dp,
            isPhone = true,
            effectiveSidebar = false,
            showBackButton = false,
            subPageTitle = null,
            showTopSearch = true,
            showAccount = true,
            actionCount = 3,
            hasWorkspaceBubble = false
        )
        assertTrue(visibility.showLogo, "仅标题让位时，Logo 图标仍应保留")
        assertFalse(visibility.showTitle, "空间不够时，应用标题应优先让位隐藏")
    }

    @Test
    fun narrowScreenWithMultipleActionsHidesTitleFirst() {
        // 360dp 窄屏基准：搜索栏开启，2 个动作（下载/设置），账号按钮开启
        val visibility = computeMobileTopBarBrandVisibility(
            totalWidth = 360.dp,
            isPhone = true,
            effectiveSidebar = false,
            showBackButton = false,
            subPageTitle = null,
            showTopSearch = true,
            showAccount = true,
            actionCount = 2,
            hasWorkspaceBubble = false
        )
        assertTrue(visibility.showLogo, "360dp 窄屏 2 动作时，Logo 仍保留")
        assertFalse(visibility.showTitle, "360dp 窄屏 2 动作时，应用标题让位")
    }

    @Test
    fun severelyConstrainedSpaceHidesLeftmostLogoAsWell() {
        // 360dp 极度受限窄屏：搜索栏开启，4 个动作全部启用，账号按钮开启
        // 此时连紧凑搜索框都难以容纳，最左侧 Logo 也隐藏让位
        val visibility = computeMobileTopBarBrandVisibility(
            totalWidth = 360.dp,
            isPhone = true,
            effectiveSidebar = false,
            showBackButton = false,
            subPageTitle = null,
            showTopSearch = true,
            showAccount = true,
            actionCount = 4,
            hasWorkspaceBubble = false
        )
        assertFalse(visibility.showLogo, "空间实在不够时，最左侧 Logo 也应隐藏让位")
        assertFalse(visibility.showTitle, "空间实在不够时，应用标题隐藏让位")
    }

    @Test
    fun nonSearchTopBarYieldsStepByStepUnderCrowdedActions() {
        // 360dp 窄屏且搜索栏关闭：
        // 1. 无动作时：品牌完好
        val emptyActions = computeMobileTopBarBrandVisibility(
            totalWidth = 360.dp,
            isPhone = true,
            effectiveSidebar = false,
            showBackButton = false,
            subPageTitle = null,
            showTopSearch = false,
            showAccount = true,
            actionCount = 0,
            hasWorkspaceBubble = false
        )
        assertTrue(emptyActions.showLogo)
        assertTrue(emptyActions.showTitle)

        // 2. 4 动作 + 气泡 + 账号极端挤占：标题优先让位
        val crowded = computeMobileTopBarBrandVisibility(
            totalWidth = 360.dp,
            isPhone = true,
            effectiveSidebar = false,
            showBackButton = false,
            subPageTitle = null,
            showTopSearch = false,
            showAccount = true,
            actionCount = 4,
            hasWorkspaceBubble = true
        )
        assertTrue(crowded.showLogo)
        assertFalse(crowded.showTitle)
    }

    @Test
    fun nonPhoneTierAlwaysRetainsBrandElements() {
        // 桌面/平板等宽屏端不触发移动端让位
        val visibility = computeMobileTopBarBrandVisibility(
            totalWidth = 1000.dp,
            isPhone = false,
            effectiveSidebar = false,
            showBackButton = false,
            subPageTitle = null,
            showTopSearch = true,
            showAccount = true,
            actionCount = 4,
            hasWorkspaceBubble = true
        )
        assertTrue(visibility.showLogo)
        assertTrue(visibility.showTitle)
    }

    @Test
    fun subPageReplacesBrandWithSubPageTitleAndBackButton() {
        // 子页面导航时左侧是返回键，品牌 Logo 本身不展示，子页面标题展示
        val visibility = computeMobileTopBarBrandVisibility(
            totalWidth = 360.dp,
            isPhone = true,
            effectiveSidebar = false,
            showBackButton = true,
            subPageTitle = "设置",
            showTopSearch = false,
            showAccount = false,
            actionCount = 0
        )
        assertFalse(visibility.showLogo)
        assertTrue(visibility.showTitle)
    }

    @Test
    fun effectiveSidebarSuppressesTopBarBrand() {
        // 宽屏存在侧栏时，顶栏品牌 Logo 不展示避免重复
        val visibility = computeMobileTopBarBrandVisibility(
            totalWidth = 800.dp,
            isPhone = false,
            effectiveSidebar = true,
            showBackButton = false,
            subPageTitle = null,
            showTopSearch = true,
            showAccount = true,
            actionCount = 2
        )
        assertFalse(visibility.showLogo)
        assertFalse(visibility.showTitle)
    }

    @Test
    fun emptyDesktopSidebarRootTopBarHasNoVisibleContent() {
        assertFalse(
            hasVisibleMainTopBarContent(
                isPhone = false,
                effectiveSidebar = true,
                showBackButton = false,
                showBrandInTopBar = false,
                showHostBadge = false,
                showTopSearch = false,
                showMobilePulsePill = false,
                hasGroupedActions = false,
                hasWorkspaceBubble = false,
                showAccount = false
            )
        )
    }

    @Test
    fun topBarRetainsContentWhenSearchBadgeAccountOrSubpageIsShown() {
        assertTrue(
            hasVisibleMainTopBarContent(
                isPhone = false,
                effectiveSidebar = true,
                showBackButton = true,
                showBrandInTopBar = true,
                showHostBadge = false,
                showTopSearch = false,
                showMobilePulsePill = false,
                hasGroupedActions = false,
                hasWorkspaceBubble = false,
                showAccount = false
            )
        )
        assertTrue(
            hasVisibleMainTopBarContent(
                isPhone = false,
                effectiveSidebar = true,
                showBackButton = false,
                showBrandInTopBar = false,
                showHostBadge = true,
                showTopSearch = false,
                showMobilePulsePill = false,
                hasGroupedActions = false,
                hasWorkspaceBubble = false,
                showAccount = false
            )
        )
        assertTrue(
            hasVisibleMainTopBarContent(
                isPhone = false,
                effectiveSidebar = true,
                showBackButton = false,
                showBrandInTopBar = false,
                showHostBadge = false,
                showTopSearch = true,
                showMobilePulsePill = false,
                hasGroupedActions = false,
                hasWorkspaceBubble = false,
                showAccount = false
            )
        )
        assertTrue(
            hasVisibleMainTopBarContent(
                isPhone = false,
                effectiveSidebar = true,
                showBackButton = false,
                showBrandInTopBar = false,
                showHostBadge = false,
                showTopSearch = false,
                showMobilePulsePill = false,
                hasGroupedActions = false,
                hasWorkspaceBubble = false,
                showAccount = true
            )
        )
        assertTrue(
            hasVisibleMainTopBarContent(
                isPhone = true,
                effectiveSidebar = false,
                showBackButton = false,
                showBrandInTopBar = false,
                showHostBadge = false,
                showTopSearch = false,
                showMobilePulsePill = true,
                hasGroupedActions = false,
                hasWorkspaceBubble = false,
                showAccount = false
            )
        )
    }
}
