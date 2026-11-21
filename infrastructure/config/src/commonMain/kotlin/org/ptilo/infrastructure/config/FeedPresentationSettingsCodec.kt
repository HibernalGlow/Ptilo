package org.ptilo.infrastructure.config

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import org.ptilo.core.domain.FeedLayoutMode
import org.ptilo.core.domain.MultiImageLayoutMode
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SocialPostColumnMode

internal fun PtiloSettings.withFeedPresentationSettings(
    extensions: JsonObject,
    shaft: Map<String, JsonElement>
): PtiloSettings {
    val shaftFollowingDefault = if ((shaft["useStaggeredLayout"] as? JsonPrimitive)?.booleanOrNull == false) {
        FeedLayoutMode.SOCIAL
    } else FeedLayoutMode.MASONRY
    return copy(
        feedPresentation = feedPresentation.copy(
            discoverFeedLayout = extensions.enumSetting("discoverFeedLayout", FeedLayoutMode.MASONRY),
            followingFeedLayout = extensions.enumSetting("followingFeedLayout", shaftFollowingDefault),
            searchFeedLayout = extensions.enumSetting("searchFeedLayout", FeedLayoutMode.MASONRY),
            rankingFeedLayout = extensions.enumSetting("rankingFeedLayout", FeedLayoutMode.MASONRY),
            recommendationsFeedLayout = extensions.enumSetting("recommendationsFeedLayout", FeedLayoutMode.MASONRY),
            libraryFeedLayout = extensions.enumSetting("libraryFeedLayout", FeedLayoutMode.MASONRY),
            watchLaterFeedLayout = extensions.enumSetting("watchLaterFeedLayout", FeedLayoutMode.MASONRY),
            historyFeedLayout = extensions.enumSetting("historyFeedLayout", FeedLayoutMode.MASONRY),
            recommendationHistoryFeedLayout = extensions.enumSetting("recommendationHistoryFeedLayout", FeedLayoutMode.MASONRY),
            r18FeedLayout = extensions.enumSetting("r18FeedLayout", FeedLayoutMode.MASONRY),
            multiImageLayoutMode = extensions.enumSetting("multiImageLayoutMode", MultiImageLayoutMode.GRID),
            socialPostColumnMode = extensions.enumSetting("socialPostColumnMode", SocialPostColumnMode.SINGLE),
            mergeSingleImagePosts = (extensions["mergeSingleImagePosts"] as? JsonPrimitive)?.booleanOrNull ?: false,
        ),
    )
}

internal fun JsonObjectBuilder.putFeedPresentationSettings(settings: PtiloSettings) {
    put("discoverFeedLayout", settings.discoverFeedLayout.name)
    put("followingFeedLayout", settings.followingFeedLayout.name)
    put("searchFeedLayout", settings.searchFeedLayout.name)
    put("rankingFeedLayout", settings.rankingFeedLayout.name)
    put("recommendationsFeedLayout", settings.recommendationsFeedLayout.name)
    put("libraryFeedLayout", settings.libraryFeedLayout.name)
    put("watchLaterFeedLayout", settings.watchLaterFeedLayout.name)
    put("historyFeedLayout", settings.historyFeedLayout.name)
    put("recommendationHistoryFeedLayout", settings.recommendationHistoryFeedLayout.name)
    put("r18FeedLayout", settings.r18FeedLayout.name)
    put("multiImageLayoutMode", settings.multiImageLayoutMode.name)
    put("socialPostColumnMode", settings.socialPostColumnMode.name)
    put("mergeSingleImagePosts", settings.mergeSingleImagePosts)
}

private inline fun <reified E : Enum<E>> JsonObject.enumSetting(key: String, default: E): E {
    val name = (get(key) as? JsonPrimitive)?.contentOrNull
    return enumValues<E>().firstOrNull { it.name == name } ?: default
}
