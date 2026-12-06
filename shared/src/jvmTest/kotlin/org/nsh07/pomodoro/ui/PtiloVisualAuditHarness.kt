package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.core.module.Module
import org.koin.dsl.module
import org.nsh07.pomodoro.di.ptiloSharedCoreModule
import org.nsh07.pomodoro.ui.hub.LocalGlobalHubController
import org.nsh07.pomodoro.ui.hub.PtiloGlobalHubController
import org.nsh07.pomodoro.ui.notification.LocalNotificationCenter
import org.nsh07.pomodoro.ui.notification.PtiloNotificationCenter
import org.nsh07.pomodoro.ui.novelfeed.NovelFeedStore
import org.nsh07.pomodoro.ui.novelfeed.NovelNavigation
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.nsh07.pomodoro.ui.workspace.ArtistWorkspace
import org.nsh07.pomodoro.ui.workspace.LocalWorkspaceActive
import org.nsh07.pomodoro.ui.workspace.WorkspaceManager
import org.ptilo.core.application.AuthUseCases
import org.ptilo.core.application.DownloadAndTaskUseCases
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.SettingsUseCases
import org.ptilo.core.application.statistics.StatisticsUseCases
import org.ptilo.core.contracts.AccountSummaryDto
import org.ptilo.core.contracts.AuthStatusDto
import org.ptilo.core.contracts.DiagnosticItemDto
import org.ptilo.core.contracts.DiagnosticReportDto
import org.ptilo.core.contracts.DownloadTaskDto
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.contracts.PrimeTagInfo
import org.ptilo.core.contracts.PrimeTagIndexItem
import org.ptilo.core.contracts.ShaftDiscoverShelvesDto
import org.ptilo.core.contracts.SpotlightArticleDto
import org.ptilo.core.contracts.TrendingTagDto
import org.ptilo.core.contracts.UserDetailDto
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.contracts.WorkTagDto
import org.ptilo.core.domain.AccountSession
import org.ptilo.core.domain.AuthGateway
import org.ptilo.core.domain.BrowseHistoryEntry
import org.ptilo.core.domain.CollectedPresetWork
import org.ptilo.core.domain.DockPlatform
import org.ptilo.core.domain.DockStyle
import org.ptilo.core.domain.DownloadGateway
import org.ptilo.core.domain.FeedMediaFilter
import org.ptilo.core.domain.FeedMediaFilterRepository
import org.ptilo.core.domain.FeedMediaSurface
import org.ptilo.core.domain.NetworkDiagnosticsGateway
import org.ptilo.core.domain.NovelContent
import org.ptilo.core.domain.PagedItems
import org.ptilo.core.domain.PixivGateway
import org.ptilo.core.domain.PixivIllust
import org.ptilo.core.domain.PixivNovel
import org.ptilo.core.domain.PixivTag
import org.ptilo.core.domain.PixivUser
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.PresetCollectionGateway
import org.ptilo.core.domain.PresetCollectionPage
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.RecommendationBatch
import org.ptilo.core.domain.RecommendationStatus
import org.ptilo.core.domain.SearchPreset
import org.ptilo.core.domain.SearchSettings
import org.ptilo.core.domain.SearchSortType
import org.ptilo.core.domain.ShaftSearchFilterV3
import org.ptilo.core.domain.SidebarStyle
import org.ptilo.core.domain.UgoiraMetadata
import org.ptilo.core.domain.defaultPlatformFileSystem
import org.ptilo.core.domain.dockProfile
import org.ptilo.core.domain.withDockProfile
import org.ptilo.core.domain.mirror.BookmarkMirrorGateway
import org.ptilo.core.domain.mirror.MirrorFetchedPage
import org.ptilo.core.domain.mirror.MirrorIllustPayload
import org.ptilo.core.domain.mirror.MirrorNovelPayload
import org.ptilo.core.domain.mirror.MirrorRestrict
import org.ptilo.core.domain.mirror.MirrorUserPreviewPayload
import org.ptilo.infrastructure.storage.JvmPtiloStorageProvider
import org.ptilo.infrastructure.storage.PtiloStorageProvider
import org.ptilo.infrastructure.storage.ShaftRecommendationCacheSource
import java.io.File
import java.nio.file.Files

internal object VisualAuditViewports {
    val DESKTOP_1280x840 = PhoneViewportSpec(
        label = "desktop-1280x840@1.0",
        width = 1280.dp,
        height = 840.dp,
        density = Density(1f, 1f)
    )

    val MOBILE_400x890 = PhoneAuditViewports.BASELINE_2670x1200

