package org.ptilo.infrastructure.network.shaft

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import okhttp3.FormBody
import okhttp3.Request
import okhttp3.ResponseBody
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
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.AuthGateway
import org.ptilo.core.domain.PagedItems
import org.ptilo.core.domain.PixivExtendedGateway
import org.ptilo.core.domain.PixivIllust
import org.ptilo.core.domain.PixivNovel
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.ShaftSearchFilterV3
import org.ptilo.core.domain.ShaftSearchTarget
import org.ptilo.core.domain.ShaftSortType
import org.ptilo.core.domain.effectiveWord
import org.ptilo.core.domain.resolvedDateRange
import org.ptilo.infrastructure.network.PixivNetworkFactory
import retrofit2.Retrofit
import java.io.IOException

/**
 * 薄适配器：直接调用由 Gradle 从 `upstream/pixiv-shaft` 同步生成的
 * [ShaftExtendedAppApi]（源自 `ceui/pixiv/api/API.kt`）与 [ShaftExtendedWebApi]（源自 `ceui/pixiv/api/PixivWebApi.kt`），
 * 保证上游更新可直接通过 `git submodule update --remote` 同步生效。
 */
class ShaftExtendedAdapter(
    private val accountRepository: AccountRepository,
    private val authGateway: AuthGateway
) : PixivExtendedGateway {

    private val apiHost = "https://app-api.pixiv.net/"
    private val webHost = "https://www.pixiv.net/"
    private val pixivisionHost = "https://www.pixivision.net"
    private val json = Json { ignoreUnknownKeys = true }
    private val refreshLock = Any()

    private fun createClient(settings: PtiloSettings) = PixivNetworkFactory.createApiClient(
        settings = settings,
        bearerTokenProvider = { accountRepository.getActiveAccount()?.accessToken },
        onRefreshToken = {
            synchronized(refreshLock) {
                val active = accountRepository.getActiveAccount() ?: return@synchronized null
                authGateway.refreshToken(settings, active.refreshToken).getOrNull()?.let { refreshed ->
                    accountRepository.updateTokens(
                        active.userId,
                        refreshed.accessToken,
                        refreshed.refreshToken.ifBlank { active.refreshToken },
                        refreshed.expiresAt
                    )
                    refreshed.accessToken
                }
            }
        }
    )

    private fun appApi(settings: PtiloSettings): ShaftExtendedAppApi =
        Retrofit.Builder().baseUrl(apiHost).client(createClient(settings)).build()
            .create(ShaftExtendedAppApi::class.java)

    private fun webApi(settings: PtiloSettings, referer: String? = null): ShaftExtendedWebApi {
        val baseClient = createClient(settings)
        val client = if (referer.isNullOrBlank()) baseClient else baseClient.newBuilder()
            .addInterceptor { chain ->
                chain.proceed(chain.request().newBuilder().header("Referer", referer).build())
            }.build()
        return Retrofit.Builder().baseUrl(webHost).client(client).build()
            .create(ShaftExtendedWebApi::class.java)
    }

    private fun ResponseBody.toJsonObject(): JsonObject = use { body ->
        val raw = body.string()
        if (raw.isBlank()) JsonObject(emptyMap()) else json.parseToJsonElement(raw).jsonObject
    }

    override suspend fun getUserWorkTags(
        settings: PtiloSettings,
        userId: Long,
        category: String
    ): List<UserWorkTagDto> = withContext(Dispatchers.IO) {
        val safeCategory = when (category.lowercase()) {
            "manga" -> "manga"
            "novels", "novel" -> "novels"
            else -> "illusts"
        }
        val obj = webApi(settings, "${webHost}users/$userId")
            .getUserWorkTags(userId = userId, category = safeCategory)
            .toJsonObject()
        ShaftExtendedResponseParsers.parseUserWorkTags(obj)
    }

    override suspend fun getUserIllustsByTag(
        settings: PtiloSettings,
        userId: Long,
        tag: String,
        type: String,
        offset: Int,
        cursor: String?
    ): PagedItems<PixivIllust> = withContext(Dispatchers.IO) {
        val safeCategory = if (type.equals("manga", ignoreCase = true)) "manga" else "illusts"
        val effectiveOffset = cursor?.toIntOrNull() ?: offset
        val limit = 48
        val obj = webApi(settings, "${webHost}users/$userId")
            .getUserIllustsByTag(userId = userId, category = safeCategory, tag = tag, offset = effectiveOffset, limit = limit)
            .toJsonObject()
        ShaftExtendedResponseParsers.parseWebUserIllustsByTag(obj, effectiveOffset, limit)
    }

    override suspend fun getUserNovelsByTag(
        settings: PtiloSettings,
        userId: Long,
        tag: String,
        offset: Int,
        cursor: String?
    ): PagedItems<PixivNovel> = withContext(Dispatchers.IO) {
        val effectiveOffset = cursor?.toIntOrNull() ?: offset
        val limit = 48
        val obj = webApi(settings, "${webHost}users/$userId")
            .getUserNovelsByTag(userId = userId, tag = tag, offset = effectiveOffset, limit = limit)
            .toJsonObject()
        ShaftExtendedResponseParsers.parseWebUserNovelsByTag(obj, effectiveOffset, limit)
    }

    override suspend fun getPixivisionArticleDetail(
        settings: PtiloSettings,
        articleId: Long
    ): PixivisionArticleDetailDto = withContext(Dispatchers.IO) {
        val url = "$pixivisionHost/zh/a/$articleId"
        val html = appApi(settings).generalGet(url).use { it.string() }
        ShaftExtendedResponseParsers.parsePixivisionArticleHtml(articleId, html, url)
    }

    override suspend fun getIllustLikers(
        settings: PtiloSettings,
        illustId: Long,
        cursor: String?
    ): PagedItems<IllustLikerDto> = withContext(Dispatchers.IO) {
        val api = appApi(settings)
        val obj = if (!cursor.isNullOrBlank()) {
            api.generalGet(cursor).toJsonObject()
        } else {
            api.getUsersWhoLikeThisIllust(illustId).toJsonObject()
        }
        ShaftExtendedResponseParsers.parseLikersPage(obj)
    }

    override suspend fun getNovelLikers(
        settings: PtiloSettings,
        novelId: Long,
        cursor: String?
    ): PagedItems<IllustLikerDto> = withContext(Dispatchers.IO) {
        val api = appApi(settings)
        val obj = if (!cursor.isNullOrBlank()) {
            api.generalGet(cursor).toJsonObject()
        } else {
            api.getUsersWhoLikeThisNovel(novelId).toJsonObject()
        }
        ShaftExtendedResponseParsers.parseLikersPage(obj)
    }

    override suspend fun getUserRequestPlans(
        settings: PtiloSettings,
        userId: Long
    ): List<RequestPlanDetailDto> = withContext(Dispatchers.IO) {
        val obj = appApi(settings).getUserRequestPlans(userId).toJsonObject()
        ShaftExtendedResponseParsers.parseRequestPlans(obj, userId)
    }

    override suspend fun getIllustCommentsV3(
        settings: PtiloSettings,
        illustId: Long,
        cursor: String?
    ): CommentPageDto = withContext(Dispatchers.IO) {
        val api = appApi(settings)
        val obj = if (!cursor.isNullOrBlank()) {
            api.generalGet(cursor).toJsonObject()
        } else {
            api.getIllustComments(illustId).toJsonObject()
        }
        ShaftExtendedResponseParsers.parseCommentPageV3(obj)
    }

    override suspend fun postIllustCommentRich(
        settings: PtiloSettings,
        illustId: Long,
        comment: String,
        parentCommentId: Long?,
        stampId: Long?
    ): IllustCommentDto = withContext(Dispatchers.IO) {
        val obj = appApi(settings)
            .postIllustComment(illustId, comment.trim(), parentCommentId, stampId)
            .toJsonObject()
        val commentObj = obj["comment"] as? JsonObject
        if (commentObj != null) {
            ShaftExtendedResponseParsers.parseRichComment(commentObj)
        } else {
            IllustCommentDto(
                id = 0L,
                comment = comment.trim(),
                date = "",
                userId = accountRepository.getActiveAccount()?.userId ?: 0L,
                userName = accountRepository.getActiveAccount()?.userName.orEmpty(),
                parentCommentId = parentCommentId,
                stampId = stampId
            )
        }
    }

    override suspend fun getNovelReportTopics(settings: PtiloSettings): List<ReportTopicDto> = withContext(Dispatchers.IO) {
        val api = appApi(settings)
        val obj = runCatching { api.generalGet("${apiHost}v1/novel/report/topic-list").toJsonObject() }
            .getOrElse { api.getIllustReportTopicList().toJsonObject() }
        ShaftExtendedResponseParsers.parseReportTopics(obj)
    }

    override suspend fun postNovelReport(
        settings: PtiloSettings,
        novelId: Long,
        topicId: Int,
        description: String
    ): ReportSubmitResultDto = withContext(Dispatchers.IO) {
        postReportForm(settings, "${apiHost}v2/novel/report", "novel_id", novelId, topicId, description)
        ReportSubmitResultDto(ReportTargetType.NOVEL, novelId, topicId, accepted = true, message = "举报已提交")
    }

    override suspend fun getUserReportTopics(settings: PtiloSettings): List<ReportTopicDto> = withContext(Dispatchers.IO) {
        val api = appApi(settings)
        val obj = runCatching { api.generalGet("${apiHost}v1/user/report/topic-list").toJsonObject() }
            .getOrElse { api.getIllustReportTopicList().toJsonObject() }
        ShaftExtendedResponseParsers.parseReportTopics(obj)
    }

    override suspend fun postUserReport(
        settings: PtiloSettings,
        userId: Long,
        topicId: Int,
        description: String
    ): ReportSubmitResultDto = withContext(Dispatchers.IO) {
        postReportForm(settings, "${apiHost}v2/user/report", "user_id", userId, topicId, description)
        ReportSubmitResultDto(ReportTargetType.USER, userId, topicId, accepted = true, message = "举报已提交")
    }

    override suspend fun searchNovelsV3(
        settings: PtiloSettings,
        query: String,
        filter: ShaftSearchFilterV3,
        todayIso: String,
        offset: Int,
        cursor: String?
    ): PagedItems<PixivNovel> = withContext(Dispatchers.IO) {
        val api = appApi(settings)
        val obj = if (!cursor.isNullOrBlank()) {
            api.generalGet(cursor).toJsonObject()
        } else {
            val isPremium = accountRepository.getActiveAccount()?.isPremium == true
            val word = filter.effectiveWord(query)
            val sort = ShaftSortType.sanitize(filter.sort) ?: ShaftSortType.POPULAR_DESC
            val (start, end) = filter.resolvedDateRange(todayIso)
            val target = ShaftSearchTarget.toQueryValue(filter.searchTarget.apiValue)
            val ai = filter.aiMode.searchAiType()
            val body = if (ShaftSortType.usesPopularPreview(sort, isPremium)) {
                api.popularPreviewNovel(
                    word = word,
                    sort = sort,
                    search_target = target,
                    merge_plain_keyword_results = true,
                    include_translated_tag_results = true,
                    search_ai_type = ai,
                    bookmark_num_min = filter.bookmarkRange?.min,
                    bookmark_num_max = filter.bookmarkRange?.max,
                    lang = filter.lang,
                    start_date = start,
                    end_date = end
                )
            } else {
                api.searchNovel(
                    word = word,
                    sort = sort,
                    search_target = target,
                    merge_plain_keyword_results = true,
                    include_translated_tag_results = true,
                    search_ai_type = ai,
                    bookmark_num_min = filter.bookmarkRange?.min,
                    bookmark_num_max = filter.bookmarkRange?.max,
                    lang = filter.lang,
                    start_date = start,
                    end_date = end
                )
            }
            body.toJsonObject()
        }
        ShaftExtendedResponseParsers.parseNovelPage(obj)
    }

    override suspend fun searchNovelsGroupedBySeries(
        settings: PtiloSettings,
        query: String,
        filter: ShaftSearchFilterV3,
        todayIso: String,
        offset: Int,
        cursor: String?
    ): PagedItems<NovelSeriesDetailDto> = withContext(Dispatchers.IO) {
        val page = cursor?.toIntOrNull() ?: ((offset / 24) + 1).coerceAtLeast(1)
        val word = filter.effectiveWord(query)
        val sort = ShaftSortType.sanitize(filter.sort) ?: ShaftSortType.DATE_DESC
        val webOrder = when (sort) {
            ShaftSortType.DATE_ASC -> "date"
            ShaftSortType.POPULAR_DESC -> "popular_d"
            else -> "date_d"
        }
        val (start, end) = filter.resolvedDateRange(todayIso)
        val obj = webApi(settings, "${webHost}tags/$word/novels")
            .searchNovelsGroupedBySeries(
                word = word,
                wordQuery = word,
                page = page,
                groupBySeries = 1,
                order = webOrder,
                mode = "all",
                sMode = "s_tag",
                startDate = start,
                endDate = end,
                bookmarkMin = filter.bookmarkRange?.min,
                bookmarkMax = filter.bookmarkRange?.max,
                potentialViolationWorks = if (filter.includePotentialViolationWorks) 1 else 0
            )
            .toJsonObject()
        ShaftExtendedResponseParsers.parseNovelsGroupedBySeries(obj, currentPage = page)
    }

    private fun postReportForm(
        settings: PtiloSettings,
        url: String,
        idField: String,
        targetId: Long,
        topicId: Int,
        description: String
    ) {
        val form = FormBody.Builder()
            .add(idField, targetId.toString())
            .add("topic_id", topicId.toString())
            .add("description", description.trim())
            .build()
        val req = Request.Builder().url(url).post(form).build()
        createClient(settings).newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("Report HTTP ${resp.code}: ${resp.body?.string().orEmpty().take(160)}")
            }
        }
    }
}
