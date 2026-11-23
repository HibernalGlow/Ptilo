package org.ptilo.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class PtiloSettingsAbiTest {
    @Test
    fun aggregateConstructorAndCopyOnlyAcceptFeatureGroups() {
        val groups = listOf(
            PixivConnectionSettings::class.java,
            BrowsingSettings::class.java,
            BookmarkSettings::class.java,
            BrowsingHistorySettings::class.java,
            DownloadSettings::class.java,
            SearchSettings::class.java,
            NovelReaderSettings::class.java,
            TranslationSettings::class.java,
            AppearanceSettings::class.java,
            NavigationSettings::class.java,
            ArtworkDetailSettings::class.java,
            ArtworkCardSettings::class.java,
            FeedPresentationSettings::class.java,
            CloudSyncSettings::class.java,
            ShaftNativeSettings::class.java,
            PtiloExtensionSettings::class.java,
        )
        val aggregate = PtiloSettings::class.java
        // Deliberately pin the descriptors: adding a preference must not extend these signatures.
        val constructor = aggregate.constructors.single { !it.isSynthetic && it.parameterCount > 0 }
        assertEquals(groups, constructor.parameterTypes.toList())
        assertEquals(groups, aggregate.declaredMethods.single { it.name == "copy" }.parameterTypes.toList())
    }

    @Test
    fun updatingAGroupPreservesOtherMembersAndGroups() {
        val original = PtiloSettings(
            network = PixivConnectionSettings(customImageHost = "images.example.test"),
            download = DownloadSettings(maxConcurrentDownloads = 4),
        )
        val updated = original.copy(network = original.network.copy(directConnect = true))

        assertEquals(PixivConnectionSettings(directConnect = true, customImageHost = "images.example.test"), updated.network)
        assertSame(original.download, updated.download)
        assertEquals(updated.network.directConnect, updated.directConnect)
        assertEquals(original, updated.copy(network = original.network))
    }

    @Test
    fun quickReviewTopBarEntryIsEnabledByDefault() {
        assertEquals(true, NavigationSettings().topBarShowQuickReview)
        assertEquals(true, PtiloSettings().navigation.topBarShowQuickReview)
    }
}
