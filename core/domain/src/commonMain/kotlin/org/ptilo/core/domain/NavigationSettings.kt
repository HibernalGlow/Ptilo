package org.ptilo.core.domain

enum class TopNotificationPosition {
    TOP_BAR_OVERLAY,
    BELOW_TOP_BAR,
    TOP_END
}

data class NavigationSettings(
    val bottomBarOrder: Int = 0,
    val feedBackToTopFab: Boolean = false,
    val navigationInitPosition: String = "TUIJIAN",
    val widgetRefreshIntervalMinutes: Int = 30,
    val tabletLayout: Boolean = false,
    val tabletDetailSwapSides: Boolean = false,
    val bottomBarHideOnScroll: Boolean = true,
    val topBarHideOnScroll: Boolean = true,
    val useAccountAvatarAsDrawerIcon: Boolean = false,
    val widgetHideBookmarkButton: Boolean = false,
    val widgetHideRefreshButton: Boolean = false,
    val useSidebarNavigation: Boolean = true,
    // A missing platform profile still falls back to the legacy shared Dock settings.
    val mobileDockProfile: DockProfile? = DockProfile(
        style = DockStyle.FLOATING_BOTTOM,
        labelMode = DockLabelMode.SELECTED_ONLY,
        vibrant = true,
        tabOrder = listOf(
            "RECOMMEND", "DISCOVER", "SEARCH", "LIBRARY", "NOVELS",
            "DOWNLOADS", "SETTINGS", "FOLLOWING", "ME", "RANKING"
        ),
        hiddenTabs = listOf(
            "NOVELS", "LIBRARY", "RANKING", "SETTINGS",
            "QUICK_REVIEW", "STATS", "DOWNLOADS", "SEARCH"
        ),
        sidebarExpanded = false,
        sidebarStyle = SidebarStyle.FLOATING_ISLANDS,
        workspaceBubblesInBottomDock = true,
        mobileBubblePlacement = MobileBubblePlacement.IN_TOP_BAR,
        startupTab = null,
    ),
    val desktopDockProfile: DockProfile? = DockProfile(
        style = DockStyle.SIDE_RAIL,
        labelMode = DockLabelMode.SELECTED_ONLY,
        vibrant = true,
        tabOrder = listOf(
            "RECOMMEND", "DISCOVER", "SEARCH", "QUICK_REVIEW", "DOWNLOADS",
            "LIBRARY", "STATS", "SETTINGS", "FOLLOWING", "ME", "RANKING"
        ),
        hiddenTabs = listOf(
            "NOVELS", "LIBRARY", "DOWNLOADS", "RANKING",
            "SETTINGS", "QUICK_REVIEW", "STATS"
        ),
        sidebarExpanded = false,
        sidebarStyle = SidebarStyle.CLASSIC_RAIL,
        workspaceBubblesInBottomDock = false,
        mobileBubblePlacement = MobileBubblePlacement.FLOATING_ABOVE_DOCK,
        startupTab = null,
    ),
    val dockStyle: DockStyle = DockStyle.SIDE_RAIL,
    val dockLabelMode: DockLabelMode = DockLabelMode.SELECTED_ONLY,
    val dockVibrant: Boolean = true,
    val workspaceBubblesInBottomDockMobile: Boolean = true,
    val workspaceBubblesInBottomDockDesktop: Boolean = false,
    val dockTabOrder: List<String> = listOf("RECOMMEND", "DISCOVER", "SEARCH", "LIBRARY", "NOVELS", "DOWNLOADS", "SETTINGS", "FOLLOWING", "ME", "RANKING"),
    val dockHiddenTabs: List<String> = listOf("NOVELS", "LIBRARY", "DOWNLOADS", "RANKING", "SETTINGS"),
    val showR18TabInRecommend: Boolean = false,
    val sidebarExpanded: Boolean = false,
    val tabOrders: Map<String, List<String>> = mapOf(
        "discover_channels" to listOf("RECOMMENDED", "RANKING", "FOLLOWING"),
        "library_tabs" to listOf("HISTORY", "BOOKMARKS", "WATCH_LATER"),
    ),
    val searchAsTab: Boolean = true,
    val downloadsAsTab: Boolean = false,
    val settingsAsTab: Boolean = false,
    val topBarShowLogo: Boolean = true,
    val topBarShowSearch: Boolean = true,
    val topBarShowQuickReview: Boolean = false,
    val topBarShowSync: Boolean = true,
    val topBarShowDownloads: Boolean = false,
    val topBarShowSettings: Boolean = true,
    val topBarShowAccount: Boolean = false,
    val topBarShowHostBadge: Boolean = false,
    val predictiveBackEnabled: Boolean = true,
    val confirmExitEnabled: Boolean = true,
    val specialPanelBubblesEnabled: Boolean = true,
    val recommendedArtistsInBubble: Boolean = true,
    val quickReviewInBubble: Boolean = true,
    val searchInBubble: Boolean = false,
    val settingsInBubble: Boolean = true,
    val specialBubbleSingleInstance: Boolean = false,
    val tagSearchInBubble: Boolean = true,
    val tagBubbleWindowMode: TagBubbleWindowMode = TagBubbleWindowMode.FLOATING,
    val floatingStageStyle: FloatingStageStyle = FloatingStageStyle.FLOATING,
    // 1. 独立应用内通知系统（不依赖脉搏中枢或底栏，关闭任何中枢时仍独立工作）
    val inAppNotificationsEnabled: Boolean = true,
    val inAppNotifyResumeProgress: Boolean = true,
    val topNotificationPosition: TopNotificationPosition = TopNotificationPosition.TOP_BAR_OVERLAY,
    /** 0 表示常驻直到手动操作或滚动；3..30 表示自动收起秒数 */
    val topNotificationDurationSeconds: Int = 0,
    // 2. 脉搏信息中枢（纯可选展示容器，单向订阅通知流；移动端默认关闭）
    val pulseHubEnabled: Boolean = false,
    val pulseHubDesktopSidebarEnabled: Boolean = true,
    val pulseHubMobileTopBarEnabled: Boolean = false,
    val pulseHubMobileCollapseSearchToButton: Boolean = true,
    val pulseHubMobileStackButtonsWhenTight: Boolean = true,
    val pulseHubReceiveNotifications: Boolean = true,
    val pulseHubSuppressDuplicatePopupWhenVisible: Boolean = true,
    val pulseHubAutoCarousel: Boolean = true,
    val pulseHubShowResumeProgressCard: Boolean = true,
    val pulseHubShowSyncCard: Boolean = true,
    val pulseHubShowPresetUpdatesCard: Boolean = true,
    val pulseHubShowRankingAndFollowingCard: Boolean = true,
    val pulseHubShowStatsCard: Boolean = true,
    val pulseHubCarouselIntervalSeconds: Int = 6,
    // 3. 全局上下文操作按钮与工作区底栏（与通知、脉搏中枢完全解耦）
    val globalHubEnabled: Boolean = false,
    val globalHubAnchor: GlobalHubAnchor = GlobalHubAnchor.BOTTOM_DOCK_CENTER,
    val globalHubMenuLayout: GlobalHubMenuLayout = GlobalHubMenuLayout.DUAL_COLUMN,
    // 兼容旧配置保留字段（默认关闭，不再强行向底栏塞入轮播迷你条）
    val pulseHubBottomMiniBarEnabled: Boolean = false,
    // Rhythm Player 风格全屏工作区连接式分段底栏
    val workspaceRhythmConnectedBarEnabled: Boolean = true,
)