    val MOBILE_360x800 = PhoneAuditViewports.NARROW_360

    val DESKTOP_AND_MOBILE = listOf(
        "desktop" to DESKTOP_1280x840,
        "mobile" to MOBILE_400x890
    )

    val ALL_THREE = listOf(
        "desktop" to DESKTOP_1280x840,
        "mobile" to MOBILE_400x890,
        "mobile-360" to MOBILE_360x800
    )
}

internal object VisualAuditPaths {
    private val rootDir: File = File(
        System.getProperty("ptilo.visualAudit.outDir")
            ?.takeIf { it.isNotBlank() }
            ?: "/Users/glow/Base/Code/Freya/Ptilo/build/ui-review/screenshots"
    )

    fun outputFile(platformFolder: String, screenId: String): File {
        val dir = File(rootDir, platformFolder)
        dir.mkdirs()
        return File(dir, "$screenId.png")
    }
}

internal class VisualAuditEnvironment : AutoCloseable {
    private val tempDir = Files.createTempDirectory("ptilo-visual-audit").toFile()
    val storage: JvmPtiloStorageProvider = JvmPtiloStorageProvider(tempDir)
    val scope = CoroutineScope(SupervisorJob())
    val settings = loadAuditDeviceSettings(defaultPresets = VisualAuditFixtures.searchPresets)

    private val gateway = object : PixivGateway, PresetCollectionGateway, BookmarkMirrorGateway {
        override suspend fun getWalkthroughIllusts(settings: PtiloSettings) =
            PagedItems(VisualAuditFixtures.pixivIllusts)

        override suspend fun getRecommendedIllusts(settings: PtiloSettings, cursor: String?) =
            PagedItems(VisualAuditFixtures.pixivIllusts, nextCursor = "cursor-2")

        override suspend fun getFollowingIllusts(settings: PtiloSettings, restrict: String, cursor: String?) =
            PagedItems(VisualAuditFixtures.pixivIllusts, nextCursor = "cursor-2")

        override suspend fun getRelatedIllusts(settings: PtiloSettings, illustId: Long, cursor: String?) =
            PagedItems(VisualAuditFixtures.pixivIllusts.drop(1))

        override suspend fun getIllustRanking(
            settings: PtiloSettings,
            mode: String,
            date: String?,
            offset: Int,
            cursor: String?
        ) = PagedItems(VisualAuditFixtures.pixivIllusts, nextCursor = "cursor-2")

        override suspend fun getIllustDetail(settings: PtiloSettings, illustId: Long) =
            VisualAuditFixtures.pixivIllusts.firstOrNull { it.id == illustId }
                ?: VisualAuditFixtures.pixivIllusts.first().copy(id = illustId)

        override suspend fun getUgoiraMetadata(settings: PtiloSettings, illustId: Long) = UgoiraMetadata()

        override suspend fun searchIllusts(
            settings: PtiloSettings,
            query: String,
            sort: SearchSortType,
            offset: Int,
            cursor: String?
        ) = PagedItems(VisualAuditFixtures.pixivIllusts)

        override suspend fun searchNovels(
            settings: PtiloSettings,
            query: String,
            sort: SearchSortType,
            offset: Int,
            cursor: String?
        ) = PagedItems(VisualAuditFixtures.pixivNovels)

        override suspend fun searchUsers(settings: PtiloSettings, query: String, offset: Int) =
            PagedItems(VisualAuditFixtures.pixivUsers)

        override suspend fun getUserDetail(settings: PtiloSettings, userId: Long) =
            UserDetailDto(
                id = userId,
                name = VisualAuditFixtures.artists.firstOrNull { it.id == userId }?.name ?: "街子まき",
                account = "machiko_art",
                avatarUrl = "https://img.invalid/avatar/$userId.jpg",
                comment = "自由插画师，专注透明感海岸风景与少女日常插画。约稿与委托请看置顶说明。",
                isFollowed = true,
                totalIllusts = 128,
                totalManga = 14,
                totalNovels = 6,
                totalIllustBookmarksPublic = 842
            )

        override suspend fun followUser(settings: PtiloSettings, userId: Long, restrict: String) = Unit
        override suspend fun unfollowUser(settings: PtiloSettings, userId: Long) = Unit

        override suspend fun getUserIllusts(settings: PtiloSettings, userId: Long, offset: Int, cursor: String?) =
            PagedItems(VisualAuditFixtures.pixivIllusts)

        override suspend fun addIllustBookmark(settings: PtiloSettings, illustId: Long, restrict: String) = Unit
        override suspend fun deleteIllustBookmark(settings: PtiloSettings, illustId: Long) = Unit

        override suspend fun getUserBookmarkIllusts(settings: PtiloSettings, userId: Long, maxBookmarkId: Long?) =
            PagedItems(VisualAuditFixtures.pixivIllusts)

        override suspend fun getNovelDetail(settings: PtiloSettings, novelId: Long) =
            VisualAuditFixtures.pixivNovels.first().copy(id = novelId)

        override suspend fun getNovelContent(settings: PtiloSettings, novelId: Long) = NovelContent(
            novelId = novelId,
            title = "雨夜灯塔下的告别信",
            authorName = "街子まき",
            text = "夜雨顺着玻璃斜落下来，灯塔的光柱一圈圈掠过潮湿的防波堤。\n\n" +
                "她把折好的信纸放进外套口袋，站在长椅旁看着最后一班渡轮慢慢离港。" +
                "远处港口的橘色路灯在水面上拉成细碎的光带，风里还带着夏末未散的海盐味。\n\n" +
                "[newpage]\n" +
                "清晨五点的防波堤比夜里安静得多，天空刚泛起淡淡的钴蓝色。"
        )

        override suspend fun getTrendingIllustTags(settings: PtiloSettings) = VisualAuditFixtures.trendingTags
        override suspend fun getIllustComments(settings: PtiloSettings, illustId: Long) = VisualAuditFixtures.comments
        override suspend fun postIllustComment(settings: PtiloSettings, illustId: Long, comment: String) = Unit

        override suspend fun getUserFollowing(
            settings: PtiloSettings,
            userId: Long,
            restrict: String,
            offset: Int,
            cursor: String?
        ) = PagedItems(VisualAuditFixtures.pixivUsers)

        override suspend fun searchCollectionPage(
            accountId: Long,
            settings: PtiloSettings,
            query: String,
            filter: ShaftSearchFilterV3,
            today: String,
            cursor: String?
        ) = PresetCollectionPage(emptyList(), null)

        override suspend fun collectionWork(accountId: Long, settings: PtiloSettings, id: Long): CollectedPresetWork =
            VisualAuditFixtures.collectedPresetWorks.first()

        override suspend fun fetchIllustBookmarksPage(
            settings: PtiloSettings,
            ownerUid: Long,
            restrict: MirrorRestrict,
            nextUrl: String?
        ) = MirrorFetchedPage<MirrorIllustPayload>(emptyList(), null)

        override suspend fun fetchNovelBookmarksPage(
            settings: PtiloSettings,
            ownerUid: Long,
            restrict: MirrorRestrict,
            nextUrl: String?
        ) = MirrorFetchedPage<MirrorNovelPayload>(emptyList(), null)

        override suspend fun fetchFollowingUsersPage(
            settings: PtiloSettings,
            ownerUid: Long,
            restrict: MirrorRestrict,
            nextUrl: String?
        ) = MirrorFetchedPage<MirrorUserPreviewPayload>(emptyList(), null)
    }

