package org.ptilo.core.domain

data class BookmarkSettings(
    val privateStar: Boolean = false,
    val privateFollow: Boolean = false,
    val showPixivDialog: Boolean = true,
    val showLikeButton: Boolean = true,
    val likeHapticEnable: Boolean = true,
    val showIllustCardBookmarkButton: Boolean = true,
    val hideStarButtonAtMyCollection: Boolean = false,
    val starWithTagSelectAll: Boolean = false,
    val filterComment: Boolean = false,
    val showRelatedWhenStar: Boolean = true,
    val autoFollowAfterStar: Boolean = false,
    val autoDownloadAfterStar: Boolean = false,
    val pinnedAuthors: List<PinnedAuthor> = emptyList(),
)
