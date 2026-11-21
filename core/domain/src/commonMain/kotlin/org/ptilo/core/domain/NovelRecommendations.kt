package org.ptilo.core.domain

data class NovelRecommendations(
    val page: PagedItems<PixivNovel>,
    val rankingPreview: List<PixivNovel> = emptyList()
)
