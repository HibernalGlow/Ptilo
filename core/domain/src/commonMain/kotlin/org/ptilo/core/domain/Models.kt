package org.ptilo.core.domain

import kotlinx.serialization.Serializable
import org.ptilo.core.domain.download.OverwritePolicy
import org.ptilo.core.domain.network.PixivNetworkPolicy

@Serializable
enum class ImageHostMode(val ordinalValue: Int, val displayName: String) {
    PIXIV(0, "官方原生 (i.pximg.net)"),
    PIXIV_CAT(1, "pixiv.cat 镜像"),
    PIXIV_RE(2, "pixiv.re 镜像"),
    PIXIV_NL(3, "pixiv.nl 镜像"),
    CUSTOM(4, "自定义反代");

    companion object {
        fun fromOrdinal(ordinal: Int): ImageHostMode =
            entries.find { it.ordinalValue == ordinal } ?: PIXIV
    }
}

@Serializable
enum class ProxyType(val displayName: String) {
    DIRECT("直连 (无代理)"),
    SYSTEM("跟随系统代理"),
    HTTP("HTTP 代理"),
    SOCKS5("SOCKS5 代理")
}

@Serializable
enum class SearchSortType(val apiValue: String, val displayName: String) {
    DATE_DESC("date_desc", "最新优先"),
    DATE_ASC("date_asc", "最早优先"),
    POPULAR_DESC("popular_desc", "综合热门"),
    POPULAR_MALE_DESC("popular_male_desc", "男性向热门"),
    POPULAR_FEMALE_DESC("popular_female_desc", "女性向热门"),
    BOOKMARK_DESC("popular_desc", "高收藏优先")
}

@Serializable
enum class SearchTargetType(val apiValue: String, val displayName: String) {
    PARTIAL_MATCH_FOR_TAGS("partial_match_for_tags", "标签部分匹配"),
    EXACT_MATCH_FOR_TAGS("exact_match_for_tags", "标签完全匹配"),
    TITLE_AND_CAPTION("title_and_caption", "标题与简介")
}

@Serializable
data class SearchPreset(
    val id: String,
    val name: String,
    val query: String,
    val sort: SearchSortType = SearchSortType.DATE_DESC,
    val searchTarget: SearchTargetType = SearchTargetType.PARTIAL_MATCH_FOR_TAGS,
    val aiFilter: AiFilterMode = AiFilterMode.DO_NOT_FILTER,
    val r18Filter: R18FilterMode = R18FilterMode.ALL,
    val sizeFilter: SearchSizeFilter = SearchSizeFilter.ALL,
    val minBookmarks: Int = 0,
    val dateRangeLabel: String? = null,
    val startDate: String? = null,
    val endDate: String? = null,
    val lastKnownCount: Int = 0,
    val lastTopIllustId: Long? = null,
    val lastCheckedAt: Long = 0L,
    val unreadNewCount: Int = 0,
    val countDelta: Int = 0,
    val autoCheckEnabled: Boolean = true,
    val filterV3: ShaftSearchFilterV3? = null
)

@Serializable
enum class AiFilterMode(val displayName: String) {
    DO_NOT_FILTER("全部作品"),
    HIDE_AI("隐藏 AI 作品"),
    SHOW_ONLY_AI("仅看 AI 作品")
}

@Serializable
enum class R18FilterMode(val displayName: String) {
    ALL("全部年龄"),
    SAFE_ONLY("仅全年龄"),
    R18_ONLY("仅 R-18")
}

@Serializable
enum class SearchSizeFilter(val displayName: String) {
    ALL("全部尺寸"),
    MEDIUM_OR_ABOVE("中图及以上 (>=1000px)"),
    LARGE_ONLY("大图 (>=2000px)"),
    LANDSCAPE("横图"),
    PORTRAIT("竖图")
}

@Serializable
enum class DownloadTaskState {
    QUEUED,
    RUNNING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED
}

@Serializable
enum class CardAspectMode(val displayName: String) {
    MASONRY("瀑布流原比例"),
    SQUARE("1:1 方形"),
    PORTRAIT("3:4 竖图"),
    LANDSCAPE("4:3 横图")
}

@Serializable
enum class CardInfoStyle(val displayName: String) {
    BELOW("卡片下方信息栏"),
    OVERLAY("底部渐变叠层"),
    MINIMAL("纯图极简")
}

