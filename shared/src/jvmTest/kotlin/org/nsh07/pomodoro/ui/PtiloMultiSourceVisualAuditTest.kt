package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.source.DetailExtensionSlotsSection
import org.nsh07.pomodoro.ui.source.PtiloArtworkItem
import org.nsh07.pomodoro.ui.source.SharedAuthorRef
import org.nsh07.pomodoro.ui.source.SharedBooruDiscoverView
import org.nsh07.pomodoro.ui.source.SharedDiscoverFeedMode
import org.nsh07.pomodoro.ui.source.SharedSearchSourceScopeStrip
import org.nsh07.pomodoro.ui.source.SharedSearchWarningsBanner
import org.nsh07.pomodoro.ui.source.SharedSourceSearchOutcome
import org.nsh07.pomodoro.ui.source.resolveDetailExtensionSlots
import org.nsh07.pomodoro.ui.source.toPtiloArtworkItem
import org.nsh07.pomodoro.ui.workspace.ArtistWorkspace
import org.nsh07.pomodoro.ui.workspace.PtiloArtistWorkspaceHost
import org.nsh07.pomodoro.ui.workspace.WorkspaceManager
import org.ptilo.core.contracts.ArtworkAuthorRef
import org.ptilo.core.contracts.ContentRating
import org.ptilo.core.contracts.MediaKey
import org.ptilo.core.contracts.MediaVariant
import org.ptilo.core.contracts.MediaVariantRole
import org.ptilo.core.contracts.NormalizedTag
import org.ptilo.core.contracts.PagedResult
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.core.contracts.SourceIds
import org.ptilo.core.contracts.TagCategory
import org.ptilo.core.contracts.UnifiedArtwork
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import org.ptilo.core.domain.FeedLayoutMode
import org.ptilo.core.domain.source.ArtworkPool
import org.ptilo.core.domain.source.ArtworkTranslationNote
import org.ptilo.core.domain.source.BooruPresetSites
import org.ptilo.core.domain.source.BooruSiteConfig
import kotlin.test.Test

/**
 * B1–B4 多源改造视觉验收：用 Pixiv（fixture）+ Booru（模拟 UnifiedArtwork）混合图源，
 * 验证共享 Feed、详情扩展槽、多源搜索条在桌面/手机的渲染。
 */
class PtiloMultiSourceVisualAuditTest {

    private val danbooruSite = BooruPresetSites.defaults().first { it.id == SourceIds.BOORU_DANBOORU }

    /** 模拟一个 Booru 作品，经 UnifiedArtwork.toPtiloArtworkItem 投影为方案 B 统一模型。 */
    private fun booruItem(
        nativeId: String,
        title: String,
        score: Int,
        sourceUrl: String? = null,
        parentId: String? = null,
        hasChildren: Boolean = false
    ): PtiloArtworkItem {
        val unified = UnifiedArtwork(
            key = MediaKey(SourceIds.BOORU_DANBOORU, nativeId),
            title = title,
            authors = listOf(ArtworkAuthorRef(id = "machiko_art", name = "街子まき")),
            mediaAssets = listOf(
                MediaVariant(MediaVariantRole.PREVIEW, "https://img.invalid/booru/${nativeId}_p.jpg", 800, 1200),
                MediaVariant(MediaVariantRole.SAMPLE, "https://img.invalid/booru/${nativeId}_s.jpg", 1200, 1800),
                MediaVariant(MediaVariantRole.ORIGINAL, "https://img.invalid/booru/${nativeId}_o.jpg", 2400, 3600)
            ),
            tags = listOf(
                NormalizedTag("街子まき", category = TagCategory.ARTIST),
                NormalizedTag("1girl", "女孩子", TagCategory.GENERAL),
                NormalizedTag("original", "原创", TagCategory.GENERAL),
                NormalizedTag("sea", "海", TagCategory.GENERAL)
            ),
            rating = ContentRating.GENERAL,
            score = score,
            favoriteCount = score / 2,
            sourceUrl = sourceUrl,
            parentId = parentId,
            hasChildren = hasChildren,
            pageCount = 1
        )
        return unified.toPtiloArtworkItem(
            sourceDisplayName = danbooruSite.displayName,
            siteConfig = danbooruSite
        )
    }

