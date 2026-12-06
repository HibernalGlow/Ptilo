package org.ptilo.core.application

import kotlinx.coroutines.ensureActive

import org.ptilo.core.contracts.BrowseHistoryDto
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.FileOutputInfo
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.IllustDetailDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.TrendingTagDto
import org.ptilo.core.contracts.UgoiraFrameDto
import org.ptilo.core.contracts.UgoiraMetadataDto
import org.ptilo.core.contracts.NovelReadDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.contracts.PagedResult
import org.ptilo.core.contracts.PtiloMeta
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.core.contracts.UserDetailDto
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.AiFilterMode
import org.ptilo.core.domain.BrowseHistoryEntry
import org.ptilo.core.domain.DownloadGateway
import org.ptilo.core.domain.HistoryRepository
import org.ptilo.core.domain.KeepRepository
import org.ptilo.core.domain.MuteRepository
import org.ptilo.core.domain.PixivGateway
import org.ptilo.core.domain.PixivIllust
import org.ptilo.core.domain.PixivNovel
import org.ptilo.core.domain.PixivUser
import org.ptilo.core.domain.PtiloAiTagRules
import org.ptilo.core.domain.R18FilterMode
import org.ptilo.core.domain.SearchSizeFilter
import org.ptilo.core.domain.SearchSortType
import org.ptilo.core.domain.SearchTargetType
import org.ptilo.core.domain.SettingsRepository
import org.ptilo.core.domain.WatchLaterRepository
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.core.domain.defaultPlatformFileSystem
import org.ptilo.core.domain.download.DownloadNaming
import org.ptilo.core.domain.toWorkTagDetails