/** 内容列表的一级展示模式。MASONRY 保持原比例的瀑布流，SOCIAL 提供可滚动的信息流帖子。 */
@Serializable
enum class FeedLayoutMode(val displayName: String) {
    MASONRY("瀑布流"),
    SOCIAL("社交信息流")
}

/** 社交信息流中一条作品包含多张图片时的媒体排列方式。 */
@Serializable
enum class MultiImageLayoutMode(val displayName: String) {
    GRID("网格"),
    TILED("平铺")
}

/** 社交信息流中单张图片帖子的列数。 */
@Serializable
enum class SocialPostColumnMode(val displayName: String) {
    SINGLE("单列"),
    DOUBLE("并列")
}

@Serializable
enum class DockStyle(val displayName: String) {
    FLOATING_BOTTOM("底部悬浮胶囊"),
    DOCKED_BOTTOM("底部通栏导航"),
    SIDE_RAIL("左侧边栏")
}

@Serializable
enum class DockLabelMode(val displayName: String) {
    SELECTED_ONLY("仅选中展开"),
    ALWAYS("始终显示"),
    ICON_ONLY("纯图标")
}

@Serializable
enum class DetailPresentationStyle(val displayName: String) {
    SIDE_PANEL("侧栏停靠"),
    FLOATING_CENTER("悬浮居中"),
    DOME_SHEET("圆顶展开")
}

@Serializable
enum class DetailSidebarSide(val displayName: String) {
    RIGHT("右侧栏"),
    LEFT("左侧栏")
}

@Serializable
enum class ThemePaletteStyle(val displayName: String) {
    TONAL_SPOT("标准 TonalSpot"),
    EXPRESSIVE("表现力 Expressive"),
    VIBRANT("高饱和 Vibrant"),
    FIDELITY("忠实原色 Fidelity"),
    FRUIT_SALAD("撞色 FruitSalad"),
    RAINBOW("彩虹 Rainbow"),
    NEUTRAL("柔和 Neutral"),
    MONOCHROME("极简单色")
}

@Serializable
enum class ShapeRandomTrigger(val displayName: String, val description: String) {
    FIXED("固定形状", "关闭随机，始终使用经典 Tomato 预设形状"),
    ON_LAUNCH("启动时随机", "每次启动应用生成一组稳定形状，会话期间不跳变"),
    ON_TAB_SWITCH("切换页面时", "每次切换主 Tab 时平滑变形为下一组形状"),
    ON_REFRESH("刷新内容时", "手动刷新发现流或收藏库时刷新装饰形状"),
    TIMED("定时轮换", "按设定时间间隔自动平滑变形")
}

@Serializable
enum class SyncProviderType(val displayName: String) {
    NONE("未启用"),
    WEBDAV("WebDAV"),
    GITHUB("GitHub 仓库")
}

@Serializable
enum class SyncConflictPolicy(val displayName: String) {
    MERGE_THREE_WAY("智能三路合并"),
    PREFER_LOCAL("以本地为准"),
    PREFER_REMOTE("以云端为准")
}

@Serializable
enum class TranslateEngineType(val displayName: String) {
    GOOGLE_WEB("Google 网页翻译（免密钥）"),
    OPENAI_COMPAT("OpenAI 兼容 AI（文本/漫画识图）")
}

@Serializable
data class PinnedAuthor(
    val userId: Long,
    val name: String,
    val account: String = "",
    val avatarUrl: String = "",
    val pinnedAt: Long = currentTimeMillis()
)

@Serializable
data class ThemePreset(
    val id: String,
    val name: String,
    val appTheme: String = "auto",
    val seedColorArgb: Long = 0xFF6B5CE7L,
    val blackTheme: Boolean = false,
    val paletteStyle: ThemePaletteStyle = ThemePaletteStyle.TONAL_SPOT,
    val contrastLevel: Float = 0.0f,
    val isBuiltIn: Boolean = false
)

@Serializable
data class PtiloExtensionSettings(
    val languageCode: String = "zh",
    val desktopDownloadDir: String = "",
    val desktopProxyType: ProxyType = ProxyType.SYSTEM,
    val desktopProxyHost: String = "127.0.0.1",
    val desktopProxyPort: Int = 7890,
    val allowInsecureNoSniImageTls: Boolean = false,
    val externalImageProgram: String = "",
    val externalNovelProgram: String = ""
)

