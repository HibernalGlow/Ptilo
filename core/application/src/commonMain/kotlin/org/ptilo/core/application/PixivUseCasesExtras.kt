package org.ptilo.core.application

import kotlin.jvm.JvmName
import org.ptilo.core.contracts.BookmarkTagDto
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.IllustDetailDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NotificationItemDto
import org.ptilo.core.contracts.NovelReadDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.contracts.PagedResult
import org.ptilo.core.contracts.PtiloMeta
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.core.contracts.ReportTopicDto
import org.ptilo.core.contracts.WatchlistSeriesDto
import org.ptilo.core.domain.BrowseHistoryEntry
import org.ptilo.core.domain.IllustPreviewPages
import org.ptilo.core.domain.PixivIllust
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SearchSortType
import org.ptilo.core.domain.SearchTargetType
import org.ptilo.core.domain.AiFilterMode
import org.ptilo.core.domain.R18FilterMode
import org.ptilo.core.domain.SearchSizeFilter
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.core.domain.toWorkTagDetails

// ── 社交可见性与默认值解析 ──────────────────────────────────────────

fun PixivUseCases.defaultBookmarkRestrict(settings: PtiloSettings = settingsRepository.load()): String =
    if (settings.privateStar) "private" else "public"

fun PixivUseCases.defaultFollowRestrict(settings: PtiloSettings = settingsRepository.load()): String =
    if (settings.privateFollow) "private" else "public"

// ── 标签收藏辅助 ────────────────────────────────────────────────────

fun resolveBookmarkTagsSelection(
    tags: List<BookmarkTagDto>,
    workTagNames: List<String> = emptyList(),
    starWithTagSelectAll: Boolean = false
): List<BookmarkTagDto> {
    if (!starWithTagSelectAll && workTagNames.isEmpty()) {
        return tags
    }
    val workTagSet = workTagNames.map { it.lowercase() }.toSet()
    return tags.map { tag ->
        val matched = if (starWithTagSelectAll) {
            workTagNames.isEmpty() || workTagSet.contains(tag.name.lowercase())
        } else {
            workTagSet.contains(tag.name.lowercase())
        }
        if (matched) tag.copy(isRegistered = true) else tag
    }
}

fun PixivUseCases.resolveBookmarkTagsSelection(
    tags: List<BookmarkTagDto>,
    workTagNames: List<String> = emptyList(),
    settings: PtiloSettings = settingsRepository.load()
): List<BookmarkTagDto> = resolveBookmarkTagsSelection(tags, workTagNames, settings.starWithTagSelectAll)

// ── 收藏 / 取消收藏 / 自动关注 ──────────────────────────────────────

suspend fun PixivUseCases.addBookmarkWithTags(
    illustId: Long,
    restrict: String? = null,
    tags: List<String> = emptyList(),
    authorId: Long? = null,
    authorFollowed: Boolean? = null
): PtiloResponse<Map<String, String>> {
    val active = accountRepository.getActiveAccount()
        ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "添加收藏需要先登录 Pixiv 账号")
    val settings = settingsRepository.load()
    val effectiveRestrict = restrict ?: defaultBookmarkRestrict(settings)
    val effectiveTags = if (tags.isEmpty() && settings.starWithTagSelectAll) {
        runCatching {
            pixivGateway.getAllIllustBookmarkTags(settings, active.userId, effectiveRestrict, null).items.map { it.name }
        }.getOrDefault(emptyList())
    } else {
        tags
    }
    return runCatching {
        pixivGateway.addIllustBookmarkWithTags(settings, illustId, effectiveRestrict, effectiveTags)
        if (settings.autoFollowAfterStar) {
            val targetAuthorId = authorId ?: runCatching { pixivGateway.getIllustDetail(settings, illustId).user.id }.getOrNull()
            if (targetAuthorId != null && targetAuthorId > 0L && authorFollowed != true) {
                runCatching { pixivGateway.followUser(settings, targetAuthorId, defaultFollowRestrict(settings)) }
            }
        }
        PtiloResponse.success(
            data = mapOf("illustId" to illustId.toString(), "status" to "bookmarked", "restrict" to effectiveRestrict),
            meta = PtiloMeta(command = "bookmarks.add_with_tags", activeUserId = active.userId)
        )
    }.getOrElse { err ->
        PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "添加带标签收藏失败", retryable = true)
    }
}

