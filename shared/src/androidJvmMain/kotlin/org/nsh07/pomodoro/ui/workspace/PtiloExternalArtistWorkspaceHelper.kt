package org.nsh07.pomodoro.ui.workspace

import org.nsh07.pomodoro.ui.source.PtiloArtworkItem
import org.nsh07.pomodoro.ui.source.SharedAuthorRef
import org.nsh07.pomodoro.ui.source.SharedMultiSourceSearchAdapter
import org.nsh07.pomodoro.ui.source.toPtiloArtworkItem
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.source.ArtworkQuery
import org.ptilo.core.domain.source.BooruSiteConfig
import org.ptilo.core.domain.source.MultiSourceSubscription
import org.ptilo.core.domain.source.SubscriptionTargetKind

/** 判断非 Pixiv 作者是否已在本地订阅中关注。 */
internal fun isExternalAuthorFollowed(
    author: SharedAuthorRef?,
    settings: PtiloSettings
): Boolean {
    if (author == null || author.isPixiv) return false
    val queryTag = author.effectiveQueryTag()
    return settings.ptiloExtensions.subscriptions.subscriptions.any { sub ->
        sub.kind == SubscriptionTargetKind.ARTIST &&
            sub.query.equals(queryTag, ignoreCase = true) &&
            author.sourceId in sub.sourceIds
    }
}

/** 切换非 Pixiv 作者的本地关注状态并返回更新后的设置。 */
internal fun toggleExternalAuthorFollow(
    author: SharedAuthorRef,
    follow: Boolean,
    settings: PtiloSettings
): PtiloSettings {
    val queryTag = author.effectiveQueryTag()
    val currentSubs = settings.ptiloExtensions.subscriptions
    val nextList = if (follow) {
        val existing = currentSubs.subscriptions.any {
            it.kind == SubscriptionTargetKind.ARTIST &&
                it.query.equals(queryTag, ignoreCase = true) &&
                author.sourceId in it.sourceIds
        }
        if (existing) currentSubs.subscriptions else listOf(
            MultiSourceSubscription(
                id = "sub_artist_${author.sourceId}_${queryTag.lowercase()}",
                name = author.name,
                kind = SubscriptionTargetKind.ARTIST,
                query = queryTag,
                sourceIds = listOf(author.sourceId)
            )
        ) + currentSubs.subscriptions
    } else {
        currentSubs.subscriptions.filterNot {
            it.kind == SubscriptionTargetKind.ARTIST &&
                it.query.equals(queryTag, ignoreCase = true) &&
                author.sourceId in it.sourceIds
        }
    }
    return settings.copy(
        ptiloExtensions = settings.ptiloExtensions.copy(
            subscriptions = currentSubs.copy(subscriptions = nextList)
        )
    )
}

/** 拉取非 Pixiv 作者的作品列表并直接产出强类型 [PtiloArtworkItem]。 */
internal suspend fun fetchExternalAuthorArtworks(
    author: SharedAuthorRef,
    site: BooruSiteConfig?,
    settings: PtiloSettings,
    limit: Int = 40
): List<PtiloArtworkItem> {
    if (site == null) return emptyList()
    val caps = SharedMultiSourceSearchAdapter.booruRegistry.capabilitiesFor(site)
    return SharedMultiSourceSearchAdapter.booruRegistry.searchSafely(
        settings = settings.ptiloExtensions.booru,
        site = site,
        query = ArtworkQuery(rawQuery = author.effectiveQueryTag(), limit = limit)
    ).getOrNull()?.items.orEmpty().map { art ->
        val u = art.previewUrl().ifBlank { art.sampleUrl().ifBlank { art.originalUrl() } }
        art.toPtiloArtworkItem(
            sourceDisplayName = site.displayName,
            siteConfig = site,
            capabilities = caps,
            mediaHeaders = SharedMultiSourceSearchAdapter.booruRegistry.resolveMediaHeaders(site, u)
        )
    }
}