@Serializable
data class ShaftNativeSettings(
    // 上游 Shaft 原生字段：仅由 ShaftSettingsCompat 以根 JSON 键名读写，
    // 从 PtiloSettings 构造器中抽出以规避 JVM 单方法 255 槽位上限。
    val aiTranslatePrompt: String = "",
    val aiTranslateThinkingMode: Int = 0,
    val aiTranslateStreaming: Boolean = true,
    val aiTranslateReadTimeoutSeconds: Int = 120,
    val cloudTranslateEnabled: Boolean = true,
    val doneListLayoutMode: Int = 1,
    val illustDetailKeepScreenOn: Boolean = false,
    val keepStatusBarWhenViewImage: Boolean = false,
    val immersiveWhenViewImage: Boolean = false,
    val filterInvalidBookmarks: Boolean = false,
    val bookmarkMirrorEnabled: Boolean = true,
    val synonymDictEnabled: Boolean = false,
    val autoPlayUgoira: Boolean = true,
    val ugoiraPlayButtonPosition: Int = 0,
    val viewerViewportLinkMode: Int = 0,
    val ugoiraSaveFormat: Int = 1,
    val autoRefreshHomeFeed: Boolean = true,
    val recommendHotTagsFirst: Boolean = false,
    val doubleTapZoomMode: Int = 0,
    val customZoomAddScale: Float = 1.8f,
    val longPressBehavior: Int = 0,
    val viewerDismissDistance: Float = 0.18f,
    val viewerDismissVelocity: Float = 1200f,
    val viewerDismissScaleShrink: Float = 0.3f,
    val viewerDismissOnlyAtMinScale: Boolean = false,
    val artworkV3FabDownloadOnLeft: Boolean = true,
    val artworkV3ShowComments: Boolean = true,
    val artworkV3ShowCommentJumpFab: Boolean = false,
    val artworkV3AutoExpandMultiPage: Boolean = false,
    val artworkV3FabPosition: Int = 0,
    val defaultUpscaleModel: String = "",
    val defaultRembgModel: String = "",
    val defaultNovelExportFormat: String = "",
    val defaultNovelExportEpubOnImages: Boolean = false,
    val defaultImageResolution: String = "",
    val showChatRoomPushBanner: Boolean = false,
    val lineCount: Int = 2,
    val useStaggeredLayout: Boolean = true,
    val illustListLayout: Int = 0,
    val themeIndex: Int = 0,
    val customThemeColor: String? = null,
    val tagTranslationColorIndex: Int? = null,
    val tagTranslationColorCustomHex: String? = null,
    val relatedIllustNoLimit: Boolean = true,
    val trendsForPrivate: Boolean = false,
    val viewHistoryAnimate: Boolean = true,
    val settingsAnimate: Boolean = true,
    val moonAppliedVersions: Map<String, Int> = emptyMap(),
)

