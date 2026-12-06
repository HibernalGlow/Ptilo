package org.nsh07.pomodoro.ui

import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.comic.PtiloComicReaderV3Overlay
import org.nsh07.pomodoro.ui.mirror.PtiloMirrorFilterSheet
import org.nsh07.pomodoro.ui.mirror.PtiloMirrorProfile
import org.nsh07.pomodoro.ui.reader.PtiloNovelReader
import org.nsh07.pomodoro.ui.source.toPtiloArtworkItem
import org.nsh07.pomodoro.ui.workspace.PtiloArtistWorkspaceHost
import org.nsh07.pomodoro.ui.workspace.WorkspaceManager
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import org.ptilo.core.domain.ShaftSearchFilterV3
import org.ptilo.core.domain.mirror.BookmarkFilter
import org.ptilo.core.domain.mirror.MirrorContentType
import kotlin.test.Test

class PtiloVisualAuditSettingsAndOverlaysTest {

    @Test
    fun captureSettingsHomeAndDetailPanes() = withVisualAuditEnvironment { env ->
        VisualAuditViewports.ALL_THREE.forEach { (platform, viewport) ->
            val tier = PtiloWindowTier.fromWidth(viewport.width)
            runVisualAuditCapture(viewport, platform, "26_settings_home") {
                VisualAuditHost(env, viewport) {
                    PtiloSettingsScreen(
                        settings = env.settings,
                        diagnostics = VisualAuditFixtures.diagnostics,
                        diagLoading = false,
                        appTheme = "light",
                        seedColor = Color(0xFF0061A4),
                        blackTheme = false,
                        appLanguage = "zh",
                        windowTier = tier,
                        bottomPadding = 24.dp,
                        onThemeChange = {},
                        onSeedColorChange = {},
                        onBlackThemeChange = {},
                        onLanguageChange = {},
                        onUpdateSettings = {},
                        onOpenDockCustomize = {},
                        onOpenCardCustomize = {},
                        onRunDiagnostics = {},
                        onExportJson = { "{}" },
                        onImportJson = { true }
                    )
                }
            }
        }

        VisualAuditViewports.DESKTOP_AND_MOBILE.forEach { (platform, viewport) ->
            runVisualAuditCapture(viewport, platform, "27_settings_network") {
                VisualAuditHost(env, viewport) {
                    NetworkSettingsDetailPane(env.settings, VisualAuditFixtures.diagnostics, false, 24.dp, {}, null, {}, {})
                }
            }
            runVisualAuditCapture(viewport, platform, "28_settings_direct_test") {
                VisualAuditHost(env, viewport) {
                    PtiloDirectTestPane(env.settings, 24.dp, {})
                }
            }
            runVisualAuditCapture(viewport, platform, "29_settings_theme") {
                VisualAuditHost(env, viewport) {
                    ThemeSettingsDetailPane(env.settings, "light", Color(0xFF0061A4), false, 24.dp, {}, null, {}, {}, {}, {})
                }
            }
            runVisualAuditCapture(viewport, platform, "30_settings_appearance") {
                VisualAuditHost(env, viewport) {
                    AppearanceSettingsDetailPane(env.settings, "zh", 24.dp, {}, null, {}, {})
                }
            }
            runVisualAuditCapture(viewport, platform, "31_settings_navigation") {
                VisualAuditHost(env, viewport) {
                    NavigationSettingsDetailPane(env.settings, 24.dp, {}, null, {})
                }
            }
            runVisualAuditCapture(viewport, platform, "32_settings_pulse_hub") {
                VisualAuditHost(env, viewport) {
                    PulseHubSettingsDetailPane(env.settings, 24.dp, {}, {})
                }
            }
            runVisualAuditCapture(viewport, platform, "33_settings_cards") {
                VisualAuditHost(env, viewport) {
                    CardsSettingsDetailPane(env.settings, 24.dp, {}, null, {})
                }
            }
            runVisualAuditCapture(viewport, platform, "34_settings_reader") {
                VisualAuditHost(env, viewport) {
                    ReaderSettingsDetailPane(env.settings, 24.dp, {}, null, {})
                }
            }
            runVisualAuditCapture(viewport, platform, "35_settings_browse") {
                VisualAuditHost(env, viewport) {
                    BrowseSettingsDetailPane(env.settings, 24.dp, {}, null, {})
                }
            }
            runVisualAuditCapture(viewport, platform, "36_settings_quick_review", settleRealIoMs = 500L) {
                VisualAuditHost(env, viewport) {
                    QuickReviewSettingsDetailPane(env.settings, 24.dp, {}, null, {})
                }
            }
            runVisualAuditCapture(viewport, platform, "38_settings_ai_translate") {
                VisualAuditHost(env, viewport) {
                    PtiloAiAndTranslateSettingsPane(env.settings, 24.dp, {}, null, {})
                }
            }
            runVisualAuditCapture(viewport, platform, "39_settings_favorites") {
                VisualAuditHost(env, viewport) {
                    PtiloCollectionManagementPane(env.settings, 24.dp, {})
                }
            }
            runVisualAuditCapture(viewport, platform, "40_settings_mutes") {
                VisualAuditHost(env, viewport) {
                    MuteSettingsDetailPane(env.settings, 24.dp, {})
                }
            }
            runVisualAuditCapture(viewport, platform, "41_settings_sync_backup") {
                VisualAuditHost(env, viewport) {
                    PtiloSyncSettingsPane(env.settings, 24.dp, {}, null, {}, { "{}" }, { true })
                }
            }
            runVisualAuditCapture(viewport, platform, "42_settings_download") {
                VisualAuditHost(env, viewport) {
                    DownloadSettingsDetailPane(env.settings, 24.dp, {}, null, {})
                }
            }
            runVisualAuditCapture(viewport, platform, "43_settings_backup_restore") {
                VisualAuditHost(env, viewport) {
                    BackupRestoreDetailPane(24.dp, {}, { "{}" }, { true })
                }
            }
            runVisualAuditCapture(viewport, platform, "44_settings_plugins") {
                VisualAuditHost(env, viewport) {
                    PtiloPluginSettingsPane(24.dp, {})
                }
            }
            runVisualAuditCapture(viewport, platform, "45_settings_about") {
                VisualAuditHost(env, viewport) {
                    AboutPtiloDetailPane(24.dp, {})
                }
            }
        }
    }

