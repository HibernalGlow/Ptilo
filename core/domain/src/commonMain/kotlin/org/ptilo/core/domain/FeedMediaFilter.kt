package org.ptilo.core.domain

enum class FeedMediaFilter { ALL, PICTURES, NOVELS }

enum class FeedMediaSurface(val key: String, val defaultFilter: FeedMediaFilter = FeedMediaFilter.ALL) {
    FOLLOWING("following"),
    RECOMMENDATIONS("recommendations"),
    LIBRARY("library"),
    RANKING("ranking", FeedMediaFilter.PICTURES);

    fun accepts(filter: FeedMediaFilter): Boolean = this != RANKING || filter != FeedMediaFilter.ALL
}

interface FeedMediaFilterRepository {
    fun load(surface: FeedMediaSurface): FeedMediaFilter
    fun save(surface: FeedMediaSurface, filter: FeedMediaFilter)
}
