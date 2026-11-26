package org.ptilo.core.domain

import ceui.pixiv.db.synonym.SynonymMatcher
import ceui.pixiv.db.synonym.SynonymTagEntity
import ceui.pixiv.db.synonym.SynonymTargetEntity
import ceui.pixiv.db.synonym.TargetWithSynonyms
import ceui.pixiv.ui.detail.frames.ClipRanges
import ceui.pixiv.ui.search.SortType
import kotlinx.serialization.json.Json
import org.ptilo.core.contracts.DiscoverRouteKind
import org.ptilo.core.contracts.PtiloJson
import org.ptilo.core.contracts.RankingEndpointKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class Wave0DomainTest {

    @Test
    fun syncedClipRangesEnforcesMinFramesAndSuffixFormatting() {
        assertEquals(2, ClipRanges.MIN_FRAMES)
        assertEquals(0..9, ClipRanges.clamp(null, 10))
        assertEquals(0..4, ClipRanges.clamp(intArrayOf(-3, 4), 10))
        assertEquals(6..7, ClipRanges.clamp(intArrayOf(9, 2), 8))

        // withStart pushes end to last when start crosses end - 1
        assertEquals(8..9, ClipRanges.withStart(2..5, 8, 10))
        // withEnd pulls start back to 0 when end crosses start + 1
        assertEquals(0..2, ClipRanges.withEnd(5..9, 2, 10))
        assertEquals(3..7, ClipRanges.dragStart(1..7, 3))
        assertEquals(2..5, ClipRanges.dragEnd(2..9, 6, 10))

        assertEquals("_frame07", ClipRanges.frameSuffix(6, 20))
        assertEquals("_clip03-09", ClipRanges.clipSuffix(2..8, 20))
        assertEquals("_clip003-009", ClipRanges.clipSuffix(2..8, 120))
    }

    @Test
    fun ugoiraClipRangeAndSequenceBuilderDelegateToSyncedClipRanges() {
        val source = UgoiraClipSource(
            illustId = 777L,
            frames = (0 until 6).map { idx ->
                UgoiraClipFrame(index = idx, filePath = "/tmp/frame_$idx.jpg", delayMs = 80)
            }
        )
        val full = UgoiraClipRange.full(source.frameCount)
        assertEquals(0..5, full.intRange)

        val trimmedRange = UgoiraClipRange.withStart(full, 2).let { UgoiraClipRange.withEnd(it, 4) }
        assertEquals(2..4, trimmedRange.intRange)
        assertEquals("_clip03-05", trimmedRange.toClipSuffix())

        val seq = UgoiraClipEngine.defaultBuildTrimmedSequence(source, trimmedRange, speedMultiplier = 2.0f)
        assertEquals(3, seq.size)
        assertEquals(listOf(0, 1, 2), seq.map { it.index })
        assertEquals(listOf("/tmp/frame_2.jpg", "/tmp/frame_3.jpg", "/tmp/frame_4.jpg"), seq.map { it.filePath })
        assertTrue(seq.all { it.delayMs == 40 })
    }

    @Test
    fun syncedSynonymMatcherMatchesWholeTagsCaseInsensitivelyAndSerializesCleanly() {
        val targetEva = SynonymTargetEntity(id = 1L, name = "EVA", createdAt = 100L, lastUsedAt = 200L)
        val targetSchool = SynonymTargetEntity(id = 2L, name = "JK", createdAt = 100L, lastUsedAt = 150L)
        val dict = listOf(
            TargetWithSynonyms(
                target = targetEva,
                synonyms = listOf(
                    SynonymTagEntity(id = 11L, targetId = 1L, name = "Evangelion", remark = "英文", createdAt = 100L),
                    SynonymTagEntity(id = 12L, targetId = 1L, name = "新世紀エヴァンゲリオン", remark = "日文", createdAt = 100L)
                )
            ),
            TargetWithSynonyms(
                target = targetSchool,
                synonyms = listOf(
                    SynonymTagEntity(id = 21L, targetId = 2L, name = "high school girl", remark = "整词匹配", createdAt = 100L)
                )
            )
        )

        val workTags = listOf(
            "新世紀エヴァンゲリオン" to "新世纪福音战士",
            "evangelion" to null,
            "high" to null,
            "school" to null,
            "girl" to null
        )
        val results = SynonymMatcher.match(workTags, dict)
        assertEquals(2, results.size)
        assertTrue(results[0].matched)
        assertEquals(listOf("新世紀エヴァンゲリオン", "Evangelion"), results[0].matchedSynonyms.map { it.synonym.name })
        // Must NOT split multi-word synonym "high school girl" into single tokens
        assertFalse(results[1].matched)
        assertEquals(listOf("JK"), SynonymMatcher.matchedTargetNames(listOf("high school girl"), dict))

        // Verify Room-stripped entities are @Serializable in commonMain
        val encoded = PtiloJson.instance.encodeToString(TargetWithSynonyms.serializer(), dict.first())
        val decoded = PtiloJson.instance.decodeFromString(TargetWithSynonyms.serializer(), encoded)
        assertEquals(dict.first(), decoded)
    }

    @Test
    fun discoverChannelRouteAndRankingSpecDistinguishOfficialAndShaftEndpoints() {
        val official = DiscoverRoutingCatalog.findByKey("pixiv_illust_day")
        assertEquals(RankingEndpointKind.PIXIV_OFFICIAL, official?.endpointKind)
        assertEquals(DiscoverRouteKind.PIXIV_ILLUST_FEED, official?.routeKind)
        assertIs<DiscoverChannelRoute.PixivIllustFeed>(official?.route)
        assertEquals(ChannelCapability.OfficialPixiv, official?.capability)
        assertTrue(official?.supportsDatePicker == true)

        val officialNovel = DiscoverRoutingCatalog.findByKey("pixiv_novel_day_r18")
        assertIs<DiscoverChannelRoute.PixivNovelFeed>(officialNovel?.route)
        assertTrue(officialNovel?.isR18 == true)

        val shaftRank = DiscoverRoutingCatalog.findByKey("bookmark_rank")
        assertEquals(RankingEndpointKind.SHAFT_STATISTICS, shaftRank?.endpointKind)
        assertEquals(DiscoverRouteKind.SHAFT_RANK_ENDPOINT, shaftRank?.routeKind)
        val shaftRoute = assertIs<DiscoverChannelRoute.ShaftRankEndpoint>(shaftRank?.route)
        assertEquals("api/v1/discover/most-bookmarked", shaftRoute.path)
        assertTrue(shaftRoute.supportsWorkType)
        assertEquals(ChannelCapability.ShaftBackend("shaft-api-v2"), shaftRank?.capability)
        assertFalse(shaftRank?.supportsDatePicker == true)

        val dedicated = DiscoverChannelRoute.DedicatedScreen("ARTLISTS")
        assertEquals(DiscoverRouteKind.DEDICATED_SCREEN, dedicated.routeKind)
        val unavailable = DiscoverChannelRoute.ExternalUnavailable("仅网页可用", "https://www.pixiv.net")
        assertEquals(DiscoverRouteKind.EXTERNAL_UNAVAILABLE, unavailable.routeKind)
    }

    @Test
    fun ptiloFeatureStateAndChannelCapabilityBehaveConsistently() {
        val loading: PtiloFeatureState<List<String>> = PtiloFeatureState.Loading
        assertTrue(loading.isLoading)
        assertNull(loading.dataOrNull)

        val ready = PtiloFeatureState.Ready(listOf(1, 2), nextCursor = "next", isAppending = true)
        val mapped = ready.mapReady { list -> list.map { it.toString() } }
        assertIs<PtiloFeatureState.Ready<List<String>>>(mapped)
        assertEquals(listOf("1", "2"), mapped.data)
        assertEquals("next", mapped.nextCursor)
        assertTrue(mapped.isAppending)

        val auth = PtiloFeatureState.AuthRequired("FANBOX", "请先登录 FANBOX")
        assertEquals("FANBOX", auth.serviceName)
        val unavailable = PtiloFeatureState.ServiceUnavailable("Shaft", "维护中", "https://pixshaft.com")
        assertEquals("https://pixshaft.com", unavailable.externalUrl)
        val error = PtiloFeatureState.Error("timeout", retryable = true)
        assertTrue(error.retryable)

        val caps: List<ChannelCapability> = listOf(
            ChannelCapability.OfficialPixiv,
            ChannelCapability.ShaftBackend("pixshaft"),
            ChannelCapability.FanboxSession,
            ChannelCapability.RequiresLogin("Pixiv Web"),
            ChannelCapability.Unavailable("disabled")
        )
        assertEquals(5, caps.size)
    }

    @Test
    fun searchFilterPersistDefaultsAndExtensionSettingsDefaultsArePreserved() {
        val defaults = SearchFilterPersistDefaults()
        assertEquals(FilterPersist.Global, defaults.aiModePersist)
        assertEquals(FilterPersist.Global, defaults.r18ModePersist)
        assertEquals(FilterPersist.Global, defaults.sortPersist)
        assertEquals(FilterPersist.Global, defaults.targetPersist)
        assertNull(defaults.rememberedSort)
        assertNull(defaults.rememberedTarget)
        assertNull(defaults.rememberedNovelGenre)
        assertNull(defaults.rememberedNovelOriginalOnly)
        assertNull(defaults.rememberedNovelReplaceableOnly)
        assertNull(defaults.rememberedNovelGroupBySeries)

        val custom = SearchFilterPersistDefaults(
            aiModePersist = FilterPersist.RememberHere,
            r18ModePersist = FilterPersist.Temporary,
            sortPersist = FilterPersist.RememberHere,
            targetPersist = FilterPersist.RememberHere,
            rememberedSort = SortType.DATE_DESC,
            rememberedTarget = ShaftSearchTarget.NovelText.apiValue,
            rememberedNovelGenre = 7,
            rememberedNovelOriginalOnly = true,
            rememberedNovelReplaceableOnly = false,
            rememberedNovelGroupBySeries = true
        )
        val encoded = Json.encodeToString(SearchFilterPersistDefaults.serializer(), custom)
        val decoded = Json.decodeFromString(SearchFilterPersistDefaults.serializer(), encoded)
        assertEquals(custom, decoded)

        val searchSettings = SearchSettings(searchFilterV3Defaults = custom)
        assertEquals(custom, searchSettings.searchFilterV3Defaults)

        val ext = PtiloExtensionSettings()
        assertTrue(ext.artlistsEnabled)
        assertFalse(ext.fanboxEnabled)
        assertFalse(ext.shaftCommunityEnabled)
        assertFalse(ext.plazaChatEnabled)
        assertEquals("", ext.shaftCommunityBaseUrl)
        assertEquals(0L, ext.tagTranslationColorArgb)
    }
}