    @Test
    fun captureInspectorsWorkspacesReadersAndViewers() = withVisualAuditEnvironment { env ->
        val sampleIllust = VisualAuditFixtures.illusts.first()
        val sampleNovel = VisualAuditFixtures.novels.first()
        VisualAuditViewports.DESKTOP_AND_MOBILE.forEach { (platform, viewport) ->
            val tier = PtiloWindowTier.fromWidth(viewport.width)
            val isPhone = tier == PtiloWindowTier.PHONE

            runVisualAuditCapture(viewport, platform, "46_inspector_illust_side") {
                VisualAuditHost(env, viewport) {
                    IllustInspectorPane(
                        artworkItem = sampleIllust.toPtiloArtworkItem(),
                        settings = env.settings,
                        pixivUseCases = env.pixivUseCases,
                        bottomPadding = 16.dp,
                        presentationStyle = DetailPresentationStyle.SIDE_PANEL,
                        sidebarSide = DetailSidebarSide.RIGHT,
                        isPhone = isPhone,
                        isWideOverlay = false,
                        sidebarWidthDp = 420,
                        onChangeStyle = { _, _ -> },
                        onChangeSidebarWidth = {},
                        onClose = {},
                        onOpenArtist = {},
                        onOpenSeries = { _, _ -> },
                        onSelectRelated = {},
                        onOpenViewer = { _, _ -> },
                        onTagClick = {},
                        onBookmark = {},
                        onDownload = {}
                    )
                }
            }

            runVisualAuditCapture(viewport, platform, "47_inspector_illust_floating") {
                VisualAuditHost(env, viewport) {
                    FloatingCenterIllustInspector(
                        illust = sampleIllust,
                        detailTags = VisualAuditFixtures.workTags,
                        detailCaption = "使用平板绘制的水彩风格海边日常练习，欢迎收藏与评论交流。",
                        pageUrls = listOf("https://img.invalid/101_p0.jpg", "https://img.invalid/101_p1.jpg", "https://img.invalid/101_p2.jpg"),
                        activePageIndex = 0,
                        resolvedSeries = 900L to "海岸物语系列",
                        relatedItems = VisualAuditFixtures.illusts.drop(1),
                        relatedStatus = InspectorLoadStatus.Ready,
                        comments = VisualAuditFixtures.comments,
                        commentsStatus = InspectorLoadStatus.Ready,
                        bookmarked = false,
                        isWatchLater = true,
                        settings = env.settings,
                        isPhone = isPhone,
                        presentationStyle = DetailPresentationStyle.FLOATING_CENTER,
                        sidebarSide = DetailSidebarSide.RIGHT,
                        onChangeStyle = { _, _ -> },
                        onSelectPage = {},
                        onOpenViewer = { _, _ -> },
                        onOpenArtist = {},
                        onOpenSeries = { _, _ -> },
                        onSelectRelated = {},
                        onRetryRelated = {},
                        onTagClick = {},
                        onBookmark = {},
                        onDownload = {},
                        onOpenComments = {},
                        onUpdateSettings = {},
                        onOpenFileWithProgram = { Result.success(Unit) },
                        onMessage = {},
                        onClose = {},
                        pixivUseCases = env.pixivUseCases
                    )
                }
            }

            runVisualAuditCapture(viewport, platform, "48_inspector_novel") {
                VisualAuditHost(env, viewport) {
                    NovelInspectorPane(
                        novel = sampleNovel,
                        settings = env.settings,
                        pixivUseCases = env.pixivUseCases,
                        bottomPadding = 16.dp,
                        presentationStyle = DetailPresentationStyle.SIDE_PANEL,
                        sidebarSide = DetailSidebarSide.RIGHT,
                        isPhone = isPhone,
                        isWideOverlay = false,
                        sidebarWidthDp = 420,
                        onChangeStyle = { _, _ -> },
                        onChangeSidebarWidth = {},
                        onClose = {},
                        onStartReading = {},
                        onOpenArtist = { _, _ -> },
                        onTagClick = {},
                        onBookmark = {},
                        onMessage = {}
                    )
                }
            }

            runVisualAuditCapture(viewport, platform, "49_workspace_artist") {
                VisualAuditHost(env, viewport) {
                    val manager = remember {
                        WorkspaceManager(
                            initialWorkspaces = listOf(VisualAuditFixtures.sampleArtistWorkspace),
                            initialSelectedId = VisualAuditFixtures.sampleArtistWorkspace.workspaceId
                        )
                    }
                    PtiloArtistWorkspaceHost(
                        workspace = VisualAuditFixtures.sampleArtistWorkspace,
                        manager = manager,
                        settings = env.settings,
                        pixivUseCases = env.pixivUseCases,
                        downloadUseCases = env.downloadUseCases,
                        isPhone = isPhone,
                        bottomPadding = 24.dp,
                        onUpdateSettings = {},
                        onOpenSeries = { _, _ -> },
                        onOpenViewer = { _, _, _ -> },
                        onSearchTag = {},
                        onShowMessage = {},
                        onRequireAuth = {}
                    )
                }
            }

            runVisualAuditCapture(viewport, platform, "50_viewer_image") {
                VisualAuditHost(env, viewport) {
                    PtiloImageViewerOverlay(
                        illust = sampleIllust,
                        pageUrls = listOf("https://img.invalid/101_p0.jpg", "https://img.invalid/101_p1.jpg", "https://img.invalid/101_p2.jpg"),
                        initialPage = 0,
                        settings = env.settings,
                        isPhone = isPhone,
                        pixivUseCases = env.pixivUseCases,
                        onClose = {},
                        onDownload = {}
                    )
                }
            }

            runVisualAuditCapture(viewport, platform, "51_reader_comic_v3") {
                VisualAuditHost(env, viewport) {
                    PtiloComicReaderV3Overlay(
                        illust = VisualAuditFixtures.illusts[3],
                        pageUrls = List(4) { "https://img.invalid/104_p$it.jpg" },
                        initialPage = 0,
                        accountId = 1L,
                        settings = env.settings,
                        isPhone = isPhone,
                        pixivUseCases = env.pixivUseCases,
                        onClose = {},
                        onDownload = {}
                    )
                }
            }

            runVisualAuditCapture(viewport, platform, "52_reader_manga") {
                VisualAuditHost(env, viewport) {
                    PtiloMangaReader(
                        illust = VisualAuditFixtures.illusts[3],
                        initialPageUrls = List(4) { "https://img.invalid/104_p$it.jpg" },
                        initialPageIndex = 0,
                        settings = env.settings,
                        pixivUseCases = env.pixivUseCases,
                        onClose = {}
                    )
                }
            }

            runVisualAuditCapture(viewport, platform, "53_reader_novel", settleRealIoMs = 350L) {
                VisualAuditHost(env, viewport) {
                    PtiloNovelReader(
                        pixivUseCases = env.pixivUseCases,
                        novelId = sampleNovel.id,
                        accountId = 1L,
                        settings = env.settings,
                        onClose = {},
                        onShowMessage = {}
                    )
                }
            }
        }
    }

