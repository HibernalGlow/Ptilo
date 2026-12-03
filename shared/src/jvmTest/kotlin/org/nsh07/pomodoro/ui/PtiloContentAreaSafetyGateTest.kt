package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.nsh07.pomodoro.ui.mirror.PtiloBookmarkMirrorView
import org.nsh07.pomodoro.ui.novelfeed.PtiloMediaLens
import org.nsh07.pomodoro.ui.novelfeed.PtiloMediaLensSelector
import org.nsh07.pomodoro.ui.quickreview.QuickReviewBatchSnapshot
import org.nsh07.pomodoro.ui.quickreview.QuickReviewPage
import org.nsh07.pomodoro.ui.quickreview.QuickReviewPageState
import org.nsh07.pomodoro.ui.quickreview.QuickReviewSource
import org.nsh07.pomodoro.ui.source.PtiloArtworkItem
import org.nsh07.pomodoro.ui.source.SharedBooruDiscoverView
import org.nsh07.pomodoro.ui.source.SharedBooruFollowingView
import org.nsh07.pomodoro.ui.source.SharedDiscoverFeedMode
import org.nsh07.pomodoro.ui.source.SharedSourceSearchOutcome
import org.nsh07.pomodoro.ui.source.toPtiloArtworkItem
import org.ptilo.core.contracts.PagedResult
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.core.contracts.SourceIds
import org.ptilo.core.domain.AiFilterMode
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.R18FilterMode
import org.ptilo.core.domain.SearchSizeFilter
import org.ptilo.core.domain.SearchSortType
import org.ptilo.core.domain.SearchTargetType
import org.ptilo.core.domain.ShaftSearchFilterV3
import org.ptilo.core.domain.ShaftSortType
import org.ptilo.core.domain.source.ArtworkMediaFilter
import org.ptilo.core.domain.source.BooruPresetSites
import org.ptilo.core.domain.source.BooruSiteConfig
import org.ptilo.core.domain.source.MultiSourceSubscription
import java.io.File
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * UI 内容区安全门禁测试（Content-Area Safety Gate）：
 *
 * 通过无头 Skiko 渲染全应用主要内容流页面（手机主力基线 400x890dp 与窄屏基线 360x800dp），
 * 强制校验：
 * 1. 顶部工具区（ScrollAwayHeader）高度占比不超过预算上限，避免下滑展开时遮占半屏；
 * 2. 可视内容区高度占比不低于安全下限，确保首屏始终展示充足的作品/正文内容；
 * 3. 头部关键短标签（如「插画 / 小说 / 画师 / 筛选 / 搜索 / 本地」）无省略号截断；
 * 4. 同步输出模拟截图至 `build/ui-review/content-safety-gate/` 供视觉 Spike 复核。
 */
@OptIn(ExperimentalTestApi::class)
class PtiloContentAreaSafetyGateTest {

    private data class ContentSafetyBudget(
        val maxHeaderRatioBaseline: Float = 0.22f,
        val maxHeaderRatioNarrow: Float = 0.24f,
        val minVisibleContentRatio: Float = 0.72f,
        val protectedShortLabels: List<String> = emptyList()
    )

    private data class ScreenAuditRecord(
        val screenId: String,
        val viewportLabel: String,
        val viewportHeightDp: Float,
        val headerHeightDp: Float,
        val contentTopDp: Float,
        val headerRatio: Float,
        val visibleContentRatio: Float,
        val ellipsizedLabels: List<String>,
        val violations: List<String>
    )

    private val gateOutputDir: File = File("/Users/glow/Base/Code/Freya/Ptilo/build/ui-review/content-safety-gate")

