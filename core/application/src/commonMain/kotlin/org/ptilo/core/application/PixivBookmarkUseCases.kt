package org.ptilo.core.application

import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.PagedResult
import org.ptilo.core.contracts.PtiloMeta
import org.ptilo.core.contracts.PtiloResponse

internal suspend fun PixivUseCases.loadBookmarkPage(limit: Int, maxBookmarkId: Long?): PtiloResponse<PagedResult<IllustSummaryDto>> {
    val active = accountRepository.getActiveAccount()
        ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "查看收藏需要先登录 Pixiv 账号")
    val settings = settingsRepository.load()
    return runCatching {
        val paged = pixivGateway.getUserBookmarkIllusts(settings, active.userId, maxBookmarkId)
        PtiloResponse.success(
            data = PagedResult(items = paged.items.take(limit).map { it.toSummaryDto() }, nextCursor = paged.nextCursor),
            meta = PtiloMeta(command = "bookmarks.list", activeUserId = active.userId)
        )
    }.getOrElse { err ->
        PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取收藏列表失败", retryable = true)
    }
}

internal suspend fun PixivUseCases.addWorkBookmark(illustId: Long, restrict: String): PtiloResponse<Map<String, String>> {
    val active = accountRepository.getActiveAccount()
        ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "添加收藏需要先登录 Pixiv 账号")
    val settings = settingsRepository.load()
    return runCatching {
        pixivGateway.addIllustBookmark(settings, illustId, restrict)
        PtiloResponse.success(
            data = mapOf("illustId" to illustId.toString(), "status" to "bookmarked"),
            meta = PtiloMeta(command = "bookmarks.add", activeUserId = active.userId)
        )
    }.getOrElse { err ->
        PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "添加收藏失败", retryable = true)
    }
}

internal suspend fun PixivUseCases.removeWorkBookmark(illustId: Long): PtiloResponse<Map<String, String>> {
    val active = accountRepository.getActiveAccount()
        ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "取消收藏需要先登录 Pixiv 账号")
    val settings = settingsRepository.load()
    return runCatching {
        pixivGateway.deleteIllustBookmark(settings, illustId)
        PtiloResponse.success(
            data = mapOf("illustId" to illustId.toString(), "status" to "removed"),
            meta = PtiloMeta(command = "bookmarks.remove", activeUserId = active.userId)
        )
    }.getOrElse { err ->
        PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "取消收藏失败", retryable = true)
    }
}

internal suspend fun PixivUseCases.loadUserBookmarks(userId: Long, limit: Int, maxBookmarkId: Long?): PtiloResponse<PagedResult<IllustSummaryDto>> {
    val settings = settingsRepository.load()
    return runCatching {
        val paged = pixivGateway.getUserBookmarkIllusts(settings, userId, maxBookmarkId)
        PtiloResponse.success(
            data = PagedResult(items = paged.items.take(limit).map { it.toSummaryDto() }, nextCursor = paged.nextCursor),
            meta = PtiloMeta(command = "user.bookmarks", activeUserId = accountRepository.getActiveAccount()?.userId)
        )
    }.getOrElse { err ->
        PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取画师收藏失败", retryable = true)
    }
}