    private val authGateway = object : AuthGateway {
        override fun createPkceSession() = "https://example.invalid/pkce" to "verifier"
        override fun exchangeCode(settings: PtiloSettings, codeOrUrl: String, codeVerifier: String) =
            Result.failure<AccountSession>(IllegalStateException("offline audit"))

        override fun refreshToken(settings: PtiloSettings, refreshToken: String) =
            Result.failure<AccountSession>(IllegalStateException("offline audit"))
    }

    private val downloadGateway = object : DownloadGateway {
        override suspend fun downloadFile(
            url: String,
            destPath: String,
            settings: PtiloSettings,
            onProgress: (Long, Long) -> Unit
        ) = Result.success(0L)
    }

    private val diagnosticsGateway = object : NetworkDiagnosticsGateway {
        override suspend fun runDiagnostics(settings: PtiloSettings) = VisualAuditFixtures.diagnostics
    }

    val feedMediaFilterRepository: FeedMediaFilterRepository = object : FeedMediaFilterRepository {
        private val filters = mutableMapOf<FeedMediaSurface, FeedMediaFilter>()
        override fun load(surface: FeedMediaSurface) = filters[surface] ?: surface.defaultFilter
        override fun save(surface: FeedMediaSurface, filter: FeedMediaFilter) {
            filters[surface] = filter
        }
    }

