package org.ptilo.core.application

import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import org.ptilo.core.contracts.BookmarkTagDto
import org.ptilo.core.contracts.BookmarkTagMigrationResultDto
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.contracts.PagedResult
import org.ptilo.core.contracts.PtiloMeta
import org.ptilo.core.contracts.PtiloResponse
import kotlin.coroutines.coroutineContext

// 单个 (restrict, workType) 组合最多扫描的页数，防止 next_url 异常导致死循环。
private const val MIGRATION_MAX_PAGES = 500

/** 读取某作品当前已勾选的收藏标签（网络层已实现，此处补上 Application 调用链）。 */
suspend fun PixivUseCases.getWorkBookmarkTags(illustId: Long): PtiloResponse<List<BookmarkTagDto>> {
    val settings = settingsRepository.load()
    return runCatching {
        PtiloResponse.success(
            pixivGateway.getIllustBookmarkDetailTags(settings, illustId),
            meta = PtiloMeta(command = "bookmarks.tags.work", activeUserId = accountRepository.getActiveAccount()?.userId)
        )
    }.getOrElse { err ->
        PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取作品收藏标签失败", retryable = true)
    }
}

/** 按收藏标签分页浏览插画收藏。 */
suspend fun PixivUseCases.listBookmarksByTag(
    tag: String,
    restrict: String? = null,
    limit: Int = 30,
    cursor: String? = null
): PtiloResponse<PagedResult<IllustSummaryDto>> {
    if (tag.isBlank()) return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "收藏标签不能为空")
    return listOfficialIllustBookmarks(restrict, tag, limit, cursor)
}

/** List one Pixiv shelf; blank tag means the whole shelf. */
suspend fun PixivUseCases.listOfficialIllustBookmarks(
    restrict: String? = null,
    tag: String = "",
    limit: Int = 30,
    cursor: String? = null
): PtiloResponse<PagedResult<IllustSummaryDto>> {
    val active = accountRepository.getActiveAccount()
        ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "按标签查看收藏需要先登录 Pixiv 账号")
    val settings = settingsRepository.load()
    val effectiveRestrict = restrict ?: defaultBookmarkRestrict(settings)
    return runCatching {
        val paged = pixivGateway.getUserBookmarkIllustsByTag(settings, active.userId, effectiveRestrict, tag.trim(), cursor)
        PtiloResponse.success(
            data = PagedResult(items = paged.items.take(limit).map { it.toSummaryDto() }, nextCursor = paged.nextCursor),
            meta = PtiloMeta(command = "bookmarks.list_by_tag", activeUserId = active.userId)
        )
    }.getOrElse { err ->
        PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "按标签获取收藏失败", retryable = true)
    }
}

/** 按收藏标签分页浏览小说收藏。 */
suspend fun PixivUseCases.listNovelBookmarksByTag(
    tag: String,
    restrict: String? = null,
    limit: Int = 30,
    cursor: String? = null
): PtiloResponse<PagedResult<NovelSummaryDto>> {
    if (tag.isBlank()) return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "收藏标签不能为空")
    return listOfficialNovelBookmarks(restrict, tag, limit, cursor)
}

/** List one Pixiv shelf; blank tag means the whole shelf. */
suspend fun PixivUseCases.listOfficialNovelBookmarks(
    restrict: String? = null,
    tag: String = "",
    limit: Int = 30,
    cursor: String? = null
): PtiloResponse<PagedResult<NovelSummaryDto>> {
    val active = accountRepository.getActiveAccount()
        ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "按标签查看小说收藏需要先登录 Pixiv 账号")
    val settings = settingsRepository.load()
    val effectiveRestrict = restrict ?: defaultBookmarkRestrict(settings)
    return runCatching {
        val paged = pixivGateway.getUserBookmarkNovelsByTag(settings, active.userId, effectiveRestrict, tag.trim(), cursor)
        PtiloResponse.success(
            data = PagedResult(items = paged.items.take(limit).map { it.toSummaryDto() }, nextCursor = paged.nextCursor),
            meta = PtiloMeta(command = "novel.bookmarks.list_by_tag", activeUserId = active.userId)
        )
    }.getOrElse { err ->
        PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "按标签获取小说收藏失败", retryable = true)
    }
}

/**
 * 覆盖式迁移收藏标签：枚举该标签下全部作品，逐条读取当前标签后重新提交。
 *
 * - `newTag == null` 为删除：从每个作品的标签中移除原标签；最后一个作品移除后标签自然消失。
 * - `newTag != null` 为重命名：把每个作品上的原标签替换为新标签，其余标签原样保留。
 * - 官方 App API 没有标签实体端点，故只能逐条覆盖；写入是幂等的，失败可安全重试。
 *
 * @param restrict 为 null 时依次处理 public 与 private（两者标签可能独立）；workType 为 all 时插画与小说都处理。
 * @param requestDelayMs 每次成功写入后的节流间隔，UI/CLI 可传入以控制请求速率，测试默认 0。
 */