suspend fun PixivUseCases.addNovelBookmarkWithTags(
    novelId: Long,
    restrict: String? = null,
    tags: List<String> = emptyList(),
    authorId: Long? = null,
    authorFollowed: Boolean? = null
): PtiloResponse<Map<String, String>> {
    val active = accountRepository.getActiveAccount()
        ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "收藏小说需要先登录 Pixiv 账号")
    val settings = settingsRepository.load()
    val effectiveRestrict = restrict ?: defaultBookmarkRestrict(settings)
    val effectiveTags = if (tags.isEmpty() && settings.starWithTagSelectAll) {
        runCatching {
            pixivGateway.getAllNovelBookmarkTags(settings, active.userId, effectiveRestrict, null).items.map { it.name }
        }.getOrDefault(emptyList())
    } else {
        tags
    }
    return runCatching {
        pixivGateway.addNovelBookmarkWithTags(settings, novelId, effectiveRestrict, effectiveTags)
        if (settings.autoFollowAfterStar) {
            val targetAuthorId = authorId ?: runCatching { pixivGateway.getNovelDetail(settings, novelId).user.id }.getOrNull()
            if (targetAuthorId != null && targetAuthorId > 0L && authorFollowed != true) {
                runCatching { pixivGateway.followUser(settings, targetAuthorId, defaultFollowRestrict(settings)) }
            }
        }
        PtiloResponse.success(
            data = mapOf("novelId" to novelId.toString(), "status" to "bookmarked", "restrict" to effectiveRestrict),
            meta = PtiloMeta(command = "novel.bookmarks.add_with_tags", activeUserId = active.userId)
        )
    }.getOrElse { err ->
        PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "添加带标签小说收藏失败", retryable = true)
    }
}

suspend fun PixivUseCases.bookmarkIllust(
    illustId: Long,
    restrict: String? = null,
    authorId: Long? = null,
    authorFollowed: Boolean? = null
): PtiloResponse<Map<String, String>> {
    val active = accountRepository.getActiveAccount()
        ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "添加收藏需要先登录 Pixiv 账号")
    val settings = settingsRepository.load()
    val effectiveRestrict = restrict ?: defaultBookmarkRestrict(settings)
    return runCatching {
        pixivGateway.addIllustBookmark(settings, illustId, effectiveRestrict)
        if (settings.autoFollowAfterStar) {
            val targetAuthorId = authorId ?: runCatching { pixivGateway.getIllustDetail(settings, illustId).user.id }.getOrNull()
            if (targetAuthorId != null && targetAuthorId > 0L && authorFollowed != true) {
                runCatching { pixivGateway.followUser(settings, targetAuthorId, defaultFollowRestrict(settings)) }
            }
        }
        PtiloResponse.success(
            data = mapOf("illustId" to illustId.toString(), "status" to "bookmarked", "restrict" to effectiveRestrict),
            meta = PtiloMeta(command = "bookmarks.add", activeUserId = active.userId)
        )
    }.getOrElse { err ->
        PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "添加收藏失败", retryable = true)
    }
}

suspend fun PixivUseCases.bookmark(
    illustId: Long,
    restrict: String? = null,
    authorId: Long? = null,
    authorFollowed: Boolean? = null
): PtiloResponse<Map<String, String>> = bookmarkIllust(illustId, restrict, authorId, authorFollowed)

suspend fun PixivUseCases.bookmarkNovel(
    novelId: Long,
    restrict: String? = null,
    authorId: Long? = null,
    authorFollowed: Boolean? = null
): PtiloResponse<Map<String, String>> {
    val active = accountRepository.getActiveAccount()
        ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "收藏小说需要先登录 Pixiv 账号")
    val settings = settingsRepository.load()
    val effectiveRestrict = restrict ?: defaultBookmarkRestrict(settings)
    return runCatching {
        pixivGateway.addNovelBookmark(settings, novelId, effectiveRestrict)
        if (settings.autoFollowAfterStar) {
            val targetAuthorId = authorId ?: runCatching { pixivGateway.getNovelDetail(settings, novelId).user.id }.getOrNull()
            if (targetAuthorId != null && targetAuthorId > 0L && authorFollowed != true) {
                runCatching { pixivGateway.followUser(settings, targetAuthorId, defaultFollowRestrict(settings)) }
            }
        }
        PtiloResponse.success(
            data = mapOf("novelId" to novelId.toString(), "status" to "bookmarked", "restrict" to effectiveRestrict),
            meta = PtiloMeta(command = "novel.bookmarks.add", activeUserId = active.userId)
        )
    }.getOrElse { err ->
        PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "收藏小说失败", retryable = true)
    }
}