    private val isolatedFileSystem: PlatformFileSystem = object : PlatformFileSystem by defaultPlatformFileSystem() {
        override fun defaultPluginsDir(): String = tempDir.resolve("plugins").apply { mkdirs() }.absolutePath
        override fun defaultConfigDir(): String = tempDir.resolve("config").apply { mkdirs() }.absolutePath
        override fun defaultDownloadsDir(): String = tempDir.resolve("downloads").apply { mkdirs() }.absolutePath
        override fun defaultNovelsDir(): String = tempDir.resolve("novels").apply { mkdirs() }.absolutePath
    }

    private val koin = run {
        storage.accountRepository.saveAndActivate(
            AccountSession(1L, "Freya 测试账号", "freya_dev", "https://img.invalid/u/1.jpg", "tok", "ref", Long.MAX_VALUE)
        )
        storage.settingsRepository.save(settings)
        storage.keepRepository.addKeep(101L, 1_700_000_000_000L)
        storage.keepRepository.addKeep(102L, 1_700_000_100_000L)
        storage.keepRepository.addKeep(103L, 1_700_000_200_000L)
        seedVisualAuditMirrorRows(storage, VisualAuditFixtures.illusts)
        runBlocking {
            VisualAuditFixtures.illusts.forEach {
                storage.historyRepository.recordVisit(
                    BrowseHistoryEntry(
                        workId = it.id,
                        title = it.title,
                        authorId = it.authorId,
                        authorName = it.authorName,
                        coverUrl = it.previewUrl,
                        workType = "illust"
                    )
                )
            }
            storage.recommendationHistoryRepository.createBatch(
                RecommendationBatch(
                    id = "batch-sample-1",
                    accountId = 1L,
                    recommendationType = "ILLUST",
                    createdAt = 1_700_000_000_000L,
                    updatedAt = 1_700_000_500_000L,
                    lastFetchedAt = 1_700_000_500_000L,
                    status = RecommendationStatus.COMPLETE,
                    nextCursor = null,
                    itemCount = 6,
                    pageCount = 1,
                    source = "ptilo"
                ),
                items = VisualAuditFixtures.illusts
            )
        }
        PtiloRecommendedArtistsStore.reset()
        stopKoin()
        val envModule: Module = module {
            single<PlatformFileSystem> { isolatedFileSystem }
            single<PtiloStorageProvider> { storage }
            single<PixivGateway> { gateway }
            single<AuthGateway> { authGateway }
            single<DownloadGateway> { downloadGateway }
            single<NetworkDiagnosticsGateway> { diagnosticsGateway }
            single { ShaftRecommendationCacheSource { emptyList() } }
        }
        val started = startKoin {
            allowOverride(true)
            modules(ptiloSharedCoreModule("jvm"), envModule)
        }.koin
        PtiloWatchLaterStore.reloadAll()
        PtiloMuteStore.reloadAll()
        started
    }

    val pixivUseCases: PixivUseCases = koin.get()
    val downloadUseCases: DownloadAndTaskUseCases = koin.get()
    val authUseCases: AuthUseCases = koin.get()
    val settingsUseCases: SettingsUseCases = koin.get()
    val statisticsUseCases: StatisticsUseCases = koin.get()
    val novelFeedStore = NovelFeedStore(scope, pixivUseCases, 1L)
    val novelNavigation = NovelNavigation(
        pixiv = pixivUseCases,
        accountId = 1L,
        settings = settings,
        feedStore = novelFeedStore,
        selectNovel = {},
        open = { _, _ -> },
        author = { _, _ -> },
        search = {},
        login = {},
        openQuickReviewBubble = {},
        openQuickReviewLocally = {}
    )

    override fun close() {
        scope.cancel()
        PtiloRecommendedArtistsStore.reset()
        stopKoin()
        tempDir.deleteRecursively()
    }
}

internal inline fun withVisualAuditEnvironment(block: (VisualAuditEnvironment) -> Unit) {
    val env = VisualAuditEnvironment()
    try {
        block(env)
    } finally {
        env.close()
    }
}