suspend fun PixivUseCases.migrateBookmarkTag(
    tag: String,
    newTag: String? = null,
    restrict: String? = null,
    workType: String = "all",
    requestDelayMs: Long = 0L,
    onProgress: (scanned: Int, updated: Int, failed: Int) -> Unit = { _, _, _ -> },
    isCancelled: () -> Boolean = { false }
): PtiloResponse<BookmarkTagMigrationResultDto> {
    val trimmed = tag.trim()
    if (trimmed.isEmpty()) {
        return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "要迁移的收藏标签不能为空")
    }
    val replacement = newTag?.trim()?.takeIf { it.isNotEmpty() }
    if (newTag != null && (replacement == null || replacement == trimmed)) {
        return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "新标签不能为空且必须与原标签不同")
    }
    val operation = if (replacement == null) "delete" else "rename"
    val active = accountRepository.getActiveAccount()
        ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "管理收藏标签需要先登录 Pixiv 账号")
    val settings = settingsRepository.load()
    val scopes = if (restrict.isNullOrBlank()) listOf("public", "private") else listOf(restrict)
    val types = when (workType) {
        "illust" -> listOf("illust")
        "novel" -> listOf("novel")
        else -> listOf("illust", "novel")
    }

    var scanned = 0
    var updated = 0
    var failed = 0
    var cancelled = false
    val failures = mutableListOf<String>()

    for (scope in scopes) {
        for (type in types) {
            if (cancelled || isCancelled()) {
                cancelled = true
                break
            }
            val workIds = mutableListOf<Long>()
            var cursor: String? = null
            var pages = 0
            while (pages < MIGRATION_MAX_PAGES) {
                pages++
                val next = try {
                    if (type == "illust") {
                        val page = pixivGateway.getUserBookmarkIllustsByTag(settings, active.userId, scope, trimmed, cursor)
                        workIds += page.items.map { it.id }
                        page.nextCursor
                    } else {
                        val page = pixivGateway.getUserBookmarkNovelsByTag(settings, active.userId, scope, trimmed, cursor)
                        workIds += page.items.map { it.id }
                        page.nextCursor
                    }
                } catch (err: Throwable) {
                    failures += "$type/$scope:list:${err.message ?: "unknown"}"
                    failed++
                    break
                }
                if (next.isNullOrBlank() || next == cursor) break
                cursor = next
            }

            for (id in workIds) {
                coroutineContext.ensureActive()
                if (cancelled || isCancelled()) {
                    cancelled = true
                    break
                }
                scanned++
                val current = try {
                    if (type == "illust") {
                        pixivGateway.getIllustBookmarkDetailTags(settings, id)
                    } else {
                        pixivGateway.getNovelBookmarkDetailTags(settings, id)
                    }
                } catch (err: Throwable) {
                    failures += "$type:$id:read:${err.message ?: "unknown"}"
                    failed++
                    onProgress(scanned, updated, failed)
                    continue
                }
                if (current.none { it.name == trimmed }) {
                    onProgress(scanned, updated, failed)
                    continue
                }
                val nextTags = current.mapNotNull { tagDto ->
                    when (tagDto.name) {
                        trimmed -> replacement
                        else -> tagDto.name
                    }
                }.distinct().filter { it.isNotBlank() }

                val written = try {
                    if (type == "illust") {
                        pixivGateway.addIllustBookmarkWithTags(settings, id, scope, nextTags)
                    } else {
                        pixivGateway.addNovelBookmarkWithTags(settings, id, scope, nextTags)
                    }
                    true
                } catch (err: Throwable) {
                    failures += "$type:$id:write:${err.message ?: "unknown"}"
                    failed++
                    false
                }
                if (written) {
                    updated++
                    if (requestDelayMs > 0) delay(requestDelayMs)
                }
                onProgress(scanned, updated, failed)
            }
            if (cancelled) break
        }
        if (cancelled) break
    }
    onProgress(scanned, updated, failed)

    return PtiloResponse.success(
        data = BookmarkTagMigrationResultDto(
            tag = trimmed,
            operation = operation,
            newTag = replacement,
            restrict = restrict ?: "all",
            workType = workType,
            scanned = scanned,
            updated = updated,
            failed = failed,
            failures = failures.take(20),
            cancelled = cancelled
        ),
        meta = PtiloMeta(command = "bookmarks.tag.migrate", activeUserId = active.userId)
    )
}
