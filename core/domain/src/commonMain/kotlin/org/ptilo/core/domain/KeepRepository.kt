package org.ptilo.core.domain

import kotlinx.coroutines.flow.Flow

data class KeepEntry(
    val artworkId: Long,
    val createdAt: Long = currentTimeMillis()
)

/**
 * 本地「留存（Keep）」仓储契约：
 * - 仅存储稳定的 Pixiv `artworkId` 与加入时间 `createdAt`，不复制作品元数据
 * - 与 Pixiv 官方收藏、稍后再看完全独立
 */
interface KeepRepository {
    /**
     * 幂等加入留存。
     * @return 若为新加入返回 true；若已在留存中则保留原有 createdAt 并返回 false。
     */
    fun addKeep(artworkId: Long, createdAt: Long = currentTimeMillis()): Boolean

    /**
     * 取消留存。
     * @return 若存在并成功移除返回 true；否则返回 false。
     */
    fun removeKeep(artworkId: Long): Boolean

    /**
     * 切换留存状态。
     * @return 切换后的最终状态（true = 已留存，false = 未留存）。
     */
    fun toggleKeep(artworkId: Long, createdAt: Long = currentTimeMillis()): Boolean

    fun isKept(artworkId: Long): Boolean

    /** 批量查询已留存的作品 ID，避免作品列表 N+1 查询。 */
    fun getKeptArtworkIds(artworkIds: Collection<Long>): Set<Long>

    /** 分页获取留存记录，默认按加入时间倒序。 */
    fun listKeeps(limit: Int = 100, offset: Int = 0, ascending: Boolean = false): List<KeepEntry>

    fun countKeeps(): Int

    /** 响应式观察已留存作品 ID 集合。 */
    fun observeKeptArtworkIds(): Flow<Set<Long>>
}
