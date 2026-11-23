package org.nsh07.pomodoro.ui.recall.sources

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.nsh07.pomodoro.ui.quickreview.QuickReviewSourceException
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.domain.randomUuidString
import org.ptilo.core.domain.recall.RecallCapability
import org.ptilo.core.domain.recall.RecallContentTypes
import org.ptilo.core.domain.recall.RecallCursor
import org.ptilo.core.domain.recall.RecallDataSource
import org.ptilo.core.domain.recall.RecallPage
import org.ptilo.core.domain.recall.RecallSession
import org.ptilo.core.domain.recall.RecallSessionRequest
import org.ptilo.core.domain.recall.RecallSourceDescriptor

internal class ArtistWorksRecallSource(
    private val pixiv: PixivUseCases
) : RecallDataSource {
    override val descriptor: RecallSourceDescriptor = RecallSourceDescriptor(
        id = RecallSourceIds.ARTIST_WORKS,
        name = "画师作品",
        description = "指定画师的插画与小说列表",
        supportedContentTypes = setOf(RecallContentTypes.ARTWORK, RecallContentTypes.NOVEL),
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
        val artistId = session.parameters["artistId"]?.jsonPrimitive?.longOrNull
            ?: throw QuickReviewSourceException("缺少画师 ID。")
        val contentType = session.parameters["contentType"]?.jsonPrimitive?.contentOrNull ?: RecallContentTypes.ARTWORK
        return if (contentType == RecallContentTypes.NOVEL) {
            validateRecallCursor(cursor?.value, "/v1/user/novels")
            val response = pixiv.getUserNovels(userId = artistId, limit = Int.MAX_VALUE, cursor = cursor?.value)
            pixiv.ensureActiveRecallAccount(session.accountId)
            val page = response.data ?: throw QuickReviewSourceException(response.error?.message ?: "无法读取画师小说")
            RecallPage(
                items = page.items.map { it.toRecallItem(descriptor.id) },
                nextCursor = page.nextCursor?.let { RecallCursor(it) },
                hasMore = page.nextCursor != null
            )
        } else {
            val bookmarks = session.parameters["tab"]?.jsonPrimitive?.contentOrNull == "bookmarks"
            val response = if (bookmarks) {
                validateRecallCursor(cursor?.value, "/v1/user/bookmarks/illust")
                val maxBookmarkId = cursor?.let {
                    it.value.toHttpUrlOrNull()?.queryParameter("max_bookmark_id")?.toLongOrNull()
                        ?: throw QuickReviewSourceException("画师收藏返回了无效的分页位置。")
                }
                pixiv.getUserBookmarks(userId = artistId, limit = Int.MAX_VALUE, maxBookmarkId = maxBookmarkId)
            } else {
                validateRecallCursor(cursor?.value, "/v1/user/illusts")
                pixiv.getUserIllustrations(userId = artistId, limit = Int.MAX_VALUE, cursor = cursor?.value)
            }
            pixiv.ensureActiveRecallAccount(session.accountId)
            val page = response.data ?: throw QuickReviewSourceException(response.error?.message ?: "无法读取画师作品")
            RecallPage(
                items = page.items.map { it.toRecallItem(descriptor.id) },
                nextCursor = page.nextCursor?.let { RecallCursor(it) },
                hasMore = page.nextCursor != null
            )
        }
    }
}