suspend fun PixivUseCases.unbookmarkIllust(illustId: Long): PtiloResponse<Map<String, String>> {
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

suspend fun PixivUseCases.unbookmark(illustId: Long): PtiloResponse<Map<String, String>> =
    unbookmarkIllust(illustId)

suspend fun PixivUseCases.unbookmarkNovel(novelId: Long): PtiloResponse<Map<String, String>> {
    val active = accountRepository.getActiveAccount()
        ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "取消小说收藏需要先登录 Pixiv 账号")
    val settings = settingsRepository.load()
    return runCatching {
        pixivGateway.deleteNovelBookmark(settings, novelId)
        PtiloResponse.success(
            data = mapOf("novelId" to novelId.toString(), "status" to "removed"),
            meta = PtiloMeta(command = "novel.bookmarks.remove", activeUserId = active.userId)
        )
    }.getOrElse { err ->
        PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "取消小说收藏失败", retryable = true)
    }
}

suspend fun PixivUseCases.toggleBookmarkIllust(
    illustId: Long,
    isCurrentlyBookmarked: Boolean,
    restrict: String? = null,
    authorId: Long? = null,
    authorFollowed: Boolean? = null
): PtiloResponse<Map<String, String>> =
    if (isCurrentlyBookmarked) unbookmarkIllust(illustId)
    else bookmarkIllust(illustId, restrict, authorId, authorFollowed)

suspend fun PixivUseCases.setIllustBookmark(
    illustId: Long,
    bookmark: Boolean,
    restrict: String? = null,
    authorId: Long? = null,
    authorFollowed: Boolean? = null
): PtiloResponse<Map<String, String>> =
    if (bookmark) bookmarkIllust(illustId, restrict, authorId, authorFollowed)
    else unbookmarkIllust(illustId)

// ── 关注 / 取消关注 ────────────────────────────────────────────────

suspend fun PixivUseCases.followUserWithPreferences(
    userId: Long,
    restrict: String? = null
): PtiloResponse<Map<String, String>> {
    val active = accountRepository.getActiveAccount()
        ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "关注画师需要先登录 Pixiv 账号")
    val settings = settingsRepository.load()
    val effectiveRestrict = restrict ?: defaultFollowRestrict(settings)
    return runCatching {
        pixivGateway.followUser(settings, userId, effectiveRestrict)
        PtiloResponse.success(
            data = mapOf("userId" to userId.toString(), "status" to "followed", "restrict" to effectiveRestrict),
            meta = PtiloMeta(command = "user.follow", activeUserId = active.userId)
        )
    }.getOrElse { err ->
        PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "关注画师失败", retryable = true)
    }
}

suspend fun PixivUseCases.followArtist(
    userId: Long,
    restrict: String? = null
): PtiloResponse<Map<String, String>> = followUserWithPreferences(userId, restrict)

suspend fun PixivUseCases.follow(
    userId: Long,
    restrict: String? = null
): PtiloResponse<Map<String, String>> = followUserWithPreferences(userId, restrict)

suspend fun PixivUseCases.unfollowArtist(userId: Long): PtiloResponse<Map<String, String>> =
    unfollowUser(userId)

// ── 浏览历史逻辑（尊重 settings.saveViewHistory）────────────────────

fun PixivUseCases.recordBrowseHistory(
    entry: BrowseHistoryEntry,
    settings: PtiloSettings = settingsRepository.load()
): Boolean {
    if (!settings.saveViewHistory) return false
    historyRepository.recordVisit(entry)
    return true
}

fun PixivUseCases.recordIllustViewHistory(
    illust: PixivIllust,
    settings: PtiloSettings = settingsRepository.load()
): Boolean {
    if (!settings.saveViewHistory) return false
    historyRepository.recordVisit(
        BrowseHistoryEntry(
            workId = illust.id,
            title = illust.title,
            authorId = illust.user.id,
            authorName = illust.user.name,
            coverUrl = illust.previewUrl,
            workType = illust.type,
            previewPages = IllustPreviewPages(illust.pageCount, illust.pagePreviewUrls.ifEmpty { illust.pageUrls })
        )
    )
    return true
}

fun PixivUseCases.recordNovelViewHistory(
    novelId: Long,
    title: String,
    authorName: String,
    authorId: Long = 0L,
    coverUrl: String = "",
    settings: PtiloSettings = settingsRepository.load()
): Boolean {
    if (!settings.saveViewHistory) return false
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
    return true
}

