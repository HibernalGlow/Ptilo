package org.nsh07.pomodoro.ui.recall.sources

import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.nsh07.pomodoro.ui.PtiloDiscoverWorkShelf
import org.nsh07.pomodoro.ui.ShaftDiscoverSubChannel
import org.nsh07.pomodoro.ui.quickreview.QuickReviewSourceException
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.PagedResult
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.core.domain.randomUuidString
import org.ptilo.core.domain.recall.*

internal class DiscoverRecallSource(private val pixiv: PixivUseCases) : RecallDataSource {
    override val descriptor = RecallSourceDescriptor(
        id = RecallSourceIds.DISCOVER_WORKS,
        name = "发现作品",
        supportedContentTypes = setOf(RecallContentTypes.ARTWORK, RecallContentTypes.NOVEL),
        capabilities = setOf(RecallCapability.PAGINATION, RecallCapability.REFRESH, RecallCapability.READ_TRACKING)
    )

    override suspend fun createSession(request: RecallSessionRequest) = RecallSession(
        request.existingSessionId ?: randomUuidString(), request.sourceId, request.accountId, request.parameters,
        readScope = request.readScope
    )

    override suspend fun loadPage(session: RecallSession, cursor: RecallCursor?): RecallPage {
        pixiv.ensureActiveRecallAccount(session.accountId)
        val novel = session.parameters["contentType"]?.jsonPrimitive?.contentOrNull == RecallContentTypes.NOVEL
        val channel = session.parameters["channel"]?.jsonPrimitive?.contentOrNull
        val value = cursor?.value
        val shelfName = session.parameters["shelf"]?.jsonPrimitive?.contentOrNull
        val result = if (shelfName != null) {
            val shelf = PtiloDiscoverWorkShelf.forChannel(ShaftDiscoverSubChannel.entries.find { it.name == shelfName })
                ?: throw QuickReviewSourceException("此频道不提供作品回顾。")
            shelf.load(pixiv, limit = Int.MAX_VALUE, cursor = value, validateCursor = ::validateRecallCursor)
                .asRecallPage { it.toRecallItem(descriptor.id) }
        } else if (novel) {
            val response = when (channel) {
                "NEW_ILLUSTS" -> {
                    validateRecallCursor(value, "/v1/novel/new")
                    pixiv.getNewNovels(limit = Int.MAX_VALUE, cursor = value)
                }
                "RECOMMENDED" -> {
                    validateRecallCursor(value, "/v1/novel/recommended")
                    pixiv.getRecommendedNovels(limit = Int.MAX_VALUE, cursor = value)
                }
                else -> throw QuickReviewSourceException("此频道不提供小说回顾。")
            }
            response.asRecallPage { it.toRecallItem(descriptor.id) }
        } else {
            val response = when (channel) {
                "NEW_ILLUSTS" -> {
                    validateRecallCursor(value, "/v1/illust/new")
                    pixiv.getNewIllusts(limit = Int.MAX_VALUE, cursor = value)
                }
                "RECOMMENDED" -> {
                    validateRecallCursor(value, "/v1/illust/recommended")
                    pixiv.getHomeFeed(mode = "recommended", limit = Int.MAX_VALUE, cursor = value)
                }
                "MYPIXIV" -> {
                    validateRecallCursor(value, "/v2/illust/mypixiv")
                    pixiv.getNiceFriendIllusts(limit = Int.MAX_VALUE, cursor = value)
                }
                else -> throw QuickReviewSourceException("此频道不提供作品回顾。")
            }
            response.asRecallPage { it.toRecallItem(descriptor.id) }
        }
        pixiv.ensureActiveRecallAccount(session.accountId)
        return result
    }

    private inline fun <T> PtiloResponse<PagedResult<T>>.asRecallPage(map: (T) -> RecallItem): RecallPage {
        val page = data ?: throw QuickReviewSourceException(error?.message ?: "无法读取当前频道")
        return RecallPage(page.items.map(map), page.nextCursor?.let(::RecallCursor), page.nextCursor != null)
    }
}
