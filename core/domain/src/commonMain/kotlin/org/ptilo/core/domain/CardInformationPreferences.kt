package org.ptilo.core.domain

import kotlinx.serialization.Serializable

/** One information style vocabulary, with a separate profile for each feed layout. */
@Serializable
data class CardInformationPreferences(
    val style: CardInfoStyle = CardInfoStyle.BELOW,
    val overlayOpacity: Float = 0.62f,
    val titleMaxLines: Int = 1,
    val showTitle: Boolean = true,
    val showTags: Boolean = false,
    val showAuthor: Boolean = true,
    val showAuthorAvatar: Boolean = true,
    val showBookmarks: Boolean = true,
    val showBadges: Boolean = true,
    val showQuickDownload: Boolean = false
)

fun PtiloSettings.cardInformation(mode: FeedLayoutMode): CardInformationPreferences = when (mode) {
    FeedLayoutMode.SOCIAL -> socialCardInformation
    FeedLayoutMode.MASONRY -> CardInformationPreferences(
        style = cardInfoStyle,
        overlayOpacity = cardOverlayOpacity,
        titleMaxLines = cardTitleMaxLines,
        showTitle = cardShowTitle,
        showTags = cardShowTags,
        showAuthor = cardShowAuthor,
        showAuthorAvatar = cardShowAuthorAvatar,
        showBookmarks = cardShowBookmarks,
        showBadges = cardShowBadges,
        showQuickDownload = cardShowQuickDownload
    )
}

fun PtiloSettings.withCardInformation(mode: FeedLayoutMode, profile: CardInformationPreferences): PtiloSettings = when (mode) {
    FeedLayoutMode.SOCIAL -> copy(cards = cards.copy(socialCardInformation = profile))
    FeedLayoutMode.MASONRY -> copy(
        cards = cards.copy(
            cardInfoStyle = profile.style,
            cardOverlayOpacity = profile.overlayOpacity,
            cardTitleMaxLines = profile.titleMaxLines,
            cardShowTitle = profile.showTitle,
            cardShowTags = profile.showTags,
            cardShowAuthor = profile.showAuthor,
            cardShowAuthorAvatar = profile.showAuthorAvatar,
            cardShowBookmarks = profile.showBookmarks,
            cardShowBadges = profile.showBadges,
            cardShowQuickDownload = profile.showQuickDownload,
        ),
    )
}
