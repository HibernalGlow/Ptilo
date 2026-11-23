package org.ptilo.core.application

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.KeepEntryDto
import org.ptilo.core.contracts.KeepStatusDto
import org.ptilo.core.contracts.PagedResult
import org.ptilo.core.contracts.PtiloMeta
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.core.domain.currentTimeMillis

/**
 * 本地「留存（Keep）」独立业务能力：
 * - 不调用 Pixiv 官方收藏 API，不与稍后再看混淆
 * - 供 GUI、CLI、MCP 共享同一套业务规则与持久化边界
 */
fun PixivUseCases.addToKeep(artworkId: Long): PtiloResponse<KeepStatusDto> {
    if (artworkId <= 0L) {
        return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "无效的作品 ID: $artworkId")
    }
    val repo = keepRepository
        ?: return PtiloResponse.failure(ErrorCode.INTERNAL_ERROR, "KeepRepository 未配置")
    val now = currentTimeMillis()
    repo.addKeep(artworkId, now)
    return PtiloResponse.success(
        data = KeepStatusDto(artworkId = artworkId, kept = true, createdAt = now),
        meta = PtiloMeta(command = "keep.add")
    )
}

fun PixivUseCases.removeFromKeep(artworkId: Long): PtiloResponse<KeepStatusDto> {
    if (artworkId <= 0L) {
        return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "无效的作品 ID: $artworkId")
    }
    val repo = keepRepository
        ?: return PtiloResponse.failure(ErrorCode.INTERNAL_ERROR, "KeepRepository 未配置")
    repo.removeKeep(artworkId)
    return PtiloResponse.success(
        data = KeepStatusDto(artworkId = artworkId, kept = false),
        meta = PtiloMeta(command = "keep.remove")
    )
}

fun PixivUseCases.toggleKeep(artworkId: Long): PtiloResponse<KeepStatusDto> {
    if (artworkId <= 0L) {
        return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "无效的作品 ID: $artworkId")
    }
    val repo = keepRepository
        ?: return PtiloResponse.failure(ErrorCode.INTERNAL_ERROR, "KeepRepository 未配置")
    val now = currentTimeMillis()
    val kept = repo.toggleKeep(artworkId, now)
    return PtiloResponse.success(
        data = KeepStatusDto(artworkId = artworkId, kept = kept, createdAt = if (kept) now else null),
        meta = PtiloMeta(command = "keep.toggle")
    )
}

fun PixivUseCases.isKept(artworkId: Long): PtiloResponse<KeepStatusDto> {
    if (artworkId <= 0L) {
        return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "无效的作品 ID: $artworkId")
    }
    val repo = keepRepository
        ?: return PtiloResponse.success(KeepStatusDto(artworkId = artworkId, kept = false), meta = PtiloMeta(command = "keep.status"))
    val kept = repo.isKept(artworkId)
    return PtiloResponse.success(
        data = KeepStatusDto(artworkId = artworkId, kept = kept),
        meta = PtiloMeta(command = "keep.status")
    )
}

fun PixivUseCases.getKeptStatusBatch(artworkIds: Collection<Long>): PtiloResponse<Set<Long>> {
    val repo = keepRepository
        ?: return PtiloResponse.success(emptySet(), meta = PtiloMeta(command = "keep.batch_status"))
    return PtiloResponse.success(
        data = repo.getKeptArtworkIds(artworkIds),
        meta = PtiloMeta(command = "keep.batch_status")
    )
}

fun PixivUseCases.getKeptArtworks(
    limit: Int = 100,
    offset: Int = 0,
    ascending: Boolean = false
): PtiloResponse<PagedResult<KeepEntryDto>> {
    val repo = keepRepository
        ?: return PtiloResponse.failure(ErrorCode.INTERNAL_ERROR, "KeepRepository 未配置")
    val safeLimit = limit.coerceIn(1, 500)
    val safeOffset = offset.coerceAtLeast(0)
    val entries = repo.listKeeps(limit = safeLimit, offset = safeOffset, ascending = ascending)
        .map { KeepEntryDto(artworkId = it.artworkId, createdAt = it.createdAt) }
    val total = repo.countKeeps()
    val nextCursor = if (safeOffset + entries.size < total) (safeOffset + entries.size).toString() else null
    return PtiloResponse.success(
        data = PagedResult(items = entries, nextCursor = nextCursor),
        meta = PtiloMeta(command = "keep.list")
    )
}

fun PixivUseCases.observeKeepStatus(): Flow<Set<Long>> =
    keepRepository?.observeKeptArtworkIds() ?: emptyFlow()