@OptIn(ExperimentalTestApi::class)
internal fun runVisualAuditCapture(
    viewport: PhoneViewportSpec,
    platformFolder: String,
    screenId: String,
    advanceMs: Long = 750L,
    settleRealIoMs: Long = 0L,
    content: @Composable () -> Unit
) {
    runSkikoComposeUiTest(
        size = androidx.compose.ui.geometry.Size(viewport.widthPx, viewport.heightPx),
        density = viewport.density
    ) {
        mainClock.autoAdvance = false
        setContent {
            CompositionLocalProvider(
                LocalDensity provides viewport.density,
                LocalInspectionMode provides true
            ) {
                content()
            }
        }
        mainClock.advanceTimeByFrame()
        if (settleRealIoMs > 0L) {
            val steps = ((settleRealIoMs + 19L) / 20L).toInt().coerceAtLeast(1)
            repeat(steps) {
                Thread.sleep(20L)
                mainClock.advanceTimeBy(40L)
                mainClock.advanceTimeByFrame()
            }
        }
        mainClock.advanceTimeBy(advanceMs)
        mainClock.advanceTimeByFrame()

        val roots = onAllNodes(isRoot()).fetchSemanticsNodes(atLeastOneRootRequired = false)
        val image = if (roots.size > 1) {
            onAllNodes(isRoot())[roots.lastIndex].captureToImage()
        } else {
            onRoot().captureToImage()
        }
        val bytes = Image.makeFromBitmap(image.asSkiaBitmap())
            .encodeToData(EncodedImageFormat.PNG)
            ?.bytes
            ?: error("Failed to encode PNG for $platformFolder/$screenId")
        VisualAuditPaths.outputFile(platformFolder, screenId).writeBytes(bytes)
    }
}

