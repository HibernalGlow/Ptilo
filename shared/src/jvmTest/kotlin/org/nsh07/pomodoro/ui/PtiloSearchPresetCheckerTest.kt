package org.nsh07.pomodoro.ui

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.*
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PtiloSearchPresetCheckerTest {

    @Test
    fun popularPreviewPreset_withReorderedWorks_reportsZeroUpdates() = runBlocking {
        val returnedIllusts = listOf(
            PixivIllust(id = 103L),
            PixivIllust(id = 101L),
            PixivIllust(id = 102L),
        )
        val pixiv = createMockPixivUseCases(returnedIllusts)
        val preset = SearchPreset(
            id = "preset-1",
            name = "热度预设",
            query = "Genshin",
            sort = SearchSortType.POPULAR_DESC,
            lastKnownCount = 3,
            countDelta = 5,
            lastWorkIds = listOf(101L, 102L, 103L),
            autoCheckEnabled = true
        )

        val (updatedPresets, totalUpdated) = checkSearchPresetsForUpdates(
            pixivUseCases = pixiv,
            presets = listOf(preset),
            force = true
        )

        assertEquals(0, totalUpdated)
        val updated = updatedPresets.first { it.id == "preset-1" }
        assertEquals(0, updated.unreadNewCount)
        assertEquals(0, updated.countDelta)
        assertEquals(listOf(101L, 102L, 103L), updated.lastWorkIds)
    }

    @Test
    fun popularPreviewPreset_withNewWorksEnteringPreview_detectsNewWorks() = runBlocking {
        // 热度预览返回的总数量恒定为 4 项，但其中 2 项发生替换（99 和 88 新入榜）
        val returnedIllusts = listOf(
            PixivIllust(id = 99L),
            PixivIllust(id = 101L),
            PixivIllust(id = 88L),
            PixivIllust(id = 102L),
        )
        val pixiv = createMockPixivUseCases(returnedIllusts)
        val preset = SearchPreset(
            id = "preset-popular",
            name = "热门预览",
            query = "Arknights",
            sort = SearchSortType.POPULAR_DESC,
            lastKnownCount = 4,
            lastWorkIds = listOf(101L, 102L, 103L, 104L),
            autoCheckEnabled = true
        )

        val (updatedPresets, totalUpdated) = checkSearchPresetsForUpdates(
            pixivUseCases = pixiv,
            presets = listOf(preset),
            force = true
        )

        assertEquals(1, totalUpdated)
        val updated = updatedPresets.first { it.id == "preset-popular" }
        // 99 和 88 不在原有 lastWorkIds 中，因此即使总数仍为 4，也能精准识别 2 个新作品
        assertEquals(2, updated.unreadNewCount)
        assertEquals(0, updated.countDelta)
    }

    @Test
    fun legacyNewestFirstPreset_seedsTheWholePageWithoutGuessingNewWorks() = runBlocking {
        val returnedIllusts = listOf(
            PixivIllust(id = 200L),
            PixivIllust(id = 100L)
        )
        val pixiv = createMockPixivUseCases(returnedIllusts)
        val legacyPreset = SearchPreset(
            id = "legacy-preset",
            name = "旧预设",
            query = "Fate",
            sort = SearchSortType.DATE_DESC,
            lastKnownCount = 1,
            lastTopIllustId = 100L,
            autoCheckEnabled = true
        )

        val (updatedPresets, totalUpdated) = checkSearchPresetsForUpdates(
            pixivUseCases = pixiv,
            presets = listOf(legacyPreset),
            force = true
        )

        assertEquals(0, totalUpdated)
        val updated = updatedPresets.single()
        assertEquals(0, updated.unreadNewCount)
        assertEquals(listOf(200L, 100L), updated.lastWorkIds)
        assertEquals(0, check(updated, listOf(200L, 100L)).unreadNewCount)
        assertEquals(1, check(updated, listOf(300L, 200L)).unreadNewCount)
    }

    @Test
    fun syncPresetOnSearchSuccess_updatesWorkIdsAndClearsUnreadCounters() {
        val initialPreset = SearchPreset(
            id = "preset-sync",
            name = "待同步预设",
            query = "Blue Archive",
            lastKnownCount = 2,
            lastWorkIds = listOf(1L, 2L),
            unreadNewCount = 5,
            countDelta = 3
        )
        val settings = PtiloSettings().let {
            it.copy(search = it.search.copy(searchPresets = listOf(initialPreset)))
        }
        val incomingItems = listOf(
            summary(id = 10L, title = "A"),
            summary(id = 11L, title = "B"),
            summary(id = 12L, title = "C")
        )

        val syncedSettings = syncPresetOnSearchSuccess(
            settings = settings,
            presetId = "preset-sync",
            firstPage = SearchPresetFirstPage(1L, initialPreset.query, filterFromSearchPreset(initialPreset), incomingItems)
        )

        val updated = syncedSettings.searchPresets.first { it.id == "preset-sync" }
        assertEquals(0, updated.unreadNewCount)
        assertEquals(0, updated.countDelta)
        assertEquals(3, updated.lastKnownCount)
        assertEquals(10L, updated.lastTopIllustId)
        assertEquals(listOf(10L, 11L, 12L), updated.lastWorkIds)
    }

    @Test
    fun unrelatedSearchDoesNotOverwriteTheSnapshot() {
        val preset = previewPreset().copy(unreadNewCount = 2)
        val base = PtiloSettings()
        val settings = base.copy(search = base.search.copy(searchPresets = listOf(preset)))
        val results = listOf(summary(id = 7L, title = "Other work"))
        val filter = filterFromSearchPreset(preset)
        val unrelatedPage = SearchPresetFirstPage(1L, "other", filter, results)
        val differentFilter = unrelatedPage.copy(query = preset.query, filter = filter.copy(sort = ShaftSortType.DATE_DESC))
        assertEquals(settings, syncPresetOnSearchSuccess(settings, preset.id, unrelatedPage))
        assertEquals(settings, syncPresetOnSearchSuccess(settings, preset.id, differentFilter))
    }

    @Test
    fun buildNewSearchPreset_recordsLastWorkIds() {
        val items = listOf(
            summary(id = 50L, title = "Work 50"),
            summary(id = 51L, title = "Work 51")
        )

        val preset = buildNewSearchPreset(
            presetName = "新建预设",
            query = "Kancolle",
            filter = ShaftSearchFilterV3(sort = ShaftSortType.POPULAR_PREVIEW),
            currentItems = items,
            autoCheck = true
        )

        val restored = Json.decodeFromString<SearchPreset>(Json.encodeToString(preset))
        assertEquals(ShaftSortType.POPULAR_PREVIEW, filterFromSearchPreset(restored).sort)
        assertEquals(preset.lastWorkIds, restored.lastWorkIds)
        assertEquals("新建预设", preset.name)
        assertEquals(2, preset.lastKnownCount)
        assertEquals(50L, preset.lastTopIllustId)
        assertEquals(listOf(50L, 51L), preset.lastWorkIds)
        assertEquals(0, preset.unreadNewCount)
        assertTrue(preset.autoCheckEnabled)
    }

    @Test
    fun savingAnUnsearchedQueryDoesNotBorrowAnotherSearchOrAccountsFirstPage() {
        val filter = ShaftSearchFilterV3(sort = ShaftSortType.POPULAR_PREVIEW)
        val work = summary(id = 99L, title = "Previous work")
        val firstPage = SearchPresetFirstPage(1L, "previous", filter, listOf(work))
        assertEquals(listOf(work), firstPage.itemsFor(1L, " previous ", filter))
        assertEquals(null, firstPage.itemsFor(2L, "previous", filter))
        assertEquals(null, firstPage.itemsFor(1L, "previous", filter.copy(sort = ShaftSortType.DATE_DESC)))

        val notSearched = buildNewSearchPreset("未搜索", "new", filter, firstPage.itemsFor(1L, "new", filter), true)
        assertEquals(null, notSearched.lastWorkIds)
        assertEquals(0L, notSearched.lastCheckedAt)

        val emptyPage = firstPage.copy(items = emptyList())
        val empty = buildNewSearchPreset("空结果", "previous", filter, emptyPage.itemsFor(1L, "previous", filter), true)
        assertEquals(emptyList(), empty.lastWorkIds)
    }

    @Test
    fun legacyPreviewBootstrapsWithoutTreatingOldRankOrderAsNewWorks() = runBlocking {
        val legacy = previewPreset().copy(lastTopIllustId = 2L, lastKnownCount = 3, lastWorkIds = null)
        val firstCheck = check(legacy, listOf(3L, 2L, 1L))
        assertEquals(0, firstCheck.unreadNewCount)
        assertEquals(listOf(3L, 2L, 1L), firstCheck.lastWorkIds)
        assertEquals(1, check(firstCheck, listOf(3L, 2L, 4L)).unreadNewCount)
    }

    @Test
    fun snapshotDistinguishesAnEmptyResultFromAnUninitializedPreset() = runBlocking {
        val fresh = Json.decodeFromString<SearchPreset>("""{"id":"preset","name":"预设","query":"test"}""")
        assertEquals(null, fresh.lastWorkIds)
        val empty = check(fresh, emptyList())
        assertTrue(empty.lastWorkIds?.isEmpty() == true)
        val restored = Json.decodeFromString<SearchPreset>(Json.encodeToString(empty))
        assertEquals(1, check(restored, listOf(1L)).unreadNewCount)
    }

    @Test
    fun unreadUsesUniqueIdsInTheCurrentResultAndDoesNotCountRemovals() = runBlocking {
        val initial = previewPreset()
        val changed = check(initial, listOf(7L, 7L, 8L, 1L))
        assertEquals(2, changed.unreadNewCount)
        assertEquals(initial.lastWorkIds, changed.lastWorkIds)
        assertEquals(1, check(changed, listOf(8L, 1L, 2L)).unreadNewCount)
        assertEquals(0, check(changed, listOf(1L, 2L)).unreadNewCount)
    }

    @Test
    fun comparisonIgnoresWorksBeyondTheFirstPageLimit() = runBlocking {
        val firstPage = (1L..SEARCH_PRESET_SNAPSHOT_LIMIT.toLong()).toList()
        val preset = previewPreset().copy(lastWorkIds = firstPage, lastKnownCount = firstPage.size)
        val updated = check(preset, firstPage + listOf(101L, 102L))
        assertEquals(0, updated.unreadNewCount)
        assertEquals(firstPage, updated.lastWorkIds)
    }

    @Test
    fun failedCheckDoesNotTouchTheSnapshotOrUnreadCount() = runBlocking {
        val initial = previewPreset().copy(lastCheckedAt = 100L, unreadNewCount = 2)
        val pixiv = createMockPixivUseCases(emptyList(), fail = true)
        val (checked, affected) = checkSearchPresetsForUpdates(pixiv, listOf(initial), force = true)
        assertEquals(listOf(initial), checked)
        assertEquals(0, affected)
    }

    @Test
    fun pendingCheckDoesNotOverwriteAnAcknowledgedOrDeletedPreset() {
        val initial = previewPreset()
        val deleted = initial.copy(id = "deleted")
        val added = initial.copy(id = "added")
        val opened = initial.copy(lastWorkIds = listOf(4L, 2L, 3L), lastCheckedAt = 100L)
        val checked = listOf(initial.copy(unreadNewCount = 1), deleted.copy(unreadNewCount = 1))
        assertEquals(listOf(opened, added), mergeSearchPresetChecks(listOf(opened, added), listOf(initial, deleted), checked))
        assertEquals(listOf(checked[0]), mergeSearchPresetChecks(listOf(initial), listOf(initial), checked))
    }

    @Test
    fun updateSearchPreset_metadataOnlyChangePreservesSnapshotAndCollectionConfig() {
        val customConfig = PresetCollectionConfig(automatic = false, maxPages = 25)
        val existing = previewPreset().copy(
            unreadNewCount = 2,
            lastCheckedAt = 500L,
            collectionConfig = customConfig
        )
        val updated = updateSearchPreset(
            existing = existing,
            name = "重命名预设",
            query = existing.query,
            filter = filterFromSearchPreset(existing),
            autoCheck = false
        )

        assertEquals(existing.id, updated.id)
        assertEquals("重命名预设", updated.name)
        assertEquals(false, updated.autoCheckEnabled)
        assertEquals(customConfig, updated.collectionConfig)
        assertEquals(existing.lastWorkIds, updated.lastWorkIds)
        assertEquals(existing.unreadNewCount, updated.unreadNewCount)
        assertEquals(500L, updated.lastCheckedAt)
    }

    @Test
    fun updateSearchPreset_criteriaChangeResetsOrSeedsSnapshotWhileKeepingIdAndConfig() {
        val customConfig = PresetCollectionConfig(automatic = false, onOpen = true)
        val existing = previewPreset().copy(unreadNewCount = 4, collectionConfig = customConfig)
        val newFilter = ShaftSearchFilterV3(
            sort = ShaftSortType.DATE_DESC,
            bookmarkRange = BookmarkRangeSpec(1000, null)
        )

        val reset = updateSearchPreset(
            existing = existing,
            name = existing.name,
            query = "Arknights",
            filter = newFilter,
            autoCheck = true,
            currentItems = null
        )
        assertEquals(existing.id, reset.id)
        assertEquals(customConfig, reset.collectionConfig)
        assertEquals("Arknights", reset.query)
        assertEquals(1000, reset.minBookmarks)
        assertEquals(null, reset.lastWorkIds)
        assertEquals(0, reset.unreadNewCount)

        val seeded = updateSearchPreset(
            existing = existing,
            name = existing.name,
            query = "Arknights",
            filter = newFilter,
            autoCheck = true,
            currentItems = listOf(summary(88L, "W88"), summary(89L, "W89"))
        )
        assertEquals(listOf(88L, 89L), seeded.lastWorkIds)
        assertEquals(2, seeded.lastKnownCount)
        assertEquals(88L, seeded.lastTopIllustId)
    }

    @Test
    fun resolveRankingPreset_onlyResolvesExplicitSelectionWithoutFallingBackToFirst() {
        val p1 = previewPreset().copy(id = "p1")
        val p2 = previewPreset().copy(id = "p2")
        val p3 = previewPreset().copy(id = "p3")

        assertEquals(p3, resolveRankingPreset(listOf(p1, p2, p3), selectedId = "p3"))
        assertEquals(null, resolveRankingPreset(listOf(p1, p2, p3), selectedId = "missing"))
        assertEquals(null, resolveRankingPreset(listOf(p1, p2, p3), selectedId = null))
        assertEquals(null, resolveRankingPreset(emptyList(), selectedId = null))
    }

    @Test
    fun withLastLocalRankingPreset_andDeleteSearchPreset_keepRememberedPresetConsistent() {
        val p1 = previewPreset().copy(id = "p1")
        val p2 = previewPreset().copy(id = "p2")
        val base = PtiloSettings(
            search = SearchSettings(searchPresets = listOf(p1, p2), lastLocalRankingPresetId = null)
        )

        assertEquals(null, withLastLocalRankingPreset(base, null))
        val updated = withLastLocalRankingPreset(base, "p2")!!
        assertEquals("p2", updated.search.lastLocalRankingPresetId)
        assertEquals(null, withLastLocalRankingPreset(updated, "p2"))

        val afterDeleteOther = deleteSearchPresetFromSettings(updated, "p1")
        assertEquals("p2", afterDeleteOther.search.lastLocalRankingPresetId)

        val afterDeleteRemembered = deleteSearchPresetFromSettings(updated, "p2")
        assertEquals(null, afterDeleteRemembered.search.lastLocalRankingPresetId)
    }

    private fun summary(id: Long, title: String) = IllustSummaryDto(
        id = id, title = title, authorId = 1L, authorName = "Fixture", width = 600, height = 800,
        pageCount = 1, totalBookmarks = 0, totalViews = 0, isBookmarked = false, isAi = false,
        isR18 = false, tags = emptyList(), previewUrl = ""
    )

    private fun previewPreset() = SearchPreset(
        id = "preview", name = "热门预览", query = "test",
        filterV3 = ShaftSearchFilterV3(sort = ShaftSortType.POPULAR_PREVIEW),
        lastWorkIds = listOf(1L, 2L, 3L), lastKnownCount = 3
    )

    private suspend fun check(preset: SearchPreset, workIds: List<Long>): SearchPreset =
        checkSearchPresetsForUpdates(
            createMockPixivUseCases(workIds.map { PixivIllust(id = it) }), listOf(preset), force = true
        ).first.single()

    private fun createMockPixivUseCases(returnedIllusts: List<PixivIllust>, fail: Boolean = false): PixivUseCases {
        val gateway = object : PixivGateway by unused() {
            override suspend fun searchIllustsV3(
                settings: PtiloSettings,
                query: String,
                filter: ShaftSearchFilterV3,
                todayIso: String,
                offset: Int,
                cursor: String?
            ): PagedItems<PixivIllust> {
                check(!fail) { "Request failed" }
                return PagedItems(items = returnedIllusts, nextCursor = null)
            }
        }
        val accountRepo = object : AccountRepository by unused() {
            override fun getActiveAccount() = null
        }
        val settingsRepo = object : SettingsRepository by unused() {
            override fun load() = PtiloSettings()
        }
        val historyRepo = unused<HistoryRepository>()
        return PixivUseCases(
            pixivGateway = gateway,
            accountRepository = accountRepo,
            settingsRepository = settingsRepo,
            historyRepository = historyRepo
        )
    }

    private inline fun <reified T> unused(): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
            error("Unexpected ${T::class.simpleName}.${method.name}")
        } as T
}