@Serializable
data class PtiloSettings(
    // ── 上游 Shaft 原生网络字段（Settings.java 1:1 对齐） ──
    val directConnect: Boolean = false, // Shaft @SerializedName("autoFuckChina")
    val useSecureDns: Boolean = true,
    val imageHostMode: ImageHostMode = ImageHostMode.PIXIV,
    val customImageHost: String = "",
    val appApiProxy: String = "",
    val githubProxy: String = "",
    val imageReadTimeout: Int = 15,
    val imageReadTimeoutSeconds: Int = 0,
    val imageLoadRetryOnStall: Boolean = false,

    // ── 上游 Shaft 原生浏览、过滤、AI 屏蔽与收藏字段（Settings.java 1:1 对齐） ──
    val mainViewR18: Boolean = false,
    val privateStar: Boolean = false,
    val privateFollow: Boolean = false,
    val deleteStarIllust: Boolean = false,
    val filterRankBookmarked: Boolean = true,
    val searchFilterBookmarked: Boolean = false,
    val filterRecmdBookmarked: Boolean = false,
    val deleteAIIllust: Boolean = false,
    val aiBlockStrength: Int = 0,
    val aiBlockExemptAuthorIds: List<Long> = emptyList(),
    val aiBlockExemptDisabledIds: List<Long> = emptyList(),
    val aiBlockExemptFollowedAuthors: Boolean = true,
    val aiTagUserTags: List<String> = emptyList(),
    val aiTagDisabledTags: List<String> = emptyList(),
    val showLargeThumbnailImage: Boolean = false,
    val showOriginalPreviewImage: Boolean = false,
    val showPixivDialog: Boolean = true,
    val showLikeButton: Boolean = true,
    val likeHapticEnable: Boolean = true,
    val scrollEdgeHapticEnable: Boolean = true,
    val showIllustCardBookmarkButton: Boolean = true,
    val showNovelCardTags: Boolean = true,
    val showNovelCardTagTranslations: Boolean = false,
    val collapseNovelCardTags: Boolean = true,
    val directDownloadAllImage: Boolean = true,
    val writeTagsToImageExif: Boolean = false,
    val silentDownload: Boolean = false,
    val saveViewHistory: Boolean = true,
    val cloudHistorySync: Boolean = true,
    val cloudHistoryConsentShown: Boolean = false,
    val cloudHistoryBackfillDoneUid: Long = 0L,
    val r18DivideSave: Boolean = false,
    val AIDivideSave: Boolean = false,
    val hideStarButtonAtMyCollection: Boolean = false,
    val starWithTagSelectAll: Boolean = false,
    val hasP0: Boolean = false,
    val useArtworkV3: Boolean = false,
    val novelListDirectToReader: Boolean = false,
    val detailPanelCollapsedByDefault: Boolean = false,
    val novelFilterMinTextLength: Int = 0,
    val novelFilterMaxTextLength: Int = 0,
    val novelFilterMaxTagNameLength: Int = 0,
    val illustPath: String = "",
    val novelPath: String = "",
    val gifResultPath: String = "",
    val gifZipPath: String = "",
    val gifUnzipPath: String = "",
    val webDownloadPath: String = "",
    val novelHolderColor: Int = 0,
    val novelHolderTextColor: Int = 0,
    val novelHolderTextSize: Int = 16,
    val bottomBarOrder: Int = 0,
    val reverseDialogNeverShowAgain: Boolean = false,
    val legacyShaftAppLanguage: String = "",
    val fileNameJson: String = "",
    val rootPathUri: String = "",
    val downloadWay: Int = 0,
    val filterComment: Boolean = false,
    val transformerType: Int = 5,
    val showRelatedWhenStar: Boolean = true,
    val illustLongPressDownload: Boolean = false,
    val saveForSeparateAuthorStatus: Int = 0,
    val autoPostLikeWhenDownload: Boolean = false,
    val autoFollowAfterStar: Boolean = false,
    val autoDownloadAfterStar: Boolean = false,
    val autoSnapshotOnBookmark: Boolean = false,
    val autoSnapshotOnIllustManga: Boolean = false,
    val autoSnapshotPreferCachedOriginal: Boolean = false,
    val autoSnapshotMaxMb: Int = 200,
    val imageCacheMaxMb: Int = 250,
    val originalImageCacheMaxMb: Int = 1024,
    val r18FilterDefaultEnable: Boolean = false,
    val toastDownloadResult: Boolean = true,
    val mutedDownloadToasts: List<String> = emptyList(),
    val downloadToastsMigrated: Boolean = false,
    val autoExportIllustCaption: Boolean = false,
    val autoExportCaptionMinLength: Int = 1,
    val searchDefaultSortType: String = "",
    val searchExitConfirm: Boolean = false,
    val feedBackToTopFab: Boolean = false,
    val searchRememberedAiMode: String? = null,
    val searchRememberedBookmarkFilter: String? = null,
    val searchRememberedR18Mode: String? = null,
    val searchRememberedPotentialViolation: String? = null,
    val navigationInitPosition: String = "TUIJIAN",
    val downloadLimitType: Int = 0,
    val maxConcurrentDownloads: Int = 3,
    val widgetRefreshIntervalMinutes: Int = 30,
    val tabletLayout: Boolean = false,
    val tabletDetailSwapSides: Boolean = false,
    val bottomBarHideOnScroll: Boolean = true,
    val topBarHideOnScroll: Boolean = true,
    val useAccountAvatarAsDrawerIcon: Boolean = false,
    val widgetHideBookmarkButton: Boolean = false,
    val widgetHideRefreshButton: Boolean = false,
    val aiTranslateEnabled: Boolean = false,
    val aiTranslateApiKey: String = "",
    // 上游 Shaft 原生字段容器（导出时由 ShaftSettingsCompat 拍平到根 JSON）
    val shaftNative: ShaftNativeSettings = ShaftNativeSettings(),

    // 搜索与筛选偏好（Ptilo 拓展）
    val searchSortType: SearchSortType = SearchSortType.DATE_DESC,
    val aiFilter: AiFilterMode = AiFilterMode.DO_NOT_FILTER,
    val r18Filter: R18FilterMode = R18FilterMode.ALL,
    val searchSizeFilter: SearchSizeFilter = SearchSizeFilter.ALL,
    val starIllustMinimum: Int = 0,
    val searchHistory: List<String> = emptyList(),
    val pinnedSearches: List<String> = emptyList(),
    val searchPresets: List<SearchPreset> = emptyList(),

    // 小说偏好（Ptilo 拓展）
    val novelFontSize: Int = 18,
    val novelLineSpacing: Float = 1.6f,
    val defaultNovelExportFormat: String = "",

    // 下载偏好（Ptilo 拓展）
    val downloadConcurrentTasks: Int = 3,
    val fileNameTemplate: String = "{id}_{title}_p{page}",
    val downloadOverwritePolicy: OverwritePolicy = OverwritePolicy.Replace,
    val downloadPageIndexFrom1: Boolean = true,
    val downloadPadPageNumber: Boolean = false,
    val ugoiraSaveFormat: Int = 1,

    // 桌面与 CLI 专属命名空间（Ptilo 拓展）
    val desktopDownloadDir: String = "",
    val desktopProxyType: ProxyType = ProxyType.SYSTEM,
    val desktopProxyHost: String = "127.0.0.1",
    val desktopProxyPort: Int = 7890,
    val allowInsecureNoSniImageTls: Boolean = false,
    /** Per-target policy; legacy directConnect remains the compatibility switch. */
    val pixivNetworkPolicy: PixivNetworkPolicy = PixivNetworkPolicy(),

    // Tomato Expressive 外观、主题色板、对比度与多语言持久化（Ptilo 拓展）
    val appTheme: String = "auto",
    val seedColorArgb: Long = 0xFF6B5CE7L,
    val blackTheme: Boolean = false,
    val themePaletteStyle: ThemePaletteStyle = ThemePaletteStyle.TONAL_SPOT,
    val themeContrastLevel: Float = 0.0f,
    val activeThemePresetId: String = "preset_lavender",
    val themePresets: List<ThemePreset> = emptyList(),
    val useSidebarNavigation: Boolean = false,
    val appLanguage: String = "zh",

    // Material 3 Expressive 随机形状系统与形状变形配置（Ptilo 拓展）
    val shapeRandomTrigger: ShapeRandomTrigger = ShapeRandomTrigger.ON_LAUNCH,
    val shapeRandomIntervalSeconds: Int = 30,
    val shapeMorphEnabled: Boolean = true,
    val shapeFixedHeroPreset: String = "COOKIE_12_SIDED",
    val shapeApplyAvatars: Boolean = true,
    val shapeApplyHero: Boolean = true,
    val shapeApplyEmptyStates: Boolean = true,
    val shapeApplyBadges: Boolean = true,
    val shapeApplyMediaAccents: Boolean = true,

    // 自定义 Dock 与全站 Tab 顺序配置（Ptilo 拓展）
    val mobileDockProfile: DockProfile? = null,
    val desktopDockProfile: DockProfile? = null,
    // 旧版共享 Dock 字段保留，用于未定制平台的迁移与旧版备份兼容。
    val dockStyle: DockStyle = DockStyle.FLOATING_BOTTOM,
    val dockLabelMode: DockLabelMode = DockLabelMode.SELECTED_ONLY,
    val dockVibrant: Boolean = true,
    val workspaceBubblesInBottomDockMobile: Boolean = true,
    val workspaceBubblesInBottomDockDesktop: Boolean = false,
    val dockTabOrder: List<String> = listOf("DISCOVER", "RANKING", "FOLLOWING", "ME", "SEARCH", "LIBRARY", "NOVELS", "DOWNLOADS", "SETTINGS"),
    val dockHiddenTabs: List<String> = listOf("SEARCH", "LIBRARY", "NOVELS", "DOWNLOADS", "SETTINGS"),
    val showR18TabInRecommend: Boolean = false,
    val sidebarExpanded: Boolean = false,
    val tabOrders: Map<String, List<String>> = emptyMap(),

    // 顶部标题栏与独立入口自定义配置（Ptilo 拓展）
    val searchAsTab: Boolean = false,
    val downloadsAsTab: Boolean = false,
    val settingsAsTab: Boolean = false,
    val topBarShowLogo: Boolean = true,
    val topBarShowSearch: Boolean = true,
    val topBarShowDownloads: Boolean = false,
    val topBarShowSettings: Boolean = false,
    val topBarShowAccount: Boolean = false,
    val topBarShowHostBadge: Boolean = false,

    // 作品详情页展示样式配置（Ptilo 拓展）
    val detailPresentationStyle: DetailPresentationStyle = DetailPresentationStyle.SIDE_PANEL,
    val detailSidebarSide: DetailSidebarSide = DetailSidebarSide.RIGHT,
    val detailSidebarPinned: Boolean = true,
    val detailSidebarWidthDp: Int = 360,
    val detailSidebarPlaceholderEnabled: Boolean = false,
    val hideSingleArtworkTab: Boolean = true,

    // 插画卡片与画框精细自定义配置（Ptilo 拓展）
    val cardAspectMode: CardAspectMode = CardAspectMode.MASONRY,
    val cardInfoStyle: CardInfoStyle = CardInfoStyle.BELOW,
    val cardMinWidthDp: Int = 210,
    val cardCornerRadiusDp: Int = 18,
    val cardGridSpacingDp: Int = 12,
    val cardBorderWidthDp: Int = 0,
    val cardElevationDp: Int = 1,
    val cardOverlayOpacity: Float = 0.62f,
    val cardTitleMaxLines: Int = 1,
    val cardShowTitle: Boolean = true,
    val cardShowAuthor: Boolean = true,
    val cardShowAuthorAvatar: Boolean = true,
    val cardShowBookmarks: Boolean = true,
    val cardShowBadges: Boolean = true,
    val cardShowQuickDownload: Boolean = false,

    // 各内容入口独立的列表布局配置（兼容旧配置：新增字段使用瀑布流默认值）
    val discoverFeedLayout: FeedLayoutMode = FeedLayoutMode.MASONRY,
    val followingFeedLayout: FeedLayoutMode = FeedLayoutMode.MASONRY,
    val searchFeedLayout: FeedLayoutMode = FeedLayoutMode.MASONRY,
    val rankingFeedLayout: FeedLayoutMode = FeedLayoutMode.MASONRY,
    val recommendationsFeedLayout: FeedLayoutMode = FeedLayoutMode.MASONRY,
    val libraryFeedLayout: FeedLayoutMode = FeedLayoutMode.MASONRY,
    val watchLaterFeedLayout: FeedLayoutMode = FeedLayoutMode.MASONRY,
    val historyFeedLayout: FeedLayoutMode = FeedLayoutMode.MASONRY,
    val recommendationHistoryFeedLayout: FeedLayoutMode = FeedLayoutMode.MASONRY,
    val r18FeedLayout: FeedLayoutMode = FeedLayoutMode.MASONRY,
    val multiImageLayoutMode: MultiImageLayoutMode = MultiImageLayoutMode.GRID,
    val socialPostColumnMode: SocialPostColumnMode = SocialPostColumnMode.SINGLE,
    val mergeSingleImagePosts: Boolean = false,

    // 云同步配置（Ptilo 拓展）
    val syncProvider: SyncProviderType = SyncProviderType.NONE,
    val syncAutoEnabled: Boolean = false,
    val syncIntervalMinutes: Int = 60,
    val syncConflictPolicy: SyncConflictPolicy = SyncConflictPolicy.MERGE_THREE_WAY,
    val syncWebDavUrl: String = "",
    val syncWebDavRemotePath: String = "/Ptilo/ptilo-sync.json",
    val syncGithubRepo: String = "",
    val syncGithubBranch: String = "main",
    val syncGithubFilePath: String = "ptilo-sync.json",
    val syncIncludeDownloadsInZip: Boolean = false,
    val syncIncludeAccount: Boolean = false,
    val syncIncludeSettings: Boolean = true,
    val syncIncludeSearchPresets: Boolean = true,
    val syncIncludeHistory: Boolean = true,
    val syncIncludeWatchLater: Boolean = true,
    val syncIncludeMutes: Boolean = true,
    val syncLastTimestamp: Long = 0L,
    val syncLastSummary: String = "",

    // Pixiv-Shaft v4.9.5–v4.9.9 迁移配置：AI 标签辅助识别、就地过滤、置顶作者与翻译引擎
    val aiTagAssistEnabled: Boolean = true,
    val aiTagCustomTags: List<String> = emptyList(),
    val hideBookmarkedInFeeds: Boolean = false,
    val hideSearchObstruction: Boolean = false,
    val translateEngine: TranslateEngineType = TranslateEngineType.GOOGLE_WEB,
    val translateTargetLang: String = "zh-CN",
    val aiTranslateBaseUrl: String = "https://api.openai.com/v1",
    val aiTranslateModel: String = "gpt-4o-mini",
    val pinnedAuthors: List<PinnedAuthor> = emptyList(),

    // Aria2 远程下载设置 (NAS)（Shaft 原生字段）
    val aria2Enabled: Boolean = false,
    val aria2RpcUrl: String = "",
    val aria2RpcSecret: String = "",
    val aria2RemoteDir: String = "",

    // 屏蔽系统过滤偏好（Ptilo 拓展）
    val filterMutedInFeeds: Boolean = false,

    // 返回手势与退出确认偏好（Ptilo 拓展）
    val predictiveBackEnabled: Boolean = true,
    val confirmExitEnabled: Boolean = false,

    val recommendationHistoryMaxBatches: Int = 100,
    val recommendationHistoryMaxAgeDays: Int = 30,
    val autoLoadMoreRecommendations: Boolean = false,

    // Ptilo 扩展设置结构化容器（JSON 导出时统一置于 `ptiloExtensions` 命名空间，与 Shaft 根字段零重叠）
    val ptiloExtensions: PtiloExtensionSettings = PtiloExtensionSettings()
)

