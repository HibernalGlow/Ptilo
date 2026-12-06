package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.core.module.Module
import org.koin.dsl.module
import org.nsh07.pomodoro.di.ptiloSharedCoreModule
import org.nsh07.pomodoro.ui.novelfeed.NovelFeedStore
import org.nsh07.pomodoro.ui.novelfeed.NovelNavigation
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.statistics.StatisticsUseCases
import org.ptilo.core.contracts.AccountSummaryDto
import org.ptilo.core.contracts.AuthStatusDto
import org.ptilo.core.contracts.DiagnosticReportDto
import org.ptilo.core.contracts.DownloadTaskDto
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.contracts.ShaftDiscoverShelvesDto
import org.ptilo.core.contracts.SpotlightArticleDto
import org.ptilo.core.contracts.TrendingTagDto
import org.ptilo.core.contracts.UserDetailDto
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.domain.AccountSession
import org.ptilo.core.domain.AuthGateway
import org.ptilo.core.domain.CollectedPresetWork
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
import org.ptilo.core.domain.PixivUser
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.PresetCollectionGateway
import org.ptilo.core.domain.PresetCollectionPage
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SearchSortType
import org.ptilo.core.domain.ShaftSearchFilterV3
import org.ptilo.core.domain.UgoiraMetadata
import org.ptilo.core.domain.defaultPlatformFileSystem
import org.ptilo.core.domain.mirror.BookmarkMirrorGateway
import org.ptilo.core.domain.mirror.MirrorFetchedPage
import org.ptilo.core.domain.mirror.MirrorIllustPayload
import org.ptilo.core.domain.mirror.MirrorNovelPayload
import org.ptilo.core.domain.mirror.MirrorRestrict
import org.ptilo.core.domain.mirror.MirrorUserPreviewPayload
import org.ptilo.infrastructure.storage.JvmPtiloStorageProvider
import org.ptilo.infrastructure.storage.PtiloStorageProvider
import org.ptilo.infrastructure.storage.ShaftRecommendationCacheSource
import java.nio.file.Files
import kotlin.math.max
import kotlin.math.min
import kotlin.test.assertTrue

internal data class PhoneViewportSpec(
    val label: String,
    val width: Dp,
    val height: Dp,
    val density: Density = Density(3f, 1f)
) {
    val widthPx: Float get() = width.value * density.density
    val heightPx: Float get() = height.value * density.density
}

internal object PhoneAuditViewports {
    /** 1200 × 2670 px @ density 3.0 = 400 × 890 dp */
    val BASELINE_2670x1200 = PhoneViewportSpec(
        label = "2670x1200@3.0 (400x890dp)",
        width = 400.dp,
        height = 890.dp,
        density = Density(3f, 1f)
    )

    /** AGENTS.md narrow mobile baseline */
    val NARROW_360 = PhoneViewportSpec(
        label = "360x800@3.0 (AGENTS narrow baseline)",
        width = 360.dp,
        height = 800.dp,
        density = Density(3f, 1f)
    )

    val ALL = listOf(BASELINE_2670x1200, NARROW_360)
}

internal class PhoneAuditEnvironment(recommendedNovel: PixivNovel? = null) : AutoCloseable {
    private val tempDir = Files.createTempDirectory("ptilo-phone-audit").toFile()
    val storage: JvmPtiloStorageProvider = JvmPtiloStorageProvider(tempDir)
    val scope = CoroutineScope(SupervisorJob())
    val settings = loadAuditDeviceSettings(defaultPresets = emptyList(), preserveWidgetBoards = false)