suspend fun PixivUseCases.getIllustrationDetailWithHistory(illustId: Long): PtiloResponse<IllustDetailDto> {
    val start = currentTimeMillis()
    val settings = settingsRepository.load()
    return runCatching {
        val illust = pixivGateway.getIllustDetail(settings, illustId)
        recordIllustViewHistory(illust, settings)
        PtiloResponse.success(
            data = IllustDetailDto(
                summary = IllustSummaryDto(
                    id = illust.id,
                    title = illust.title,
                    authorId = illust.user.id,
                    authorName = illust.user.name,
                    width = illust.width,
                    height = illust.height,
                    pageCount = illust.pageCount,
                    totalBookmarks = illust.totalBookmarks,
                    totalViews = illust.totalViews,
                    isBookmarked = illust.isBookmarked,
                    isAi = illust.isAi,
                    isR18 = illust.isR18,
                    tags = illust.tags.map { it.name },
                    tagDetails = illust.tags.toWorkTagDetails(),
                    previewUrl = illust.previewUrl,
                    pageUrls = illust.pagePreviewUrls.ifEmpty { illust.pageUrls },
                    seriesId = illust.seriesId,
                    seriesTitle = illust.seriesTitle,
                    type = illust.type,
                    authorAvatarUrl = illust.user.avatarUrl
                ),
                caption = illust.caption,
                pageUrls = illust.pageUrls
            ),
            meta = PtiloMeta(command = "illustration.detail", durationMs = currentTimeMillis() - start, activeUserId = accountRepository.getActiveAccount()?.userId)
        )
    }.getOrElse { err ->
        PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取作品详情失败", retryable = true)
    }
}

suspend fun PixivUseCases.getIllustrationInfoWithHistory(illustId: Long): PtiloResponse<IllustSummaryDto> {
    val start = currentTimeMillis()
    val settings = settingsRepository.load()
    return runCatching {
        val illust = pixivGateway.getIllustDetail(settings, illustId)
        recordIllustViewHistory(illust, settings)
        PtiloResponse.success(
            data = IllustSummaryDto(
                id = illust.id,
                title = illust.title,
                authorId = illust.user.id,
                authorName = illust.user.name,
                width = illust.width,
                height = illust.height,
                pageCount = illust.pageCount,
                totalBookmarks = illust.totalBookmarks,
                totalViews = illust.totalViews,
                isBookmarked = illust.isBookmarked,
                isAi = illust.isAi,
                isR18 = illust.isR18,
                tags = illust.tags.map { it.name },
                tagDetails = illust.tags.toWorkTagDetails(),
                previewUrl = illust.previewUrl,
                pageUrls = illust.pagePreviewUrls.ifEmpty { illust.pageUrls },
                seriesId = illust.seriesId,
                seriesTitle = illust.seriesTitle,
                type = illust.type,
                authorAvatarUrl = illust.user.avatarUrl
            ),
            meta = PtiloMeta(command = "illustration.info", durationMs = currentTimeMillis() - start, activeUserId = accountRepository.getActiveAccount()?.userId)
        )
    }.getOrElse { err ->
        PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取作品信息失败", retryable = true)
    }
}

suspend fun PixivUseCases.readNovelWithHistory(novelId: Long): PtiloResponse<NovelReadDto> {
    val settings = settingsRepository.load()
    return runCatching {
        val content = pixivGateway.getNovelContent(settings, novelId)
        recordNovelViewHistory(novelId = novelId, title = content.title, authorName = content.authorName, settings = settings)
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
        PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "读取小说失败", retryable = true)
    }
}

// ── 列表与排行榜已收藏过滤（filterRankBookmarked / filterRecmdBookmarked / searchFilterBookmarked / deleteStarIllust）──

fun filterRankBookmarked(illusts: List<PixivIllust>, settings: PtiloSettings): List<PixivIllust> =
    if (settings.filterRankBookmarked) illusts.filterNot { it.isBookmarked } else illusts

fun filterRecmdBookmarked(illusts: List<PixivIllust>, settings: PtiloSettings): List<PixivIllust> =
    if (settings.filterRecmdBookmarked) illusts.filterNot { it.isBookmarked } else illusts

fun searchFilterBookmarked(illusts: List<PixivIllust>, settings: PtiloSettings): List<PixivIllust> =
    if (settings.searchFilterBookmarked) illusts.filterNot { it.isBookmarked } else illusts

fun filterFollowingBookmarked(illusts: List<PixivIllust>, settings: PtiloSettings): List<PixivIllust> =
    if (settings.deleteStarIllust) illusts.filterNot { it.isBookmarked } else illusts

