package org.nsh07.pomodoro.ui

import kotlinx.serialization.json.Json
import org.ptilo.core.contracts.WorkTagDto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class PtiloTagExplorerTest {
    @Test
    fun searchMatchesBothNamespacesWithoutMergingIdenticalNames() {
        val saved = ExplorerTag("Blue Night")
        val official = ExplorerTag("Blue Night", 9)
        val tags = listOf(saved, official, ExplorerTag("Blue Hour", 1))
        assertEquals(listOf(saved, official), filterExplorerTags(tags, "  #night BLUE  "))
        assertEquals(tags, filterExplorerTags(tags, "   "))
        assertNotEquals(saved.key, official.key)
        assertEquals(saved.key, ExplorerTag("blue night").key)
    }

    @Test
    fun overlappingMuteTakesPrecedenceWithoutChangingTheBookmarkCategory() {
        val saved = ExplorerTag("Blue Night")
        val muted = saved.copy(isMuted = true)
        val official = ExplorerTag("Blue Night", 9)

        assertEquals(TagHighlightKind.FAVORITE, saved.highlight)
        assertEquals(TagHighlightKind.BLOCKED, muted.highlight)
        assertEquals(TagHighlightKind.NORMAL, official.highlight)
        assertEquals(saved.key, muted.key)
        assertNotEquals(official.key, muted.key)
    }

    @Test
    fun workTagsPutFavoritesFirstWithoutHidingAnOverlappingMute() {
        val favorite = setOf("sky", "moon")
        val muted = setOf("rain", "moon")
        val originals = listOf("Street", "Rain", "Sky", "Moon", "Night")
        val expectedNames = listOf("Sky", "Moon", "Rain", "Street", "Night")
        val expectedHighlights = listOf(TagHighlightKind.FAVORITE, TagHighlightKind.BLOCKED,
            TagHighlightKind.BLOCKED, TagHighlightKind.NORMAL, TagHighlightKind.NORMAL)
        val details = originals.map { WorkTagDto(it) }

        val sortedDetails = sortWorkTagsForDisplay(details, muted, favorite) { it.name }
        val sortedCards = classifyAndSortCardTags(originals, muted, favorite)
        assertEquals(expectedNames, sortedDetails.map { it.name })
        assertEquals(expectedNames, sortedCards.map { it.name })
        assertEquals(expectedHighlights, sortedCards.map { it.kind })
    }

    @Test
    fun indexGroupsMultilingualInitialsAndDigits() {
        assertEquals(listOf("B", "0–9", "かな", "汉字", "한글", "其他"),
            listOf("blue", "2026", "カナ", "春", "밤", "★").map(::explorerIndexKey))
    }

    @Test
    fun capturedWorkMetadataCanBeRestoredWithoutQueryingPixiv() {
        val captured = TagRepresentative(25L, "封面", "sample", true, TagRepresentative.Origin.SAVED_FROM)
        assertEquals(captured, Json.decodeFromString<TagRepresentative>(Json.encodeToString(captured)))
    }

    @Test
    fun representativePrioritizesUserBookmarksBeforePopularFallback() = kotlinx.coroutines.runBlocking {
        val bookmarked = TagRepresentative(1L, "我的收藏画", "u://bm", false, TagRepresentative.Origin.BOOKMARK)
        val captured = TagRepresentative(2L, "收藏来源画", "u://cap", false, TagRepresentative.Origin.SAVED_FROM)
        val trending = TagRepresentative(3L, "热门封面", "u://trend", false, TagRepresentative.Origin.TRENDING)
        val popular = TagRepresentative(4L, "热门作品", "u://pop", false, TagRepresentative.Origin.POPULAR)

        // Local favorite tag: user's own mirrored bookmark wins over captured, trending, and popular.
        val localHit = resolveTagRepresentativeOrder(
            official = false,
            captured = captured,
            findOfficialBookmark = { null },
            findMirroredBookmark = { bookmarked },
            findTrending = { trending },
            findPopular = { popular }
        )
        assertEquals(bookmarked, localHit)

        // Local favorite tag with no bookmark or capture falls back to trending, then popular.
        val localTrending = resolveTagRepresentativeOrder(
            official = false,
            captured = null,
            findOfficialBookmark = { null },
            findMirroredBookmark = { null },
            findTrending = { trending },
            findPopular = { popular }
        )
        assertEquals(trending, localTrending)

        val localPopular = resolveTagRepresentativeOrder(
            official = false,
            captured = null,
            findOfficialBookmark = { null },
            findMirroredBookmark = { null },
            findTrending = { null },
            findPopular = { popular }
        )
        assertEquals(popular, localPopular)

        // Official Pixiv category: official bookmark wins; if empty, falls back to popular.
        val officialHit = resolveTagRepresentativeOrder(
            official = true,
            captured = null,
            findOfficialBookmark = { bookmarked },
            findMirroredBookmark = { null },
            findTrending = { trending },
            findPopular = { popular }
        )
        assertEquals(bookmarked, officialHit)

        val officialFallback = resolveTagRepresentativeOrder(
            official = true,
            captured = null,
            findOfficialBookmark = { null },
            findMirroredBookmark = { null },
            findTrending = { null },
            findPopular = { popular }
        )
        assertEquals(popular, officialFallback)
    }
}
