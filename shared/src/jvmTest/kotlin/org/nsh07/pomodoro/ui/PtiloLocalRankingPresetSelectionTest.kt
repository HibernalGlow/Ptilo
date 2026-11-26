package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.nsh07.pomodoro.ui.workspace.LocalWorkspaceActive
import org.ptilo.core.application.PresetCollectorUseCases
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.AccountSession
import org.ptilo.core.domain.BrowsingSettings
import org.ptilo.core.domain.CollectedPresetWork
import org.ptilo.core.domain.FeedProgressCheckpoint
import org.ptilo.core.domain.FeedProgressRepository
import org.ptilo.core.domain.FeedProgressResumeMode
import org.ptilo.core.domain.FeedProgressSyncArchive
import org.ptilo.core.domain.PresetCollectionGateway
import org.ptilo.core.domain.PresetCollectionMode
import org.ptilo.core.domain.PresetCollectionPage
import org.ptilo.core.domain.PresetCollectionRepository
import org.ptilo.core.domain.PresetCollectionRevision
import org.ptilo.core.domain.PresetCollectionRun
import org.ptilo.core.domain.PresetRankBucket
import org.ptilo.core.domain.PresetRankInsights
import org.ptilo.core.domain.PresetRankOverlap
import org.ptilo.core.domain.PresetRankQuery
import org.ptilo.core.domain.PresetRankRow
import org.ptilo.core.domain.PresetRankTotals
import org.ptilo.core.domain.PresetRunStatus
import org.ptilo.core.domain.PresetWatermark
import org.ptilo.core.domain.PresetWorkSample
import org.ptilo.core.domain.PresetWorkUpdate
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SearchPreset
import org.ptilo.core.domain.SearchSettings
import org.ptilo.core.domain.SearchSortType
import org.ptilo.core.domain.SettingsRepository
import org.ptilo.core.domain.ShaftSearchFilterV3
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class PtiloLocalRankingPresetSelectionTest {

    private class FakePresetCollectionRepo(
        private val worksByPreset: Map<String, List<CollectedPresetWork>>
    ) : PresetCollectionRepository {
        val loadedPresetIds = mutableListOf<String>()

        override suspend fun activate(accountId: Long, presetId: String, fingerprint: String, now: Long): PresetCollectionRevision {
            loadedPresetIds.add(presetId)
            return PresetCollectionRevision("rev-$presetId", accountId, presetId, fingerprint, now, null, now, null)
        }

        override suspend fun versions(accountId: Long, presetId: String): List<PresetCollectionRevision> =
            listOf(PresetCollectionRevision("rev-$presetId", accountId, presetId, "fp-$presetId", 1_000L, null, 1_000L, null))

        override suspend fun deleteMissing(accountId: Long, presetIds: Set<String>, now: Long) = Unit
        override suspend fun markSeen(accountId: Long, revisionId: String, now: Long) = Unit
        override suspend fun start(run: PresetCollectionRun): PresetCollectionRun = run
        override suspend fun lastRun(accountId: Long, revisionId: String, mode: PresetCollectionMode?): PresetCollectionRun? = null
        override suspend fun claim(run: PresetCollectionRun, token: String, now: Long, expiresAt: Long): Boolean = false
        override suspend fun renew(run: PresetCollectionRun, token: String, now: Long, expiresAt: Long): Boolean = false
        override suspend fun manualWorkWaiting(run: PresetCollectionRun): Boolean = false
        override suspend fun release(run: PresetCollectionRun, token: String) = Unit
        override suspend fun control(accountId: Long, runId: String, status: PresetRunStatus, now: Long) = Unit
        override suspend fun linkedIds(run: PresetCollectionRun, ids: Set<Long>): Set<Long> = emptySet()
        override suspend fun savePage(
            run: PresetCollectionRun,
            token: String,
            works: List<CollectedPresetWork>,
            capture: Boolean,
            discover: Boolean
        ): PresetCollectionRun? = null

        override suspend fun finish(run: PresetCollectionRun, token: String, watermark: PresetWatermark?): Boolean = true
        override suspend fun pendingWorks(run: PresetCollectionRun, limit: Int, afterId: Long): List<PresetWorkUpdate> = emptyList()

        override suspend fun totals(accountId: Long, revisionId: String, query: PresetRankQuery): PresetRankTotals {
            val presetId = revisionId.removePrefix("rev-")
            val works = worksByPreset[presetId].orEmpty()
            return PresetRankTotals(works.size.toLong(), works.size.toLong(), 100.0, 1_000L, 2_000L, 0L)
        }

        override suspend fun rank(accountId: Long, revisionId: String, query: PresetRankQuery, now: Long): List<PresetRankRow> {
            val presetId = revisionId.removePrefix("rev-")
            val works = worksByPreset[presetId].orEmpty()
            return works.drop(query.offset).take(query.limit).map { work ->
                PresetRankRow(
                    work = work,
                    observedAt = 2_000L,
                    score = work.bookmarks?.toDouble(),
                    sampleFrom = null,
                    sampleTo = null
                )
            }
        }

        override suspend fun samples(accountId: Long, revisionId: String, workId: Long): List<PresetWorkSample> = emptyList()
        override suspend fun insights(accountId: Long, revisionId: String): PresetRankInsights =
            PresetRankInsights(emptyList<PresetRankBucket>(), emptyList(), emptyList(), emptyList())

        override suspend fun overlap(accountId: Long, first: String, second: String): PresetRankOverlap =
            PresetRankOverlap(0L, 0L, 0L)
    }

    private class FakeFeedProgressRepo(
        private val checkpoints: Map<String, FeedProgressCheckpoint>
    ) : FeedProgressRepository {
        val requestedStreamKeys = mutableListOf<String>()
        override val feedProgressChanges: Flow<Long> = emptyFlow()

        override suspend fun getCheckpoint(accountId: Long, streamKey: String): FeedProgressCheckpoint? {
            requestedStreamKeys.add(streamKey)
            return checkpoints[streamKey]
        }

        override suspend fun saveCheckpoint(accountId: Long, checkpoint: FeedProgressCheckpoint) = Unit
        override suspend fun deleteCheckpoint(accountId: Long, streamKey: String, deletedAt: Long) = Unit
        override suspend fun clearAllCheckpoints(accountId: Long, deletedAt: Long) = Unit
        override suspend fun getAllCheckpoints(accountId: Long): List<FeedProgressCheckpoint> = checkpoints.values.toList()
        override suspend fun getSyncArchive(accountId: Long): FeedProgressSyncArchive = FeedProgressSyncArchive()
        override suspend fun mergeSyncArchive(accountId: Long, remote: FeedProgressSyncArchive, now: Long): FeedProgressSyncArchive = remote
    }

    private fun work(id: Long, title: String) = CollectedPresetWork(
        id = id,
        title = title,
        authorId = 10L,
        author = "画师",
        thumb = "",
        tags = emptyList(),
        restriction = 0,
        aiType = 0,
        publishedAt = 1_000L,
        publishedDay = "2026-11-26",
        bookmarks = (1000L - id).coerceAtLeast(1L),
        views = 5_000L,
        width = 800,
        height = 1200,
        pageCount = 1
    )

    private fun preset(id: String, name: String) = SearchPreset(
        id = id,
        name = name,
        query = name,
        filterV3 = ShaftSearchFilterV3()
    )

    private fun startFakeKoin(
        worksByPreset: Map<String, List<CollectedPresetWork>>,
        checkpoints: Map<String, FeedProgressCheckpoint>,
        settingsState: () -> PtiloSettings
    ): Pair<FakePresetCollectionRepo, FakeFeedProgressRepo> {
        val presetRepo = FakePresetCollectionRepo(worksByPreset)
        val progressRepo = FakeFeedProgressRepo(checkpoints)
        val accountRepo = object : AccountRepository {
            private val session = AccountSession(1L, "Test", "test", "", "t", "r", Long.MAX_VALUE)
            override fun getActiveAccount(): AccountSession = session
            override fun getAllAccounts(): List<AccountSession> = listOf(session)
            override fun saveAndActivate(account: AccountSession) = Unit
            override fun switchAccount(userId: Long): Boolean = true
            override fun updateTokens(userId: Long, accessToken: String, refreshToken: String, expiresAt: Long) = Unit
            override fun removeAccount(userId: Long): Boolean = true
        }
        val settingsRepo = object : SettingsRepository {
            override fun load(): PtiloSettings = settingsState()
            override fun save(settings: PtiloSettings) = Unit
        }
        val gateway = object : PresetCollectionGateway {
            override suspend fun searchCollectionPage(
                accountId: Long,
                settings: PtiloSettings,
                query: String,
                filter: ShaftSearchFilterV3,
                today: String,
                cursor: String?
            ): PresetCollectionPage = PresetCollectionPage(emptyList(), null)

            override suspend fun collectionWork(
                accountId: Long,
                settings: PtiloSettings,
                id: Long
            ): CollectedPresetWork = work(id, "Work $id")
        }
        val collector = PresetCollectorUseCases(presetRepo, gateway, accountRepo, settingsRepo)
        stopKoin()
        startKoin {
            allowOverride(true)
            modules(
                module {
                    single<PresetCollectionRepository> { presetRepo }
                    single<FeedProgressRepository> { progressRepo }
                    single<AccountRepository> { accountRepo }
                    single<SettingsRepository> { settingsRepo }
                    single { collector }
                }
            )
        }
        return presetRepo to progressRepo
    }

    @AfterTest
    fun tearDown() {
        stopKoin()
    }

    @Test
    fun enteringLocalRankingWaitsForPresetSelectionBeforeLoadingOrRestoringProgress() = runComposeUiTest {
        val p1 = preset("p1", "首个预设")
        val p2 = preset("p2", "第二个预设")
        val p3 = preset("p3", "上次浏览预设")
        val worksP1 = (1L..30L).map { work(it, "P1作品$it") }
        val worksP3 = (101L..130L).map { work(it, "P3作品$it") }
        val defaultDateWindowHash = "null_null_null_null".hashCode().toString(16)
        val checkpoints = mapOf(
            "preset_rank:p1:rev-p1:BOOKMARKS:$defaultDateWindowHash" to FeedProgressCheckpoint(
                streamKey = "preset_rank:p1:rev-p1:BOOKMARKS:$defaultDateWindowHash",
                anchorWorkId = 20L,
                approxIndex = 19,
                updatedAt = 1_000L,
                deviceId = "dev",
                deviceLabel = "Test"
            ),
            "preset_rank:p3:rev-p3:BOOKMARKS:$defaultDateWindowHash" to FeedProgressCheckpoint(
                streamKey = "preset_rank:p3:rev-p3:BOOKMARKS:$defaultDateWindowHash",
                anchorWorkId = 122L,
                approxIndex = 21,
                updatedAt = 2_000L,
                deviceId = "dev",
                deviceLabel = "Test"
            )
        )
        var settings by mutableStateOf(
            PtiloSettings(
                browsing = BrowsingSettings(
                    rememberFeedProgress = true,
                    feedProgressResumeMode = FeedProgressResumeMode.AUTO
                ),
                search = SearchSettings(
                    searchPresets = listOf(p1, p2, p3),
                    lastLocalRankingPresetId = "p3"
                )
            )
        )
        val (presetRepo, progressRepo) = startFakeKoin(
            worksByPreset = mapOf("p1" to worksP1, "p3" to worksP3),
            checkpoints = checkpoints,
            settingsState = { settings }
        )
        val summaries = mapOf(
            "p1" to PresetRankTotals(30, 30, 100.0, 1000L, 2000L, 0L),
            "p3" to PresetRankTotals(30, 30, 100.0, 1000L, 2000L, 0L)
        )
        var selectedPresetId by mutableStateOf<String?>(null)

        setContent {
            TomatoTheme(darkTheme = false, dynamicColor = false) {
                CompositionLocalProvider(LocalWorkspaceActive provides true) {
                    Box(Modifier.size(400.dp, 840.dp)) {
                        PtiloLocalRankingContent(
                            settings = settings,
                            windowTier = PtiloWindowTier.PHONE,
                            selectedId = null,
                            bottomPadding = 0.dp,
                            presetCollection = PresetSearchBinding(1L, p1, summaries) { _, _, _ -> },
                            selectedPresetId = selectedPresetId,
                            onSelectPresetId = { next ->
                                selectedPresetId = next
                                withLastLocalRankingPreset(settings, next)?.let { settings = it }
                            },
                            currentQuery = "",
                            currentFilter = ShaftSearchFilterV3(),
                            searchOptions = null,
                            isPremium = false,
                            canOverwriteWithCurrent = false,
                            onOverwritePresetWithCurrent = {},
                            onUpdatePreset = { _, _, _, _, _ -> },
                            onSelectIllust = {},
                            onQuickDownload = {}
                        )
                    }
                }
            }
        }

        waitForIdle()
        // 1. 进入本地榜时应先停留在预设选择界面，绝不直接加载首个预设或提前恢复进度
        onNodeWithTag("local_ranking_preset_selector").assertIsDisplayed()
        onNodeWithTag("local_ranking_continue_last_card").assertIsDisplayed()
        onNodeWithText("继续").assertIsDisplayed()
        assertTrue(presetRepo.loadedPresetIds.isEmpty(), "未确认预设前不应加载首个预设榜单")
        assertTrue(progressRepo.requestedStreamKeys.isEmpty(), "未确认预设前不应请求任何进度断点")
        onNodeWithText("P1作品1").assertDoesNotExist()
        onNodeWithText("P1作品20").assertDoesNotExist()

        // 2. 点击「继续上次」卡片选择 p3 后，才加载 p3 并恢复 p3 的阅读进度
        onNodeWithTag("local_ranking_continue_last_card").performClick()
        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithText("P3作品122").fetchSemanticsNodes().isNotEmpty()
        }
        waitForIdle()

        assertEquals("p3", selectedPresetId)
        assertEquals("p3", settings.search.lastLocalRankingPresetId)
        assertTrue(presetRepo.loadedPresetIds.isNotEmpty() && presetRepo.loadedPresetIds.all { it == "p3" }, "只应加载用户选中的 p3，而不加载 p1: ${presetRepo.loadedPresetIds}")
        assertTrue(
            progressRepo.requestedStreamKeys.isNotEmpty() &&
                progressRepo.requestedStreamKeys.all { it.startsWith("preset_rank:p3:") },
            "只应为选中的 p3 恢复进度，不应请求 p1 断点: ${progressRepo.requestedStreamKeys}"
        )
        onNodeWithText("P3作品122").assertExists("选中 p3 后应恢复到 p3 的断点作品")
        onNodeWithText("P1作品20").assertDoesNotExist()
    }

    @Test
    fun searchPageLocalTabShowsPresetSelectorEvenWhenOnlineSearchHadActivePreset() = runComposeUiTest {
        val p1 = preset("p1", "在线已选首个预设")
        val p2 = preset("p2", "备选预设")
        var settings by mutableStateOf(
            PtiloSettings(
                search = SearchSettings(
                    searchPresets = listOf(p1, p2),
                    lastLocalRankingPresetId = "p2"
                )
            )
        )
        val (presetRepo, progressRepo) = startFakeKoin(
            worksByPreset = mapOf("p1" to listOf(work(1L, "P1作品1"))),
            checkpoints = emptyMap(),
            settingsState = { settings }
        )
        var localRankingPresetId by mutableStateOf<String?>(null)

        setContent {
            TomatoTheme(darkTheme = false, dynamicColor = false) {
                CompositionLocalProvider(LocalWorkspaceActive provides true) {
                    val binding = remember(settings) {
                        PresetSearchBinding(1L, p1, emptyMap()) { _, _, _ -> }
                    }
                    Box(Modifier.size(400.dp, 840.dp)) {
                        SearchPage(
                            mode = 0,
                            query = "",
                            sort = SearchSortType.DATE_DESC,
                            items = emptyList(),
                            userItems = emptyList(),
                            trendingTags = emptyList(),
                            hasMore = false,
                            selectedId = null,
                            settings = settings,
                            windowTier = PtiloWindowTier.PHONE,
                            isLoading = false,
                            checkingPresets = false,
                            error = null,
                            bottomPadding = 0.dp,
                            localRankingPresetId = localRankingPresetId,
                            onLocalRankingPresetIdChange = { next ->
                                localRankingPresetId = next
                                withLastLocalRankingPreset(settings, next)?.let { settings = it }
                            },
                            onModeChange = {},
                            onQueryChange = {},
                            onSearch = {},
                            onTogglePinQuery = {},
                            onClearSearchHistory = {},
                            onLoadMore = {},
                            onSortChange = {},
                            onSavePreset = { _, _ -> },
                            onApplyPreset = {},
                            onDeletePreset = {},
                            onTogglePresetAutoCheck = {},
                            onCheckPresetsNow = {},
                            onOpenLogin = {},
                            onSelectIllust = {},
                            onOpenArtist = {},
                            onQuickDownload = {},
                            presetCollection = binding,
                            onUpdateSettings = { settings = it }
                        )
                    }
                }
            }
        }

        waitForIdle()
        onNodeWithText("本地").performClick()
        waitForIdle()

        // 即使搜索 Tab 存在 active=p1，切进本地 Tab 仍应先让用户选预设
        onNodeWithTag("local_ranking_preset_selector").assertIsDisplayed()
        assertTrue(presetRepo.loadedPresetIds.isEmpty())
        assertTrue(progressRepo.requestedStreamKeys.isEmpty())

        onNodeWithTag("local_ranking_preset_item_p1").performClick()
        waitForIdle()

        assertEquals("p1", localRankingPresetId)
        assertEquals("p1", settings.search.lastLocalRankingPresetId)
    }

    @Test
    fun presetSelectorFits360dpAnd400dpPhoneViewportsWithoutOverlap() {
        val longName = "明日方舟 超长标签预设名称防止把继续按钮挤出屏幕 10000users入り"
        val presets = listOf(
            preset("p1", longName).copy(unreadNewCount = 5),
            preset("p2", "白面鸮精选").copy(unreadNewCount = 2)
        )
        val summaries = mapOf(
            "p1" to PresetRankTotals(1496, 1496, 420.0, 25000, 1_795_219_200_000L, 5),
            "p2" to PresetRankTotals(320, 320, 280.0, 12000, 1_795_219_200_000L, 2)
        )

        PhoneAuditViewports.ALL.forEach { viewport ->
            runPhoneAuditUiTest(viewport) {
                setContent {
                    TomatoTheme(darkTheme = false, dynamicColor = false) {
                        Surface(color = colorScheme.surface, modifier = Modifier.fillMaxSize()) {
                            Box(Modifier.fillMaxSize().padding(12.dp)) {
                                PtiloLocalRankingPresetSelector(
                                    presets = presets,
                                    lastPresetId = "p1",
                                    activeSearchPresetId = "p2",
                                    summaries = summaries,
                                    windowTier = PtiloWindowTier.PHONE,
                                    isPremium = false,
                                    canOverwriteWithCurrent = true,
                                    bottomPadding = 24.dp,
                                    onSelectPreset = {},
                                    onEditPreset = {},
                                    onOverwritePreset = {},
                                    onPopOutToBubble = {}
                                )
                            }
                        }
                    }
                }
                waitForIdle()

                val titleBounds = requireDisplayedBounds("选择本地热度预设")
                val countBounds = requireDisplayedBounds("2 个")
                val popOutBounds = requireDisplayedDescBounds("转为悬浮气泡")
                val continueBtnBounds = requireDisplayedBounds("继续")
                assertWithinViewport(titleBounds, viewport, "Selector/title")
                assertWithinViewport(countBounds, viewport, "Selector/count")
                assertWithinViewport(popOutBounds, viewport, "Selector/popOut")
                assertWithinViewport(continueBtnBounds, viewport, "Selector/continue")
                assertNoPairwiseOverlap(
                    listOf(
                        "title" to titleBounds,
                        "count" to countBounds,
                        "popOut" to popOutBounds
                    )
                )
            }
        }
    }
}