fun PixivUseCases.filterRankBookmarked(
    illusts: List<PixivIllust>,
    settings: PtiloSettings = settingsRepository.load()
): List<PixivIllust> = if (settings.filterRankBookmarked) illusts.filterNot { it.isBookmarked } else illusts

fun PixivUseCases.filterRecmdBookmarked(
    illusts: List<PixivIllust>,
    settings: PtiloSettings = settingsRepository.load()
): List<PixivIllust> = if (settings.filterRecmdBookmarked) illusts.filterNot { it.isBookmarked } else illusts

fun PixivUseCases.searchFilterBookmarked(
    illusts: List<PixivIllust>,
    settings: PtiloSettings = settingsRepository.load()
): List<PixivIllust> = if (settings.searchFilterBookmarked) illusts.filterNot { it.isBookmarked } else illusts

fun PixivUseCases.filterFollowingBookmarked(
    illusts: List<PixivIllust>,
    settings: PtiloSettings = settingsRepository.load()
): List<PixivIllust> = if (settings.deleteStarIllust) illusts.filterNot { it.isBookmarked } else illusts

@JvmName("filterRankBookmarkedDtos")
fun filterRankBookmarked(dtos: List<IllustSummaryDto>, settings: PtiloSettings): List<IllustSummaryDto> =
    if (settings.filterRankBookmarked) dtos.filterNot { it.isBookmarked } else dtos

@JvmName("filterRecmdBookmarkedDtos")
fun filterRecmdBookmarked(dtos: List<IllustSummaryDto>, settings: PtiloSettings): List<IllustSummaryDto> =
    if (settings.filterRecmdBookmarked) dtos.filterNot { it.isBookmarked } else dtos

@JvmName("searchFilterBookmarkedDtos")
fun searchFilterBookmarked(dtos: List<IllustSummaryDto>, settings: PtiloSettings): List<IllustSummaryDto> =
    if (settings.searchFilterBookmarked) dtos.filterNot { it.isBookmarked } else dtos

@JvmName("filterFollowingBookmarkedDtos")
fun filterFollowingBookmarked(dtos: List<IllustSummaryDto>, settings: PtiloSettings): List<IllustSummaryDto> =
    if (settings.deleteStarIllust) dtos.filterNot { it.isBookmarked } else dtos

@JvmName("filterRankBookmarkedDtosExt")
fun PixivUseCases.filterRankBookmarked(
    dtos: List<IllustSummaryDto>,
    settings: PtiloSettings = settingsRepository.load()
): List<IllustSummaryDto> = if (settings.filterRankBookmarked) dtos.filterNot { it.isBookmarked } else dtos

@JvmName("filterRecmdBookmarkedDtosExt")
fun PixivUseCases.filterRecmdBookmarked(
    dtos: List<IllustSummaryDto>,
    settings: PtiloSettings = settingsRepository.load()
): List<IllustSummaryDto> = if (settings.filterRecmdBookmarked) dtos.filterNot { it.isBookmarked } else dtos

@JvmName("searchFilterBookmarkedDtosExt")
fun PixivUseCases.searchFilterBookmarked(
    dtos: List<IllustSummaryDto>,
    settings: PtiloSettings = settingsRepository.load()
): List<IllustSummaryDto> = if (settings.searchFilterBookmarked) dtos.filterNot { it.isBookmarked } else dtos

@JvmName("filterFollowingBookmarkedDtosExt")
fun PixivUseCases.filterFollowingBookmarked(
    dtos: List<IllustSummaryDto>,
    settings: PtiloSettings = settingsRepository.load()
): List<IllustSummaryDto> = if (settings.deleteStarIllust) dtos.filterNot { it.isBookmarked } else dtos

suspend fun PixivUseCases.getRankingFeedFiltered(
    mode: String = "day",
    date: String? = null,
    limit: Int = 30,
    offset: Int = 0,
    cursor: String? = null,
    filterMuted: Boolean = false
): PtiloResponse<PagedResult<IllustSummaryDto>> {
    val resp = getRankingFeed(mode = mode, date = date, limit = limit, offset = offset, cursor = cursor, filterMuted = filterMuted)
    if (!resp.ok || resp.data == null) return resp
    val settings = settingsRepository.load()
    val filtered = filterRankBookmarked(resp.data!!.items, settings)
    return PtiloResponse.success(resp.data!!.copy(items = filtered), meta = resp.meta)
}

