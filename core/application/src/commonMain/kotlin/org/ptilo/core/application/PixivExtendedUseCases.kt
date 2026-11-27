package org.ptilo.core.application

import kotlinx.coroutines.CancellationException
import org.ptilo.core.contracts.CommentPageDto
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.IllustLikerDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSeriesDetailDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.contracts.PagedResult
import org.ptilo.core.contracts.PixivisionArticleDetailDto
import org.ptilo.core.contracts.PtiloMeta
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.core.contracts.ReportSubmitResultDto
import org.ptilo.core.contracts.ReportTopicDto
import org.ptilo.core.contracts.RequestPlanDetailDto
import org.ptilo.core.contracts.UserWorkTagDto
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.DiscoverRankingSpec
import org.ptilo.core.domain.DiscoverRoutingCatalog
import org.ptilo.core.domain.MuteRepository
import org.ptilo.core.domain.PixivExtendedGateway
import org.ptilo.core.domain.PixivIllust
import org.ptilo.core.domain.PixivNovel
import org.ptilo.core.domain.SettingsRepository
import org.ptilo.core.domain.ShaftSearchFilterV3
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.core.domain.toWorkTagDetails

/**
 * Wave 0 / P0 Pixiv 扩展用例集：
 * 画师全量标签与按标签筛选、Pixivision 文章详情、点赞用户列表、约稿方案、V3 富评论、举报、V3 小说搜索与系列聚合。
 */
