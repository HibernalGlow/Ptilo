package org.ptilo.core.domain

import kotlinx.serialization.Serializable

enum class DetailSpotlightContext(
    val displayName: String,
    val defaultSpotlight: Boolean
) {
    DISCOVER("发现与排行", defaultSpotlight = false),
    FOLLOWING("关注动态", defaultSpotlight = true),
    RECOMMENDED_ARTISTS("推荐画师", defaultSpotlight = true),
    QUICK_REVIEW("快速回顾", defaultSpotlight = true),
    ARTIST_WORKSPACE("画师主页", defaultSpotlight = true),
    SEARCH("搜索", defaultSpotlight = false),
    LIBRARY("收藏与历史", defaultSpotlight = false),
}

@Serializable
enum class DetailSpotlightToolbarDock(val displayName: String) {
    ABOVE_RESTORE("图片正下方"),
    LEFT("左侧边"),
    RIGHT("右侧边"),
}

@Serializable
data class DetailSpotlightProfile(
    val defaultExpanded: Boolean = false,
    val defaultByContext: Map<String, Boolean> = emptyMap(),
    val overflowSidebar: Boolean = false,
    val showToolbar: Boolean = true,
    val toolbarDock: DetailSpotlightToolbarDock = DetailSpotlightToolbarDock.ABOVE_RESTORE,
    val hoverToRestore: Boolean = false,
    val hoverRestoreDelayMs: Int = 450,
    val seamlessExit: Boolean = true,
) {
    fun isDefaultFor(context: DetailSpotlightContext): Boolean =
        defaultByContext[context.name] ?: (defaultExpanded || context.defaultSpotlight)

    fun withContextDefault(context: DetailSpotlightContext, enabled: Boolean): DetailSpotlightProfile =
        copy(defaultByContext = defaultByContext + (context.name to enabled))
}

data class ArtworkDetailSettings(
    val hasP0: Boolean = false,
    val useArtworkV3: Boolean = false,
    val detailPanelCollapsedByDefault: Boolean = false,
    val reverseDialogNeverShowAgain: Boolean = false,
    val detailPresentationStyle: DetailPresentationStyle = DetailPresentationStyle.SIDE_PANEL,
    val detailContentLayout: DetailContentLayout = DetailContentLayout.CLASSIC,
    val detailSidebarSide: DetailSidebarSide = DetailSidebarSide.RIGHT,
    val detailSidebarPinned: Boolean = true,
    val detailSidebarWidthDp: Int = 470,
    val detailSidebarPlaceholderEnabled: Boolean = true,
    val hideSingleArtworkTab: Boolean = true,
    /** 隐藏作品详情页右上角的关闭按钮（Esc / 返回键 / 右键菜单仍可关闭）。 */
    val detailHideTopCloseButton: Boolean = true,
    val detailMediaSpotlightDefault: Boolean = false,
    val detailMediaSpotlightByContext: Map<String, Boolean> = mapOf("FOLLOWING" to false),
    val detailMediaSpotlightOverflowSidebar: Boolean = false,
    val detailMediaSpotlightShowToolbar: Boolean = true,
    val detailMediaSpotlightToolbarDock: DetailSpotlightToolbarDock = DetailSpotlightToolbarDock.ABOVE_RESTORE,
    val detailMediaSpotlightHoverToRestore: Boolean = false,
    val detailMediaSpotlightHoverRestoreDelayMs: Int = 450,
    val detailMediaSpotlightSeamlessExit: Boolean = false,
    val mobileSpotlightProfile: DetailSpotlightProfile? = DetailSpotlightProfile(
        defaultExpanded = false,
        defaultByContext = mapOf("FOLLOWING" to false),
        overflowSidebar = false,
        showToolbar = false,
        toolbarDock = DetailSpotlightToolbarDock.ABOVE_RESTORE,
        hoverToRestore = false,
        hoverRestoreDelayMs = 450,
        seamlessExit = true,
    ),
    val desktopSpotlightProfile: DetailSpotlightProfile? = null,
    val danmaku: DanmakuSettings = DanmakuSettings(),
    val thumbnailBar: DetailThumbnailBarSettings = DetailThumbnailBarSettings(),
    val previewTileSizeMode: DetailPreviewTileSizeMode = DetailPreviewTileSizeMode.AUTO,
    val previewTileSizeDp: Int = 96,
) {
    fun spotlightProfile(platform: DockPlatform): DetailSpotlightProfile = when (platform) {
        DockPlatform.MOBILE -> mobileSpotlightProfile
        DockPlatform.DESKTOP -> desktopSpotlightProfile
    } ?: DetailSpotlightProfile(
        defaultExpanded = detailMediaSpotlightDefault,
        defaultByContext = detailMediaSpotlightByContext,
        overflowSidebar = detailMediaSpotlightOverflowSidebar,
        showToolbar = detailMediaSpotlightShowToolbar,
        toolbarDock = detailMediaSpotlightToolbarDock,
        hoverToRestore = detailMediaSpotlightHoverToRestore,
        hoverRestoreDelayMs = detailMediaSpotlightHoverRestoreDelayMs,
        seamlessExit = detailMediaSpotlightSeamlessExit,
    )

    fun withSpotlightProfile(
        platform: DockPlatform,
        profile: DetailSpotlightProfile
    ): ArtworkDetailSettings = when (platform) {
        DockPlatform.MOBILE -> copy(mobileSpotlightProfile = profile)
        DockPlatform.DESKTOP -> copy(desktopSpotlightProfile = profile)
    }

    fun isMediaSpotlightDefault(context: DetailSpotlightContext): Boolean =
        detailMediaSpotlightByContext[context.name]
            ?: (detailMediaSpotlightDefault || context.defaultSpotlight)

    fun isMediaSpotlightDefault(context: DetailSpotlightContext, platform: DockPlatform): Boolean =
        spotlightProfile(platform).isDefaultFor(context)

    fun withMediaSpotlightForContext(
        context: DetailSpotlightContext,
        enabled: Boolean
    ): ArtworkDetailSettings = copy(
        detailMediaSpotlightByContext = detailMediaSpotlightByContext + (context.name to enabled)
    )

    fun withMediaSpotlightForContext(
        context: DetailSpotlightContext,
        enabled: Boolean,
        platform: DockPlatform
    ): ArtworkDetailSettings = withSpotlightProfile(
        platform,
        spotlightProfile(platform).withContextDefault(context, enabled)
    )
}

