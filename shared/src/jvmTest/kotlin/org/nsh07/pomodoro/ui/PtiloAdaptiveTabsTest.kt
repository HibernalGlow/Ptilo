package org.nsh07.pomodoro.ui

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PtiloAdaptiveTabsTest {

    private fun show(
        width: Float,
        count: Int,
        labelWidth: Float = 64f,
        forceIconOnly: Boolean = false
    ) = ptiloShowTabLabels(
        availableWidthPx = width,
        tabCount = count,
        maxLabelWidthPx = labelWidth,
        iconWidthPx = 18f,
        gapPx = 4f,
        horizontalPaddingPx = 24f,
        forceIconOnly = forceIconOnly
    )

    @Test
    fun widePhoneKeepsLabelsForTwoTabs() {
        assertTrue(show(width = 360f, count = 2))
    }

    @Test
    fun narrowPhoneDropsLabelsForTwoTabs() {
        assertFalse(show(width = 200f, count = 2))
    }

    @Test
    fun threeTabsDropLabelsOnSmallPhoneButKeepOnWide() {
        assertFalse(show(width = 300f, count = 3))
        assertTrue(show(width = 420f, count = 3))
    }

    @Test
    fun squeezingForTrailingButtonsForcesIconOnlyEvenOnWideScreen() {
        // 推荐页：右侧还有布局/透镜/R18/刷新四个按钮，分段实际只剩 ~150px
        assertFalse(show(width = 150f, count = 2))
    }

    @Test
    fun searchAndLocalTabsDropLabelsWhenSqueezedByActionButtons() {
        // 搜索/本地双 Tab 在被结果切换、回顾、气泡控制按钮挤压时（可用宽度 ~130px）退化为纯图标
        assertFalse(show(width = 130f, count = 2))
        assertTrue(show(width = 400f, count = 2))
    }

    @Test
    fun forceIconOnlyAlwaysHidesLabels() {
        assertFalse(show(width = 1200f, count = 2, forceIconOnly = true))
    }

    @Test
    fun fiveLibraryTabsDropLabelsWhenSqueezed() {
        // 收藏库 5 个 tab：在窄屏被右侧操作区挤压时自动退化为纯图标，宽屏保留文字
        assertFalse(show(width = 250f, count = 5))
        assertTrue(show(width = 800f, count = 5))
    }

    @Test
    fun emptyOrZeroWidthNeverShowsLabels() {
        assertFalse(show(width = 360f, count = 0))
        assertFalse(show(width = 0f, count = 2))
    }
}