    private fun multiSourceSettings(base: PtiloSettings): PtiloSettings {
        val enabledSites = BooruPresetSites.defaults().take(2).map { it.copy(enabled = true) }
        return base.copy(
            ptiloExtensions = base.ptiloExtensions.copy(
                booru = base.ptiloExtensions.booru.copy(
                    enabled = true,
                    sites = enabledSites
                ),
                subscriptions = base.ptiloExtensions.subscriptions.copy(
                    subscriptions = listOf(
                        MultiSourceSubscription(
                            id = "sub-1",
                            name = "街子まき",
                            query = "machiko",
                            sourceIds = listOf(SourceIds.BOORU_DANBOORU)
                        ),
                        MultiSourceSubscription(
                            id = "sub-2",
                            name = "海边风景",
                            query = "sea_scenery",
                            sourceIds = listOf(SourceIds.BOORU_DANBOORU)
                        )
                    )
                )
            )
        )
    }

    private fun auditScrollAwayScreen(
        screenId: String,
        viewport: PhoneViewportSpec,
        budget: ContentSafetyBudget,
        bottomOverlayDp: Float = 0f,
        content: @Composable () -> Unit
    ): ScreenAuditRecord {
        lateinit var record: ScreenAuditRecord
        runSkikoComposeUiTest(
            size = Size(viewport.widthPx, viewport.heightPx),
            density = viewport.density
        ) {
            mainClock.autoAdvance = false
            setContent {
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalDensity provides viewport.density,
                    LocalInspectionMode provides true
                ) {
                    content()
                }
            }
            mainClock.advanceTimeByFrame()
            mainClock.advanceTimeBy(600L)
            mainClock.advanceTimeByFrame()

            val density = viewport.density.density
            val viewportHeightDp = viewport.height.value
            val headerNodes = onAllNodesWithTag(PTILO_SCROLL_AWAY_HEADER_TAG, useUnmergedTree = true)
                .fetchSemanticsNodes(atLeastOneRootRequired = false)
            val contentNodes = onAllNodesWithTag(PTILO_SCROLL_AWAY_CONTENT_TAG, useUnmergedTree = true)
                .fetchSemanticsNodes(atLeastOneRootRequired = false)

            val headerHeightDp = headerNodes.firstOrNull()?.boundsInRoot?.height?.div(density) ?: 0f
            val contentTopDp = contentNodes.firstOrNull()?.boundsInRoot?.top?.div(density) ?: headerHeightDp
            val headerRatio = if (viewportHeightDp > 0f) headerHeightDp / viewportHeightDp else 0f
            val visibleContentDp = (viewportHeightDp - contentTopDp - bottomOverlayDp).coerceAtLeast(0f)
            val visibleContentRatio = if (viewportHeightDp > 0f) visibleContentDp / viewportHeightDp else 0f

            val ellipsizedLabels = findEllipsizedProtectedLabels(budget.protectedShortLabels)

            val maxHeaderRatio = if (viewport == PhoneAuditViewports.NARROW_360) {
                budget.maxHeaderRatioNarrow
            } else {
                budget.maxHeaderRatioBaseline
            }
            val violations = buildList {
                if (headerNodes.isEmpty()) {
                    add("未检测到 PtiloScrollAwayHeader 节点")
                }
                if (headerRatio > maxHeaderRatio) {
                    add(
                        String.format(
                            Locale.US,
                            "头部高度占比超标: %.1f%% (%.0fdp / %.0fdp) > 上限 %.1f%%",
                            headerRatio * 100f,
                            headerHeightDp,
                            viewportHeightDp,
                            maxHeaderRatio * 100f
                        )
                    )
                }
                if (visibleContentRatio < budget.minVisibleContentRatio) {
                    add(
                        String.format(
                            Locale.US,
                            "可视内容区占比不足: %.1f%% (%.0fdp / %.0fdp) < 下限 %.1f%%",
                            visibleContentRatio * 100f,
                            visibleContentDp,
                            viewportHeightDp,
                            budget.minVisibleContentRatio * 100f
                        )
                    )
                }
                if (ellipsizedLabels.isNotEmpty()) {
                    add("短标签发生省略截断: ${ellipsizedLabels.joinToString(", ")}")
                }
            }

            // 输出截图用于可视化 Spike 核查
            val folderName = if (viewport == PhoneAuditViewports.NARROW_360) "mobile-360" else "mobile-400"
            val dir = File(gateOutputDir, folderName).apply { mkdirs() }
            val roots = onAllNodes(isRoot()).fetchSemanticsNodes(atLeastOneRootRequired = false)
            val img = if (roots.size > 1) {
                onAllNodes(isRoot())[roots.lastIndex].captureToImage()
            } else {
                onRoot().captureToImage()
            }
            val png = Image.makeFromBitmap(img.asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)?.bytes
            if (png != null) {
                File(dir, "$screenId.png").writeBytes(png)
            }

            record = ScreenAuditRecord(
                screenId = screenId,
                viewportLabel = folderName,
                viewportHeightDp = viewportHeightDp,
                headerHeightDp = headerHeightDp,
                contentTopDp = contentTopDp,
                headerRatio = headerRatio,
                visibleContentRatio = visibleContentRatio,
                ellipsizedLabels = ellipsizedLabels,
                violations = violations
            )
        }
        return record
    }

    private fun SkikoComposeUiTest.findEllipsizedProtectedLabels(labels: List<String>): List<String> {
        if (labels.isEmpty()) return emptyList()
        val ellipsized = mutableListOf<String>()
        labels.forEach { target ->
            val nodes = displayedNodesWithText(target, substring = false, useUnmergedTree = true)
            for (node in nodes) {
                val getLayout = node.config.getOrNull(SemanticsActions.GetTextLayoutResult) ?: continue
                val results = mutableListOf<TextLayoutResult>()
                getLayout.action?.invoke(results)
                val layout = results.firstOrNull() ?: continue
                val ellipsizedLine = layout.lineCount > 0 && layout.isLineEllipsized(0)
                val renderedWidth = if (layout.lineCount > 0) {
                    layout.getLineRight(0) - layout.getLineLeft(0)
                } else 0f
                val realWidthOverflow = renderedWidth > layout.size.width + 2f
                if (ellipsizedLine || realWidthOverflow) {
                    ellipsized += target
                    break
                }
            }
        }
        return ellipsized.distinct()
    }

    @Test
    fun allScrollableFeedScreens_meetContentAreaSafetyBudgetOnMobile() = withVisualAuditEnvironment { env ->
        val msSettings = multiSourceSettings(env.settings)
        val activeFilterV3 = ShaftSearchFilterV3(
            sort = ShaftSortType.POPULAR_DESC,
            r18Mode = org.ptilo.core.domain.ShaftR18Mode.SafeOnly
        )
        val activeArtistFilters = listOf(
            SearchArtistFilter(userId = 11L, name = "街子まき", avatarUrl = "")
        )
        val records = mutableListOf<ScreenAuditRecord>()

        val searchBudget = ContentSafetyBudget(
            maxHeaderRatioBaseline = 0.24f,
            maxHeaderRatioNarrow = 0.26f,
            minVisibleContentRatio = 0.70f,
            protectedShortLabels = listOf("插画", "小说", "画师", "筛选")
        )
        val feedBudget = ContentSafetyBudget(
            maxHeaderRatioBaseline = 0.22f,
            maxHeaderRatioNarrow = 0.24f,
            minVisibleContentRatio = 0.72f
        )

        val viewports = listOf(PhoneAuditViewports.BASELINE_2670x1200, PhoneAuditViewports.NARROW_360)

        viewports.forEach { viewport ->
            // 1. 搜索页 - 气泡模式（复现用户截图：allowLocalTab=false + 多图源 + 媒体筛选 + 已选标签 + 结果流）
            records += auditScrollAwayScreen(
                screenId = "01_search_bubble_results",
                viewport = viewport,
                budget = searchBudget
            ) {
                VisualAuditHost(env, viewport, settings = msSettings, darkTheme = true) {
                    SearchPage(
                        mode = 0,
                        query = "永渡香名江",
                        sort = SearchSortType.DATE_DESC,
                        searchTarget = SearchTargetType.PARTIAL_MATCH_FOR_TAGS,
                        ai = AiFilterMode.DO_NOT_FILTER,
                        r18 = R18FilterMode.ALL,
                        sizeFilter = SearchSizeFilter.ALL,
                        items = VisualAuditFixtures.illusts,
                        userItems = VisualAuditFixtures.artists,
                        trendingTags = VisualAuditFixtures.trendingTags,
                        hasMore = true,
                        selectedId = null,
                        settings = msSettings,
                        windowTier = PtiloWindowTier.PHONE,
                        isLoading = false,
                        checkingPresets = false,
                        error = null,
                        bottomPadding = 24.dp,
                        allowLocalTab = false,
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
                        filterV3 = ShaftSearchFilterV3(),
                        pixivUseCases = env.pixivUseCases,
                        mediaFilter = ArtworkMediaFilter.ALL,
                        onSelectMediaFilter = {},
                        onSelectSessionSource = {}
                    )
                }
            }

            // 2. 搜索页 - 主 Tab 完整模式（allowLocalTab=true + 多图源 + 媒体筛选 + 多标签 + 激活筛选 + 限定画师）
            records += auditScrollAwayScreen(
                screenId = "02_search_main_heavy_filters",
                viewport = viewport,
                budget = searchBudget.copy(
                    protectedShortLabels = listOf("搜索", "本地", "插画", "小说", "画师", "筛选")
                )
            ) {
                VisualAuditHost(env, viewport, settings = msSettings, darkTheme = true) {
                    SearchPage(
                        mode = 0,
                        query = "永渡香名江 オリジナル",
                        sort = SearchSortType.POPULAR_DESC,
                        searchTarget = SearchTargetType.PARTIAL_MATCH_FOR_TAGS,
                        ai = AiFilterMode.DO_NOT_FILTER,
                        r18 = R18FilterMode.SAFE_ONLY,
                        sizeFilter = SearchSizeFilter.ALL,
                        items = VisualAuditFixtures.illusts,
                        userItems = VisualAuditFixtures.artists,
                        trendingTags = VisualAuditFixtures.trendingTags,
                        hasMore = true,
                        selectedId = null,
                        settings = msSettings,
                        windowTier = PtiloWindowTier.PHONE,
                        isLoading = false,
                        checkingPresets = false,
                        error = null,
                        bottomPadding = 88.dp,
                        allowLocalTab = true,
                        onPopOutToBubble = {},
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
                        filterV3 = activeFilterV3,
                        artistFilters = activeArtistFilters,
                        pixivUseCases = env.pixivUseCases,
                        mediaFilter = ArtworkMediaFilter.IMAGE,
                        onSelectMediaFilter = {},
                        onSelectSessionSource = {}
                    )
                }
            }

            // 3. 发现页（频道）
            records += auditScrollAwayScreen(
                screenId = "03_discover_channel",
                viewport = viewport,
                budget = feedBudget
            ) {
                VisualAuditHost(env, viewport, settings = msSettings) {
                    DiscoverPage(
                        channel = DiscoverChannel.RANKING,
                        period = RankingPeriod.DAY,
                        items = VisualAuditFixtures.illusts,
                        hasMore = true,
                        selectedId = null,
                        settings = msSettings,
                        windowTier = PtiloWindowTier.PHONE,
                        isLoading = false,
                        error = null,
                        isLoggedIn = true,
                        bottomPadding = 88.dp,
                        onSelectChannel = {},
                        onSelectPeriod = {},
                        onRefresh = {},
                        onLoadMore = {},
                        onOpenLogin = {},
                        onSelectIllust = {},
                        onQuickDownload = {},
                        headerTrailing = {
                            PtiloMediaLensSelector(selected = PtiloMediaLens.ALL, onSelect = {})
                        },
                        accountId = 1L
                    )
                }
            }

            // 4. 发现首页（货架）
            records += auditScrollAwayScreen(
                screenId = "04_discover_shelf",
                viewport = viewport,
                budget = feedBudget
            ) {
                VisualAuditHost(env, viewport, settings = msSettings) {
                    PtiloDiscoverShelfContent(
                        shelves = VisualAuditFixtures.discoverShelves,
                        isLoading = false,
                        error = null,
                        moduleOrder = DiscoverShelfModule.entries,
                        isReordering = false,
                        showChannels = true,
                        settings = msSettings,
                        windowTier = PtiloWindowTier.PHONE,
                        selectedId = null,
                        isLoggedIn = true,
                        bottomPadding = 88.dp
                    )
                }
            }

            // 5. 推荐页
            records += auditScrollAwayScreen(
                screenId = "05_recommend",
                viewport = viewport,
                budget = feedBudget
            ) {
                VisualAuditHost(env, viewport, settings = msSettings) {
                    PtiloRecommendPage(
                        rankingPreviewItems = VisualAuditFixtures.illusts.take(4),
                        recommendedItems = VisualAuditFixtures.illusts,
                        trendingTags = VisualAuditFixtures.trendingTags,
                        hasMore = true,
                        selectedId = null,
                        settings = msSettings,
                        windowTier = PtiloWindowTier.PHONE,
                        isLoading = false,
                        error = null,
                        isLoggedIn = true,
                        bottomPadding = 88.dp,
                        onRefresh = {},
                        onLoadMore = {},
                        onOpenLogin = {},
                        onOpenFullRanking = {},
                        onSelectIllust = {},
                        onQuickDownload = {},
                        onSelectTagSearch = {},
                        showR18Tab = true
                    )
                }
            }

            // 6. 关注动态页
            records += auditScrollAwayScreen(
                screenId = "06_following",
                viewport = viewport,
                budget = feedBudget
            ) {
                VisualAuditHost(env, viewport, settings = msSettings) {
                    PtiloFollowingPage(
                        restrict = "all",
                        items = VisualAuditFixtures.illusts,
                        hasMore = true,
                        selectedId = null,
                        settings = msSettings,
                        windowTier = PtiloWindowTier.PHONE,
                        isLoading = false,
                        error = null,
                        isLoggedIn = true,
                        bottomPadding = 88.dp,
                        onSelectRestrict = {},
                        onRefresh = {},
                        onLoadMore = {},
                        onOpenLogin = {},
                        onSelectIllust = {},
                        onQuickDownload = {}
                    )
                }
            }

            // 7. 收藏与历史页
            records += auditScrollAwayScreen(
                screenId = "07_library_bookmarks",
                viewport = viewport,
                budget = feedBudget
            ) {
                VisualAuditHost(env, viewport, settings = msSettings) {
                    PtiloLibraryPage(
                        subTab = LibrarySubTab.BOOKMARKS,
                        bookmarkItems = VisualAuditFixtures.illusts,
                        historyItems = VisualAuditFixtures.illusts,
                        selectedId = null,
                        settings = msSettings,
                        windowTier = PtiloWindowTier.PHONE,
                        isLoading = false,
                        error = null,
                        isLoggedIn = true,
                        bottomPadding = 88.dp,
                        accountId = 1L,
                        pixivUseCases = env.pixivUseCases,
                        onSelectSubTab = {},
                        onRefresh = {},
                        onClearHistory = {},
                        onOpenLogin = {},
                        onSelectIllust = {},
                        onQuickDownload = {}
                    )
                }
            }

            // 8. 本地收藏镜像页
            records += auditScrollAwayScreen(
                screenId = "08_bookmark_mirror",
                viewport = viewport,
                budget = feedBudget
            ) {
                VisualAuditHost(env, viewport, settings = msSettings) {
                    Box(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
                        PtiloBookmarkMirrorView(
                            accountId = 1L,
                            lens = PtiloMediaLens.ALL,
                            settings = msSettings,
                            selectedIllustId = null,
                            bottomPadding = 24.dp,
                            minCardWidth = 150.dp,
                            spacing = 8.dp,
                            onSelectIllust = {},
                            onQuickDownload = {},
                            onSwitchToOnline = {}
                        )
                    }
                }
            }

            // 9. 下载中心
            records += auditScrollAwayScreen(
                screenId = "09_downloads",
                viewport = viewport,
                budget = feedBudget
            ) {
                VisualAuditHost(env, viewport, settings = msSettings) {
                    DownloadsPage(
                        tasks = VisualAuditFixtures.tasks,
                        settings = msSettings,
                        bottomPadding = 88.dp,
                        onRefresh = {},
                        onCancel = {},
                        onOpenFolder = {},
                        windowTier = PtiloWindowTier.PHONE
                    )
                }
            }

            // 10. 快速回顾（网格态）
            records += auditScrollAwayScreen(
                screenId = "10_quick_review",
                viewport = viewport,
                budget = feedBudget
            ) {
                VisualAuditHost(env, viewport, settings = msSettings) {
                    QuickReviewPage(
                        state = QuickReviewPageState(
                            batch = QuickReviewBatchSnapshot(
                                id = "batch-1",
                                accountId = 1L,
                                createdAt = 1_700_000_000_000L,
                                workIds = VisualAuditFixtures.illusts.map { it.id },
                                works = VisualAuditFixtures.illusts,
                                source = QuickReviewSource.FOLLOWING
                            ),
                            reviewedCount = 2,
                            canUndo = true,
                            sourceLabel = "关注动态"
                        ),
                        settings = msSettings,
                        windowTier = PtiloWindowTier.PHONE,
                        selectedIllustId = null,
                        bottomPadding = 88.dp,
                        hasAccount = true,
                        accountId = 1L,
                        onAction = {},
                        onSelectIllust = {},
                        onQuickDownload = {},
                        onOpenNovel = {}
                    )
                }
            }

            // 11. Booru 发现页
            val booruItems = VisualAuditFixtures.illusts.map { it.toPtiloArtworkItem() }
            val booruProvider: suspend (BooruSiteConfig, SharedDiscoverFeedMode, String?) -> SharedSourceSearchOutcome =
                { _, _, _ ->
                    SharedSourceSearchOutcome(
                        response = PtiloResponse.success(PagedResult(items = booruItems, nextCursor = null))
                    )
                }
            records += auditScrollAwayScreen(
                screenId = "11_booru_discover",
                viewport = viewport,
                budget = feedBudget
            ) {
                VisualAuditHost(env, viewport, settings = msSettings) {
                    SharedBooruDiscoverView(
                        settings = msSettings,
                        windowTier = PtiloWindowTier.PHONE,
                        selectedKey = null,
                        bottomPadding = 88.dp,
                        onSelectArtwork = {},
                        onQuickDownloadArtwork = {},
                        feedProvider = booruProvider
                    )
                }
            }

            // 12. Booru 关注动态页
            records += auditScrollAwayScreen(
                screenId = "12_booru_following",
                viewport = viewport,
                budget = feedBudget
            ) {
                VisualAuditHost(env, viewport, settings = msSettings) {
                    SharedBooruFollowingView(
                        settings = msSettings,
                        windowTier = PtiloWindowTier.PHONE,
                        selectedKey = null,
                        bottomPadding = 88.dp,
                        onSelectArtwork = {},
                        onQuickDownloadArtwork = {}
                    )
                }
            }
        }

        val report = buildString {
            appendLine()
            appendLine("=== Ptilo UI Content-Area Safety Gate Report ===")
            appendLine(String.format(Locale.US, "%-28s %-11s %8s %8s %9s  %s", "Screen", "Viewport", "Header", "Hdr%", "Content%", "Status"))
            appendLine("-".repeat(96))
            records.forEach { r ->
                val status = if (r.violations.isEmpty()) "PASS" else "FAIL: ${r.violations.joinToString(" | ")}"
                appendLine(
                    String.format(
                        Locale.US,
                        "%-28s %-11s %6.0fdp %7.1f%% %8.1f%%  %s",
                        r.screenId,
                        r.viewportLabel,
                        r.headerHeightDp,
                        r.headerRatio * 100f,
                        r.visibleContentRatio * 100f,
                        status
                    )
                )
            }
            appendLine("Screenshots saved to: ${gateOutputDir.absolutePath}")
        }
        println(report)

        val failed = records.filter { it.violations.isNotEmpty() }
        assertTrue(
            failed.isEmpty(),
            "Content-Area Safety Gate FAILED on ${failed.size}/${records.size} checks:$report"
        )
    }
}
