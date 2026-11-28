package org.ptilo.core.domain.source

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.ptilo.core.contracts.ContentRating
import org.ptilo.core.contracts.MediaKey
import org.ptilo.core.contracts.NormalizedTag
import org.ptilo.core.contracts.SourceIds
import org.ptilo.core.contracts.TagCategory
import org.ptilo.core.contracts.UnifiedArtwork

class TagWorkspaceEngineTest {

    @Test
    fun crossSourceMapperTranslatesBooruToPixivAndDegradesUnsupportedMetaTags() {
        val pixivMapped = TagCrossSourceMapper.mapQueryForSource(
            rawQuery = "blue_eyes score:>100 -nsfw",
            sourceId = SourceIds.PIXIV,
            sourceDisplayName = "Pixiv",
            engineType = null
        )
        assertEquals("青い目", pixivMapped.effectiveQuery)
        assertEquals(TagMappingStatus.PARTIAL_DEGRADED, pixivMapped.status)
        assertEquals(2, pixivMapped.degradedConditions.size)
        assertTrue(pixivMapped.mappings.any { it.originalTag == "blue_eyes" && it.mappedTag == "青い目" })

        val danbooruMapped = TagCrossSourceMapper.mapQueryForSource(
            rawQuery = "蓝瞳 -sketch",
            sourceId = SourceIds.BOORU_DANBOORU,
            sourceDisplayName = "Danbooru",
            engineType = BooruEngineType.DANBOORU_V2
        )
        assertEquals("blue_eyes -sketch", danbooruMapped.effectiveQuery)
        assertEquals(TagMappingStatus.TRANSLATED_MAPPING, danbooruMapped.status)
    }

    @Test
    fun crossSourceMapperHonorsCustomMappingOverrides() {
        val custom = TagWorkspaceSettings(
            customTagMappings = mapOf(
                "my_char" to mapOf(SourceIds.PIXIV to "オリジナルキャラ", SourceIds.BOORU_DANBOORU to "original_character")
            )
        )
        val pixiv = TagCrossSourceMapper.mapQueryForSource(
            rawQuery = "my_char",
            sourceId = SourceIds.PIXIV,
            sourceDisplayName = "Pixiv",
            engineType = null,
            workspaceSettings = custom
        )
        val danbooru = TagCrossSourceMapper.mapQueryForSource(
            rawQuery = "my_char",
            sourceId = SourceIds.BOORU_DANBOORU,
            sourceDisplayName = "Danbooru",
            engineType = BooruEngineType.DANBOORU_V2,
            workspaceSettings = custom
        )
        assertEquals("オリジナルキャラ", pixiv.effectiveQuery)
        assertEquals("original_character", danbooru.effectiveQuery)
    }

    @Test
    fun tagGroupsComposeDeduplicatedIncludeAndExcludeQuery() {
        val charGroup = TagGroup(
            id = "g1",
            name = "白面鸮",
            category = TagGroupCategory.CHARACTER,
            includeTags = listOf("ptilopsis_(arknights)", "arknights"),
            excludeTags = listOf("monochrome")
        )
        val outfitGroup = TagGroup(
            id = "g2",
            name = "校服风",
            category = TagGroupCategory.OUTFIT,
            includeTags = listOf("school_uniform", "arknights"),
            excludeTags = listOf("sketch")
        )
        val query = TagWorkspaceEngine.composeGroupsQuery(listOf(charGroup, outfitGroup), extraQuery = "blue_eyes")
        assertEquals("ptilopsis_(arknights) arknights school_uniform blue_eyes -monochrome -sketch", query)
    }

    @Test
    fun cooccurrenceAnalyzerComputesExactRatios() {
        val works = listOf(
            artwork("1", listOf("blue_eyes", "long_hair", "school_uniform")),
            artwork("2", listOf("blue_eyes", "long_hair", "smile")),
            artwork("3", listOf("blue_eyes", "school_uniform")),
            artwork("4", listOf("red_eyes", "long_hair"))
        )
        val co = TagWorkspaceEngine.computeCooccurrence("blue_eyes", works)
        assertEquals("long_hair", co[0].tag)
        assertEquals(2, co[0].cooccurrenceCount)
        assertEquals(3, co[0].totalAnchorWorks)
        assertEquals(66, co[0].percentage)
        assertEquals("school_uniform", co[1].tag)
        assertEquals(2, co[1].cooccurrenceCount)
        assertEquals("smile", co[2].tag)
        assertEquals(1, co[2].cooccurrenceCount)
    }

    @Test
    fun smartCorrectionDetectsAliasDeprecatedAndSpellingTypos() {
        val hints = TagWorkspaceEngine.analyzeTagHints("fgo high_res blue_eyez")
        assertTrue(hints.any { it.originalTag == "fgo" && it.kind == TagCorrectionKind.ALIAS && it.suggestedTag == "fate/grand_order" })
        assertTrue(hints.any { it.originalTag == "high_res" && it.kind == TagCorrectionKind.DEPRECATED && it.suggestedTag == "highres" })
        assertTrue(hints.any { it.originalTag == "blue_eyez" && it.kind == TagCorrectionKind.SPELLING && it.suggestedTag == "blue_eyes" })
    }

    @Test
    fun unifiedSearchFilterEvaluatesSourceAuthorRatingAndSort() {
        val works = listOf(
            artwork("1", listOf("blue_eyes"), sourceId = SourceIds.PIXIV, score = 50, rating = ContentRating.GENERAL),
            artwork("2", listOf("blue_eyes", "school_uniform"), sourceId = SourceIds.BOORU_DANBOORU, score = 300, rating = ContentRating.SENSITIVE),
            artwork("3", listOf("blue_eyes"), sourceId = SourceIds.BOORU_YANDERE, score = 900, rating = ContentRating.EXPLICIT)
        )
        val filtered = UnifiedSearchFilterEvaluator.apply(
            works,
            UnifiedSearchFilter(
                maxRating = ContentRating.SENSITIVE,
                sort = UnifiedSearchSort.SCORE_DESC
            )
        )
        assertEquals(2, filtered.size)
        assertEquals(SourceIds.BOORU_DANBOORU, filtered[0].key.sourceId)
        assertEquals(SourceIds.PIXIV, filtered[1].key.sourceId)
        assertFalse(filtered.any { it.rating == ContentRating.EXPLICIT })
    }

    private fun artwork(
        id: String,
        tags: List<String>,
        sourceId: String = SourceIds.BOORU_DANBOORU,
        score: Int = 10,
        rating: ContentRating = ContentRating.GENERAL
    ): UnifiedArtwork = UnifiedArtwork(
        key = MediaKey(sourceId, id),
        title = "work-$id",
        tags = tags.map { NormalizedTag(it, category = TagCategory.GENERAL) },
        rating = rating,
        score = score
    )
}
