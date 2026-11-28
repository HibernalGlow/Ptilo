package org.ptilo.core.domain.source

import kotlinx.coroutines.flow.Flow
import org.ptilo.core.contracts.MediaKey
import org.ptilo.core.domain.currentTimeMillis

data class MultiSourceKeepEntry(
    val key: MediaKey,
    val title: String = "",
    val previewUrl: String = "",
    val createdAt: Long = currentTimeMillis()
)

/**
 * 跨图源本地「留存（Keep）」仓储契约：
 * - 以复合主键 `(sourceId, nativeId)` 存储任意图源作品的留存状态；
 * - 当 `sourceId == "pixiv"` 时，Room 实现会自动与历史 `ptilo_keeps` 表保持双向兼容。
 */
interface MultiSourceKeepRepository {
    fun addKeep(
        key: MediaKey,
        title: String = "",
        previewUrl: String = "",
        createdAt: Long = currentTimeMillis()
    ): Boolean

    fun removeKeep(key: MediaKey): Boolean

    fun toggleKeep(
        key: MediaKey,
        title: String = "",
        previewUrl: String = "",
        createdAt: Long = currentTimeMillis()
    ): Boolean

    fun isKept(key: MediaKey): Boolean

    fun getKeptKeys(keys: Collection<MediaKey>): Set<MediaKey>

    fun listKeeps(
        sourceId: String? = null,
        limit: Int = 100,
        offset: Int = 0,
        ascending: Boolean = false
    ): List<MultiSourceKeepEntry>

    fun countKeeps(sourceId: String? = null): Int

    fun observeKeptKeys(sourceId: String? = null): Flow<Set<MediaKey>>
}
