package org.nsh07.pomodoro.ui.recall.sources

import java.time.LocalDate
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.nsh07.pomodoro.ui.quickreview.QuickReviewSourceException
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.searchIllustrationsV3
import org.ptilo.core.domain.AiFilterMode
import org.ptilo.core.domain.R18FilterMode
import org.ptilo.core.domain.SearchSortType
import org.ptilo.core.domain.randomUuidString
import org.ptilo.core.domain.recall.RecallCapability
import org.ptilo.core.domain.recall.RecallContentTypes
import org.ptilo.core.domain.recall.RecallCursor
import org.ptilo.core.domain.recall.RecallDataSource
import org.ptilo.core.domain.recall.RecallPage
import org.ptilo.core.domain.recall.RecallSession
import org.ptilo.core.domain.recall.RecallSessionRequest
import org.ptilo.core.domain.recall.RecallSourceDescriptor

internal class SearchRecallSource(
    private val pixiv: PixivUseCases
) : RecallDataSource {
    override val descriptor: RecallSourceDescriptor = RecallSourceDescriptor(
        id = RecallSourceIds.SEARCH_WORKS,
        name = "搜索结果",
        description = "按关键词与过滤条件回顾插画、小说或画师搜索结果",
        supportedContentTypes = setOf(
            RecallContentTypes.ARTWORK,
            RecallContentTypes.NOVEL,
            RecallContentTypes.ARTIST
        ),
        capabilities = setOf(
            RecallCapability.PAGINATION,
            RecallCapability.REFRESH,
            RecallCapability.RESTORE_CONTEXT,
            RecallCapability.READ_TRACKING,
            RecallCapability.FILTER_READ,
            RecallCapability.STATISTICS
        )
    )

    override suspend fun createSession(request: RecallSessionRequest): RecallSession = RecallSession(
        sessionId = request.existingSessionId ?: randomUuidString(),
        sourceId = descriptor.id,
        accountId = request.accountId,
        parameters = request.parameters,
        readScope = request.readScope
    )

    override suspend fun loadPage(session: RecallSession, cursor: RecallCursor?): RecallPage {
        pixiv.ensureActiveRecallAccount(session.accountId)
        val query = session.parameters["query"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (query.isEmpty() && cursor == null) {
            throw QuickReviewSourceException("请先提供搜索关键词。")
        }
        val contentType = session.parameters["contentType"]?.jsonPrimitive?.contentOrNull ?: RecallContentTypes.ARTWORK
        val sort = session.parameters["sort"]?.jsonPrimitive?.contentOrNull?.let { name ->
            SearchSortType.entries.find { it.name == name }
        }
        return when (contentType) {
            RecallContentTypes.ARTIST -> {
                val offset = recallSearchUserOffset(cursor?.value)
                val response = pixiv.searchUsers(query = query, limit = 30, offset = offset)
                pixiv.ensureActiveRecallAccount(session.accountId)
                val page = response.data ?: throw QuickReviewSourceException(response.error?.message ?: "搜索画师失败")
                RecallPage(
                    items = page.items.map { it.toRecallItem(descriptor.id) },
                    nextCursor = page.nextCursor?.let { RecallCursor(it) },
                    hasMore = page.nextCursor != null
                )
            }
            RecallContentTypes.NOVEL -> {
                validateRecallCursor(cursor?.value, "/v1/search/novel")
                val response = pixiv.searchNovels(query = query, sort = sort, limit = 30, cursor = cursor?.value)
                pixiv.ensureActiveRecallAccount(session.accountId)
                val page = response.data ?: throw QuickReviewSourceException(response.error?.message ?: "搜索小说失败")
                RecallPage(
                    items = page.items.map { it.toRecallItem(descriptor.id) },
                    nextCursor = page.nextCursor?.let { RecallCursor(it) },
                    hasMore = page.nextCursor != null
                )
            }
            else -> {
                val aiFilter = session.parameters["aiFilter"]?.jsonPrimitive?.contentOrNull?.let { n ->
                    AiFilterMode.entries.find { it.name == n }
                }
                val r18Filter = session.parameters["r18Filter"]?.jsonPrimitive?.contentOrNull?.let { n ->
                    R18FilterMode.entries.find { it.name == n }
                }
                val minBookmarks = session.parameters["minBookmarks"]?.jsonPrimitive?.intOrNull ?: 0
                validateRecallCursor(cursor?.value, "/v1/search/illust")
                val filter = (session.parameters["filterV3"] as? JsonObject)?.toRecallSearchFilter()
                val response = if (filter != null) {
                    pixiv.searchIllustrationsV3(query, filter, LocalDate.now().toString(), limit = Int.MAX_VALUE, cursor = cursor?.value)
                } else pixiv.searchIllustrations(
                    query = query,
                    sort = sort,
                    aiFilter = aiFilter,
                    r18Filter = r18Filter,
                    minBookmarks = minBookmarks,
                    limit = Int.MAX_VALUE,
                    cursor = cursor?.value
                )
                pixiv.ensureActiveRecallAccount(session.accountId)
                val page = response.data ?: throw QuickReviewSourceException(response.error?.message ?: "搜索作品失败")
                RecallPage(
                    items = page.items.map { it.toRecallItem(descriptor.id) },
                    nextCursor = page.nextCursor?.let { RecallCursor(it) },
                    hasMore = page.nextCursor != null
                )
            }
        }
    }
}

private fun recallSearchUserOffset(cursor: String?): Int {
    if (cursor == null) return 0
    cursor.toIntOrNull()?.takeIf { it >= 0 }?.let { return it }
    validateRecallCursor(cursor, "/v1/search/user")
    return cursor.substringAfter("?", "").split('&').firstNotNullOfOrNull { field ->
        field.takeIf { it.startsWith("offset=") }?.substringAfter('=')?.toIntOrNull()?.takeIf { it >= 0 }
    } ?: throw QuickReviewSourceException("搜索画师返回了无效的分页位置。")
}
