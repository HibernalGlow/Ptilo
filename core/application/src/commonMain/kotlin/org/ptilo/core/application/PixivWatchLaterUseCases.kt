package org.ptilo.core.application

import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.PtiloMeta
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.core.contracts.WatchLaterEntryDto
import org.ptilo.core.domain.WatchLaterEntry
import org.ptilo.core.domain.currentTimeMillis

/**
 * 稍后再看（Watch Later）本地队列 Use Cases。
 */
fun PixivUseCases.addWatchLater(
    workId: Long,
    workType: String = "illust",
    title: String = "",
    authorName: String = "",
    coverUrl: String = ""
): PtiloResponse<Map<String, String>> {
    if (workId <= 0L) {
        return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "无效的作品 ID: $workId")
    }
    val repo = watchLaterRepository
        ?: return PtiloResponse.failure(ErrorCode.INTERNAL_ERROR, "WatchLaterRepository 未配置")

    repo.addWatchLater(
        WatchLaterEntry(
            workId = workId,
            workType = workType,
            title = title.trim(),
            authorName = authorName.trim(),
            coverUrl = coverUrl.trim(),
            addedAt = currentTimeMillis()
        )
    )

    return PtiloResponse.success(
        data = mapOf(
            "workId" to workId.toString(),
            "workType" to workType,
            "status" to "added"
        ),
        meta = PtiloMeta(command = "watch_later.add")
    )
}

fun PixivUseCases.removeWatchLater(
    workId: Long,
    workType: String = "illust"
): PtiloResponse<Map<String, String>> {
    val repo = watchLaterRepository
        ?: return PtiloResponse.failure(ErrorCode.INTERNAL_ERROR, "WatchLaterRepository 未配置")

    val removed = repo.removeWatchLater(workId, workType)
    return PtiloResponse.success(
        data = mapOf(
            "workId" to workId.toString(),
            "workType" to workType,
            "status" to if (removed) "removed" else "not_found"
        ),
        meta = PtiloMeta(command = "watch_later.remove")
    )
}

fun PixivUseCases.listWatchLater(
    limit: Int = 100,
    offset: Int = 0
): PtiloResponse<List<WatchLaterEntryDto>> {
    val repo = watchLaterRepository
        ?: return PtiloResponse.failure(ErrorCode.INTERNAL_ERROR, "WatchLaterRepository 未配置")

    val list = repo.listWatchLater(limit, offset).map {
        WatchLaterEntryDto(
            workId = it.workId,
            workType = it.workType,
            title = it.title,
            authorName = it.authorName,
            coverUrl = it.coverUrl,
            addedAt = it.addedAt
        )
    }
    return PtiloResponse.success(data = list, meta = PtiloMeta(command = "watch_later.list"))
}

fun PixivUseCases.isWatchLater(
    workId: Long,
    workType: String = "illust"
): PtiloResponse<Boolean> {
    val repo = watchLaterRepository ?: return PtiloResponse.success(false)
    return PtiloResponse.success(
        data = repo.isWatchLater(workId, workType),
        meta = PtiloMeta(command = "watch_later.check")
    )
}

fun PixivUseCases.clearWatchLater(): PtiloResponse<Map<String, String>> {
    val repo = watchLaterRepository
        ?: return PtiloResponse.failure(ErrorCode.INTERNAL_ERROR, "WatchLaterRepository 未配置")
    repo.clearAll()
    return PtiloResponse.success(data = mapOf("status" to "cleared"), meta = PtiloMeta(command = "watch_later.clear"))
}