data class ArtworkCardSettings(
    val cardAspectMode: CardAspectMode = CardAspectMode.MASONRY,
    val cardInfoStyle: CardInfoStyle = CardInfoStyle.OVERLAY,
    val cardMinWidthDp: Int = 210,
    val cardCornerRadiusDp: Int = 18,
    val cardGridSpacingDp: Int = 12,
    val cardBorderWidthDp: Int = 0,
    val cardElevationDp: Int = 1,
    val cardOverlayOpacity: Float = 0.62f,
    val cardTitleMaxLines: Int = 2,
    val cardShowTitle: Boolean = true,
    val cardShowAuthor: Boolean = true,
    val cardShowAuthorAvatar: Boolean = true,
    val cardShowBookmarks: Boolean = true,
    val cardShowBadges: Boolean = true,
    val cardShowQuickDownload: Boolean = false,
    val cardShowTags: Boolean = true,
    val socialCardInformation: CardInformationPreferences = CardInformationPreferences(),
)

data class FeedPresentationSettings(
    val discoverFeedLayout: FeedLayoutMode = FeedLayoutMode.MASONRY,
    val followingFeedLayout: FeedLayoutMode = FeedLayoutMode.MASONRY,
    val searchFeedLayout: FeedLayoutMode = FeedLayoutMode.MASONRY,
    val rankingFeedLayout: FeedLayoutMode = FeedLayoutMode.MASONRY,
    val recommendationsFeedLayout: FeedLayoutMode = FeedLayoutMode.MASONRY,
    val libraryFeedLayout: FeedLayoutMode = FeedLayoutMode.MASONRY,
    val watchLaterFeedLayout: FeedLayoutMode = FeedLayoutMode.MASONRY,
    val historyFeedLayout: FeedLayoutMode = FeedLayoutMode.MASONRY,
    val recommendationHistoryFeedLayout: FeedLayoutMode = FeedLayoutMode.MASONRY,
    val r18FeedLayout: FeedLayoutMode = FeedLayoutMode.MASONRY,
    val artistFeedLayout: FeedLayoutMode = FeedLayoutMode.SOCIAL,
    val multiImageLayoutMode: MultiImageLayoutMode = MultiImageLayoutMode.GRID,
    val masonryMultiImageCarousel: Boolean = true,
    val masonrySwipeStepScroll: Boolean = false,
    val socialSwipeStepScroll: Boolean = false,
    val feedSwipeStepThresholdDp: Int = 72,
    val socialPostColumnMode: SocialPostColumnMode = SocialPostColumnMode.SINGLE,
    val mergeSingleImagePosts: Boolean = true,
    val socialFeedMinWidthDp: Int = 460,
    val socialMultiColumnThresholdDp: Int = 600,
)

@Serializable
enum class ThumbnailPageIndicatorPosition(val displayName: String) {
    RIGHT("右侧（默认）"),
    LEFT("左侧"),
}

@Serializable
enum class ThumbnailStripContainerStyle(val displayName: String) {
    CAPSULE("悬浮胶囊"),
    ROUNDED_CARD("圆角卡片"),
    TRANSLUCENT_GLASS("毛玻璃浮层"),
    SEAMLESS_FLAT("极简无底色"),
}

@Serializable
enum class ThumbnailItemShape(val displayName: String) {
    EXPRESSIVE_MORPH("动态超椭圆形变"),
    CIRCLE("统一柔圆"),
    ROUNDED_SQUARE("统一圆角方块"),
}

@Serializable
data class DetailThumbnailBarSettings(
    val indicatorPosition: ThumbnailPageIndicatorPosition = ThumbnailPageIndicatorPosition.RIGHT,
    val containerStyle: ThumbnailStripContainerStyle = ThumbnailStripContainerStyle.CAPSULE,
    val itemShape: ThumbnailItemShape = ThumbnailItemShape.EXPRESSIVE_MORPH,
    val thumbnailSizeDp: Int = 40,
    val maxVisibleThumbnails: Int = 0,
    val showPageIndicator: Boolean = true,
    val enableSpringMorph: Boolean = true,
)

@Serializable
enum class DetailPreviewTileSizeMode(val displayName: String) {
    AUTO("自动"),
    MANUAL("手动"),
}