    private val gateway = object : PixivGateway, PresetCollectionGateway, BookmarkMirrorGateway {
        override suspend fun getWalkthroughIllusts(settings: PtiloSettings) = PagedItems<PixivIllust>(emptyList())
        override suspend fun getRecommendedIllusts(settings: PtiloSettings, cursor: String?) = PagedItems<PixivIllust>(emptyList())
        override suspend fun getFollowingIllusts(settings: PtiloSettings, restrict: String, cursor: String?) = PagedItems<PixivIllust>(emptyList())
        override suspend fun getRelatedIllusts(settings: PtiloSettings, illustId: Long, cursor: String?) = PagedItems<PixivIllust>(emptyList())
        override suspend fun getIllustRanking(settings: PtiloSettings, mode: String, date: String?, offset: Int, cursor: String?) = PagedItems<PixivIllust>(emptyList())
        override suspend fun getIllustDetail(settings: PtiloSettings, illustId: Long) = PixivIllust(id = illustId, title = "Work $illustId")
        override suspend fun getUgoiraMetadata(settings: PtiloSettings, illustId: Long) = UgoiraMetadata()
        override suspend fun searchIllusts(settings: PtiloSettings, query: String, sort: SearchSortType, offset: Int, cursor: String?) = PagedItems<PixivIllust>(emptyList())
        override suspend fun searchNovels(settings: PtiloSettings, query: String, sort: SearchSortType, offset: Int, cursor: String?) = PagedItems<PixivNovel>(emptyList())
        override suspend fun searchUsers(settings: PtiloSettings, query: String, offset: Int) = PagedItems<PixivUser>(emptyList())
        override suspend fun getUserDetail(settings: PtiloSettings, userId: Long) = UserDetailDto(userId, "Artist $userId", "artist_$userId", "")
        override suspend fun followUser(settings: PtiloSettings, userId: Long, restrict: String) = Unit
        override suspend fun unfollowUser(settings: PtiloSettings, userId: Long) = Unit
        override suspend fun getUserIllusts(settings: PtiloSettings, userId: Long, offset: Int, cursor: String?) = PagedItems<PixivIllust>(emptyList())
        override suspend fun addIllustBookmark(settings: PtiloSettings, illustId: Long, restrict: String) = Unit
        override suspend fun deleteIllustBookmark(settings: PtiloSettings, illustId: Long) = Unit
        override suspend fun getUserBookmarkIllusts(settings: PtiloSettings, userId: Long, maxBookmarkId: Long?) = PagedItems<PixivIllust>(emptyList())
        override suspend fun getRecommendedNovels(settings: PtiloSettings, cursor: String?) =
            PagedItems(listOfNotNull(recommendedNovel))
        override suspend fun getNovelDetail(settings: PtiloSettings, novelId: Long) = PixivNovel(id = novelId, title = "Novel $novelId")
        override suspend fun getNovelContent(settings: PtiloSettings, novelId: Long) = NovelContent(novelId, "Novel $novelId", "Author", "Body")
        override suspend fun getTrendingIllustTags(settings: PtiloSettings) = emptyList<TrendingTagDto>()
        override suspend fun getIllustComments(settings: PtiloSettings, illustId: Long) = emptyList<IllustCommentDto>()
        override suspend fun postIllustComment(settings: PtiloSettings, illustId: Long, comment: String) = Unit
        override suspend fun getUserFollowing(settings: PtiloSettings, userId: Long, restrict: String, offset: Int, cursor: String?) = PagedItems<PixivUser>(emptyList())
        override suspend fun searchCollectionPage(
            accountId: Long,
            settings: PtiloSettings,
            query: String,
            filter: ShaftSearchFilterV3,
            today: String,
            cursor: String?
        ) = PresetCollectionPage(emptyList(), null)

        override suspend fun collectionWork(accountId: Long, settings: PtiloSettings, id: Long): CollectedPresetWork =
            error("collectionWork not used in layout audit")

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
        override fun createPkceSession() = "https://example.invalid" to "verifier"
        override fun exchangeCode(settings: PtiloSettings, codeOrUrl: String, codeVerifier: String) =
            Result.failure<AccountSession>(IllegalStateException("unused"))
        override fun refreshToken(settings: PtiloSettings, refreshToken: String) =
            Result.failure<AccountSession>(IllegalStateException("unused"))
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
        override suspend fun runDiagnostics(settings: PtiloSettings) = DiagnosticReportDto(true, emptyList())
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
            AccountSession(1L, "Freya 测试账号", "freya_dev", "", "tok", "ref", Long.MAX_VALUE)
        )
        storage.settingsRepository.save(settings)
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
        startKoin {
            allowOverride(true)
            modules(ptiloSharedCoreModule("jvm"), envModule)
        }.koin
    }

    val pixivUseCases: PixivUseCases = koin.get()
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

internal inline fun withPhoneAuditEnvironment(block: (PhoneAuditEnvironment) -> Unit) {
    val env = PhoneAuditEnvironment()
    try {
        block(env)
    } finally {
        env.close()
    }
}

@OptIn(ExperimentalTestApi::class)
internal fun runPhoneAuditUiTest(
    viewport: PhoneViewportSpec,
    block: SkikoComposeUiTest.() -> Unit
) = runSkikoComposeUiTest(
    size = Size(viewport.widthPx, viewport.heightPx),
    density = viewport.density,
    block = block
)