suspend fun PixivUseCases.getRecommendedFeedFiltered(
    limit: Int = 30,
    cursor: String? = null,
    filterMuted: Boolean = false
): PtiloResponse<PagedResult<IllustSummaryDto>> {
    val resp = getHomeFeed(mode = "recommended", limit = limit, cursor = cursor, filterMuted = filterMuted)
    if (!resp.ok || resp.data == null) return resp
    val settings = settingsRepository.load()
    val filtered = filterRecmdBookmarked(resp.data!!.items, settings)
    return PtiloResponse.success(resp.data!!.copy(items = filtered), meta = resp.meta)
}

suspend fun PixivUseCases.getFollowingFeedFiltered(
    restrict: String = "all",
    limit: Int = 30,
    cursor: String? = null
): PtiloResponse<PagedResult<IllustSummaryDto>> {
    val resp = getFollowingFeed(restrict = restrict, limit = limit, cursor = cursor)
    if (!resp.ok || resp.data == null) return resp
    val settings = settingsRepository.load()
    val filtered = filterFollowingBookmarked(resp.data!!.items, settings)
    return PtiloResponse.success(resp.data!!.copy(items = filtered), meta = resp.meta)
}

suspend fun PixivUseCases.searchIllustrationsFiltered(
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
    val resp = searchIllustrations(
        query = query, sort = sort, aiFilter = aiFilter, r18Filter = r18Filter,
        sizeFilter = sizeFilter, searchTarget = searchTarget, startDate = startDate,
        endDate = endDate, minBookmarks = minBookmarks, limit = limit, offset = offset,
        cursor = cursor, filterMuted = filterMuted
    )
    if (!resp.ok || resp.data == null) return resp
    val settings = settingsRepository.load()
    val filtered = searchFilterBookmarked(resp.data!!.items, settings)
    return PtiloResponse.success(resp.data!!.copy(items = filtered), meta = resp.meta)
}

suspend fun PixivUseCases.getHomeFeedFiltered(
    mode: String = "day",
    limit: Int = 30,
    cursor: String? = null,
    date: String? = null,
    filterMuted: Boolean = false
): PtiloResponse<PagedResult<IllustSummaryDto>> {
    return if (mode == "recommended") {
        getRecommendedFeedFiltered(limit, cursor, filterMuted)
    } else {
        val resp = getHomeFeed(mode = mode, limit = limit, cursor = cursor, date = date, filterMuted = filterMuted)
        if (!resp.ok || resp.data == null) return resp
        val settings = settingsRepository.load()
        val filtered = filterRankBookmarked(resp.data!!.items, settings)
        PtiloResponse.success(resp.data!!.copy(items = filtered), meta = resp.meta)
    }
}

// ── 现有 Shaft 全量业务接口（带标签收藏、追更、评论、举报与通知） ──────

suspend fun PixivUseCases.getAllIllustBookmarkTags(
    restrict: String? = null,
    cursor: String? = null,
    workTagNames: List<String> = emptyList()
): PtiloResponse<PagedResult<BookmarkTagDto>> {
    val active = accountRepository.getActiveAccount()
        ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "查看收藏标签需要先登录 Pixiv 账号")
    val settings = settingsRepository.load()
    val effectiveRestrict = restrict ?: defaultBookmarkRestrict(settings)
    return runCatching {
        val paged = pixivGateway.getAllIllustBookmarkTags(settings, active.userId, effectiveRestrict, cursor)
        val transformedItems = resolveBookmarkTagsSelection(paged.items, workTagNames, settings.starWithTagSelectAll)
        PtiloResponse.success(
            data = PagedResult(items = transformedItems, nextCursor = paged.nextCursor),
            meta = PtiloMeta(command = "bookmarks.tags", activeUserId = active.userId)
        )
    }.getOrElse { err ->
        PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取收藏标签列表失败", retryable = true)
    }
}

suspend fun PixivUseCases.getAllNovelBookmarkTags(
    restrict: String? = null,
    cursor: String? = null,
    workTagNames: List<String> = emptyList()
): PtiloResponse<PagedResult<BookmarkTagDto>> {
    val active = accountRepository.getActiveAccount()
        ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "查看小说收藏标签需要先登录 Pixiv 账号")
    val settings = settingsRepository.load()
    val effectiveRestrict = restrict ?: defaultBookmarkRestrict(settings)
    return runCatching {
        val paged = pixivGateway.getAllNovelBookmarkTags(settings, active.userId, effectiveRestrict, cursor)
        val transformedItems = resolveBookmarkTagsSelection(paged.items, workTagNames, settings.starWithTagSelectAll)
        PtiloResponse.success(
            data = PagedResult(items = transformedItems, nextCursor = paged.nextCursor),
            meta = PtiloMeta(command = "novel.bookmarks.tags", activeUserId = active.userId)
        )
    }.getOrElse { err ->
        PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取小说收藏标签列表失败", retryable = true)
    }
}