class PixivExtendedUseCases(
    private val extendedGateway: PixivExtendedGateway,
    private val accountRepository: AccountRepository,
    private val settingsRepository: SettingsRepository,
    private val muteRepository: MuteRepository? = null
) {

    fun listDiscoverRankings(includeR18: Boolean = false): List<DiscoverRankingSpec> =
        if (includeR18) DiscoverRoutingCatalog.allRankings
        else DiscoverRoutingCatalog.allRankings.filterNot { it.isR18 }

    fun resolveRankingSpec(key: String): DiscoverRankingSpec? =
        DiscoverRoutingCatalog.findByKey(key)

    suspend fun getUserWorkTags(userId: Long, category: String = "illusts"): PtiloResponse<List<UserWorkTagDto>> {
        val start = currentTimeMillis()
        if (userId <= 0L) return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "画师 ID 无效")
        val settings = settingsRepository.load()
        return runCatching {
            val tags = extendedGateway.getUserWorkTags(settings, userId, category)
            PtiloResponse.success(
                data = tags,
                meta = PtiloMeta("user.work_tags", currentTimeMillis() - start, accountRepository.getActiveAccount()?.userId)
            )
        }.getOrElse { err ->
            if (err is CancellationException) throw err
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取画师作品标签失败", retryable = true)
        }
    }

    suspend fun getUserIllustsByTag(
        userId: Long,
        tag: String,
        type: String = "illusts",
        offset: Int = 0,
        cursor: String? = null
    ): PtiloResponse<PagedResult<IllustSummaryDto>> {
        val start = currentTimeMillis()
        if (userId <= 0L || tag.isBlank()) {
            return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "画师 ID 或标签不能为空")
        }
        val settings = settingsRepository.load()
        return runCatching {
            val paged = extendedGateway.getUserIllustsByTag(settings, userId, tag.trim(), type, offset, cursor)
            val items = paged.items
                .filterNot { settings.filterMutedInFeeds && isIllustMuted(it) }
                .map { it.toSummaryDto() }
            PtiloResponse.success(
                data = PagedResult(items = items, nextCursor = paged.nextCursor),
                meta = PtiloMeta("user.illusts_by_tag", currentTimeMillis() - start, accountRepository.getActiveAccount()?.userId)
            )
        }.getOrElse { err ->
            if (err is CancellationException) throw err
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "按标签筛选画师作品失败", retryable = true)
        }
    }

    suspend fun getUserNovelsByTag(
        userId: Long,
        tag: String,
        offset: Int = 0,
        cursor: String? = null
    ): PtiloResponse<PagedResult<NovelSummaryDto>> {
        val start = currentTimeMillis()
        if (userId <= 0L || tag.isBlank()) {
            return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "画师 ID 或标签不能为空")
        }
        val settings = settingsRepository.load()
        return runCatching {
            val paged = extendedGateway.getUserNovelsByTag(settings, userId, tag.trim(), offset, cursor)
            val items = paged.items
                .filterNot { settings.filterMutedInFeeds && isNovelMuted(it) }
                .map { it.toSummaryDto() }
            PtiloResponse.success(
                data = PagedResult(items = items, nextCursor = paged.nextCursor),
                meta = PtiloMeta("user.novels_by_tag", currentTimeMillis() - start, accountRepository.getActiveAccount()?.userId)
            )
        }.getOrElse { err ->
            if (err is CancellationException) throw err
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "按标签筛选作者小说失败", retryable = true)
        }
    }

    suspend fun getPixivisionArticleDetail(articleId: Long): PtiloResponse<PixivisionArticleDetailDto> {
        val start = currentTimeMillis()
        if (articleId <= 0L) return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "特辑文章 ID 无效")
        val settings = settingsRepository.load()
        return runCatching {
            val detail = extendedGateway.getPixivisionArticleDetail(settings, articleId)
            PtiloResponse.success(
                data = detail,
                meta = PtiloMeta("pixivision.detail", currentTimeMillis() - start, accountRepository.getActiveAccount()?.userId)
            )
        }.getOrElse { err ->
            if (err is CancellationException) throw err
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取 Pixivision 文章详情失败", retryable = true)
        }
    }

    suspend fun getIllustLikers(illustId: Long, cursor: String? = null): PtiloResponse<PagedResult<IllustLikerDto>> {
        val start = currentTimeMillis()
        if (illustId <= 0L) return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "作品 ID 无效")
        val settings = settingsRepository.load()
        return runCatching {
            val paged = extendedGateway.getIllustLikers(settings, illustId, cursor)
            PtiloResponse.success(
                data = PagedResult(items = paged.items, nextCursor = paged.nextCursor),
                meta = PtiloMeta("illust.likers", currentTimeMillis() - start, accountRepository.getActiveAccount()?.userId)
            )
        }.getOrElse { err ->
            if (err is CancellationException) throw err
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取作品点赞用户失败", retryable = true)
        }
    }

    suspend fun getNovelLikers(novelId: Long, cursor: String? = null): PtiloResponse<PagedResult<IllustLikerDto>> {
        val start = currentTimeMillis()
        if (novelId <= 0L) return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "小说 ID 无效")
        val settings = settingsRepository.load()
        return runCatching {
            val paged = extendedGateway.getNovelLikers(settings, novelId, cursor)
            PtiloResponse.success(
                data = PagedResult(items = paged.items, nextCursor = paged.nextCursor),
                meta = PtiloMeta("novel.likers", currentTimeMillis() - start, accountRepository.getActiveAccount()?.userId)
            )
        }.getOrElse { err ->
            if (err is CancellationException) throw err
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取小说点赞用户失败", retryable = true)
        }
    }

    suspend fun getUserRequestPlans(userId: Long): PtiloResponse<List<RequestPlanDetailDto>> {
        val start = currentTimeMillis()
        if (userId <= 0L) return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "画师 ID 无效")
        val settings = settingsRepository.load()
        return runCatching {
            val plans = extendedGateway.getUserRequestPlans(settings, userId)
            PtiloResponse.success(
                data = plans,
                meta = PtiloMeta("user.request_plans", currentTimeMillis() - start, accountRepository.getActiveAccount()?.userId)
            )
        }.getOrElse { err ->
            if (err is CancellationException) throw err
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取约稿方案失败", retryable = true)
        }
    }

    suspend fun getIllustCommentsV3(illustId: Long, cursor: String? = null): PtiloResponse<CommentPageDto> {
        val start = currentTimeMillis()
        if (illustId <= 0L) return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "作品 ID 无效")
        val settings = settingsRepository.load()
        return runCatching {
            val page = extendedGateway.getIllustCommentsV3(settings, illustId, cursor)
            PtiloResponse.success(
                data = page,
                meta = PtiloMeta("illust.comments.v3", currentTimeMillis() - start, accountRepository.getActiveAccount()?.userId)
            )
        }.getOrElse { err ->
            if (err is CancellationException) throw err
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取评论失败", retryable = true)
        }
    }

    suspend fun postIllustCommentRich(
        illustId: Long,
        comment: String = "",
        parentCommentId: Long? = null,
        stampId: Long? = null
    ): PtiloResponse<IllustCommentDto> {
        val start = currentTimeMillis()
        val active = accountRepository.getActiveAccount()
            ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "发表评论需要先登录 Pixiv 账号")
        if (comment.isBlank() && stampId == null) {
            return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "评论内容与表情贴图不能同时为空")
        }
        val settings = settingsRepository.load()
        return runCatching {
            val posted = extendedGateway.postIllustCommentRich(settings, illustId, comment, parentCommentId, stampId)
            PtiloResponse.success(
                data = posted,
                meta = PtiloMeta("illust.comments.post_rich", currentTimeMillis() - start, active.userId)
            )
        }.getOrElse { err ->
            if (err is CancellationException) throw err
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "发表评论失败", retryable = true)
        }
    }

    suspend fun getNovelReportTopics(): PtiloResponse<List<ReportTopicDto>> {
        val settings = settingsRepository.load()
        return runCatching {
            PtiloResponse.success(extendedGateway.getNovelReportTopics(settings), meta = PtiloMeta("novel.report.topics"))
        }.getOrElse { err ->
            if (err is CancellationException) throw err
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取小说举报原因失败", retryable = true)
        }
    }

    suspend fun submitNovelReport(novelId: Long, topicId: Int, description: String): PtiloResponse<ReportSubmitResultDto> {
        val active = accountRepository.getActiveAccount()
            ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "提交举报需要先登录 Pixiv 账号")
        if (novelId <= 0L || topicId <= 0) {
            return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "举报目标或原因无效")
        }
        val settings = settingsRepository.load()
        return runCatching {
            val result = extendedGateway.postNovelReport(settings, novelId, topicId, description)
            PtiloResponse.success(result, meta = PtiloMeta("novel.report.submit", activeUserId = active.userId))
        }.getOrElse { err ->
            if (err is CancellationException) throw err
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "提交小说举报失败", retryable = true)
        }
    }

    suspend fun getUserReportTopics(): PtiloResponse<List<ReportTopicDto>> {
        val settings = settingsRepository.load()
        return runCatching {
            PtiloResponse.success(extendedGateway.getUserReportTopics(settings), meta = PtiloMeta("user.report.topics"))
        }.getOrElse { err ->
            if (err is CancellationException) throw err
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取用户举报原因失败", retryable = true)
        }
    }

    suspend fun submitUserReport(userId: Long, topicId: Int, description: String): PtiloResponse<ReportSubmitResultDto> {
        val active = accountRepository.getActiveAccount()
            ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "提交举报需要先登录 Pixiv 账号")
        if (userId <= 0L || topicId <= 0) {
            return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "举报目标或原因无效")
        }
        val settings = settingsRepository.load()
        return runCatching {
            val result = extendedGateway.postUserReport(settings, userId, topicId, description)
            PtiloResponse.success(result, meta = PtiloMeta("user.report.submit", activeUserId = active.userId))
        }.getOrElse { err ->
            if (err is CancellationException) throw err
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "提交用户举报失败", retryable = true)
        }
    }

    suspend fun searchNovelsV3(
        query: String,
        filter: ShaftSearchFilterV3,
        todayIso: String,
        offset: Int = 0,
        cursor: String? = null
    ): PtiloResponse<PagedResult<NovelSummaryDto>> {
        val start = currentTimeMillis()
        if (query.isBlank() && cursor.isNullOrBlank()) {
            return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "搜索关键词不能为空")
        }
        val settings = settingsRepository.load()
        return runCatching {
            val paged = extendedGateway.searchNovelsV3(settings, query.trim(), filter, todayIso, offset, cursor)
            val items = paged.items
                .filterNot { settings.filterMutedInFeeds && isNovelMuted(it) }
                .map { it.toSummaryDto() }
            PtiloResponse.success(
                data = PagedResult(items = items, nextCursor = paged.nextCursor),
                meta = PtiloMeta("search.novels.v3", currentTimeMillis() - start, accountRepository.getActiveAccount()?.userId)
            )
        }.getOrElse { err ->
            if (err is CancellationException) throw err
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "V3 小说搜索失败", retryable = true)
        }
    }

    suspend fun searchNovelsGroupedBySeries(
        query: String,
        filter: ShaftSearchFilterV3,
        todayIso: String,
        offset: Int = 0,
        cursor: String? = null
    ): PtiloResponse<PagedResult<NovelSeriesDetailDto>> {
        val start = currentTimeMillis()
        if (query.isBlank() && cursor.isNullOrBlank()) {
            return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "搜索关键词不能为空")
        }
        val settings = settingsRepository.load()
        return runCatching {
            val paged = extendedGateway.searchNovelsGroupedBySeries(settings, query.trim(), filter, todayIso, offset, cursor)
            PtiloResponse.success(
                data = PagedResult(items = paged.items, nextCursor = paged.nextCursor),
                meta = PtiloMeta("search.novels.series", currentTimeMillis() - start, accountRepository.getActiveAccount()?.userId)
            )
        }.getOrElse { err ->
            if (err is CancellationException) throw err
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "小说系列聚合搜索失败", retryable = true)
        }
    }

    private fun isIllustMuted(illust: PixivIllust): Boolean {
        val repo = muteRepository ?: return false
        if (repo.isWorkMuted(illust.id, "illust")) return true
        if (repo.isUserMuted(illust.user.id)) return true
        return illust.tags.any { t ->
            repo.isTagMuted(t.name) || (t.translatedName?.let { repo.isTagMuted(it) } == true)
        }
    }

    private fun isNovelMuted(novel: PixivNovel): Boolean {
        val repo = muteRepository ?: return false
        if (repo.isWorkMuted(novel.id, "novel")) return true
        if (repo.isUserMuted(novel.user.id)) return true
        return novel.tags.any { t ->
            repo.isTagMuted(t.name) || (t.translatedName?.let { repo.isTagMuted(it) } == true)
        }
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
        previewUrl = previewUrl,
        pageUrls = pagePreviewUrls.ifEmpty { pageUrls },
        seriesId = seriesId,
        seriesTitle = seriesTitle,
        type = type,
        authorAvatarUrl = user.avatarUrl,
        tagDetails = tags.toWorkTagDetails(),
        createDate = createDate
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
        tags = tags.map { it.translatedName ?: it.name }.filter { it.isNotBlank() },
        coverUrl = coverUrl,
        caption = caption,
        authorAvatarUrl = user.avatarUrl,
        tagDetails = tags.toWorkTagDetails()
    )
}