@Composable
internal fun PhoneAuditContentHost(
    env: PhoneAuditEnvironment,
    viewport: PhoneViewportSpec,
    settings: PtiloSettings = env.settings,
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(
        LocalDensity provides viewport.density,
        LocalInspectionMode provides true
    ) {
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
                        Surface(modifier = Modifier.fillMaxSize()) {
                            content()
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.displayedNodesWithText(
    text: String,
    substring: Boolean = false,
    useUnmergedTree: Boolean = false
): List<SemanticsNode> = onAllNodesWithText(text, substring = substring, useUnmergedTree = useUnmergedTree)
    .fetchSemanticsNodes(atLeastOneRootRequired = false)
    .filter { node ->
        val b = node.boundsInRoot
        b.width > 0f && b.height > 0f
    }

@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.requireDisplayedBounds(
    text: String,
    substring: Boolean = false,
    useUnmergedTree: Boolean = false
): Rect {
    val nodes = displayedNodesWithText(text, substring = substring, useUnmergedTree = useUnmergedTree)
    if (nodes.isEmpty()) {
        assertTrue(
            false,
            "Expected displayed node matching text='$text' (substring=$substring). Tree:\n${onRoot(useUnmergedTree = true).printToString()}"
        )
    }
    return nodes.first().boundsInRoot
}

@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.requireDisplayedDescBounds(
    description: String,
    substring: Boolean = false,
    useUnmergedTree: Boolean = false
): Rect {
    val nodes = onAllNodesWithContentDescription(
        description,
        substring = substring,
        useUnmergedTree = useUnmergedTree
    ).fetchSemanticsNodes(atLeastOneRootRequired = false)
        .filter { it.boundsInRoot.width > 0f && it.boundsInRoot.height > 0f }
    if (nodes.isEmpty()) {
        assertTrue(
            false,
            "Expected displayed node with contentDescription='$description'. Tree:\n${onRoot(useUnmergedTree = true).printToString()}"
        )
    }
    return nodes.first().boundsInRoot
}

@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.requireDisplayedTextOrDescBounds(label: String): Rect {
    displayedNodesWithText(label, substring = false, useUnmergedTree = false).firstOrNull()?.let {
        return it.boundsInRoot
    }
    return requireDisplayedDescBounds(label, substring = false, useUnmergedTree = false)
}

internal fun assertWithinViewport(
    bounds: Rect,
    viewport: PhoneViewportSpec,
    label: String,
    checkHeight: Boolean = true
) {
    assertTrue(bounds.width > 1f && bounds.height > 1f, "$label collapsed to empty bounds $bounds on ${viewport.label}")
    assertTrue(bounds.left >= -1.5f, "$label overflows left edge (${bounds.left} < 0) on ${viewport.label}")
    assertTrue(
        bounds.right <= viewport.widthPx + 1.5f,
        "$label overflows right edge (${bounds.right} > ${viewport.widthPx}) on ${viewport.label}"
    )
    if (checkHeight) {
        assertTrue(bounds.top >= -1.5f, "$label overflows top edge (${bounds.top} < 0) on ${viewport.label}")
        assertTrue(
            bounds.bottom <= viewport.heightPx + 1.5f,
            "$label overflows bottom edge (${bounds.bottom} > ${viewport.heightPx}) on ${viewport.label}"
        )
    }
}

internal fun assertNoOverlap(
    first: Rect,
    second: Rect,
    firstLabel: String,
    secondLabel: String,
    tolerancePx: Float = 1.5f
) {
    val xOverlap = min(first.right, second.right) - max(first.left, second.left)
    val yOverlap = min(first.bottom, second.bottom) - max(first.top, second.top)
    assertTrue(
        xOverlap <= tolerancePx || yOverlap <= tolerancePx,
        "Overlap detected between '$firstLabel' ($first) and '$secondLabel' ($second): dx=$xOverlap, dy=$yOverlap"
    )
}

internal fun assertNoPairwiseOverlap(
    namedBounds: List<Pair<String, Rect>>,
    tolerancePx: Float = 1.5f
) {
    for (i in namedBounds.indices) {
        for (j in i + 1 until namedBounds.size) {
            assertNoOverlap(
                namedBounds[i].second,
                namedBounds[j].second,
                namedBounds[i].first,
                namedBounds[j].first,
                tolerancePx = tolerancePx
            )
        }
    }
}

internal fun assertNotSquished(
    bounds: Rect,
    viewport: PhoneViewportSpec,
    minWidthDp: Dp = 24.dp,
    minHeightDp: Dp = 18.dp,
    label: String
) {
    val minW = minWidthDp.value * viewport.density.density
    val minH = minHeightDp.value * viewport.density.density
    assertTrue(
        bounds.width >= minW,
        "$label is squished horizontally (${bounds.width / viewport.density.density}dp < $minWidthDp) on ${viewport.label}"
    )
    assertTrue(
        bounds.height >= minH,
        "$label is squished vertically (${bounds.height / viewport.density.density}dp < $minHeightDp) on ${viewport.label}"
    )
}

internal fun assertSingleLine(
    bounds: Rect,
    viewport: PhoneViewportSpec,
    maxHeightDp: Dp = 32.dp,
    label: String
) {
    val maxH = maxHeightDp.value * viewport.density.density
    assertTrue(
        bounds.height <= maxH,
        "$label unexpectedly wrapped onto multiple lines (${bounds.height / viewport.density.density}dp > $maxHeightDp) on ${viewport.label}"
    )
}

internal object PhoneAuditFixtures {
    val authStatus = AuthStatusDto(
        authenticated = true,
        activeAccount = AccountSummaryDto(
            userId = 1L,
            userName = "Freya 测试用户",
            userAccount = "freya_dev",
            avatarUrl = "",
            isPremium = false,
            isActive = true
        )
    )

    val illusts = listOf(
        IllustSummaryDto(
            id = 101L,
            title = "夏きあちゃん",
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
            tags = listOf("萍亚(きあ)", "萍亚", "女の子", "水着", "海辺", "青髪", "オリジナル"),
            previewUrl = ""
        ),
        IllustSummaryDto(
            id = 102L,
            title = "小游戏",
            authorId = 12L,
            authorName = "sheep",
            width = 1000,
            height = 1480,
            pageCount = 2,
            totalBookmarks = 1850,
            totalViews = 7600,
            isBookmarked = true,
            isAi = false,
            isR18 = false,
            tags = listOf("裸足脚底", "搔痒", "足裏", "くすぐり", "女の子", "オリジナル", "イラスト", "タイツ", "青髪"),
            previewUrl = ""
        ),
        IllustSummaryDto(
            id = 103L,
            title = "たまご寿司",
            authorId = 13L,
            authorName = "チャイ",
            width = 1200,
            height = 900,
            pageCount = 1,
            totalBookmarks = 940,
            totalViews = 3400,
            isBookmarked = false,
            isAi = false,
            isR18 = false,
            tags = listOf("オリジナル", "イラスト", "猫耳", "食べ物"),
            previewUrl = ""
        )
    )

    val trendingTags = listOf(
        TrendingTagDto("オリジナル", "原创"),
        TrendingTagDto("女の子", "女孩子"),
        TrendingTagDto("風景", "风景"),
        TrendingTagDto("青髪", "蓝发")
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
            tags = listOf("オリジナル", "恋愛", "短編")
        )
    )

    val tasks = listOf(
        DownloadTaskDto(
            taskId = "t-done",
            workId = 101L,
            title = "夏きあちゃん",
            workType = "illust",
            state = "COMPLETED",
            downloadedBytes = 2048L,
            totalBytes = 2048L,
            createdAt = 1_700_000_000_000L,
            authorName = "街子まき",
            destFilePath = "/tmp/101.png"
        ),
        DownloadTaskDto(
            taskId = "t-run",
            workId = 102L,
            title = "小游戏",
            workType = "illust",
            state = "RUNNING",
            downloadedBytes = 1024L,
            totalBytes = 2048L,
            createdAt = 1_700_000_100_000L,
            authorName = "sheep",
            destFilePath = "/tmp/102.png"
        ),
        DownloadTaskDto(
            taskId = "t-fail",
            workId = 103L,
            title = "たまご寿司",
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

    val discoverShelves = ShaftDiscoverShelvesDto(
        siteRecommend = illusts,
        recentHot = illusts,
        latest = illusts,
        spotlightArticles = listOf(
            SpotlightArticleDto(
                id = 501L,
                title = "夏日海滨光影特辑",
                category = "spotlight",
                subcategoryLabel = "特集",
                publishDate = "2026-11-20"
            )
        )
    )

    val artists = listOf(
        UserSummaryDto(11L, "街子まき", "machiko", ""),
        UserSummaryDto(12L, "sheep", "sheep_art", "")
    )
}