suspend fun PixivUseCases.getWatchlistManga(cursor: String? = null): PtiloResponse<PagedResult<WatchlistSeriesDto>> {
    val active = accountRepository.getActiveAccount()
        ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "查看追更列表需要先登录 Pixiv 账号")
    val settings = settingsRepository.load()
    return runCatching {
        val paged = pixivGateway.getWatchlistManga(settings, cursor)
        PtiloResponse.success(
            data = PagedResult(items = paged.items, nextCursor = paged.nextCursor),
            meta = PtiloMeta(command = "watchlist.manga", activeUserId = active.userId)
        )
    }.getOrElse { err ->
        PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取漫画追更列表失败", retryable = true)
    }
}

suspend fun PixivUseCases.getWatchlistNovel(cursor: String? = null): PtiloResponse<PagedResult<WatchlistSeriesDto>> {
    val active = accountRepository.getActiveAccount()
        ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "查看追更列表需要先登录 Pixiv 账号")
    val settings = settingsRepository.load()
    return runCatching {
        val paged = pixivGateway.getWatchlistNovel(settings, cursor)
        PtiloResponse.success(
            data = PagedResult(items = paged.items, nextCursor = paged.nextCursor),
            meta = PtiloMeta(command = "watchlist.novel", activeUserId = active.userId)
        )
    }.getOrElse { err ->
        PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取小说追更列表失败", retryable = true)
    }
}

suspend fun PixivUseCases.addWatchlistManga(seriesId: Long): PtiloResponse<Map<String, String>> {
    val active = accountRepository.getActiveAccount()
        ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "添加追更需要先登录 Pixiv 账号")
    val settings = settingsRepository.load()
    return runCatching {
        pixivGateway.addWatchlistManga(settings, seriesId)
        PtiloResponse.success(
            mapOf("seriesId" to seriesId.toString(), "status" to "added"),
            meta = PtiloMeta(command = "watchlist.manga.add", activeUserId = active.userId)
        )
    }.getOrElse { err ->
        PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "添加漫画追更失败", retryable = true)
    }
}

suspend fun PixivUseCases.deleteWatchlistManga(seriesId: Long): PtiloResponse<Map<String, String>> {
    val active = accountRepository.getActiveAccount()
        ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "取消追更需要先登录 Pixiv 账号")
    val settings = settingsRepository.load()
    return runCatching {
        pixivGateway.deleteWatchlistManga(settings, seriesId)
        PtiloResponse.success(
            mapOf("seriesId" to seriesId.toString(), "status" to "removed"),
            meta = PtiloMeta(command = "watchlist.manga.remove", activeUserId = active.userId)
        )
    }.getOrElse { err ->
        PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "取消漫画追更失败", retryable = true)
    }
}

suspend fun PixivUseCases.addWatchlistNovel(seriesId: Long): PtiloResponse<Map<String, String>> {
    val active = accountRepository.getActiveAccount()
        ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "添加追更需要先登录 Pixiv 账号")
    val settings = settingsRepository.load()
    return runCatching {
        pixivGateway.addWatchlistNovel(settings, seriesId)
        PtiloResponse.success(
            mapOf("seriesId" to seriesId.toString(), "status" to "added"),
            meta = PtiloMeta(command = "watchlist.novel.add", activeUserId = active.userId)
        )
    }.getOrElse { err ->
        PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "添加小说追更失败", retryable = true)
    }
}

suspend fun PixivUseCases.deleteWatchlistNovel(seriesId: Long): PtiloResponse<Map<String, String>> {
    val active = accountRepository.getActiveAccount()
        ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "取消追更需要先登录 Pixiv 账号")
    val settings = settingsRepository.load()
    return runCatching {
        pixivGateway.deleteWatchlistNovel(settings, seriesId)
        PtiloResponse.success(
            mapOf("seriesId" to seriesId.toString(), "status" to "removed"),
            meta = PtiloMeta(command = "watchlist.novel.remove", activeUserId = active.userId)
        )
    }.getOrElse { err ->
        PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "取消小说追更失败", retryable = true)
    }
}

suspend fun PixivUseCases.getNovelComments(novelId: Long, cursor: String? = null): PtiloResponse<PagedResult<IllustCommentDto>> {
    val settings = settingsRepository.load()
    return runCatching {
        val paged = pixivGateway.getNovelComments(settings, novelId, cursor)
        PtiloResponse.success(
            data = PagedResult(items = paged.items, nextCursor = paged.nextCursor),
            meta = PtiloMeta(command = "novel.comments")
        )
    }.getOrElse { err ->
        PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取小说评论失败", retryable = true)
    }
}