@Serializable
data class AccountSession(
    val userId: Long,
    val userName: String,
    val userAccount: String,
    val avatarUrl: String,
    val accessToken: String,
    val refreshToken: String,
    val expiresAt: Long,
    val isPremium: Boolean = false,
    val isActive: Boolean = false,
    val updatedAt: Long = currentTimeMillis()
)

@Serializable
data class PixivUser(
    val id: Long = 0L,
    val name: String = "",
    val account: String = "",
    val avatarUrl: String = "",
    val isFollowed: Boolean = false,
    val isPremium: Boolean = false
)

@Serializable
data class PixivTag(
    val name: String = "",
    val translatedName: String? = null
)

@Serializable
data class PixivIllust(
    val id: Long = 0L,
    val title: String = "",
    val type: String = "illust",
    val caption: String = "",
    val user: PixivUser = PixivUser(),
    val tags: List<PixivTag> = emptyList(),
    val previewUrl: String = "",
    val largeUrl: String = "",
    val pageUrls: List<String> = emptyList(),
    val width: Int = 0,
    val height: Int = 0,
    val pageCount: Int = 1,
    val totalBookmarks: Int = 0,
    val totalViews: Int = 0,
    val isBookmarked: Boolean = false,
    val xRestrict: Int = 0,
    val illustAiType: Int = 0,
    val seriesId: Long? = null,
    val seriesTitle: String? = null,
    val pagePreviewUrls: List<String> = emptyList(),
    val createDate: String = ""
) {
    val isAi: Boolean get() = illustAiType == 2
    val isR18: Boolean get() = xRestrict > 0
    val isUgoira: Boolean get() = type.equals("ugoira", ignoreCase = true) || tags.any {
        it.name.contains("うごイラ") || it.name.equals("ugoira", ignoreCase = true) || it.name.contains("动图") || it.name.contains("動图")
    }
}