    @Test
    fun captureDialogsAndSheetsAcrossDesktopMobileAndNarrow() = withVisualAuditEnvironment { env ->
        val sampleIllust = VisualAuditFixtures.illusts.first()
        VisualAuditViewports.ALL_THREE.forEach { (platform, viewport) ->
            val tier = PtiloWindowTier.fromWidth(viewport.width)

            runVisualAuditCapture(viewport, platform, "54_dialog_search_filter") {
                VisualAuditHost(env, viewport) {
                    SearchFilterSheet(
                        windowTier = tier,
                        query = "オリジナル",
                        filter = ShaftSearchFilterV3(),
                        searchOptions = null,
                        isPremium = true,
                        onDismiss = {},
                        onFilterChange = {},
                        onSearch = {}
                    )
                }
            }

            runVisualAuditCapture(viewport, platform, "55_dialog_mirror_filter") {
                VisualAuditHost(env, viewport) {
                    PtiloMirrorFilterSheet(
                        profile = PtiloMirrorProfile.of(MirrorContentType.ILLUST),
                        initialFilter = BookmarkFilter(shelfKey = "1_0_0"),
                        loadCount = { 42 },
                        loadTagFacets = { emptyList() },
                        loadAuthorFacets = { emptyList() },
                        loadYearFacets = { emptyList() },
                        onApply = {},
                        onDismiss = {}
                    )
                }
            }

            runVisualAuditCapture(viewport, platform, "56_dialog_auth_manage") {
                VisualAuditHost(env, viewport) {
                    AuthManageDialog(
                        accounts = VisualAuditFixtures.accounts,
                        activeAccount = VisualAuditFixtures.accounts.first(),
                        onStartPkce = { null },
                        onCompletePkce = { _, _ -> true to "ok" },
                        onRefreshTokenLogin = { true to "ok" },
                        onCopyRefreshToken = { "refresh-token-demo" },
                        onSwitch = {},
                        onRemove = {},
                        onDismiss = {}
                    )
                }
            }

            runVisualAuditCapture(viewport, platform, "57_dialog_personal_profile") {
                VisualAuditHost(env, viewport) {
                    PtiloPersonalProfileDialog(
                        activeAccount = VisualAuditFixtures.accounts.first(),
                        settings = env.settings,
                        windowTier = tier,
                        pixivUseCases = env.pixivUseCases,
                        downloadUseCases = env.downloadUseCases,
                        onSelectIllust = {},
                        onOpenFollowingUsers = {},
                        onOpenAccountManage = {},
                        onShowMessage = {},
                        onDismiss = {}
                    )
                }
            }

            runVisualAuditCapture(viewport, platform, "58_dialog_following_users", settleRealIoMs = 500L) {
                VisualAuditHost(env, viewport) {
                    PtiloFollowingUsersDialog(
                        settings = env.settings,
                        pixivUseCases = env.pixivUseCases,
                        onSelectUser = { _, _ -> },
                        onShowMessage = {},
                        onDismiss = {}
                    )
                }
            }

            runVisualAuditCapture(viewport, platform, "59_dialog_artist") {
                VisualAuditHost(env, viewport) {
                    PtiloArtistDialog(
                        userId = 11L,
                        initialUserName = "街子まき",
                        settings = env.settings,
                        pixivUseCases = env.pixivUseCases,
                        downloadUseCases = env.downloadUseCases,
                        onSelectIllust = {},
                        onShowMessage = {},
                        onDismiss = {}
                    )
                }
            }

            runVisualAuditCapture(viewport, platform, "60_dialog_series") {
                VisualAuditHost(env, viewport) {
                    PtiloIllustSeriesDialog(
                        seriesId = 900L,
                        initialTitle = "海岸物语",
                        settings = env.settings,
                        pixivUseCases = env.pixivUseCases,
                        downloadUseCases = env.downloadUseCases,
                        onSelectIllust = {},
                        onShowMessage = {},
                        onDismiss = {}
                    )
                }
            }

            runVisualAuditCapture(viewport, platform, "61_dialog_card_customize") {
                VisualAuditHost(env, viewport) {
                    PtiloCardCustomizeDialog(env.settings, {}, {})
                }
            }

            runVisualAuditCapture(viewport, platform, "62_dialog_dock_customize") {
                VisualAuditHost(env, viewport) {
                    PtiloDockCustomizeDialog(env.settings, tier, {}, {})
                }
            }

            runVisualAuditCapture(viewport, platform, "63_dialog_thumbnail_customize") {
                VisualAuditHost(env, viewport) {
                    PtiloThumbnailBarCustomizeDialog(env.settings, {}, {})
                }
            }

            runVisualAuditCapture(viewport, platform, "64_dialog_prime_tags") {
                VisualAuditHost(env, viewport) {
                    PtiloPrimeTagsDialog(VisualAuditFixtures.primeTags, env.settings, {}, {})
                }
            }

            runVisualAuditCapture(viewport, platform, "65_dialog_ranking_date") {
                VisualAuditHost(env, viewport) {
                    PtiloRankingDatePickerDialog("2026-11-25", {}, {})
                }
            }

            runVisualAuditCapture(viewport, platform, "66_dialog_mute") {
                VisualAuditHost(env, viewport) {
                    PtiloMuteDialog(sampleIllust, env.settings, {})
                }
            }

            runVisualAuditCapture(viewport, platform, "67_dialog_reverse_search") {
                VisualAuditHost(env, viewport) {
                    PtiloReverseSearchDialog(sampleIllust, env.settings, {})
                }
            }

            runVisualAuditCapture(viewport, platform, "68_dialog_recommended_artists") {
                VisualAuditHost(env, viewport) {
                    PtiloRecommendedArtistsDialog(
                        pixiv = env.pixivUseCases,
                        settings = env.settings,
                        seedUsers = VisualAuditFixtures.artists,
                        seedCursor = null,
                        selectedId = null,
                        onSelectIllust = {},
                        onQuickDownload = {},
                        onOpenArtist = { _, _ -> },
                        onDismiss = {}
                    )
                }
            }
        }
    }
}