suspend fun PixivUseCases.postNovelComment(
    novelId: Long,
    comment: String,
    parentCommentId: Long? = null,
    stampId: Long? = null
): PtiloResponse<Map<String, String>> {
    val active = accountRepository.getActiveAccount()
        ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "发表评论需要先登录 Pixiv 账号")
    if (comment.isBlank() && stampId == null) {
        return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "评论内容不能为空")
    }
    val settings = settingsRepository.load()
    return runCatching {
        pixivGateway.postNovelComment(settings, novelId, comment, parentCommentId, stampId)
        PtiloResponse.success(
            data = mapOf("novelId" to novelId.toString(), "status" to "posted"),
            meta = PtiloMeta(command = "novel.comment.add", activeUserId = active.userId)
        )
    }.getOrElse { err ->
        PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "发表小说评论失败", retryable = true)
    }
}

suspend fun PixivUseCases.getCommentReplies(type: String = "illust", commentId: Long, cursor: String? = null): PtiloResponse<PagedResult<IllustCommentDto>> {
    val settings = settingsRepository.load()
    return runCatching {
        val paged = pixivGateway.getCommentReplies(settings, type, commentId, cursor)
        PtiloResponse.success(
            data = PagedResult(items = paged.items, nextCursor = paged.nextCursor),
            meta = PtiloMeta(command = "comment.replies")
        )
    }.getOrElse { err ->
        PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取评论回复失败", retryable = true)
    }
}

suspend fun PixivUseCases.deleteComment(type: String = "illust", commentId: Long): PtiloResponse<Map<String, String>> {
    val active = accountRepository.getActiveAccount()
        ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "删除评论需要先登录 Pixiv 账号")
    val settings = settingsRepository.load()
    return runCatching {
        pixivGateway.deleteComment(settings, type, commentId)
        PtiloResponse.success(
            data = mapOf("commentId" to commentId.toString(), "status" to "deleted"),
            meta = PtiloMeta(command = "comment.delete", activeUserId = active.userId)
        )
    }.getOrElse { err ->
        PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "删除评论失败", retryable = true)
    }
}

suspend fun PixivUseCases.getCommentStamps(): PtiloResponse<List<org.ptilo.core.contracts.CommentStampDto>> {
    val settings = settingsRepository.load()
    return runCatching {
        val stamps = pixivGateway.getCommentStamps(settings)
        PtiloResponse.success(stamps, meta = PtiloMeta(command = "comment.stamps"))
    }.getOrElse { err ->
        PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取评论表情失败", retryable = true)
    }
}

suspend fun PixivUseCases.getIllustReportTopics(): PtiloResponse<List<ReportTopicDto>> {
    val settings = settingsRepository.load()
    return runCatching {
        val topics = pixivGateway.getIllustReportTopics(settings)
        PtiloResponse.success(topics, meta = PtiloMeta(command = "illust.report.topics"))
    }.getOrElse { err ->
        PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取举报主题失败", retryable = true)
    }
}

suspend fun PixivUseCases.postIllustReport(illustId: Long, topicId: Int, description: String): PtiloResponse<Map<String, String>> {
    val active = accountRepository.getActiveAccount()
        ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "举报作品需要先登录 Pixiv 账号")
    val settings = settingsRepository.load()
    return runCatching {
        pixivGateway.postIllustReport(settings, illustId, topicId, description)
        PtiloResponse.success(
            data = mapOf("illustId" to illustId.toString(), "status" to "reported"),
            meta = PtiloMeta(command = "illust.report.submit", activeUserId = active.userId)
        )
    }.getOrElse { err ->
        PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "提交举报失败", retryable = true)
    }
}

suspend fun PixivUseCases.getNotifications(cursor: String? = null): PtiloResponse<PagedResult<NotificationItemDto>> {
    val active = accountRepository.getActiveAccount()
        ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "查看通知需要先登录 Pixiv 账号")
    val settings = settingsRepository.load()
    return runCatching {
        val paged = pixivGateway.getNotifications(settings, cursor)
        PtiloResponse.success(
            data = PagedResult(items = paged.items, nextCursor = paged.nextCursor),
            meta = PtiloMeta(command = "notifications.list", activeUserId = active.userId)
        )
    }.getOrElse { err ->
        PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取通知列表失败", retryable = true)
    }
}
