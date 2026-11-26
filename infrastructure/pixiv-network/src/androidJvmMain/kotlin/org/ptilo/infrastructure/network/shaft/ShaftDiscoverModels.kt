package org.ptilo.infrastructure.network.shaft

import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.contracts.UserSummaryDto

data class ShaftWorkPage(
    val items: List<IllustSummaryDto> = emptyList(),
    val nextUrl: String? = null,
    val complete: Boolean = true,
    val error: String? = null
)

data class ShaftNovelPage(
    val items: List<NovelSummaryDto> = emptyList(),
    val nextUrl: String? = null,
    val complete: Boolean = true,
    val error: String? = null
)

data class ShaftArtistRankItem(
    val user: UserSummaryDto,
    val previews: List<IllustSummaryDto> = emptyList(),
    val totalBookmarks: Long = 0L,
    val workCount: Int = 0,
    val followCount: Int = 0
)

data class ShaftArtistRankPage(
    val items: List<ShaftArtistRankItem> = emptyList(),
    val nextUrl: String? = null,
    val error: String? = null
)

data class ShaftSeriesRankItem(
    val type: String,
    val seriesId: Long,
    val title: String,
    val workCount: Int,
    val totalBookmarks: Int,
    val userId: Long,
    val userName: String,
    val userAvatarUrl: String,
    val coverUrl: String,
    val rank: Int
)

data class ShaftSeriesRankPage(
    val items: List<ShaftSeriesRankItem> = emptyList(),
    val nextUrl: String? = null,
    val complete: Boolean = true,
    val error: String? = null
)

data class ShaftYearBucket(
    val year: String,
    val count: Int
)

data class ShaftMonthBucket(
    val month: String,
    val count: Int
)

data class ShaftTagBucket(
    val tag: String,
    val translated: String? = null,
    val count: Int = 0
) {
    val displayName: String
        get() = translated?.takeIf { it.isNotBlank() } ?: tag
}
