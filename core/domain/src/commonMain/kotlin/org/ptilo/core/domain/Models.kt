package org.ptilo.core.domain

import kotlinx.serialization.Serializable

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
    val filterV3: ShaftSearchFilterV3? = null,
    // null = no comparable first page yet; an empty list is a successful empty result.
    val lastWorkIds: List<Long>? = null,
    val collectionConfig: PresetCollectionConfig = PresetCollectionConfig()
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

/** How the SIDE_RAIL dock is rendered on tablet/desktop. */
@Serializable
enum class SidebarStyle(val displayName: String) {
    FLOATING_ISLANDS("悬浮导航岛"),
    CLASSIC_RAIL("经典侧栏")
}

/** Where the workspace/artist bubbles appear on phones. */
@Serializable
enum class MobileBubblePlacement(val displayName: String) {
    FLOATING_ABOVE_DOCK("底栏右上方悬浮"),
    IN_BOTTOM_DOCK("嵌入底栏"),
    IN_TOP_BAR("显示在标题栏")
}

/** 全局上下文 Expressive 中枢按钮的停靠位置（默认底栏居中）。 */
@Serializable
enum class GlobalHubAnchor(val displayName: String) {
    BOTTOM_DOCK_CENTER("底栏居中"),
    BOTTOM_DOCK_START("底栏左侧"),
    BOTTOM_DOCK_END("底栏右侧"),
    FLOATING_BESIDE_DOCK("底栏右侧大按钮"),
    TOP_BAR("标题栏内")
}

/** 全局中枢展开后的菜单与气泡排布方式。 */
@Serializable
enum class GlobalHubMenuLayout(val displayName: String) {
    DUAL_COLUMN("双列分区"),
    RADIAL_FAN("扇形放射"),
    LAYERED_STRIP("分层胶囊")
}

@Serializable
enum class TagBubbleWindowMode(val displayName: String) {
    FLOATING("悬浮台"),
    FULLSCREEN("全屏沉浸")
}

