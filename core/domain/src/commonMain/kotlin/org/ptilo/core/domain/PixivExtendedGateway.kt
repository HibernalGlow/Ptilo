package org.ptilo.core.domain

import org.ptilo.core.contracts.CommentPageDto
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.IllustLikerDto
import org.ptilo.core.contracts.NovelSeriesDetailDto
import org.ptilo.core.contracts.PixivisionArticleDetailDto
import org.ptilo.core.contracts.ReportSubmitResultDto
import org.ptilo.core.contracts.ReportTargetType
import org.ptilo.core.contracts.ReportTopicDto
import org.ptilo.core.contracts.RequestPlanDetailDto
import org.ptilo.core.contracts.UserWorkTagDto

/**
 * Pixiv 扩展网关接口（独立于 [PixivGateway]，避免核心网关继续膨胀）。
 * 覆盖画师全量标签、按标签筛选、Pixivision 详情、点赞用户列表、约稿方案、富评论、小说/用户举报及 V3 小说检索。
 */
interface PixivExtendedGateway {

    suspend fun getUserWorkTags(
        settings: PtiloSettings,
        userId: Long,
        category: String = "illusts"
    ): List<UserWorkTagDto> = emptyList()

    suspend fun getUserIllustsByTag(
        settings: PtiloSettings,
        userId: Long,
        tag: String,
        type: String = "illusts",
        offset: Int = 0,
        cursor: String? = null
    ): PagedItems<PixivIllust> = PagedItems(emptyList())

    suspend fun getUserNovelsByTag(
        settings: PtiloSettings,
        userId: Long,
        tag: String,
        offset: Int = 0,
        cursor: String? = null
    ): PagedItems<PixivNovel> = PagedItems(emptyList())

    suspend fun getPixivisionArticleDetail(
        settings: PtiloSettings,
        articleId: Long
    ): PixivisionArticleDetailDto = PixivisionArticleDetailDto(id = articleId, title = "")

    suspend fun getIllustLikers(
        settings: PtiloSettings,
        illustId: Long,
        cursor: String? = null
    ): PagedItems<IllustLikerDto> = PagedItems(emptyList())

    suspend fun getNovelLikers(
        settings: PtiloSettings,
        novelId: Long,
        cursor: String? = null
    ): PagedItems<IllustLikerDto> = PagedItems(emptyList())

    suspend fun getUserRequestPlans(
        settings: PtiloSettings,
        userId: Long
    ): List<RequestPlanDetailDto> = emptyList()

    suspend fun getIllustCommentsV3(
        settings: PtiloSettings,
        illustId: Long,
        cursor: String? = null
    ): CommentPageDto = CommentPageDto()

    suspend fun postIllustCommentRich(
        settings: PtiloSettings,
        illustId: Long,
        comment: String = "",
        parentCommentId: Long? = null,
        stampId: Long? = null
    ): IllustCommentDto {
        throw UnsupportedOperationException("当前 Pixiv 扩展网关不支持发表富评论")
    }

    suspend fun getNovelReportTopics(
        settings: PtiloSettings
    ): List<ReportTopicDto> = emptyList()

    suspend fun postNovelReport(
        settings: PtiloSettings,
        novelId: Long,
        topicId: Int,
        description: String
    ): ReportSubmitResultDto = ReportSubmitResultDto(
        targetType = ReportTargetType.NOVEL,
        targetId = novelId,
        topicId = topicId,
        accepted = false,
        message = "当前 Pixiv 扩展网关不支持小说举报"
    )

    suspend fun getUserReportTopics(
        settings: PtiloSettings
    ): List<ReportTopicDto> = emptyList()

    suspend fun postUserReport(
        settings: PtiloSettings,
        userId: Long,
        topicId: Int,
        description: String
    ): ReportSubmitResultDto = ReportSubmitResultDto(
        targetType = ReportTargetType.USER,
        targetId = userId,
        topicId = topicId,
        accepted = false,
        message = "当前 Pixiv 扩展网关不支持用户举报"
    )

    suspend fun searchNovelsV3(
        settings: PtiloSettings,
        query: String,
        filter: ShaftSearchFilterV3,
        todayIso: String,
        offset: Int = 0,
        cursor: String? = null
    ): PagedItems<PixivNovel> = PagedItems(emptyList())

    suspend fun searchNovelsGroupedBySeries(
        settings: PtiloSettings,
        query: String,
        filter: ShaftSearchFilterV3,
        todayIso: String,
        offset: Int = 0,
        cursor: String? = null
    ): PagedItems<NovelSeriesDetailDto> = PagedItems(emptyList())
}
