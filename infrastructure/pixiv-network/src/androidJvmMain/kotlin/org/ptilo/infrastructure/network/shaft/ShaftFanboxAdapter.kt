package org.ptilo.infrastructure.network.shaft

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody
import org.ptilo.core.contracts.FanboxCommentDto
import org.ptilo.core.contracts.FanboxCreatorDto
import org.ptilo.core.contracts.FanboxPlanDto
import org.ptilo.core.contracts.FanboxPostDto
import org.ptilo.core.domain.FanboxGateway
import org.ptilo.core.domain.PagedItems
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.infrastructure.network.PixivNetworkFactory
import retrofit2.Retrofit
import java.io.IOException

/**
 * pixiv FANBOX 网关适配器：
 * 直接复用由 `syncShaftCommunityAndFanboxApis` 从 `upstream/pixiv-shaft` `FanboxApi.kt` 同步生成的
 * [ShaftFanboxRawApi]，按上游 `FanboxHeaderInterceptor` 要求注入 `Origin` / `Referer` 与可选 Cookie。
 */
class ShaftFanboxAdapter(
    private val cookieProvider: () -> String? = { null },
    private val baseUrl: String = defaultHttpsOrigin("api.fanbox.cc"),
    private val originHeader: String = "https://www.fanbox.cc"
) : FanboxGateway {

    private val json = Json { ignoreUnknownKeys = true }

    private fun normalizedBase(): String = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"

    private fun fanboxClient(settings: PtiloSettings): OkHttpClient {
        val base = PixivNetworkFactory.createApiClient(settings = settings, bearerTokenProvider = { null })
        return base.newBuilder()
            .addInterceptor { chain ->
                val reqBuilder = chain.request().newBuilder()
                    .header("Origin", originHeader)
                    .header("Referer", "$originHeader/")
                cookieProvider()?.takeIf { it.isNotBlank() }?.let { reqBuilder.header("Cookie", it) }
                chain.proceed(reqBuilder.build())
            }
            .build()
    }

    private fun api(settings: PtiloSettings): ShaftFanboxRawApi =
        Retrofit.Builder().baseUrl(normalizedBase()).client(fanboxClient(settings)).build()
            .create(ShaftFanboxRawApi::class.java)

    private fun ResponseBody.toJsonObject(): JsonObject = use { body ->
        val raw = body.string()
        if (raw.isBlank()) JsonObject(emptyMap()) else json.parseToJsonElement(raw).jsonObject
    }

    private fun getRawJson(settings: PtiloSettings, url: String): JsonObject {
        val req = Request.Builder().url(url).get().build()
        fanboxClient(settings).newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("Fanbox HTTP ${resp.code}: ${resp.body?.string().orEmpty().take(120)}")
            }
            val raw = resp.body?.string().orEmpty()
            return if (raw.isBlank()) JsonObject(emptyMap()) else json.parseToJsonElement(raw).jsonObject
        }
    }

    override suspend fun getFanboxCreator(settings: PtiloSettings, creatorId: String): FanboxCreatorDto? =
        withContext(Dispatchers.IO) {
            val obj = getRawJson(settings, "${normalizedBase()}creator.get?creatorId=$creatorId")
            val body = obj["body"] as? JsonObject ?: return@withContext null
            ShaftCommunityResponseParsers.parseFanboxCreator(body).takeIf { it.creatorId.isNotBlank() }
        }

    override suspend fun getFanboxHomePosts(
        settings: PtiloSettings,
        limit: Int,
        cursor: String?
    ): PagedItems<FanboxPostDto> = withContext(Dispatchers.IO) {
        val fanboxApi = api(settings)
        val obj = if (!cursor.isNullOrBlank()) fanboxApi.postListHomeByUrl(cursor).toJsonObject()
        else fanboxApi.postListHome(limit).toJsonObject()
        ShaftCommunityResponseParsers.parseFanboxPostPage(obj)
    }

    override suspend fun getFanboxRecommendedCreators(
        settings: PtiloSettings,
        limit: Int
    ): List<FanboxCreatorDto> = withContext(Dispatchers.IO) {
        val obj = api(settings).creatorListRecommended(limit).toJsonObject()
        val body = obj["body"] as? JsonObject ?: return@withContext emptyList()
        val arr = body["creators"]?.jsonArray ?: return@withContext emptyList()
        arr.mapNotNull { el ->
            (el as? JsonObject)?.let(ShaftCommunityResponseParsers::parseFanboxCreator)
                ?.takeIf { it.creatorId.isNotBlank() }
        }
    }

    override suspend fun getFanboxCreatorPosts(
        settings: PtiloSettings,
        creatorId: String,
        limit: Int,
        cursor: String?
    ): PagedItems<FanboxPostDto> = withContext(Dispatchers.IO) {
        val url = cursor?.takeIf { it.isNotBlank() }
            ?: "${normalizedBase()}post.listCreator?creatorId=$creatorId&limit=$limit"
        val obj = getRawJson(settings, url)
        ShaftCommunityResponseParsers.parseFanboxPostPage(obj)
    }

    override suspend fun getFanboxPostDetail(settings: PtiloSettings, postId: String): FanboxPostDto? =
        withContext(Dispatchers.IO) {
            val obj = api(settings).postGet(postId).toJsonObject()
            val body = obj["body"] as? JsonObject ?: return@withContext null
            val postObj = (body["post"] as? JsonObject) ?: body
            ShaftCommunityResponseParsers.parseFanboxPost(postObj).takeIf { it.id.isNotBlank() }
        }

    override suspend fun getFanboxPostComments(
        settings: PtiloSettings,
        postId: String,
        limit: Int,
        cursor: String?
    ): PagedItems<FanboxCommentDto> = withContext(Dispatchers.IO) {
        val obj = if (!cursor.isNullOrBlank()) getRawJson(settings, cursor)
        else api(settings).postGetComments(postId, limit).toJsonObject()
        ShaftCommunityResponseParsers.parseFanboxCommentsPage(obj)
    }

    override suspend fun getFanboxCreatorPlans(settings: PtiloSettings, creatorId: String): List<FanboxPlanDto> =
        withContext(Dispatchers.IO) {
            val obj = api(settings).planListCreator(creatorId).toJsonObject()
            ShaftCommunityResponseParsers.parseFanboxPlans(obj)
        }

    companion object {
        private fun defaultHttpsOrigin(host: String): String = "https://$host/"
    }
}