@Composable
internal fun VisualAuditHost(
    env: VisualAuditEnvironment,
    viewport: PhoneViewportSpec,
    settings: PtiloSettings = env.settings,
    darkTheme: Boolean = false,
    workspaceActive: Boolean = true,
    content: @Composable () -> Unit
) {
    val hubController = androidx.compose.runtime.remember { PtiloGlobalHubController() }
    val notificationCenter = androidx.compose.runtime.remember { PtiloNotificationCenter() }
    Box(modifier = Modifier.size(viewport.width, viewport.height)) {
        TomatoTheme(
            darkTheme = darkTheme,
            seedColor = Color(settings.seedColorArgb),
            dynamicColor = false,
            blackTheme = settings.blackTheme
        ) {
            ProvideExpressiveShapes(settings = settings) {
                ProvidePtiloFeedLocals(
                    navigation = env.novelNavigation,
                    openArtist = { _, _ -> },
                    feedMediaFilters = env.feedMediaFilterRepository,
                    updateFeedLayout = { _, _ -> }
                ) {
                    CompositionLocalProvider(
                        LocalGlobalHubController provides hubController,
                        LocalNotificationCenter provides notificationCenter,
                        LocalWorkspaceActive provides workspaceActive
                    ) {
                        Surface(modifier = Modifier.fillMaxSize()) {
                            content()
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VisualAuditShellHost(
    env: VisualAuditEnvironment,
    viewport: PhoneViewportSpec,
    activeTab: PtiloTab,
    settings: PtiloSettings = env.settings,
    darkTheme: Boolean = false,
    floatingIslands: Boolean = false,
    expandedSidebar: Boolean = true,
    showBackButton: Boolean = false,
    subPageTitle: String? = null,
    workspaceManager: WorkspaceManager? = null,
    content: @Composable (windowTier: PtiloWindowTier, bottomPadding: Dp) -> Unit
) {
    val windowTier = PtiloWindowTier.fromWidth(viewport.width)
    val isDesktop = windowTier != PtiloWindowTier.PHONE
    val platform = if (isDesktop) DockPlatform.DESKTOP else DockPlatform.MOBILE
    val baseProfile = settings.dockProfile(platform)
    val configuredDock = settings.withDockProfile(
        platform,
        baseProfile.copy(
            style = if (isDesktop) DockStyle.SIDE_RAIL else DockStyle.FLOATING_BOTTOM,
            sidebarStyle = if (floatingIslands) SidebarStyle.FLOATING_ISLANDS else SidebarStyle.CLASSIC_RAIL
        )
    )
    val visibleTabs = androidx.compose.runtime.remember(configuredDock, platform) {
        configuredDock.dockProfile(platform).visibleTabs()
    }

    VisualAuditHost(env = env, viewport = viewport, settings = configuredDock, darkTheme = darkTheme) {
        Scaffold(
            topBar = {
                PtiloMainTopBar(
                    activeTab = activeTab,
                    settings = configuredDock,
                    windowTier = windowTier,
                    effectiveSidebar = isDesktop,
                    authStatus = VisualAuditFixtures.authStatus,
                    searchQuery = "",
                    activeDownloadCount = 2,
                    showBackButton = showBackButton,
                    subPageTitle = subPageTitle,
                    applyStatusBarsPadding = false,
                    onSearchQueryChange = {},
                    onSubmitSearch = {},
                    onOpenSearchPage = {},
                    onAccountClick = {}
                )
            },
            bottomBar = {
                if (!isDesktop && !floatingIslands) {
                    PtiloBottomDockBar(
                        visibleTabs = visibleTabs,
                        activeTab = activeTab,
                        settings = configuredDock,
                        windowTier = windowTier,
                        onTabSelect = {}
                    )
                }
            },
            modifier = Modifier.fillMaxSize()
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize().padding(top = innerPadding.calculateTopPadding())) {
                if (isDesktop) {
                    androidx.compose.foundation.layout.Row(modifier = Modifier.fillMaxSize()) {
                        if (floatingIslands) {
                            PtiloFloatingNavigationIslands(
                                visibleTabs = visibleTabs,
                                activeTab = activeTab,
                                settings = configuredDock,
                                windowTier = windowTier,
                                expanded = expandedSidebar,
                                onToggleExpand = {},
                                onTabSelect = {},
                                onOpenDockCustomize = {}
                            )
                        } else {
                            PtiloNavigationRailBar(
                                visibleTabs = visibleTabs,
                                activeTab = activeTab,
                                settings = configuredDock,
                                windowTier = windowTier,
                                expanded = expandedSidebar,
                                onToggleExpand = {},
                                onTabSelect = {},
                                onOpenDockCustomize = {}
                            )
                        }
                        Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                            content(windowTier, 24.dp)
                        }
                    }
                } else {
                    content(windowTier, innerPadding.calculateBottomPadding() + 16.dp)
                }
            }
        }
    }
}

internal object VisualAuditFixtures {
    val authStatus = AuthStatusDto(
        authenticated = true,
        activeAccount = AccountSummaryDto(
            userId = 1L,
            userName = "Freya 测试用户",
            userAccount = "freya_dev",
            avatarUrl = "https://img.invalid/avatar/1.jpg",
            isPremium = true,
            isActive = true
        )
    )

    val accounts = listOf(
        authStatus.activeAccount!!,
        AccountSummaryDto(
            userId = 2L,
            userName = "备用小号 · Sketch",
            userAccount = "sketch_alt",
            isPremium = false,
            isActive = false,
            avatarUrl = "https://img.invalid/avatar/2.jpg"
        )
    )

    val illusts = listOf(
        IllustSummaryDto(
            id = 101L,
            title = "夏きあちゃん · 海风中的白色草帽",
            authorId = 11L,
            authorName = "街子まき",
            width = 1000,
            height = 1480,
            pageCount = 3,
            totalBookmarks = 2400,
            totalViews = 9800,
            isBookmarked = false,
            isAi = false,
            isR18 = false,
            tags = listOf("萍亚", "女の子", "水着", "海辺", "青髪"),
            previewUrl = "https://img.invalid/101.jpg"
        ),
        IllustSummaryDto(
            id = 102L,
            title = "小游戏与雨夜霓虹站台",
            authorId = 12L,
            authorName = "sheep",
            width = 1000,
            height = 1420,
            pageCount = 4,
            totalBookmarks = 1850,
            totalViews = 7600,
            isBookmarked = true,
            isAi = false,
            isR18 = false,
            tags = listOf("オリジナル", "女の子", "夜景", "タイツ"),
            previewUrl = "https://img.invalid/102.jpg"
        ),
        IllustSummaryDto(
            id = 103L,
            title = "たまご寿司と朝ごはん",
            authorId = 13L,
            authorName = "チャイ",
            width = 1400,
            height = 950,
            pageCount = 1,
            totalBookmarks = 940,
            totalViews = 3400,
            isBookmarked = false,
            isAi = false,
            isR18 = false,
            tags = listOf("オリジナル", "食べ物", "日常"),
            previewUrl = "https://img.invalid/103.jpg"
        ),
        IllustSummaryDto(
            id = 104L,
            title = "海岸物语 第4话 漫画特辑",
            authorId = 11L,
            authorName = "街子まき",
            width = 900,
            height = 1280,
            pageCount = 12,
            totalBookmarks = 5120,
            totalViews = 21000,
            isBookmarked = true,
            isAi = false,
            isR18 = false,
            tags = listOf("漫画", "オリジナル", "海岸"),
            previewUrl = "https://img.invalid/104.jpg"
        ),
        IllustSummaryDto(
            id = 105L,
            title = "玻璃花房里的微风律动 (Ugoira)",
            authorId = 14L,
            authorName = "汐月",
            width = 1200,
            height = 1200,
            pageCount = 1,
            totalBookmarks = 3300,
            totalViews = 12400,
            isBookmarked = false,
            isAi = false,
            isR18 = false,
            tags = listOf("うごイラ", "オリジナル", "花房"),
            previewUrl = "https://img.invalid/105.jpg",
            type = "ugoira"
        ),
        IllustSummaryDto(
            id = 106L,
            title = "苍穹尽头的漂浮列车",
            authorId = 15L,
            authorName = "澄川",
            width = 1600,
            height = 900,
            pageCount = 2,
            totalBookmarks = 4180,
            totalViews = 18900,
            isBookmarked = false,
            isAi = false,
            isR18 = false,
            tags = listOf("風景", "雲", "列車", "透明感"),
            previewUrl = "https://img.invalid/106.jpg"
        )
    )

    val pixivIllusts = illusts.map { dto ->
        PixivIllust(
            id = dto.id,
            title = dto.title,
            type = if (dto.tags.contains("漫画")) "manga" else if (dto.tags.contains("うごイラ")) "ugoira" else "illust",
            caption = "使用平板绘制的水彩风格海边日常练习，欢迎收藏与评论交流。",
            user = PixivUser(dto.authorId, dto.authorName, "user_${dto.authorId}", "https://img.invalid/a/${dto.authorId}.jpg", isFollowed = dto.id % 2L == 1L),
            tags = dto.tags.map { PixivTag(it, it) },
            previewUrl = dto.previewUrl,
            largeUrl = dto.previewUrl,
            pageUrls = List(dto.pageCount) { p -> "https://img.invalid/${dto.id}_p$p.jpg" },
            width = dto.width,
            height = dto.height,
            pageCount = dto.pageCount,
            totalBookmarks = dto.totalBookmarks,
            totalViews = dto.totalViews,
            isBookmarked = dto.isBookmarked
        )
    }

    val artists = listOf(
        UserSummaryDto(11L, "街子まき", "machiko", "https://img.invalid/a/11.jpg", true),
        UserSummaryDto(12L, "sheep", "sheep_art", "https://img.invalid/a/12.jpg", true),
        UserSummaryDto(13L, "チャイ", "chai", "https://img.invalid/a/13.jpg", false),
        UserSummaryDto(14L, "汐月", "shiozuki", "https://img.invalid/a/14.jpg", true)
    )

    val pixivUsers = artists.map { PixivUser(it.id, it.name, it.account, it.avatarUrl, it.isFollowed) }

    val trendingTags = listOf(
        TrendingTagDto("オリジナル", "原创"),
        TrendingTagDto("女の子", "女孩子"),
        TrendingTagDto("風景", "风景"),
        TrendingTagDto("青髪", "蓝发"),
        TrendingTagDto("海辺", "海边"),
        TrendingTagDto("漫画", "漫画")
    )

    val novels = listOf(
        NovelSummaryDto(
            id = 301L,
            title = "雨夜灯塔下的告别信",
            authorId = 11L,
            authorName = "街子まき",
            textLength = 12400,
            totalBookmarks = 540,
            isBookmarked = false,
            seriesId = 900L,
            seriesTitle = "海岸物语",
            tags = listOf("オリジナル", "恋愛", "短編"),
            coverUrl = "https://img.invalid/novel/301.jpg"
        ),
        NovelSummaryDto(
            id = 302L,
            title = "九月站台与迟到的列车",
            authorId = 12L,
            authorName = "sheep",
            textLength = 28600,
            totalBookmarks = 1290,
            isBookmarked = true,
            tags = listOf("オリジナル", "青春", "鉄道"),
            coverUrl = "https://img.invalid/novel/302.jpg"
        )
    )

    val pixivNovels = novels.map { n ->
        PixivNovel(
            id = n.id,
            title = n.title,
            caption = "傍晚六点的防波堤，风声穿过旧灯塔。",
            user = PixivUser(n.authorId, n.authorName, "novel_u_${n.authorId}", ""),
            tags = n.tags.map { PixivTag(it, it) },
            textLength = n.textLength,
            totalBookmarks = n.totalBookmarks,
            isBookmarked = n.isBookmarked,
            seriesId = n.seriesId,
            seriesTitle = n.seriesTitle,
            coverUrl = n.coverUrl
        )
    }

    val workTags = listOf(
        WorkTagDto("オリジナル", "原创"),
        WorkTagDto("海辺", "海边"),
        WorkTagDto("青髪", "蓝发"),
        WorkTagDto("女の子", "女孩子")
    )

    val comments = listOf(
        IllustCommentDto(1L, "海面的光影和风吹动裙摆的质感太通透了！", "2026-11-24T12:30:00", 21L, "汐月", ""),
        IllustCommentDto(2L, "色彩好舒服，收藏支持老师！", "2026-11-24T15:10:00", 22L, "澄川", "")
    )

    val primeTags = listOf(
        PrimeTagIndexItem(PrimeTagInfo("オリジナル", "原创"), "tag_01.json", listOf("https://img.invalid/p1.jpg")),
        PrimeTagIndexItem(PrimeTagInfo("風景", "风景"), "tag_02.json", listOf("https://img.invalid/p2.jpg")),
        PrimeTagIndexItem(PrimeTagInfo("女の子", "女孩子"), "tag_03.json", listOf("https://img.invalid/p3.jpg")),
        PrimeTagIndexItem(PrimeTagInfo("水着", "泳装"), "tag_04.json", listOf("https://img.invalid/p4.jpg"))
    )

    val discoverShelves = ShaftDiscoverShelvesDto(
        siteRecommend = illusts,
        recentHot = illusts.reversed(),
        latest = illusts,
        spotlightArticles = listOf(
            SpotlightArticleDto(501L, "夏日海滨光影与云海构图特辑", "spotlight", "特集", "2026-11-20", "https://img.invalid/s/501.jpg"),
            SpotlightArticleDto(502L, "雨夜霓虹与铁道场景参考合集", "spotlight", "精选", "2026-11-22", "https://img.invalid/s/502.jpg")
        ),
        primeTags = primeTags
    )

    val searchPresets = listOf(
        SearchPreset(
            id = "preset-1",
            name = "夏日海滨原创榜",
            query = "海辺 オリジナル",
            filterV3 = ShaftSearchFilterV3(),
            autoCheckEnabled = true,
            unreadNewCount = 5
        ),
        SearchPreset(
            id = "preset-2",
            name = "夜景高赞插画",
            query = "夜景 イラスト",
            filterV3 = ShaftSearchFilterV3(),
            autoCheckEnabled = false
        )
    )

    val tasks = listOf(
        DownloadTaskDto(
            taskId = "t-done",
            workId = 101L,
            title = "夏きあちゃん · 海风中的白色草帽",
            workType = "illust",
            state = "COMPLETED",
            downloadedBytes = 2048L,
            totalBytes = 2048L,
            errorMessage = null,
            createdAt = 1_700_000_000_000L,
            authorName = "街子まき",
            destFilePath = "/tmp/101.png"
        ),
        DownloadTaskDto(
            taskId = "t-run",
            workId = 102L,
            title = "小游戏与雨夜霓虹站台",
            workType = "illust",
            state = "RUNNING",
            downloadedBytes = 1024L,
            totalBytes = 2048L,
            errorMessage = null,
            createdAt = 1_700_000_100_000L,
            authorName = "sheep",
            destFilePath = "/tmp/102.png"
        ),
        DownloadTaskDto(
            taskId = "t-fail",
            workId = 103L,
            title = "たまご寿司と朝ごはん",
            workType = "illust",
            state = "FAILED",
            downloadedBytes = 256L,
            totalBytes = 2048L,
            errorMessage = "timeout",
            createdAt = 1_700_000_200_000L,
            authorName = "チャイ",
            destFilePath = "/tmp/103.png"
        )
    )

    val diagnostics = DiagnosticReportDto(
        allSuccess = true,
        items = listOf(
            DiagnosticItemDto("App API (HTTP/3)", "https://app-api.pixiv.net", true, 128L, 200, "QUIC 握手正常"),
            DiagnosticItemDto("Image CDN (pximg)", "https://i.pximg.net", true, 94L, 200, "DoH 直连正常")
        )
    )

    val collectedPresetWorks = illusts.mapIndexed { i, dto ->
        CollectedPresetWork(
            id = dto.id,
            title = dto.title,
            authorId = dto.authorId,
            author = dto.authorName,
            thumb = dto.previewUrl,
            tags = dto.tags,
            restriction = if (dto.isR18) 1 else 0,
            aiType = if (dto.isAi) 1 else 0,
            publishedAt = 1_700_000_000_000L + i * 1000L,
            publishedDay = "2026-11-26",
            bookmarks = dto.totalBookmarks.toLong(),
            views = dto.totalViews.toLong(),
            width = dto.width,
            height = dto.height,
            pageCount = dto.pageCount
        )
    }

    val sampleArtistWorkspace = ArtistWorkspace(
        workspaceId = "ws-artist-11",
        artistId = 11L,
        artistName = "街子まき",
        avatarUrl = "https://img.invalid/a/11.jpg",
        artworkTabs = illusts.take(3),
        activeWorkId = 101L
    )
}
