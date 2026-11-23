package org.nsh07.pomodoro.ui.recall.sources

import kotlinx.serialization.encodeToString
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.nsh07.pomodoro.ui.quickreview.QuickReviewSourceException
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.contracts.PtiloJson
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.domain.recall.RecallContentResolver
import org.ptilo.core.domain.recall.RecallContentTypes
import org.ptilo.core.domain.recall.RecallItem
import org.ptilo.core.domain.recall.RecallItemKey
import org.ptilo.core.domain.recall.RecallItemSnapshot

private const val DTO_META_KEY = "dto"

internal fun IllustSummaryDto.toRecallItem(sourceId: String): RecallItem = RecallItem(
    entryId = "$sourceId:artwork:$id",
    key = RecallItemKey.artwork(id),
    snapshot = RecallItemSnapshot(
        title = title,
        subtitle = if (pageCount > 1) "${pageCount}P · 收藏 $totalBookmarks" else "收藏 $totalBookmarks",
        coverUrl = previewUrl,
        authorName = authorName,
        metadata = mapOf(DTO_META_KEY to PtiloJson.instance.encodeToString(this))
    )
)

internal fun NovelSummaryDto.toRecallItem(sourceId: String): RecallItem = RecallItem(
    entryId = "$sourceId:novel:$id",
    key = RecallItemKey.novel(id),
    snapshot = RecallItemSnapshot(
        title = title,
        subtitle = "${textLength} 字 · 收藏 $totalBookmarks",
        coverUrl = coverUrl,
        authorName = authorName,
        metadata = mapOf(DTO_META_KEY to PtiloJson.instance.encodeToString(this))
    )
)

internal fun UserSummaryDto.toRecallItem(sourceId: String): RecallItem = RecallItem(
    entryId = "$sourceId:artist:$id",
    key = RecallItemKey.artist(id),
    snapshot = RecallItemSnapshot(
        title = name,
        subtitle = if (account.isNotBlank()) "@$account" else "UID $id",
        coverUrl = avatarUrl,
        authorName = name,
        metadata = mapOf(DTO_META_KEY to PtiloJson.instance.encodeToString(this))
    )
)

internal object IllustContentResolver : RecallContentResolver<IllustSummaryDto> {
    override val contentType: String = RecallContentTypes.ARTWORK
    override fun resolve(item: RecallItem): IllustSummaryDto? {
        if (item.key.contentType != contentType) return null
        val raw = item.snapshot.metadata[DTO_META_KEY] ?: return null
        return runCatching { PtiloJson.instance.decodeFromString<IllustSummaryDto>(raw) }.getOrNull()
    }
}

internal object NovelContentResolver : RecallContentResolver<NovelSummaryDto> {
    override val contentType: String = RecallContentTypes.NOVEL
    override fun resolve(item: RecallItem): NovelSummaryDto? {
        if (item.key.contentType != contentType) return null
        val raw = item.snapshot.metadata[DTO_META_KEY] ?: return null
        return runCatching { PtiloJson.instance.decodeFromString<NovelSummaryDto>(raw) }.getOrNull()
    }
}

internal object ArtistContentResolver : RecallContentResolver<UserSummaryDto> {
    override val contentType: String = RecallContentTypes.ARTIST
    override fun resolve(item: RecallItem): UserSummaryDto? {
        if (item.key.contentType != contentType) return null
        val raw = item.snapshot.metadata[DTO_META_KEY] ?: return null
        return runCatching { PtiloJson.instance.decodeFromString<UserSummaryDto>(raw) }.getOrNull()
    }
}

internal fun validateRecallCursor(cursor: String?, path: String) {
    if (cursor == null) return
    val url = cursor.toHttpUrlOrNull()
    if (url == null || !url.isHttps || url.host != "app-api.pixiv.net" || url.port != 443 ||
        url.encodedPath != path || url.username.isNotEmpty() || url.password.isNotEmpty()
    ) {
        throw QuickReviewSourceException("作品来源返回了无效的分页地址，请重试。")
    }
}

internal fun PixivUseCases.checkRecallAccount(accountId: Long?, responseAccount: Long?) {
    if (responseAccount != accountId || accountRepository.getActiveAccount()?.userId != accountId) {
        throw QuickReviewSourceException("账号已变化，请重新进入快速回顾。")
    }
}

internal fun PixivUseCases.ensureActiveRecallAccount(accountId: Long?) {
    if (accountRepository.getActiveAccount()?.userId != accountId) {
        throw QuickReviewSourceException("账号已变化，请重新进入快速回顾。")
    }
}