@Serializable
data class UgoiraFrame(
    val file: String = "",
    val delay: Int = 100
)

@Serializable
data class UgoiraMetadata(
    val zipUrl: String = "",
    val frames: List<UgoiraFrame> = emptyList()
)

@Serializable
data class PixivNovel(
    val id: Long = 0L,
    val title: String = "",
    val caption: String = "",
    val user: PixivUser = PixivUser(),
    val tags: List<PixivTag> = emptyList(),
    val textLength: Int = 0,
    val totalBookmarks: Int = 0,
    val isBookmarked: Boolean = false,
    val seriesId: Long? = null,
    val seriesTitle: String? = null,
    val coverUrl: String = ""
)

@Serializable
data class NovelContent(
    val novelId: Long,
    val title: String,
    val authorName: String,
    val text: String,
    val prevNovelId: Long? = null,
    val nextNovelId: Long? = null,
    val isBookmarked: Boolean = false,
    val seriesId: Long? = null,
    val seriesTitle: String? = null,
    val images: Map<String, String> = emptyMap()
)

@Serializable
data class DownloadTask(
    val taskId: String,
    val workId: Long,
    val title: String,
    val authorName: String,
    val workType: String = "illust",
    val sourceUrl: String,
    val destFilePath: String,
    val format: String = "jpg",
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val state: DownloadTaskState = DownloadTaskState.QUEUED,
    val errorMessage: String? = null,
    val createdAt: Long = currentTimeMillis(),
    val completedAt: Long? = null
)

