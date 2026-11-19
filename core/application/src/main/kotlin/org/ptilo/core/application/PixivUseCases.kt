package org.ptilo.core.application

import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.FileOutputInfo
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelReadDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.contracts.PagedResult
import org.ptilo.core.contracts.PtiloMeta
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.AiFilterMode
import org.ptilo.core.domain.BrowseHistoryEntry
import org.ptilo.core.domain.HistoryRepository
import org.ptilo.core.domain.PixivGateway
import org.ptilo.core.domain.PixivIllust
import org.ptilo.core.domain.PixivNovel
import org.ptilo.core.domain.PixivUser
import org.ptilo.core.domain.R18FilterMode
import org.ptilo.core.domain.SearchSizeFilter
import org.ptilo.core.domain.SearchSortType
import org.ptilo.core.domain.SettingsRepository
import java.io.File

class PixivUseCases(
    private val pixivGateway: PixivGateway,
    private val accountRepository: AccountRepository,
    private val settingsRepository: SettingsRepository,
    private val historyRepository: HistoryRepository
) {
    suspend fun getHomeFeed(mode: String = "day", limit: Int = 30, cursor: String? = null): PtiloResponse<PagedResult<IllustSummaryDto>> {
        val start = System.currentTimeMillis()
        val settings = settingsRepository.load()
        val active = accountRepository.getActiveAccount()
        return runCatching {
            val paged = when {
                active == null -> pixivGateway.getWalkthroughIllusts(settings)
                mode == "recommended" -> pixivGateway.getRecommendedIllusts(settings, cursor)
                else -> pixivGateway.getIllustRanking(settings, mode = mode, cursor = cursor)
            }
            val items = paged.items.take(limit).map { it.toSummaryDto() }
            PtiloResponse.success(
                data = PagedResult(items = items, nextCursor = paged.nextCursor),
                meta = PtiloMeta(
                    command = "feed.home",
                    durationMs = System.currentTimeMillis() - start,
                    activeUserId = active?.userId
                )
            )
        }.getOrElse { err ->
            PtiloResponse.failure(
                code = ErrorCode.NETWORK_ERROR,
                message = err.message ?: "获取首页列表失败",
                retryable = true,
                meta = PtiloMeta(command = "feed.home", durationMs = System.currentTimeMillis() - start)
            )
        }
    }

    suspend fun searchIllustrations(
        query: String,
        sort: SearchSortType? = null,
        aiFilter: AiFilterMode? = null,
        r18Filter: R18FilterMode? = null,
        sizeFilter: SearchSizeFilter? = null,
        limit: Int = 20,
        offset: Int = 0,
        cursor: String? = null
    ): PtiloResponse<PagedResult<IllustSummaryDto>> {
        val start = System.currentTimeMillis()
        if (query.isBlank() && cursor.isNullOrBlank()) {
            return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "搜索关键词不能为空")
        }
        val settings = settingsRepository.load()
        val effectiveSort = sort ?: settings.searchSortType
        val effectiveAi = aiFilter ?: settings.aiFilter
        val effectiveR18 = r18Filter ?: settings.r18Filter
        val effectiveSize = sizeFilter ?: settings.searchSizeFilter

        return runCatching {
            val paged = pixivGateway.searchIllusts(settings, query.trim(), effectiveSort, offset, cursor)
            val filtered = paged.items.filter { illust ->
                val aiOk = when (effectiveAi) {
                    AiFilterMode.DO_NOT_FILTER -> true
                    AiFilterMode.HIDE_AI -> !illust.isAi
                    AiFilterMode.SHOW_ONLY_AI -> illust.isAi
                }
                val r18Ok = when (effectiveR18) {
                    R18FilterMode.ALL -> true
                    R18FilterMode.SAFE_ONLY -> !illust.isR18
                    R18FilterMode.R18_ONLY -> illust.isR18
                }
                val sizeOk = when (effectiveSize) {
                    SearchSizeFilter.ALL -> true
                    SearchSizeFilter.LARGE_ONLY -> illust.width >= 2000 || illust.height >= 2000
                    SearchSizeFilter.MEDIUM_OR_ABOVE -> illust.width >= 1000 || illust.height >= 1000
                    SearchSizeFilter.LANDSCAPE -> illust.width > illust.height
                    SearchSizeFilter.PORTRAIT -> illust.height > illust.width
                }
                aiOk && r18Ok && sizeOk
            }.take(limit)

            PtiloResponse.success(
                data = PagedResult(items = filtered.map { it.toSummaryDto() }, nextCursor = paged.nextCursor),
                meta = PtiloMeta(
                    command = "search.illustrations",
                    durationMs = System.currentTimeMillis() - start,
                    activeUserId = accountRepository.getActiveAccount()?.userId
                )
            )
        }.getOrElse { err ->
            PtiloResponse.failure(
                code = ErrorCode.NETWORK_ERROR,
                message = err.message ?: "插画搜索失败",
                retryable = true,
                meta = PtiloMeta(command = "search.illustrations", durationMs = System.currentTimeMillis() - start)
            )
        }
    }

    suspend fun searchNovels(
        query: String,
        sort: SearchSortType? = null,
        limit: Int = 20,
        offset: Int = 0,
        cursor: String? = null
    ): PtiloResponse<PagedResult<NovelSummaryDto>> {
        val start = System.currentTimeMillis()
        if (query.isBlank() && cursor.isNullOrBlank()) {
            return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "搜索关键词不能为空")
        }
        val settings = settingsRepository.load()
        return runCatching {
            val paged = pixivGateway.searchNovels(settings, query.trim(), sort ?: settings.searchSortType, offset, cursor)
            PtiloResponse.success(
                data = PagedResult(items = paged.items.take(limit).map { it.toSummaryDto() }, nextCursor = paged.nextCursor),
                meta = PtiloMeta(
                    command = "search.novels",
                    durationMs = System.currentTimeMillis() - start,
                    activeUserId = accountRepository.getActiveAccount()?.userId
                )
            )
        }.getOrElse { err ->
            PtiloResponse.failure(
                code = ErrorCode.NETWORK_ERROR,
                message = err.message ?: "小说搜索失败",
                retryable = true,
                meta = PtiloMeta(command = "search.novels", durationMs = System.currentTimeMillis() - start)
            )
        }
    }

    suspend fun searchUsers(query: String, limit: Int = 20, offset: Int = 0): PtiloResponse<PagedResult<UserSummaryDto>> {
        val start = System.currentTimeMillis()
        if (query.isBlank()) {
            return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "画师关键词不能为空")
        }
        val settings = settingsRepository.load()
        return runCatching {
            val paged = pixivGateway.searchUsers(settings, query.trim(), offset)
            PtiloResponse.success(
                data = PagedResult(items = paged.items.take(limit).map { it.toSummaryDto() }, nextCursor = paged.nextCursor),
                meta = PtiloMeta(
                    command = "search.users",
                    durationMs = System.currentTimeMillis() - start,
                    activeUserId = accountRepository.getActiveAccount()?.userId
                )
            )
        }.getOrElse { err ->
            PtiloResponse.failure(
                code = ErrorCode.NETWORK_ERROR,
                message = err.message ?: "画师搜索失败",
                retryable = true,
                meta = PtiloMeta(command = "search.users", durationMs = System.currentTimeMillis() - start)
            )
        }
    }

    suspend fun getIllustrationInfo(illustId: Long): PtiloResponse<IllustSummaryDto> {
        val start = System.currentTimeMillis()
        val settings = settingsRepository.load()
        return runCatching {
            val illust = pixivGateway.getIllustDetail(settings, illustId)
            historyRepository.recordVisit(
                BrowseHistoryEntry(
                    workId = illust.id,
                    title = illust.title,
                    authorId = illust.user.id,
                    authorName = illust.user.name,
                    coverUrl = illust.previewUrl,
                    workType = illust.type
                )
            )
            PtiloResponse.success(
                data = illust.toSummaryDto(),
                meta = PtiloMeta(
                    command = "illustration.info",
                    durationMs = System.currentTimeMillis() - start,
                    activeUserId = accountRepository.getActiveAccount()?.userId
                )
            )
        }.getOrElse { err ->
            PtiloResponse.failure(
                code = ErrorCode.NETWORK_ERROR,
                message = err.message ?: "获取作品详情失败",
                retryable = true,
                meta = PtiloMeta(command = "illustration.info", durationMs = System.currentTimeMillis() - start)
            )
        }
    }

    suspend fun listBookmarks(limit: Int = 20): PtiloResponse<PagedResult<IllustSummaryDto>> {
        val active = accountRepository.getActiveAccount()
            ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "查看收藏需要先登录 Pixiv 账号")
        val settings = settingsRepository.load()
        return runCatching {
            val paged = pixivGateway.getUserBookmarkIllusts(settings, active.userId)
            PtiloResponse.success(
                data = PagedResult(items = paged.items.take(limit).map { it.toSummaryDto() }, nextCursor = paged.nextCursor),
                meta = PtiloMeta(command = "bookmarks.list", activeUserId = active.userId)
            )
        }.getOrElse { err ->
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取收藏列表失败", retryable = true)
        }
    }

    suspend fun addBookmark(illustId: Long, restrict: String = "public"): PtiloResponse<Map<String, String>> {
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

    suspend fun removeBookmark(illustId: Long): PtiloResponse<Map<String, String>> {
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

    suspend fun readNovel(novelId: Long): PtiloResponse<NovelReadDto> {
        val settings = settingsRepository.load()
        return runCatching {
            val content = pixivGateway.getNovelContent(settings, novelId)
            historyRepository.recordVisit(
                BrowseHistoryEntry(
                    workId = novelId,
                    title = content.title,
                    authorId = 0L,
                    authorName = content.authorName,
                    coverUrl = "",
                    workType = "novel"
                )
            )
            PtiloResponse.success(
                data = NovelReadDto(
                    id = content.novelId,
                    title = content.title,
                    authorName = content.authorName,
                    text = content.text,
                    prevNovelId = content.prevNovelId,
                    nextNovelId = content.nextNovelId
                ),
                meta = PtiloMeta(command = "novel.read", activeUserId = accountRepository.getActiveAccount()?.userId)
            )
        }.getOrElse { err ->
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "读取小说失败", retryable = true)
        }
    }

    suspend fun exportNovel(novelId: Long, format: String = "txt", outputDir: String? = null): PtiloResponse<FileOutputInfo> {
        val readResp = readNovel(novelId)
        val content = readResp.data ?: return PtiloResponse.failure(
            code = readResp.error?.code ?: ErrorCode.NETWORK_ERROR,
            message = readResp.error?.message ?: "无法导出小说"
        )
        val ext = if (format.equals("md", ignoreCase = true)) "md" else "txt"
        val dir = if (!outputDir.isNullOrBlank()) File(outputDir) else File(System.getProperty("user.home"), "Downloads/PtiloNovels")
        dir.mkdirs()
        val safeTitle = content.title.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "novel_$novelId" }
        val file = File(dir, "${novelId}_${safeTitle}.$ext")
        val body = if (ext == "md") {
            "# ${content.title}\n\n> 作者：${content.authorName} (ID: ${content.id})\n\n${content.text}\n"
        } else {
            "标题：${content.title}\n作者：${content.authorName}\nID：${content.id}\n\n${content.text}\n"
        }
        file.writeText(body, Charsets.UTF_8)
        return PtiloResponse.success(
            data = FileOutputInfo(path = file.absolutePath, format = ext, sizeBytes = file.length()),
            meta = PtiloMeta(command = "novel.export")
        )
    }

    private fun PixivIllust.toSummaryDto() = IllustSummaryDto(
        id = id,
        title = title,
        authorId = user.id,
        authorName = user.name,
        width = width,
        height = height,
        pageCount = pageCount,
        totalBookmarks = totalBookmarks,
        totalViews = totalViews,
        isBookmarked = isBookmarked,
        isAi = isAi,
        isR18 = isR18,
        tags = tags.map { it.translatedName ?: it.name }.filter { it.isNotBlank() },
        previewUrl = previewUrl
    )

    private fun PixivNovel.toSummaryDto() = NovelSummaryDto(
        id = id,
        title = title,
        authorId = user.id,
        authorName = user.name,
        textLength = textLength,
        totalBookmarks = totalBookmarks,
        isBookmarked = isBookmarked,
        seriesId = seriesId,
        seriesTitle = seriesTitle,
        tags = tags.map { it.translatedName ?: it.name }.filter { it.isNotBlank() }
    )

    private fun PixivUser.toSummaryDto() = UserSummaryDto(
        id = id,
        name = name,
        account = account,
        avatarUrl = avatarUrl,
        isFollowed = isFollowed
    )
}
