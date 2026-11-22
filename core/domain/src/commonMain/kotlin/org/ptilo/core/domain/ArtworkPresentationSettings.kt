package org.ptilo.core.domain

data class ArtworkDetailSettings(
    val hasP0: Boolean = false,
    val useArtworkV3: Boolean = false,
    val detailPanelCollapsedByDefault: Boolean = false,
    val reverseDialogNeverShowAgain: Boolean = false,
    val detailPresentationStyle: DetailPresentationStyle = DetailPresentationStyle.SIDE_PANEL,
    val detailSidebarSide: DetailSidebarSide = DetailSidebarSide.RIGHT,
    val detailSidebarPinned: Boolean = true,
    val detailSidebarWidthDp: Int = 360,
    val detailSidebarPlaceholderEnabled: Boolean = false,
    val hideSingleArtworkTab: Boolean = true,
)

data class ArtworkCardSettings(
    val cardAspectMode: CardAspectMode = CardAspectMode.MASONRY,
    val cardInfoStyle: CardInfoStyle = CardInfoStyle.BELOW,
    val cardMinWidthDp: Int = 210,
    val cardCornerRadiusDp: Int = 18,
    val cardGridSpacingDp: Int = 12,
    val cardBorderWidthDp: Int = 0,
    val cardElevationDp: Int = 1,
    val cardOverlayOpacity: Float = 0.62f,
    val cardTitleMaxLines: Int = 1,
    val cardShowTitle: Boolean = true,
    val cardShowAuthor: Boolean = true,
    val cardShowAuthorAvatar: Boolean = true,
    val cardShowBookmarks: Boolean = true,
    val cardShowBadges: Boolean = true,
    val cardShowQuickDownload: Boolean = false,
    val cardShowTags: Boolean = false,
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
    val multiImageLayoutMode: MultiImageLayoutMode = MultiImageLayoutMode.GRID,
    val socialPostColumnMode: SocialPostColumnMode = SocialPostColumnMode.SINGLE,
    val mergeSingleImagePosts: Boolean = false,
)