@Serializable
data class IllustPreviewPages(
    val count: Int = 1,
    val urls: List<String> = emptyList()
)

@Serializable
data class BrowseHistoryEntry(
    val workId: Long,
    val title: String,
    val authorId: Long,
    val authorName: String,
    val coverUrl: String,
    val workType: String,
    val visitedAt: Long = currentTimeMillis(),
    val previewPages: IllustPreviewPages = IllustPreviewPages()
)

@Serializable
data class PagedItems<T>(
    val items: List<T>,
    val nextCursor: String? = null
)

@Serializable
enum class RankingMode(val apiValue: String, val displayName: String) {
    DAY("day", "今日"),
    WEEK("week", "本周"),
    MONTH("month", "本月"),
    DAY_MALE("day_male", "男性向"),
    DAY_FEMALE("day_female", "女性向"),
    WEEK_ROOKIE("week_rookie", "新人"),
    DAY_MANGA("day_manga", "漫画今日"),
    WEEK_MANGA("week_manga", "漫画本周"),
    MONTH_MANGA("month_manga", "漫画本月"),
    WEEK_ROOKIE_MANGA("week_rookie_manga", "漫画新人"),
    DAY_R18("day_r18", "R-18今日"),
    DAY_MALE_R18("day_male_r18", "R-18男性向"),
    DAY_FEMALE_R18("day_female_r18", "R-18女性向"),
    WEEK_R18("week_r18", "R-18本周"),
    WEEK_R18G("week_r18g", "R-18G本周");