/** 悬浮台（FLOATING）中气泡工具条与窗体的组合形态：悬浮式（独立胶囊）或融合式（内嵌侧栏/顶栏）。 */
@Serializable
enum class FloatingStageStyle(val displayName: String) {
    FLOATING("悬浮式"),
    FUSED("融合式")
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
enum class DetailContentLayout(val displayName: String) {
    CLASSIC("经典布局"),
    SPHERICAL_CAP("球冠空间")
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
    OPENAI_COMPAT("OpenAI 兼容 AI（文本/漫画识图）"),
    LOCAL_OPUS_MT("端侧离线 Opus-MT（87MB · 日→中）"),
    LOCAL_INDEX_TRANSLATE("本地服务（Index-Translate / llama.cpp）")
}

@Serializable
enum class TranslateDisplayStyle(val displayName: String) {
    REPLACE("直接替换"),
    BILINGUAL("原文译文对照")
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
    val externalNovelProgram: String = "",
    // 推荐画师「更多」视图：瀑布流 / 信息流布局与每位画师展示的作品数量
    val recommendedArtistsFeedLayout: FeedLayoutMode = FeedLayoutMode.MASONRY,
    val recommendedArtistPreviewCount: Int = 6,
    // 进入关注动态时是否重新请求推荐画师；默认关闭，沿用上次缓存
    val refreshRecommendedArtistsOnFollowingEnter: Boolean = false,
    // 快速回顾视图：复用全站瀑布流 / 社交信息流布局
    val quickReviewFeedLayout: FeedLayoutMode = FeedLayoutMode.SOCIAL,
    // 快速回顾是否启用 StackReviewEngine 卡片栈空间浏览模式
    val quickReviewUseStackMode: Boolean = false,
    // StackReviewEngine 卡片栈回顾引擎物理与几何自定义参数
    val stackReview: StackReviewSettings = StackReviewSettings(),
    // 信息流多图帖：点击具体图片时直接进入详情页对应页码
    val openSocialImageAtPage: Boolean = true,
    // 图片查看器：分页浏览（聚焦 + 露边，原生默认）或自适应多图网格
    val imageReaderMode: ImageReaderMode = ImageReaderMode.ADAPTIVE,
    // 点开图片时默认使用的全屏阅读器：原生默认查看器 / Shaft 漫画阅读器 V3 / 多图或漫画自动进入 V3
    val defaultImageViewerMode: FullscreenImageViewerMode = FullscreenImageViewerMode.COMIC_V3,
    // 操作绑定预设：默认 / 右手 / 左手（点击网格左右翻页键位互换）
    val readerBindingPreset: ReaderBindingPreset = ReaderBindingPreset.DEFAULT,
    // 阅读方向：条漫/右开按 LTR 处理，左开(2)为 RTL
    val readerReadingDirection: Int = 1,
    // 自定义操作绑定 v2 JSON（空 = 用预设）；随 settingsJson 跨设备同步
    val readerBindingsJson: String = "",
    // 自定义轮盘配置 JSON（空 = 用出厂轮盘）
    val readerRadialConfigJson: String = "",
    // 快速回顾：点「完成」把整批标为已读后自动进入下一批
    val completeBatchAdvances: Boolean = false,
    // 统一小组件面板布局（按 boardId 隔离，如 me / discover / stats / following_recommended_artists）
    val widgetBoards: Map<String, WidgetBoardLayout> = defaultPtiloWidgetBoards(),
    // 社区与外部扩展独立开关与主题色
    val artlistsEnabled: Boolean = true,
    val fanboxEnabled: Boolean = false,
    val shaftCommunityEnabled: Boolean = false,
    val plazaChatEnabled: Boolean = false,
    val shaftCommunityBaseUrl: String = "",
    val tagTranslationColorArgb: Long = 0L,
    val booru: org.ptilo.core.domain.source.BooruSourcesSettings = org.ptilo.core.domain.source.BooruSourcesSettings(),
    val workspaces: org.ptilo.core.domain.workspace.WorkspaceSettings = org.ptilo.core.domain.workspace.WorkspaceSettings(),
    val tagWorkspace: org.ptilo.core.domain.source.TagWorkspaceSettings = org.ptilo.core.domain.source.TagWorkspaceSettings(),
    val unifiedSearch: org.ptilo.core.domain.source.UnifiedSearchSettings = org.ptilo.core.domain.source.UnifiedSearchSettings(),
    val subscriptions: org.ptilo.core.domain.source.SubscriptionSettings = org.ptilo.core.domain.source.SubscriptionSettings(),
    val discovery: org.ptilo.core.domain.source.DiscoverySettings = org.ptilo.core.domain.source.DiscoverySettings(),
)

@Serializable
data class StackReviewSettings(
    val switchThresholdFraction: Float = 0.18f,
    val expandThresholdFraction: Float = 0.68f,
    val switchVelocityPxPerSec: Float = 1300f,
    val peekDistanceDp: Float = 12f,
    val peekDecayRatio: Float = 0.48f,
    val visibleBackgroundCards: Int = 3,
    val expandedCardHeightFraction: Float = 0.44f,
    val expandedCardSpacingDp: Float = 12f,
    val expandSmoothstepStart: Float = 0.30f,
    val springDampingRatio: Float = 0.88f,
    val springStiffness: Float = 380f,
    val enableRotation: Boolean = true,
    val enableRubberBand: Boolean = true,
) {
    fun normalized(): StackReviewSettings {
        val safeSwitch = switchThresholdFraction.takeIf { it.isFinite() }?.coerceIn(0.10f, 0.45f) ?: 0.18f
        val safeExpand = expandThresholdFraction.takeIf { it.isFinite() }
            ?.coerceIn((safeSwitch + 0.15f).coerceAtMost(0.90f), 0.90f)
            ?: 0.68f
        return copy(
            switchThresholdFraction = safeSwitch,
            expandThresholdFraction = safeExpand,
            switchVelocityPxPerSec = switchVelocityPxPerSec.takeIf { it.isFinite() }?.coerceIn(600f, 2600f) ?: 1300f,
            peekDistanceDp = peekDistanceDp.takeIf { it.isFinite() }?.coerceIn(6f, 24f) ?: 12f,
            peekDecayRatio = peekDecayRatio.takeIf { it.isFinite() }?.coerceIn(0.30f, 0.70f) ?: 0.48f,
            visibleBackgroundCards = visibleBackgroundCards.coerceIn(2, 4),
            expandedCardHeightFraction = expandedCardHeightFraction.takeIf { it.isFinite() }?.coerceIn(0.34f, 0.56f) ?: 0.44f,
            expandedCardSpacingDp = expandedCardSpacingDp.takeIf { it.isFinite() }?.coerceIn(6f, 24f) ?: 12f,
            expandSmoothstepStart = expandSmoothstepStart.takeIf { it.isFinite() }?.coerceIn(0.15f, 0.55f) ?: 0.30f,
            springDampingRatio = springDampingRatio.takeIf { it.isFinite() }?.coerceIn(0.65f, 1.0f) ?: 0.88f,
            springStiffness = springStiffness.takeIf { it.isFinite() }?.coerceIn(180f, 700f) ?: 380f,
        )
    }
}

@Serializable
enum class ImageReaderMode { PAGED, ADAPTIVE, ENGINE }

@Serializable
enum class FullscreenImageViewerMode(val displayName: String) {
    NATIVE("原生默认查看器"),
    COMIC_V3("Shaft 漫画阅读器 V3"),
    AUTO_COMIC_FOR_MULTI_PAGE("多图/漫画自动用 V3")
}

@Serializable
enum class ReaderBindingPreset { DEFAULT, RIGHT_HANDED, LEFT_HANDED }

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
    // Aria2 远程下载设置 (NAS)（Shaft 根 JSON 字段，随本容器拍平导出）
    val aria2Enabled: Boolean = false,
    val aria2RpcUrl: String = "",
    val aria2RpcSecret: String = "",
    val aria2RemoteDir: String = "",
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