    /** Pixiv + Booru 混合图源，用于验证 MediaKey 稳定键与跨源卡片渲染。 */
    private fun mixedItems(): List<PtiloArtworkItem> = buildList {
        addAll(VisualAuditFixtures.illusts.take(2).map { it.toPtiloArtworkItem() })
        add(
            booruItem(
                nativeId = "8842331",
                title = "海边少女与白色草帽",
                score = 2840,
                sourceUrl = "https://www.pixiv.net/artworks/101",
                parentId = "8842000",
                hasChildren = true
            )
        )
        add(booruItem(nativeId = "8842332", title = "雨夜霓虹站台", score = 1920))
        add(booruItem(nativeId = "8842333", title = "玻璃花房里的微风", score = 1580))
    }

    @Test
    fun captureMultiSourceFeed() = withVisualAuditEnvironment { env ->
        VisualAuditViewports.DESKTOP_AND_MOBILE.forEach { (platform, viewport) ->
            runVisualAuditCapture(viewport, platform, "70_multisource_feed") {
                VisualAuditHost(env, viewport) {
                    PtiloArtworkFeedLayout(
                        items = mixedItems(),
                        settings = env.settings,
                        layoutMode = FeedLayoutMode.MASONRY,
                        selectedKey = MediaKey(SourceIds.BOORU_DANBOORU, "8842331"),
                        bottomPadding = 24.dp,
                        minCardWidth = 200.dp,
                        spacing = 12.dp,
                        onSelectArtwork = {},
                        onQuickDownload = {}
                    )
                }
            }
        }
    }

    @Test
    fun captureDetailExtensionSlots() = withVisualAuditEnvironment { env ->
        VisualAuditViewports.DESKTOP_AND_MOBILE.forEach { (platform, viewport) ->
            runVisualAuditCapture(viewport, platform, "71_detail_extension_slots") {
                VisualAuditHost(env, viewport) {
                    Column(Modifier.fillMaxSize().padding(16.dp)) {
                        val item = booruItem(
                            nativeId = "8842331",
                            title = "海边少女与白色草帽",
                            score = 2840,
                            sourceUrl = "https://www.pixiv.net/artworks/101",
                            parentId = "8842000",
                            hasChildren = true
                        )
                        val slots = resolveDetailExtensionSlots(
                            item = item,
                            notes = listOf(
                                ArtworkTranslationNote("n1", 12, 24, 180, 44, "海風の音が聞こえる"),
                                ArtworkTranslationNote("n2", 40, 120, 220, 60, "夏の朝、白い帽子")
                            ),
                            pools = listOf(
                                ArtworkPool("p1", "夏日海滨精选", postCount = 42),
                                ArtworkPool("p2", "透明感风景合集", postCount = 128)
                            )
                        )
                        DetailExtensionSlotsSection(
                            slots = slots,
                            onOpenSeries = { _, _ -> },
                            onOpenPixivOrigin = {},
                            onOpenSourceUrl = {},
                            onSearchPoolTag = {}
                        )
                    }
                }
            }
        }
    }

    @Test
    fun captureMultiSourceSearchStrip() = withVisualAuditEnvironment { env ->
        VisualAuditViewports.DESKTOP_AND_MOBILE.forEach { (platform, viewport) ->
            runVisualAuditCapture(viewport, platform, "72_multisource_search_strip") {
                VisualAuditHost(env, viewport) {
                    Column(Modifier.fillMaxSize().padding(16.dp)) {
                        SharedSearchSourceScopeStrip(
                            activeSourceId = SourceIds.BOORU_DANBOORU,
                            workspaceHasPixiv = true,
                            enabledBooruSites = BooruPresetSites.defaults(),
                            onSelectSource = {},
                            onOpenTagWorkspace = {},
                            onOpenSubscriptions = {}
                        )
                        Spacer(Modifier.height(12.dp))
                        SharedSearchWarningsBanner(
                            warnings = listOf(
                                "Danbooru 匿名访问单次查询最多 2 个标签，超出部分已转为本地后置过滤",
                                "Wallhaven 当前不可用，已从本次跨源搜索中隔离"
                            )
                        )
                    }
                }
            }
        }
    }

