package org.ptilo.core.contracts

import kotlinx.serialization.Serializable

@Serializable
enum class RankingEndpointKind {
    PIXIV_OFFICIAL,
    SHAFT_STATISTICS
}

@Serializable
enum class DiscoverRouteKind {
    PIXIV_ILLUST_FEED,
    PIXIV_NOVEL_FEED,
    SHAFT_RANK_ENDPOINT,
    DEDICATED_SCREEN,
    EXTERNAL_UNAVAILABLE
}

@Serializable
data class PixivisionArticleWorkDto(
    val workId: Long,
    val title: String = "",
    val authorId: Long = 0L,
    val authorName: String = "",
    val authorAvatarUrl: String = "",
    val imageUrl: String = "",
    val workUrl: String = "",
    val caption: String = "",
    val illust: IllustSummaryDto? = null
)

@Serializable
data class PixivisionArticleDetailDto(
    val id: Long,
    val title: String,
    val pureTitle: String = title,
    val category: String = "",
    val subcategoryLabel: String = "",
    val publishDate: String = "",
    val thumbnailUrl: String = "",
    val articleUrl: String = "",
    val description: String = "",
    val bodyHtml: String = "",
    val tags: List<String> = emptyList(),
    val works: List<PixivisionArticleWorkDto> = emptyList()
)

@Serializable
data class IllustLikerDto(
    val userId: Long,
    val userName: String,
    val userAccount: String = "",
    val avatarUrl: String = "",
    val isFollowed: Boolean = false,
    val comment: String = ""
)

@Serializable
data class UserWorkTagDto(
    val tag: String,
    val translatedName: String? = null,
    val yomigana: String? = null,
    val count: Int = 0
) {
    val displayName: String get() = translatedName?.takeIf { it.isNotBlank() } ?: tag
}
