package org.ptilo.infrastructure.storage

import org.ptilo.core.domain.FeedMediaFilter
import org.ptilo.core.domain.FeedMediaFilterRepository
import org.ptilo.core.domain.FeedMediaSurface

/** Last-used filters are device-local UI state, separate from exported app settings. */
class StoredFeedMediaFilters(
    private val read: (key: String) -> String?,
    private val write: (key: String, value: String) -> Unit
) : FeedMediaFilterRepository {
    override fun load(surface: FeedMediaSurface): FeedMediaFilter {
        val stored = read(key(surface))
        return FeedMediaFilter.entries.firstOrNull { it.name == stored && surface.accepts(it) }
            ?: surface.defaultFilter
    }

    override fun save(surface: FeedMediaSurface, filter: FeedMediaFilter) {
        if (surface.accepts(filter)) write(key(surface), filter.name)
    }

    private fun key(surface: FeedMediaSurface): String = "feed_media_filter_${surface.key}"
}