class PixivUseCases(
    val pixivGateway: PixivGateway,
    val accountRepository: AccountRepository,
    val settingsRepository: SettingsRepository,
    val historyRepository: HistoryRepository,
    val muteRepository: MuteRepository? = null,
    val watchLaterRepository: WatchLaterRepository? = null,
    val keepRepository: KeepRepository? = null,
    val downloadGateway: DownloadGateway? = null,
    val recommendationHistory: RecommendationHistoryUseCase? = null
) {
    fun isIllustMuted(illust: PixivIllust): Boolean {
        val repo = muteRepository ?: return false
        if (repo.isWorkMuted(illust.id, "illust")) return true
        if (repo.isUserMuted(illust.user.id)) return true
        return illust.tags.any { tag ->
            val trans = tag.translatedName
            repo.isTagMuted(tag.name) || (trans != null && repo.isTagMuted(trans))
        }
    }

    fun isNovelMuted(novel: PixivNovel): Boolean {
        val repo = muteRepository ?: return false
        if (repo.isWorkMuted(novel.id, "novel")) return true
        if (repo.isUserMuted(novel.user.id)) return true
        return novel.tags.any { tag ->
            val trans = tag.translatedName
            repo.isTagMuted(tag.name) || (trans != null && repo.isTagMuted(trans))
        }
    }

    suspend fun getHomeFeed(
        mode: String = "day",
        limit: Int = 30,
        cursor: String? = null,
        date: String? = null,
        filterMuted: Boolean = false,
        recommendationBatchId: String? = null
    ): PtiloResponse<PagedResult<IllustSummaryDto>> {
        val start = currentTimeMillis()
        val settings = settingsRepository.load()
        val active = accountRepository.getActiveAccount()
        return runCatching {
            val paged = when {
                active == null -> pixivGateway.getWalkthroughIllusts(settings)
                mode == "recommended" -> pixivGateway.getRecommendedIllusts(settings, cursor)
                else -> pixivGateway.getIllustRanking(settings, mode = mode, date = date, cursor = cursor)
            }
            val filtered = if (filterMuted || settings.filterMutedInFeeds) {
                paged.items.filterNot { isIllustMuted(it) }
            } else {
                paged.items
            }
            val items = filtered.take(limit).map { it.toSummaryDto() }
            check(accountRepository.getActiveAccount()?.userId == active?.userId) { "账号已切换，请重新加载" }
            var batchId = recommendationBatchId.takeIf { cursor != null }
            var warning: String? = null
            if (mode == "recommended" && active != null && recommendationHistory != null) {
                try {
                    batchId = recommendationHistory.savePage(active.userId, recommendationBatchId, cursor, items, paged.nextCursor)?.id
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    warning = "推荐历史保存失败：${error.message}"
                }
            }
            PtiloResponse.success(
                data = PagedResult(items = items, nextCursor = paged.nextCursor, recommendationBatchId = batchId, persistenceWarning = warning),
                meta = PtiloMeta(
                    command = "feed.home",
                    durationMs = currentTimeMillis() - start,
                    activeUserId = active?.userId
                )
            )
        }.getOrElse { err ->
            if (err is kotlinx.coroutines.CancellationException) throw err
            PtiloResponse.failure(
                code = ErrorCode.NETWORK_ERROR,
                message = err.message ?: "获取首页列表失败",
                retryable = true,
                meta = PtiloMeta(command = "feed.home", durationMs = currentTimeMillis() - start)
            )
        }
    }

    suspend fun getRankingFeed(
        mode: String = "day",
        date: String? = null,
        limit: Int = 30,
        offset: Int = 0,
        cursor: String? = null,
        filterMuted: Boolean = false
    ): PtiloResponse<PagedResult<IllustSummaryDto>> {
        val start = currentTimeMillis()
        val settings = settingsRepository.load()
        val active = accountRepository.getActiveAccount()
        if (active == null) return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "请先登录 Pixiv 账号查看排行榜")
        return runCatching {
            val paged = pixivGateway.getIllustRanking(settings, mode = mode, date = date, offset = offset, cursor = cursor)
            val filtered = if (filterMuted || settings.filterMutedInFeeds) {
                paged.items.filterNot { isIllustMuted(it) }
            } else {
                paged.items
            }
            val items = filtered.take(limit).map { it.toSummaryDto() }
            PtiloResponse.success(
                data = PagedResult(items = items, nextCursor = paged.nextCursor),
                meta = PtiloMeta(
                    command = "ranking.feed",
                    durationMs = currentTimeMillis() - start,
                    activeUserId = active?.userId
                )
            )
        }.getOrElse { err ->
            if (err is kotlinx.coroutines.CancellationException) throw err
            PtiloResponse.failure(
                code = ErrorCode.NETWORK_ERROR,
                message = err.message ?: "获取排行榜失败",
                retryable = true,
                meta = PtiloMeta(command = "ranking.feed", durationMs = currentTimeMillis() - start)
            )
        }
    }

    suspend fun searchIllustrations(
        query: String,
        sort: SearchSortType? = null,
        aiFilter: AiFilterMode? = null,
        r18Filter: R18FilterMode? = null,
        sizeFilter: SearchSizeFilter? = null,
        searchTarget: SearchTargetType = SearchTargetType.PARTIAL_MATCH_FOR_TAGS,
        startDate: String? = null,
        endDate: String? = null,
        minBookmarks: Int = 0,
        limit: Int = 20,
        offset: Int = 0,
        cursor: String? = null,
        filterMuted: Boolean = false
    ): PtiloResponse<PagedResult<IllustSummaryDto>> {
        val start = currentTimeMillis()
        if (query.isBlank() && cursor.isNullOrBlank()) {
            return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "搜索关键词不能为空")
        }
        val settings = settingsRepository.load()
        val effectiveSort = sort ?: settings.searchSortType
        val effectiveAi = aiFilter ?: settings.aiFilter
        val effectiveR18 = r18Filter ?: settings.r18Filter
        val effectiveSize = sizeFilter ?: settings.searchSizeFilter
        val effectiveMinBookmarks = if (minBookmarks > 0) minBookmarks else settings.starIllustMinimum

        return runCatching {
            val paged = pixivGateway.searchIllustsAdvanced(
                settings = settings,
                query = query.trim(),
                sort = effectiveSort,
                searchTarget = searchTarget,
                startDate = startDate,
                endDate = endDate,
                offset = offset,
                cursor = cursor
            )
            val filtered = paged.items.filter { illust ->
                if ((filterMuted || settings.filterMutedInFeeds) && isIllustMuted(illust)) {
                    return@filter false
                }
                val bookmarkOk = effectiveMinBookmarks <= 0 || illust.totalBookmarks >= effectiveMinBookmarks
                val effectiveIsAi = illust.isAi || (
                    settings.aiTagAssistEnabled && PtiloAiTagRules.hasAiTag(
                        tagNames = illust.tags.flatMap { listOfNotNull(it.name, it.translatedName) },
                        disabledTags = settings.aiTagDisabledTags,
                        customTags = settings.aiTagCustomTags
                    )
                )
                if (settings.hideBookmarkedInFeeds && illust.isBookmarked) return@filter false
                if (settings.hideSearchObstruction && PtiloAiTagRules.isPotentialSearchObstruction(
                        title = illust.title,
                        tags = illust.tags.map { it.name },
                        totalBookmarks = illust.totalBookmarks
                    )
                ) return@filter false
                val aiOk = when (effectiveAi) {
                    AiFilterMode.DO_NOT_FILTER -> true
                    AiFilterMode.HIDE_AI -> !effectiveIsAi
                    AiFilterMode.SHOW_ONLY_AI -> effectiveIsAi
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
                bookmarkOk && aiOk && r18Ok && sizeOk
            }.take(limit)

            PtiloResponse.success(
                data = PagedResult(items = filtered.map { it.toSummaryDto() }, nextCursor = paged.nextCursor),
                meta = PtiloMeta(
                    command = "search.illustrations",
                    durationMs = currentTimeMillis() - start,
                    activeUserId = accountRepository.getActiveAccount()?.userId
                )
            )
        }.getOrElse { err ->
            PtiloResponse.failure(
                code = ErrorCode.NETWORK_ERROR,
                message = err.message ?: "插画搜索失败",
                retryable = true,
                meta = PtiloMeta(command = "search.illustrations", durationMs = currentTimeMillis() - start)
            )
        }
    }

    suspend fun searchNovels(
        query: String,
        sort: SearchSortType? = null,
        limit: Int = 20,
        offset: Int = 0,
        cursor: String? = null,
        filterMuted: Boolean = false
    ): PtiloResponse<PagedResult<NovelSummaryDto>> {
        val start = currentTimeMillis()
        if (query.isBlank() && cursor.isNullOrBlank()) {
            return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "搜索关键词不能为空")
        }
        val settings = settingsRepository.load()
        return runCatching {
            val paged = pixivGateway.searchNovels(settings, query.trim(), sort ?: settings.searchSortType, offset, cursor)
            val filtered = if (filterMuted || settings.filterMutedInFeeds) {
                paged.items.filterNot { isNovelMuted(it) }
            } else {
                paged.items
            }
            PtiloResponse.success(
                data = PagedResult(items = filtered.take(limit).map { it.toSummaryDto() }, nextCursor = paged.nextCursor),
                meta = PtiloMeta(
                    command = "search.novels",
                    durationMs = currentTimeMillis() - start,
                    activeUserId = accountRepository.getActiveAccount()?.userId
                )
            )
        }.getOrElse { err ->
            PtiloResponse.failure(
                code = ErrorCode.NETWORK_ERROR,
                message = err.message ?: "小说搜索失败",
                retryable = true,
                meta = PtiloMeta(command = "search.novels", durationMs = currentTimeMillis() - start)
            )
        }
    }

    suspend fun searchUsers(query: String, limit: Int = 20, offset: Int = 0): PtiloResponse<PagedResult<UserSummaryDto>> {
        val start = currentTimeMillis()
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
                    durationMs = currentTimeMillis() - start,
                    activeUserId = accountRepository.getActiveAccount()?.userId
                )
            )
        }.getOrElse { err ->
            PtiloResponse.failure(
                code = ErrorCode.NETWORK_ERROR,
                message = err.message ?: "画师搜索失败",
                retryable = true,
                meta = PtiloMeta(command = "search.users", durationMs = currentTimeMillis() - start)
            )
        }
    }

    suspend fun getIllustrationInfo(illustId: Long): PtiloResponse<IllustSummaryDto> {
        val start = currentTimeMillis()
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
                    durationMs = currentTimeMillis() - start,
                    activeUserId = accountRepository.getActiveAccount()?.userId
                )
            )
        }.getOrElse { err ->
            PtiloResponse.failure(
                code = ErrorCode.NETWORK_ERROR,
                message = err.message ?: "获取作品详情失败",
                retryable = true,
                meta = PtiloMeta(command = "illustration.info", durationMs = currentTimeMillis() - start)
            )
        }
    }

    suspend fun listBookmarks(limit: Int = 20): PtiloResponse<PagedResult<IllustSummaryDto>> =
        listBookmarks(limit, maxBookmarkId = null)

    suspend fun listBookmarks(limit: Int, maxBookmarkId: Long?): PtiloResponse<PagedResult<IllustSummaryDto>> =
        loadBookmarkPage(limit, maxBookmarkId)

    suspend fun addBookmark(illustId: Long, restrict: String = "public"): PtiloResponse<Map<String, String>> =
        addWorkBookmark(illustId, restrict)

    suspend fun removeBookmark(illustId: Long): PtiloResponse<Map<String, String>> =
        removeWorkBookmark(illustId)

    fun recordNovelVisit(novelId: Long, title: String, authorName: String, coverUrl: String = "", authorId: Long = 0L) {
        historyRepository.recordVisit(
            BrowseHistoryEntry(
                workId = novelId,
                title = title,
                authorId = authorId,
                authorName = authorName,
                coverUrl = coverUrl,
                workType = "novel"
            )
        )
    }

    suspend fun getNovelDetail(novelId: Long): PtiloResponse<NovelSummaryDto> {
        val settings = settingsRepository.load()
        return runCatching {
            val novel = pixivGateway.getNovelDetail(settings, novelId)
            recordNovelVisit(novel.id, novel.title, novel.user.name, novel.coverUrl, novel.user.id)
            PtiloResponse.success(
                data = novel.toSummaryDto(),
                meta = PtiloMeta(command = "novel.detail", activeUserId = accountRepository.getActiveAccount()?.userId)
            )
        }.getOrElse { err ->
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取小说详情失败", retryable = true)
        }
    }

    suspend fun readNovel(novelId: Long): PtiloResponse<NovelReadDto> = readNovel(novelId, recordVisit = true)

    suspend fun readNovel(novelId: Long, recordVisit: Boolean): PtiloResponse<NovelReadDto> {
        val settings = settingsRepository.load()
        val accountId = accountRepository.getActiveAccount()?.userId
        return runCatching {
            val content = pixivGateway.getNovelContent(settings, novelId)
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            check(accountRepository.getActiveAccount()?.userId == accountId) { "账号已切换，请重新打开阅读器" }
            if (recordVisit) recordNovelVisit(novelId, content.title, content.authorName)
            PtiloResponse.success(
                data = NovelReadDto(
                    id = content.novelId,
                    title = content.title,
                    authorName = content.authorName,
                    text = content.text,
                    prevNovelId = content.prevNovelId,
                    nextNovelId = content.nextNovelId,
                    isBookmarked = content.isBookmarked,
                    seriesId = content.seriesId,
                    seriesTitle = content.seriesTitle,
                    images = content.images
                ),
                meta = PtiloMeta(command = "novel.read", activeUserId = accountRepository.getActiveAccount()?.userId)
            )
        }.getOrElse { err ->
            if (err is kotlinx.coroutines.CancellationException) throw err
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "读取小说失败", retryable = true)
        }
    }

    suspend fun exportNovel(novelId: Long, format: String = "", outputDir: String? = null): PtiloResponse<FileOutputInfo> {
        val readResp = readNovel(novelId)
        val content = readResp.data ?: return PtiloResponse.failure(
            code = readResp.error?.code ?: ErrorCode.NETWORK_ERROR,
            message = readResp.error?.message ?: "无法导出小说"
        )
        val settings = settingsRepository.load()
        val chosenFormat = when {
            format.isNotBlank() && !format.equals("default", ignoreCase = true) -> format
            settings.defaultNovelExportFormat.isNotBlank() -> settings.defaultNovelExportFormat
            else -> "txt"
        }
        val ext = if (chosenFormat.equals("md", ignoreCase = true)) "md" else "txt"
        val fs = defaultPlatformFileSystem()
        val dir = fs.ensureDirectory(
            when {
                !outputDir.isNullOrBlank() -> outputDir
                settings.novelPath.isNotBlank() -> settings.novelPath
                settings.desktopDownloadDir.isNotBlank() -> settings.desktopDownloadDir
                else -> fs.defaultNovelsDir()
            }
        )
        val relativePath = DownloadNaming.renderNovelPath(
            template = settings.fileNameTemplate,
            id = content.id,
            title = content.title,
            authorName = content.authorName,
            authorId = 0L,
            ext = ext
        )
        val filePath = fs.joinPath(dir, relativePath)
        val parentDir = fs.parentPath(filePath)
        if (!parentDir.isNullOrBlank()) {
            fs.ensureDirectory(parentDir)
        }
        val body = if (ext == "md") {
            "# ${content.title}\n\n> 作者：${content.authorName} (ID: ${content.id})\n\n${content.text}\n"
        } else {
            "标题：${content.title}\n作者：${content.authorName}\nID：${content.id}\n\n${content.text}\n"
        }
        val sizeBytes = fs.writeText(filePath, body)
        return PtiloResponse.success(
            data = FileOutputInfo(path = filePath, format = ext, sizeBytes = sizeBytes),
            meta = PtiloMeta(command = "novel.export")
        )
    }

    suspend fun getFollowingFeed(restrict: String = "all", limit: Int = 30, cursor: String? = null): PtiloResponse<PagedResult<IllustSummaryDto>> {
        val active = accountRepository.getActiveAccount()
            ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "查看关注动态需要先登录 Pixiv 账号")
        val settings = settingsRepository.load()
        return runCatching {
            val paged = pixivGateway.getFollowingIllusts(settings, restrict, cursor)
            PtiloResponse.success(
                data = PagedResult(items = paged.items.take(limit).map { it.toSummaryDto() }, nextCursor = paged.nextCursor),
                meta = PtiloMeta(command = "feed.following", activeUserId = active.userId)
            )
        }.getOrElse { err ->
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取关注动态失败", retryable = true)
        }
    }

    suspend fun getRelatedIllustrations(
        illustId: Long,
        limit: Int = 18,
        cursor: String? = null
    ): PtiloResponse<PagedResult<IllustSummaryDto>> {
        val settings = settingsRepository.load()
        return runCatching {
            val paged = pixivGateway.getRelatedIllusts(settings, illustId, cursor)
            PtiloResponse.success(
                data = PagedResult(items = paged.items.take(limit).map { it.toSummaryDto() }, nextCursor = paged.nextCursor),
                meta = PtiloMeta(command = "illustration.related", activeUserId = accountRepository.getActiveAccount()?.userId)
            )
        }.getOrElse { err ->
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取相关作品失败", retryable = true)
        }
    }

    suspend fun getIllustrationDetail(illustId: Long): PtiloResponse<IllustDetailDto> {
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
                data = IllustDetailDto(
                    summary = illust.toSummaryDto(),
                    caption = illust.caption,
                    pageUrls = illust.pageUrls.ifEmpty { listOfNotNull(illust.largeUrl.takeIf { it.isNotBlank() } ?: illust.previewUrl.takeIf { it.isNotBlank() }) }
                ),
                meta = PtiloMeta(command = "illustration.detail", activeUserId = accountRepository.getActiveAccount()?.userId)
            )
        }.getOrElse { err ->
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取多页详情失败", retryable = true)
        }
    }

    suspend fun getUserProfile(userId: Long): PtiloResponse<UserDetailDto> {
        val settings = settingsRepository.load()
        return runCatching {
            val detail = pixivGateway.getUserDetail(settings, userId)
            PtiloResponse.success(
                data = detail,
                meta = PtiloMeta(command = "user.detail", activeUserId = accountRepository.getActiveAccount()?.userId)
            )
        }.getOrElse { err ->
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取画师资料失败", retryable = true)
        }
    }

    suspend fun getUserIllustrations(userId: Long, limit: Int = 30, cursor: String? = null): PtiloResponse<PagedResult<IllustSummaryDto>> {
        val settings = settingsRepository.load()
        return runCatching {
            val paged = pixivGateway.getUserIllusts(settings, userId, cursor = cursor)
            PtiloResponse.success(
                data = PagedResult(items = paged.items.take(limit).map { it.toSummaryDto() }, nextCursor = paged.nextCursor),
                meta = PtiloMeta(command = "user.illustrations", activeUserId = accountRepository.getActiveAccount()?.userId)
            )
        }.getOrElse { err ->
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取画师作品失败", retryable = true)
        }
    }

    suspend fun getUserManga(userId: Long, limit: Int = 30, cursor: String? = null): PtiloResponse<PagedResult<IllustSummaryDto>> {
        val settings = settingsRepository.load()
        return runCatching {
            val paged = pixivGateway.getUserManga(settings, userId, cursor = cursor)
            PtiloResponse.success(
                data = PagedResult(items = paged.items.take(limit).map { it.toSummaryDto() }, nextCursor = paged.nextCursor),
                meta = PtiloMeta(command = "user.manga", activeUserId = accountRepository.getActiveAccount()?.userId)
            )
        }.getOrElse { err ->
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取画师漫画失败", retryable = true)
        }
    }

    suspend fun getUserMangaSeries(userId: Long, limit: Int = 30, cursor: String? = null): PtiloResponse<PagedResult<org.ptilo.core.contracts.UserMangaSeriesItemDto>> {
        val settings = settingsRepository.load()
        return runCatching {
            val paged = pixivGateway.getUserMangaSeries(settings, userId, cursor = cursor)
            PtiloResponse.success(
                data = PagedResult(items = paged.items.take(limit), nextCursor = paged.nextCursor),
                meta = PtiloMeta(command = "user.manga_series", activeUserId = accountRepository.getActiveAccount()?.userId)
            )
        }.getOrElse { err ->
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取画师漫画系列失败", retryable = true)
        }
    }

    suspend fun getUserNovelSeries(userId: Long, limit: Int = 30, cursor: String? = null): PtiloResponse<PagedResult<org.ptilo.core.contracts.UserNovelSeriesItemDto>> {
        val settings = settingsRepository.load()
        return runCatching {
            val paged = pixivGateway.getUserNovelSeries(settings, userId, cursor = cursor)
            PtiloResponse.success(
                data = PagedResult(items = paged.items.take(limit), nextCursor = paged.nextCursor),
                meta = PtiloMeta(command = "user.novel_series", activeUserId = accountRepository.getActiveAccount()?.userId)
            )
        }.getOrElse { err ->
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取画师小说系列失败", retryable = true)
        }
    }

    suspend fun getUserBookmarks(userId: Long, limit: Int = 30, maxBookmarkId: Long? = null): PtiloResponse<PagedResult<IllustSummaryDto>> =
        loadUserBookmarks(userId, limit, maxBookmarkId)

    suspend fun getUserBookmarkNovels(userId: Long, limit: Int = 30, cursor: String? = null): PtiloResponse<PagedResult<NovelSummaryDto>> {
        val settings = settingsRepository.load()
        return runCatching {
            val paged = pixivGateway.getUserBookmarkNovels(settings, userId, cursor)
            PtiloResponse.success(
                data = PagedResult(items = paged.items.take(limit).map { it.toSummaryDto() }, nextCursor = paged.nextCursor),
                meta = PtiloMeta(command = "user.bookmark_novels", activeUserId = accountRepository.getActiveAccount()?.userId)
            )
        }.getOrElse { err ->
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取画师小说收藏失败", retryable = true)
        }
    }

    suspend fun followUser(userId: Long, restrict: String = "public"): PtiloResponse<Map<String, String>> {
        val active = accountRepository.getActiveAccount()
            ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "关注画师需要先登录 Pixiv 账号")
        val settings = settingsRepository.load()
        return runCatching {
            pixivGateway.followUser(settings, userId, restrict)
            PtiloResponse.success(
                data = mapOf("userId" to userId.toString(), "status" to "followed"),
                meta = PtiloMeta(command = "user.follow", activeUserId = active.userId)
            )
        }.getOrElse { err ->
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "关注画师失败", retryable = true)
        }
    }

    suspend fun unfollowUser(userId: Long): PtiloResponse<Map<String, String>> {
        val active = accountRepository.getActiveAccount()
            ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "取消关注需要先登录 Pixiv 账号")
        val settings = settingsRepository.load()
        return runCatching {
            pixivGateway.unfollowUser(settings, userId)
            PtiloResponse.success(
                data = mapOf("userId" to userId.toString(), "status" to "unfollowed"),
                meta = PtiloMeta(command = "user.unfollow", activeUserId = active.userId)
            )
        }.getOrElse { err ->
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "取消关注失败", retryable = true)
        }
    }

    fun getBrowseHistory(limit: Int = 60): PtiloResponse<List<BrowseHistoryDto>> {
        val list = historyRepository.listRecent(limit).map {
            BrowseHistoryDto(
                it.workId, it.title, it.authorId, it.authorName, it.coverUrl, it.workType, it.visitedAt,
                pageCount = it.previewPages.count, pageUrls = it.previewPages.urls
            )
        }
        return PtiloResponse.success(data = list, meta = PtiloMeta(command = "history.list"))
    }

    fun clearBrowseHistory(): PtiloResponse<Map<String, String>> {
        historyRepository.clearAll()
        return PtiloResponse.success(data = mapOf("status" to "cleared"), meta = PtiloMeta(command = "history.clear"))
    }

    suspend fun getTrendingTags(): PtiloResponse<List<TrendingTagDto>> {
        if (accountRepository.getActiveAccount() == null) {
            return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "请先登录 Pixiv 账号查看热门标签")
        }
        val settings = settingsRepository.load()
        return runCatching {
            val tags = pixivGateway.getTrendingIllustTags(settings)
            PtiloResponse.success(data = tags, meta = PtiloMeta(command = "search.trending_tags"))
        }.getOrElse { err ->
            if (err is kotlinx.coroutines.CancellationException) throw err
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取热门标签失败", retryable = true)
        }
    }

    suspend fun getIllustComments(illustId: Long): PtiloResponse<List<IllustCommentDto>> {
        val settings = settingsRepository.load()
        return runCatching {
            val comments = pixivGateway.getIllustComments(settings, illustId)
            PtiloResponse.success(data = comments, meta = PtiloMeta(command = "illustration.comments"))
        }.getOrElse { err ->
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取评论失败", retryable = true)
        }
    }

    suspend fun postIllustComment(illustId: Long, comment: String): PtiloResponse<Map<String, String>> {
        val active = accountRepository.getActiveAccount()
            ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "发表评论需要先登录 Pixiv 账号")
        if (comment.isBlank()) {
            return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "评论内容不能为空")
        }
        val settings = settingsRepository.load()
        return runCatching {
            pixivGateway.postIllustComment(settings, illustId, comment)
            PtiloResponse.success(
                data = mapOf("illustId" to illustId.toString(), "status" to "posted"),
                meta = PtiloMeta(command = "illustration.comment.add", activeUserId = active.userId)
            )
        }.getOrElse { err ->
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "发表评论失败", retryable = true)
        }
    }

    suspend fun getIllustSeries(seriesId: Long, cursor: String? = null): PtiloResponse<org.ptilo.core.contracts.IllustSeriesDetailDto> {
        val settings = settingsRepository.load()
        return runCatching {
            val detail = pixivGateway.getIllustSeries(settings, seriesId, cursor)
            PtiloResponse.success(data = detail, meta = PtiloMeta(command = "illust.series"))
        }.getOrElse { err ->
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取插画系列失败", retryable = true)
        }
    }

    suspend fun getNovelSeries(seriesId: Long, cursor: String? = null): PtiloResponse<org.ptilo.core.contracts.NovelSeriesDetailDto> {
        val settings = settingsRepository.load()
        return runCatching {
            val detail = pixivGateway.getNovelSeries(settings, seriesId, cursor)
            PtiloResponse.success(data = detail, meta = PtiloMeta(command = "novel.series"))
        }.getOrElse { err ->
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取小说系列失败", retryable = true)
        }
    }

    suspend fun listNovelBookmarks(limit: Int = 30, cursor: String? = null): PtiloResponse<PagedResult<NovelSummaryDto>> {
        val active = accountRepository.getActiveAccount()
            ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "查看小说收藏需要先登录 Pixiv 账号")
        val settings = settingsRepository.load()
        return runCatching {
            val paged = pixivGateway.getUserBookmarkNovels(settings, active.userId, cursor)
            PtiloResponse.success(
                data = PagedResult(items = paged.items.take(limit).map { it.toSummaryDto() }, nextCursor = paged.nextCursor),
                meta = PtiloMeta(command = "novel.bookmarks.list", activeUserId = active.userId)
            )
        }.getOrElse { err ->
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取小说收藏失败", retryable = true)
        }
    }

    suspend fun addNovelBookmark(novelId: Long, restrict: String = "public"): PtiloResponse<Map<String, String>> {
        val active = accountRepository.getActiveAccount()
            ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "收藏小说需要先登录 Pixiv 账号")
        val settings = settingsRepository.load()
        return runCatching {
            pixivGateway.addNovelBookmark(settings, novelId, restrict)
            PtiloResponse.success(data = mapOf("novelId" to novelId.toString(), "status" to "bookmarked"), meta = PtiloMeta(command = "novel.bookmarks.add", activeUserId = active.userId))
        }.getOrElse { err ->
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "收藏小说失败", retryable = true)
        }
    }

    suspend fun removeNovelBookmark(novelId: Long): PtiloResponse<Map<String, String>> {
        val active = accountRepository.getActiveAccount()
            ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "取消收藏需要先登录 Pixiv 账号")
        val settings = settingsRepository.load()
        return runCatching {
            pixivGateway.deleteNovelBookmark(settings, novelId)
            PtiloResponse.success(data = mapOf("novelId" to novelId.toString(), "status" to "removed"), meta = PtiloMeta(command = "novel.bookmarks.remove", activeUserId = active.userId))
        }.getOrElse { err ->
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "取消收藏小说失败", retryable = true)
        }
    }

    // ── 上游 Shaft 完整迁移扩展用例 ──

    suspend fun getNewIllusts(contentType: String = "illust", limit: Int = 30, cursor: String? = null): PtiloResponse<PagedResult<IllustSummaryDto>> {
        val settings = settingsRepository.load()
        return runCatching {
            val paged = pixivGateway.getNewIllusts(settings, contentType, cursor)
            val filtered = if (settings.filterMutedInFeeds) paged.items.filterNot { isIllustMuted(it) } else paged.items
            PtiloResponse.success(
                data = PagedResult(items = filtered.take(limit).map { it.toSummaryDto() }, nextCursor = paged.nextCursor),
                meta = PtiloMeta(command = "feed.new_illusts", activeUserId = accountRepository.getActiveAccount()?.userId)
            )
        }.getOrElse { err ->
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取最新插画失败", retryable = true)
        }
    }

    suspend fun getNewNovels(limit: Int = 30, cursor: String? = null): PtiloResponse<PagedResult<NovelSummaryDto>> {
        val settings = settingsRepository.load()
        return runCatching {
            val paged = pixivGateway.getNewNovels(settings, cursor)
            val filtered = if (settings.filterMutedInFeeds) paged.items.filterNot { isNovelMuted(it) } else paged.items
            PtiloResponse.success(
                data = PagedResult(items = filtered.take(limit).map { it.toSummaryDto() }, nextCursor = paged.nextCursor),
                meta = PtiloMeta(command = "feed.new_novels", activeUserId = accountRepository.getActiveAccount()?.userId)
            )
        }.getOrElse { err ->
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取最新小说失败", retryable = true)
        }
    }

    suspend fun getRecommendedNovels(limit: Int = 30, cursor: String? = null): PtiloResponse<PagedResult<NovelSummaryDto>> {
        val settings = settingsRepository.load()
        return runCatching {
            val paged = pixivGateway.getRecommendedNovels(settings, cursor)
            val filtered = if (settings.filterMutedInFeeds) paged.items.filterNot { isNovelMuted(it) } else paged.items
            PtiloResponse.success(
                data = PagedResult(items = filtered.take(limit).map { it.toSummaryDto() }, nextCursor = paged.nextCursor),
                meta = PtiloMeta(command = "novel.recommended", activeUserId = accountRepository.getActiveAccount()?.userId)
            )
        }.getOrElse { err ->
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取推荐小说失败", retryable = true)
        }
    }

    suspend fun getFollowingNovels(restrict: String = "all", limit: Int = 30, cursor: String? = null): PtiloResponse<PagedResult<NovelSummaryDto>> {
        val active = accountRepository.getActiveAccount()
            ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "查看关注小说动态需要先登录 Pixiv 账号")
        val settings = settingsRepository.load()
        return runCatching {
            val paged = pixivGateway.getFollowingNovels(settings, restrict, cursor)
            val filtered = if (settings.filterMutedInFeeds) paged.items.filterNot { isNovelMuted(it) } else paged.items
            PtiloResponse.success(
                data = PagedResult(items = filtered.take(limit).map { it.toSummaryDto() }, nextCursor = paged.nextCursor),
                meta = PtiloMeta(command = "novel.following", activeUserId = active.userId)
            )
        }.getOrElse { err ->
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取关注小说失败", retryable = true)
        }
    }

    suspend fun getNovelRanking(mode: String = "day", date: String? = null, limit: Int = 30, cursor: String? = null): PtiloResponse<PagedResult<NovelSummaryDto>> {
        val settings = settingsRepository.load()
        return runCatching {
            val paged = pixivGateway.getNovelRanking(settings, mode, date, cursor)
            val filtered = if (settings.filterMutedInFeeds) paged.items.filterNot { isNovelMuted(it) } else paged.items
            PtiloResponse.success(
                data = PagedResult(items = filtered.take(limit).map { it.toSummaryDto() }, nextCursor = paged.nextCursor),
                meta = PtiloMeta(command = "novel.ranking", activeUserId = accountRepository.getActiveAccount()?.userId)
            )
        }.getOrElse { err ->
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取小说排行榜失败", retryable = true)
        }
    }

    suspend fun getNiceFriendIllusts(limit: Int = 30, cursor: String? = null): PtiloResponse<PagedResult<IllustSummaryDto>> {
        val active = accountRepository.getActiveAccount()
            ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "查看好P友动态需要先登录 Pixiv 账号")
        val settings = settingsRepository.load()
        return runCatching {
            val paged = pixivGateway.getNiceFriendIllusts(settings, cursor)
            PtiloResponse.success(
                data = PagedResult(items = paged.items.take(limit).map { it.toSummaryDto() }, nextCursor = paged.nextCursor),
                meta = PtiloMeta(command = "feed.mypixiv", activeUserId = active.userId)
            )
        }.getOrElse { err ->
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取好P友作品失败", retryable = true)
        }
    }

    suspend fun getSpotlightArticles(category: String = "all", limit: Int = 20, cursor: String? = null): PtiloResponse<PagedResult<org.ptilo.core.contracts.SpotlightArticleDto>> {
        val settings = settingsRepository.load()
        return runCatching {
            val paged = pixivGateway.getSpotlightArticles(settings, category, cursor)
            PtiloResponse.success(
                data = PagedResult(items = paged.items.take(limit), nextCursor = paged.nextCursor),
                meta = PtiloMeta(command = "spotlight.articles")
            )
        }.getOrElse { err ->
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取 Pixivision 特辑失败", retryable = true)
        }
    }

    suspend fun searchAutocomplete(word: String): PtiloResponse<List<org.ptilo.core.contracts.SearchAutocompleteTagDto>> {
        if (word.isBlank()) return PtiloResponse.success(emptyList())
        val settings = settingsRepository.load()
        return runCatching {
            val items = pixivGateway.searchAutocomplete(settings, word.trim())
            PtiloResponse.success(items, meta = PtiloMeta(command = "search.autocomplete"))
        }.getOrElse { err ->
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取搜索补全失败", retryable = true)
        }
    }

    suspend fun getTrendingNovelTags(): PtiloResponse<List<TrendingTagDto>> {
        val settings = settingsRepository.load()
        return runCatching {
            val tags = pixivGateway.getTrendingNovelTags(settings)
            PtiloResponse.success(tags, meta = PtiloMeta(command = "search.trending_novel_tags"))
        }.getOrElse { err ->
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取小说热门标签失败", retryable = true)
        }
    }

    suspend fun getUserFans(userId: Long, limit: Int = 30, cursor: String? = null): PtiloResponse<PagedResult<UserSummaryDto>> {
        val settings = settingsRepository.load()
        return runCatching {
            val paged = pixivGateway.getUserFans(settings, userId, cursor)
            PtiloResponse.success(
                data = PagedResult(items = paged.items.take(limit).map { it.toSummaryDto() }, nextCursor = paged.nextCursor),
                meta = PtiloMeta(command = "user.fans")
            )
        }.getOrElse { err ->
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取粉丝列表失败", retryable = true)
        }
    }

    suspend fun getUserPixivFriends(userId: Long, limit: Int = 30, cursor: String? = null): PtiloResponse<PagedResult<UserSummaryDto>> {
        val settings = settingsRepository.load()
        return runCatching {
            val paged = pixivGateway.getUserPixivFriends(settings, userId, cursor)
            PtiloResponse.success(
                data = PagedResult(items = paged.items.take(limit).map { it.toSummaryDto() }, nextCursor = paged.nextCursor),
                meta = PtiloMeta(command = "user.mypixiv")
            )
        }.getOrElse { err ->
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取好P友列表失败", retryable = true)
        }
    }

    suspend fun getRecommendedUsers(limit: Int = 30, cursor: String? = null): PtiloResponse<PagedResult<UserSummaryDto>> {
        val settings = settingsRepository.load()
        return runCatching {
            val paged = pixivGateway.getRecommendedUsers(settings, cursor)
            PtiloResponse.success(
                data = PagedResult(items = paged.items.take(limit).map { it.toSummaryDto() }, nextCursor = paged.nextCursor),
                meta = PtiloMeta(command = "user.recommended")
            )
        }.getOrElse { err ->
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取推荐画师失败", retryable = true)
        }
    }

    suspend fun getRelatedUsers(seedUserId: Long, limit: Int = 30, cursor: String? = null): PtiloResponse<PagedResult<UserSummaryDto>> {
        val settings = settingsRepository.load()
        return runCatching {
            val paged = pixivGateway.getRelatedUsers(settings, seedUserId, cursor)
            PtiloResponse.success(
                data = PagedResult(items = paged.items.take(limit).map { it.toSummaryDto() }, nextCursor = paged.nextCursor),
                meta = PtiloMeta(command = "user.related")
            )
        }.getOrElse { err ->
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取相关画师失败", retryable = true)
        }
    }

    suspend fun getUserNovels(userId: Long, limit: Int = 30, cursor: String? = null): PtiloResponse<PagedResult<NovelSummaryDto>> {
        val settings = settingsRepository.load()
        return runCatching {
            val paged = pixivGateway.getUserNovels(settings, userId, cursor)
            PtiloResponse.success(
                data = PagedResult(items = paged.items.take(limit).map { it.toSummaryDto() }, nextCursor = paged.nextCursor),
                meta = PtiloMeta(command = "user.novels")
            )
        }.getOrElse { err ->
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取画师小说失败", retryable = true)
        }
    }


    internal fun PixivIllust.toSummaryDto() = IllustSummaryDto(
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
        previewUrl = previewUrl,
        pageUrls = pagePreviewUrls.ifEmpty { pageUrls },
        seriesId = seriesId,
        seriesTitle = seriesTitle,
        type = type,
        authorAvatarUrl = user.avatarUrl,
        tagDetails = tags.toWorkTagDetails(),
        createDate = createDate
    )

    internal fun PixivNovel.toSummaryDto() = NovelSummaryDto(
        id = id,
        title = title,
        authorId = user.id,
        authorName = user.name,
        textLength = textLength,
        totalBookmarks = totalBookmarks,
        isBookmarked = isBookmarked,
        seriesId = seriesId,
        seriesTitle = seriesTitle,
        tags = tags.map { it.translatedName ?: it.name }.filter { it.isNotBlank() },
        coverUrl = coverUrl,
        caption = caption,
        authorAvatarUrl = user.avatarUrl,
        tagDetails = tags.toWorkTagDetails()
    )

    internal fun PixivUser.toSummaryDto() = UserSummaryDto(
        id = id,
        name = name,
        account = account,
        avatarUrl = avatarUrl,
        isFollowed = isFollowed
    )
}
