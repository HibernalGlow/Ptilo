package org.ptilo.infrastructure.sync

import kotlinx.serialization.Serializable

/** A deletion is retained so an offline device cannot resurrect an old favorite. */
@Serializable
data class SyncedFavoriteTag(val key: String, val name: String, val updatedAt: Long, val deleted: Boolean = false)

fun mergeFavoriteTags(local: List<SyncedFavoriteTag>?, remote: List<SyncedFavoriteTag>?): List<SyncedFavoriteTag>? {
    if (local == null && remote == null) return null
    return (local.orEmpty() + remote.orEmpty()).groupBy { it.key }.values.map { group ->
        group.maxWith(compareBy<SyncedFavoriteTag>({ it.updatedAt }, { it.deleted }, { it.name }))
    }.sortedBy { it.key }
}

interface FavoriteTagSyncStore {
    suspend fun capture(): List<SyncedFavoriteTag>
    suspend fun merge(remote: List<SyncedFavoriteTag>)
}
