package org.ptilo.core.application

import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.MarkedNovelDto
import org.ptilo.core.contracts.NovelMarkerDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.contracts.PagedResult
import org.ptilo.core.contracts.ParsedNovelChapterDto
import org.ptilo.core.contracts.ParsedNovelDocumentDto
import org.ptilo.core.contracts.PtiloMeta
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.domain.NovelTextParser
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.core.domain.defaultPlatformFileSystem
import org.ptilo.core.domain.toWorkTagDetails

/**
 * 社交（关注画师列表、公开/非公开关注）与小说书签（Markers）同步、本地 TXT 解析 Use Cases。
 */
suspend fun PixivUseCases.getFollowingUsers(
    userId: Long? = null,
    restrict: String = "public",
    limit: Int = 30,
    offset: Int = 0,
    cursor: String? = null
): PtiloResponse<PagedResult<UserSummaryDto>> {
    val start = currentTimeMillis()
    val active = accountRepository.getActiveAccount()
    val targetUserId = userId ?: active?.userId
        ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "查看关注列表需要先登录 Pixiv 账号或提供用户 ID")

    val settings = settingsRepository.load()
    return runCatching {
        val paged = pixivGateway.getUserFollowing(settings, targetUserId, restrict, offset, cursor)
        val items = paged.items.take(limit).map { user ->
            UserSummaryDto(
                id = user.id,
                name = user.name,
                account = user.account,
                avatarUrl = user.avatarUrl,
                isFollowed = user.isFollowed
            )
        }
        PtiloResponse.success(
            data = PagedResult(items = items, nextCursor = paged.nextCursor),
            meta = PtiloMeta(
                command = "user.following",
                durationMs = currentTimeMillis() - start,
                activeUserId = active?.userId
            )
        )
    }.getOrElse { err ->
        PtiloResponse.failure(
            code = ErrorCode.NETWORK_ERROR,
            message = err.message ?: "获取关注列表失败",
            retryable = true,
            meta = PtiloMeta(command = "user.following", durationMs = currentTimeMillis() - start)
        )
    }
}

suspend fun PixivUseCases.getNovelMarkers(
    limit: Int = 30,
    cursor: String? = null
): PtiloResponse<PagedResult<MarkedNovelDto>> {
    val start = currentTimeMillis()
    val active = accountRepository.getActiveAccount()
        ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "获取小说书签需要先登录 Pixiv 账号")

    val settings = settingsRepository.load()
    return runCatching {
        val paged = pixivGateway.getNovelMarkers(settings, cursor)
        val items = paged.items.take(limit).map { item ->
            val novel = item.novel
            MarkedNovelDto(
                novel = NovelSummaryDto(
                    id = novel.id,
                    title = novel.title,
                    authorId = novel.user.id,
                    authorName = novel.user.name,
                    textLength = novel.textLength,
                    totalBookmarks = novel.totalBookmarks,
                    isBookmarked = novel.isBookmarked,
                    seriesId = novel.seriesId,
                    seriesTitle = novel.seriesTitle,
                    tags = novel.tags.map { it.translatedName ?: it.name }.filter { it.isNotBlank() },
                    authorAvatarUrl = novel.user.avatarUrl,
                    tagDetails = novel.tags.toWorkTagDetails()
                ),
                marker = NovelMarkerDto(
                    novelId = item.marker.novelId,
                    page = item.marker.page,
                    isCancelled = item.marker.isCancelled
                )
            )
        }
        PtiloResponse.success(
            data = PagedResult(items = items, nextCursor = paged.nextCursor),
            meta = PtiloMeta(
                command = "novel.markers.list",
                durationMs = currentTimeMillis() - start,
                activeUserId = active.userId
            )
        )
    }.getOrElse { err ->
        PtiloResponse.failure(
            code = ErrorCode.NETWORK_ERROR,
            message = err.message ?: "获取小说书签失败",
            retryable = true,
            meta = PtiloMeta(command = "novel.markers.list", durationMs = currentTimeMillis() - start)
        )
    }
}

suspend fun PixivUseCases.addNovelMarker(novelId: Long, page: Int): PtiloResponse<Map<String, String>> {
    val active = accountRepository.getActiveAccount()
        ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "添加小说书签需要先登录 Pixiv 账号")

    val settings = settingsRepository.load()
    return runCatching {
        pixivGateway.addNovelMarker(settings, novelId, page)
        PtiloResponse.success(
            data = mapOf("novelId" to novelId.toString(), "page" to page.toString(), "status" to "marked"),
            meta = PtiloMeta(command = "novel.markers.add", activeUserId = active.userId)
        )
    }.getOrElse { err ->
        PtiloResponse.failure(
            code = ErrorCode.NETWORK_ERROR,
            message = err.message ?: "添加小说书签失败",
            retryable = true
        )
    }
}

suspend fun PixivUseCases.removeNovelMarker(novelId: Long): PtiloResponse<Map<String, String>> {
    val active = accountRepository.getActiveAccount()
        ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "删除小说书签需要先登录 Pixiv 账号")

    val settings = settingsRepository.load()
    return runCatching {
        pixivGateway.deleteNovelMarker(settings, novelId)
        PtiloResponse.success(
            data = mapOf("novelId" to novelId.toString(), "status" to "deleted"),
            meta = PtiloMeta(command = "novel.markers.delete", activeUserId = active.userId)
        )
    }.getOrElse { err ->
        PtiloResponse.failure(
            code = ErrorCode.NETWORK_ERROR,
            message = err.message ?: "删除小说书签失败",
            retryable = true
        )
    }
}

fun PixivUseCases.parseNovelText(
    text: String,
    title: String = "",
    author: String = ""
): PtiloResponse<ParsedNovelDocumentDto> {
    if (text.isBlank()) {
        return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "待解析的小说文本不能为空")
    }
    val doc = NovelTextParser.parseText(text, title = title, author = author)
    val dto = ParsedNovelDocumentDto(
        title = doc.title,
        author = doc.author,
        chapters = doc.chapters.map { ParsedNovelChapterDto(it.title, it.text, it.pageIndex) },
        rawText = doc.rawText,
        plainText = doc.plainText
    )
    return PtiloResponse.success(data = dto, meta = PtiloMeta(command = "novel.parse_text"))
}

fun PixivUseCases.parseLocalNovelFile(filePath: String): PtiloResponse<ParsedNovelDocumentDto> {
    val fs = defaultPlatformFileSystem()
    if (!fs.exists(filePath)) {
        return PtiloResponse.failure(ErrorCode.NOT_FOUND, "本地小说文件不存在: $filePath")
    }
    return runCatching {
        val doc = NovelTextParser.parseFilePath(filePath, fileSystem = fs)
        val dto = ParsedNovelDocumentDto(
            title = doc.title,
            author = doc.author,
            chapters = doc.chapters.map { ParsedNovelChapterDto(it.title, it.text, it.pageIndex) },
            rawText = doc.rawText,
            plainText = doc.plainText
        )
        PtiloResponse.success(data = dto, meta = PtiloMeta(command = "novel.parse_file"))
    }.getOrElse { err ->
        PtiloResponse.failure(ErrorCode.IO_ERROR, err.message ?: "解析本地小说文件失败")
    }
}