    companion object {
        fun fromApiValue(value: String): RankingMode =
            entries.find { it.apiValue.equals(value, ignoreCase = true) } ?: DAY
    }
}

@Serializable
data class MutedTag(
    val tagName: String,
    val createdAt: Long = currentTimeMillis()
)

@Serializable
data class MutedUser(
    val userId: Long,
    val userName: String = "",
    val createdAt: Long = currentTimeMillis()
)

@Serializable
data class MutedWork(
    val workId: Long,
    val workType: String = "illust",
    val title: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
data class WatchLaterEntry(
    val workId: Long,
    val workType: String = "illust",
    val title: String = "",
    val authorName: String = "",
    val coverUrl: String = "",
    val addedAt: Long = System.currentTimeMillis(),
    val previewPages: IllustPreviewPages = IllustPreviewPages()
)

@Serializable
data class NovelMarker(
    val novelId: Long,
    val page: Int,
    val isCancelled: Boolean = false
)

@Serializable
data class MarkedNovel(
    val novel: PixivNovel,
    val marker: NovelMarker
)

@Serializable
data class ParsedNovelChapter(
    val title: String,
    val text: String,
    val pageIndex: Int
)

@Serializable
data class ParsedNovelDocument(
    val title: String,
    val author: String,
    val chapters: List<ParsedNovelChapter>,
    val rawText: String,
    val plainText: String
)