    /** Booru 发现页（B4）：真实 SharedBooruDiscoverView + 注入模拟图源，验证站点下拉/频道/卡片流。 */
    @Test
    fun captureBooruDiscover() = withVisualAuditEnvironment { env ->
        val items = listOf(
            booruItem(
                "8842331", "海边少女与白色草帽", 2840,
                sourceUrl = "https://www.pixiv.net/artworks/101",
                parentId = "8842000", hasChildren = true
            ),
            booruItem("8842332", "雨夜霓虹站台", 1920),
            booruItem("8842333", "玻璃花房里的微风", 1580),
            booruItem("8842334", "清晨防波堤的蓝调", 2210),
            booruItem("8842335", "夏日祭典的浴衣少女", 1750),
            booruItem("8842336", "云海之上的列车", 3100),
            booruItem("8842337", "午后咖啡馆的侧脸", 980),
            booruItem("8842338", "镜面水洼与倒影", 1420),
            booruItem("8842339", "旧书店里的猫", 760)
        )
        val danbooruOnly = BooruPresetSites.defaults().filter { it.id == SourceIds.BOORU_DANBOORU }
        val settings = env.settings.copy(
            ptiloExtensions = env.settings.ptiloExtensions.copy(
                booru = env.settings.ptiloExtensions.booru.copy(
                    enabled = true,
                    sites = danbooruOnly
                )
            )
        )
        val provider: suspend (BooruSiteConfig, SharedDiscoverFeedMode, String?) -> SharedSourceSearchOutcome =
            { _, _, _ ->
                SharedSourceSearchOutcome(
                    response = PtiloResponse.success(
                        PagedResult(items = items, nextCursor = null, count = items.size)
                    )
                )
            }
        VisualAuditViewports.DESKTOP_AND_MOBILE.forEach { (platform, viewport) ->
            runVisualAuditCapture(viewport, platform, "73_booru_discover") {
                VisualAuditHost(env, viewport, settings = settings) {
                    SharedBooruDiscoverView(
                        settings = settings,
                        windowTier = PtiloWindowTier.fromWidth(viewport.width),
                        selectedKey = items.first().key,
                        bottomPadding = 24.dp,
                        onSelectArtwork = {},
                        onQuickDownloadArtwork = {},
                        feedProvider = provider
                    )
                }
            }
        }
    }

    /** B2 详情面板直接消费 Booru PtiloArtworkItem：验证来源标识、能力控制与扩展槽。 */
    @Test
    fun captureBooruDetailInspector() = withVisualAuditEnvironment { env ->
        val item = booruItem(
            "8842331", "海边少女与白色草帽", 2840,
            sourceUrl = "https://www.pixiv.net/artworks/101",
            parentId = "8842000", hasChildren = true
        )
        VisualAuditViewports.DESKTOP_AND_MOBILE.forEach { (platform, viewport) ->
            runVisualAuditCapture(viewport, platform, "74_booru_detail_inspector") {
                VisualAuditHost(env, viewport) {
                    IllustInspectorPane(
                        artworkItem = item,
                        settings = env.settings,
                        pixivUseCases = env.pixivUseCases,
                        bottomPadding = 16.dp,
                        presentationStyle = DetailPresentationStyle.SIDE_PANEL,
                        sidebarSide = DetailSidebarSide.RIGHT,
                        isPhone = PtiloWindowTier.fromWidth(viewport.width) == PtiloWindowTier.PHONE,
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
        }
    }

    /** B3 画师工作区泛化：Booru 作者 SharedAuthorRef + PtiloArtworkItem 作品标签页。 */
    @Test
    fun captureBooruArtistWorkspace() = withVisualAuditEnvironment { env ->
        val items = listOf(
            booruItem("8842331", "海边少女与白色草帽", 2840, sourceUrl = "https://www.pixiv.net/artworks/101"),
            booruItem("8842332", "雨夜霓虹站台", 1920),
            booruItem("8842333", "玻璃花房里的微风", 1580)
        )
        val workspace = ArtistWorkspace(
            workspaceId = "ws-booru-1",
            artistId = 0L,
            artistName = "街子まき",
            authorRef = SharedAuthorRef.booru(
                sourceId = SourceIds.BOORU_DANBOORU,
                artistTag = "街子まき",
                displayName = "街子まき"
            ),
            artworkTabs = items.map { it.toIllustSummaryDto() },
            activeWorkId = items.first().toIllustSummaryDto().id,
            artworkItemTabs = items,
            activeArtworkKey = items.first().key
        )
        VisualAuditViewports.DESKTOP_AND_MOBILE.forEach { (platform, viewport) ->
            runVisualAuditCapture(viewport, platform, "75_booru_artist_workspace") {
                VisualAuditHost(env, viewport) {
                    val manager = remember {
                        WorkspaceManager(
                            initialWorkspaces = listOf(workspace),
                            initialSelectedId = workspace.workspaceId
                        )
                    }
                    PtiloArtistWorkspaceHost(
                        workspace = workspace,
                        manager = manager,
                        settings = env.settings,
                        pixivUseCases = env.pixivUseCases,
                        downloadUseCases = env.downloadUseCases,
                        isPhone = PtiloWindowTier.fromWidth(viewport.width) == PtiloWindowTier.PHONE,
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
        }
    }
}
