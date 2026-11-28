package org.ptilo.infrastructure.config

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import org.ptilo.core.domain.CardInformationPreferences
import org.ptilo.core.domain.CardInfoStyle
import org.ptilo.core.domain.FeedLayoutMode
import org.ptilo.core.domain.ImageReaderMode
import org.ptilo.core.domain.MultiImageLayoutMode
import org.ptilo.core.domain.ReaderBindingPreset
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SocialPostColumnMode
import org.ptilo.core.domain.StackReviewSettings
import org.ptilo.core.domain.cardInformation

internal fun PtiloSettings.withFeedPresentationSettings(
    extensions: JsonObject,
    shaft: Map<String, JsonElement>
): PtiloSettings {
    val shaftFollowingDefault = if ((shaft["useStaggeredLayout"] as? JsonPrimitive)?.booleanOrNull == false) {
        FeedLayoutMode.SOCIAL
    } else FeedLayoutMode.MASONRY
    return copy(
        cards = cards.copy(
            cardShowTags = (extensions["cardShowTags"] as? JsonPrimitive)?.booleanOrNull ?: false,
            socialCardInformation = readSocialCardInformation(extensions),
        ),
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
            artistFeedLayout = extensions.enumSetting("artistFeedLayout", FeedLayoutMode.MASONRY),
            multiImageLayoutMode = extensions.enumSetting("multiImageLayoutMode", MultiImageLayoutMode.GRID),
            masonryMultiImageCarousel = (extensions["masonryMultiImageCarousel"] as? JsonPrimitive)?.booleanOrNull ?: true,
            masonrySwipeStepScroll = (extensions["masonrySwipeStepScroll"] as? JsonPrimitive)?.booleanOrNull ?: false,
            socialSwipeStepScroll = (extensions["socialSwipeStepScroll"] as? JsonPrimitive)?.booleanOrNull ?: false,
            feedSwipeStepThresholdDp = (extensions["feedSwipeStepThresholdDp"] as? JsonPrimitive)?.intOrNull
                ?.coerceIn(FEED_SWIPE_STEP_THRESHOLD_MIN, FEED_SWIPE_STEP_THRESHOLD_MAX)
                ?: DEFAULT_FEED_SWIPE_STEP_THRESHOLD_DP,
            socialPostColumnMode = extensions.enumSetting("socialPostColumnMode", SocialPostColumnMode.SINGLE),
            mergeSingleImagePosts = (extensions["mergeSingleImagePosts"] as? JsonPrimitive)?.booleanOrNull ?: false,
            socialFeedMinWidthDp = (extensions["socialFeedMinWidthDp"] as? JsonPrimitive)?.intOrNull
                ?.coerceIn(SOCIAL_FEED_MIN_WIDTH_MIN, SOCIAL_FEED_MIN_WIDTH_MAX)
                ?: DEFAULT_SOCIAL_FEED_MIN_WIDTH_DP,
            socialMultiColumnThresholdDp = (extensions["socialMultiColumnThresholdDp"] as? JsonPrimitive)?.intOrNull
                ?.coerceIn(SOCIAL_MULTI_COLUMN_THRESHOLD_MIN, SOCIAL_MULTI_COLUMN_THRESHOLD_MAX)
                ?: DEFAULT_SOCIAL_MULTI_COLUMN_THRESHOLD_DP,
        ),
        ptiloExtensions = ptiloExtensions.copy(
            recommendedArtistsFeedLayout = extensions.enumSetting("recommendedArtistsFeedLayout", FeedLayoutMode.MASONRY),
            recommendedArtistPreviewCount = (extensions["recommendedArtistPreviewCount"] as? JsonPrimitive)?.intOrNull
                ?.coerceIn(RECOMMENDED_ARTIST_PREVIEW_MIN, RECOMMENDED_ARTIST_PREVIEW_MAX)
                ?: DEFAULT_RECOMMENDED_ARTIST_PREVIEW_COUNT,
            refreshRecommendedArtistsOnFollowingEnter =
                (extensions["refreshRecommendedArtistsOnFollowingEnter"] as? JsonPrimitive)?.booleanOrNull ?: false,
            quickReviewFeedLayout = extensions.enumSetting("quickReviewFeedLayout", FeedLayoutMode.MASONRY),
            quickReviewUseStackMode = (extensions["quickReviewUseStackMode"] as? JsonPrimitive)?.booleanOrNull ?: false,
            stackReview = readStackReviewSettings(extensions),
            openSocialImageAtPage = (extensions["openSocialImageAtPage"] as? JsonPrimitive)?.booleanOrNull ?: true,
            externalImageProgram = (extensions["externalImageProgram"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
            externalNovelProgram = (extensions["externalNovelProgram"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
            imageReaderMode = extensions.enumSetting("imageReaderMode", ImageReaderMode.ENGINE),
            defaultImageViewerMode = extensions.enumSetting("defaultImageViewerMode", org.ptilo.core.domain.FullscreenImageViewerMode.NATIVE),
            readerBindingPreset = extensions.enumSetting("readerBindingPreset", ReaderBindingPreset.DEFAULT),
            readerReadingDirection = (extensions["readerReadingDirection"] as? JsonPrimitive)?.intOrNull ?: 1,
            readerBindingsJson = (extensions["readerBindingsJson"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
            readerRadialConfigJson = (extensions["readerRadialConfigJson"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
            completeBatchAdvances = (extensions["completeBatchAdvances"] as? JsonPrimitive)?.booleanOrNull ?: false,
            widgetBoards = readWidgetBoards(extensions),
            booru = readBooruSourcesSettings(extensions),
            workspaces = readWorkspaceSettings(extensions),
            tagWorkspace = readTagWorkspaceSettings(extensions),
            unifiedSearch = readUnifiedSearchSettings(extensions),
            subscriptions = readSubscriptionSettings(extensions),
            discovery = readDiscoverySettings(extensions)
        ),
    )
}

internal fun JsonObjectBuilder.putFeedPresentationSettings(settings: PtiloSettings) {
    put("cardShowTags", settings.cardShowTags)
    put("socialCardInformation", cardInformationJson.encodeToJsonElement(CardInformationPreferences.serializer(), settings.socialCardInformation))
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
    put("artistFeedLayout", settings.artistFeedLayout.name)
    put("multiImageLayoutMode", settings.multiImageLayoutMode.name)
    put("masonryMultiImageCarousel", settings.feedPresentation.masonryMultiImageCarousel)
    put("masonrySwipeStepScroll", settings.feedPresentation.masonrySwipeStepScroll)
    put("socialSwipeStepScroll", settings.feedPresentation.socialSwipeStepScroll)
    put("feedSwipeStepThresholdDp", settings.feedPresentation.feedSwipeStepThresholdDp)
    put("socialPostColumnMode", settings.socialPostColumnMode.name)
    put("mergeSingleImagePosts", settings.mergeSingleImagePosts)
    put("socialFeedMinWidthDp", settings.socialFeedMinWidthDp)
    put("socialMultiColumnThresholdDp", settings.socialMultiColumnThresholdDp)
    put("recommendedArtistsFeedLayout", settings.ptiloExtensions.recommendedArtistsFeedLayout.name)
    put("recommendedArtistPreviewCount", settings.ptiloExtensions.recommendedArtistPreviewCount)
    put("refreshRecommendedArtistsOnFollowingEnter", settings.ptiloExtensions.refreshRecommendedArtistsOnFollowingEnter)
    put("quickReviewFeedLayout", settings.ptiloExtensions.quickReviewFeedLayout.name)
    put("quickReviewUseStackMode", settings.ptiloExtensions.quickReviewUseStackMode)
    put("stackReview", cardInformationJson.encodeToJsonElement(StackReviewSettings.serializer(), settings.ptiloExtensions.stackReview.normalized()))
    put("openSocialImageAtPage", settings.ptiloExtensions.openSocialImageAtPage)
    put("externalImageProgram", settings.ptiloExtensions.externalImageProgram)
    put("externalNovelProgram", settings.ptiloExtensions.externalNovelProgram)
    put("imageReaderMode", settings.ptiloExtensions.imageReaderMode.name)
    put("defaultImageViewerMode", settings.ptiloExtensions.defaultImageViewerMode.name)
    put("readerBindingPreset", settings.ptiloExtensions.readerBindingPreset.name)
    put("readerReadingDirection", settings.ptiloExtensions.readerReadingDirection)
    put("readerBindingsJson", settings.ptiloExtensions.readerBindingsJson)
    put("readerRadialConfigJson", settings.ptiloExtensions.readerRadialConfigJson)
    put("completeBatchAdvances", settings.ptiloExtensions.completeBatchAdvances)
    putWidgetBoards(settings.ptiloExtensions.widgetBoards)
    putBooruSourcesSettings(settings.ptiloExtensions.booru)
    putWorkspaceSettings(settings.ptiloExtensions.workspaces)
    putTagWorkspaceSettings(settings.ptiloExtensions.tagWorkspace)
    putUnifiedSearchSettings(settings.ptiloExtensions.unifiedSearch)
    putSubscriptionSettings(settings.ptiloExtensions.subscriptions)
    putDiscoverySettings(settings.ptiloExtensions.discovery)
}

internal const val RECOMMENDED_ARTIST_PREVIEW_MIN = 2
internal const val RECOMMENDED_ARTIST_PREVIEW_MAX = 12
internal const val DEFAULT_RECOMMENDED_ARTIST_PREVIEW_COUNT = 6
internal const val SOCIAL_FEED_MIN_WIDTH_MIN = 220
internal const val SOCIAL_FEED_MIN_WIDTH_MAX = 760
internal const val DEFAULT_SOCIAL_FEED_MIN_WIDTH_DP = 460
internal const val SOCIAL_MULTI_COLUMN_THRESHOLD_MIN = 320
internal const val SOCIAL_MULTI_COLUMN_THRESHOLD_MAX = 1200
internal const val DEFAULT_SOCIAL_MULTI_COLUMN_THRESHOLD_DP = 600
internal const val FEED_SWIPE_STEP_THRESHOLD_MIN = 36
internal const val FEED_SWIPE_STEP_THRESHOLD_MAX = 180
internal const val DEFAULT_FEED_SWIPE_STEP_THRESHOLD_DP = 72

private inline fun <reified E : Enum<E>> JsonObject.enumSetting(key: String, default: E): E {
    val name = (get(key) as? JsonPrimitive)?.contentOrNull
    return enumValues<E>().firstOrNull { it.name == name } ?: default
}

private val cardInformationJson = Json { ignoreUnknownKeys = true; coerceInputValues = true }

private fun PtiloSettings.readSocialCardInformation(extensions: JsonObject): CardInformationPreferences {
    val profile = extensions["socialCardInformation"]?.let {
        runCatching { cardInformationJson.decodeFromJsonElement(CardInformationPreferences.serializer(), it) }.getOrNull()
    }
    // Before social profiles existed, the social cards reused the old visibility toggles only.
    if (profile == null) return cardInformation(FeedLayoutMode.MASONRY).copy(style = CardInfoStyle.BELOW)
    return profile.copy(
        overlayOpacity = profile.overlayOpacity.takeIf { it.isFinite() }?.coerceIn(0.2f, 0.95f) ?: 0.62f,
        titleMaxLines = profile.titleMaxLines.coerceIn(1, 3)
    )
}

private fun readStackReviewSettings(extensions: JsonObject): StackReviewSettings {
    val decoded = extensions["stackReview"]?.let {
        runCatching { cardInformationJson.decodeFromJsonElement(StackReviewSettings.serializer(), it) }.getOrNull()
    }
    return (decoded ?: StackReviewSettings()).normalized()
}
