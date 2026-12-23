import 'package:venire_widget_board/venire_widget_board.dart';

/// 「我的 (Me)」小组件标准 ID（1:1 对齐原版 `PtiloMeWidgetCatalog.kt` 的 `MeWidgetIds`）。
abstract final class PtiloMeWidgetIds {
  static const String library = 'me_library';
  static const String downloads = 'me_downloads';
  static const String cardStyle = 'me_card_style';
  static const String appearance = 'me_appearance';
  static const String dockNav = 'me_dock_nav';
  static const String systemQuick = 'me_system_quick';
  static const String quickReview = 'me_quick_review';
  static const String statistics = 'me_statistics';
  static const String followingArtists = 'me_following_artists';

  static const List<String> all = [
    library,
    downloads,
    cardStyle,
    appearance,
    dockNav,
    systemQuick,
    quickReview,
    statistics,
    followingArtists,
  ];
}

/// 「发现 (Discover)」小组件标准 ID（与「我的」共用同一套小组件看板契约）。
abstract final class PtiloDiscoverWidgetIds {
  static const String hotTags = 'hot_tags';
  static const String hottest = 'hottest';
  static const String monthly = 'monthly';
  static const String latest = 'latest';
  static const String pixivision = 'pixivision';
  static const String shaftRanks = 'shaft_ranks';

  static const List<String> all = [
    hotTags,
    hottest,
    monthly,
    latest,
    pixivision,
    shaftRanks,
  ];
}

/// 「动态 (Following)」小组件标准 ID（与「我的」「发现」「数据中心」共用同一套小组件看板契约）。
abstract final class PtiloFollowingWidgetIds {
  static const String recommendedArtists = 'following_recommended_artists';

  static const List<String> all = [recommendedArtists];
}

/// 「数据中心 (Stats)」小组件标准 ID（1:1 复刻原版 CMP 8 枚核心 + 4 枚 Rossi 风格趣味组件）。
abstract final class PtiloStatsWidgetIds {
  static const String views = 'stats_views';
  static const String bookmarks = 'stats_bookmarks';
  static const String authors = 'stats_authors';
  static const String downloads = 'stats_downloads';
  static const String trend = 'stats_trend';
  static const String heatmap = 'stats_heatmap';
  static const String tags = 'stats_tags';
  static const String conversion = 'stats_conversion';
  static const String streak = 'stats_streak';
  static const String persona = 'stats_persona';
  static const String luckyPick = 'stats_lucky_pick';
  static const String sourceMix = 'stats_source_mix';

  static const List<String> all = [
    views,
    bookmarks,
    authors,
    downloads,
    trend,
    heatmap,
    tags,
    conversion,
    streak,
    persona,
    luckyPick,
    sourceMix,
  ];
}

/// 数据中心默认 4 列非对称 Bento 布局（12 枚均配互不重复的全局 M3E 形状令牌，0 空隙）。
const List<PtiloMeWidgetPlacement> kDefaultStatsWidgetPlacements = [
  PtiloMeWidgetPlacement(
    id: PtiloStatsWidgetIds.views,
    span: WidgetSpan.compact1x1,
    surfaceStyle: WidgetSurfaceStyle.expressiveShape,
    chromeMode: WidgetChromeMode.ambient,
    shapeToken: 'cookie7Sided',
  ),
  PtiloMeWidgetPlacement(
    id: PtiloStatsWidgetIds.bookmarks,
    span: WidgetSpan.compact1x1,
    surfaceStyle: WidgetSurfaceStyle.expressiveShape,
    chromeMode: WidgetChromeMode.ambient,
    shapeToken: 'cookie12Sided',
  ),
  PtiloMeWidgetPlacement(
    id: PtiloStatsWidgetIds.authors,
    span: WidgetSpan.compact1x1,
    surfaceStyle: WidgetSurfaceStyle.expressiveShape,
    chromeMode: WidgetChromeMode.ambient,
    shapeToken: 'clover8Leaf',
  ),
  PtiloMeWidgetPlacement(
    id: PtiloStatsWidgetIds.downloads,
    span: WidgetSpan.compact1x1,
    surfaceStyle: WidgetSurfaceStyle.expressiveShape,
    chromeMode: WidgetChromeMode.ambient,
    shapeToken: 'verySunny',
  ),
  PtiloMeWidgetPlacement(
    id: PtiloStatsWidgetIds.trend,
    span: WidgetSpan.medium2x2,
    surfaceStyle: WidgetSurfaceStyle.tinted,
    chromeMode: WidgetChromeMode.minimal,
    shapeToken: 'burst',
  ),
  PtiloMeWidgetPlacement(
    id: PtiloStatsWidgetIds.heatmap,
    span: WidgetSpan.medium2x2,
    surfaceStyle: WidgetSurfaceStyle.borderless,
    chromeMode: WidgetChromeMode.minimal,
    shapeToken: 'cookie6Sided',
  ),
  PtiloMeWidgetPlacement(
    id: PtiloStatsWidgetIds.streak,
    span: WidgetSpan.wide2x1,
    surfaceStyle: WidgetSurfaceStyle.tinted,
    chromeMode: WidgetChromeMode.ambient,
    shapeToken: 'boom',
  ),
  PtiloMeWidgetPlacement(
    id: PtiloStatsWidgetIds.persona,
    span: WidgetSpan.wide2x1,
    surfaceStyle: WidgetSurfaceStyle.tinted,
    chromeMode: WidgetChromeMode.ambient,
    shapeToken: 'softBoom',
  ),
  PtiloMeWidgetPlacement(
    id: PtiloStatsWidgetIds.tags,
    span: WidgetSpan.medium2x2,
    surfaceStyle: WidgetSurfaceStyle.borderless,
    chromeMode: WidgetChromeMode.minimal,
    shapeToken: 'puffyDiamond',
  ),
  PtiloMeWidgetPlacement(
    id: PtiloStatsWidgetIds.conversion,
    span: WidgetSpan.medium2x2,
    surfaceStyle: WidgetSurfaceStyle.tinted,
    chromeMode: WidgetChromeMode.minimal,
    shapeToken: 'oval',
  ),
  PtiloMeWidgetPlacement(
    id: PtiloStatsWidgetIds.luckyPick,
    span: WidgetSpan.wide2x1,
    surfaceStyle: WidgetSurfaceStyle.tinted,
    chromeMode: WidgetChromeMode.ambient,
    shapeToken: 'bun',
  ),
  PtiloMeWidgetPlacement(
    id: PtiloStatsWidgetIds.sourceMix,
    span: WidgetSpan.wide2x1,
    surfaceStyle: WidgetSurfaceStyle.borderless,
    chromeMode: WidgetChromeMode.minimal,
    shapeToken: 'cookie4Sided',
  ),
];

/// 发现页默认 4 列非对称 Bento 布局（5 枚均配互不重复的全局 M3E 形状令牌，全 Ambient 零冗杂顶栏）。
const List<PtiloMeWidgetPlacement> kDefaultDiscoverWidgetPlacements = [
  PtiloMeWidgetPlacement(
    id: PtiloDiscoverWidgetIds.hottest,
    span: WidgetSpan.medium2x2,
    surfaceStyle: WidgetSurfaceStyle.borderless,
    chromeMode: WidgetChromeMode.ambient,
    shapeToken: 'sunny',
  ),
  PtiloMeWidgetPlacement(
    id: PtiloDiscoverWidgetIds.hotTags,
    span: WidgetSpan.wide2x1,
    surfaceStyle: WidgetSurfaceStyle.tinted,
    chromeMode: WidgetChromeMode.ambient,
    shapeToken: 'gem',
  ),
  PtiloMeWidgetPlacement(
    id: PtiloDiscoverWidgetIds.latest,
    span: WidgetSpan.wide2x1,
    surfaceStyle: WidgetSurfaceStyle.tinted,
    chromeMode: WidgetChromeMode.ambient,
    shapeToken: 'softBurst',
  ),
  PtiloMeWidgetPlacement(
    id: PtiloDiscoverWidgetIds.monthly,
    span: WidgetSpan.medium2x2,
    surfaceStyle: WidgetSurfaceStyle.tinted,
    chromeMode: WidgetChromeMode.ambient,
    shapeToken: 'flower',
  ),
  PtiloMeWidgetPlacement(
    id: PtiloDiscoverWidgetIds.pixivision,
    span: WidgetSpan.medium2x2,
    surfaceStyle: WidgetSurfaceStyle.borderless,
    chromeMode: WidgetChromeMode.ambient,
    shapeToken: 'arch',
  ),
  PtiloMeWidgetPlacement(
    id: PtiloDiscoverWidgetIds.shaftRanks,
    span: WidgetSpan.full4x1,
    surfaceStyle: WidgetSurfaceStyle.tinted,
    chromeMode: WidgetChromeMode.ambient,
    shapeToken: 'clover8Leaf',
  ),
];

/// 动态页默认小组件布局（与发现页共用同一套 VenireWidgetBoard 完整编辑与持久化契约）。
const List<PtiloMeWidgetPlacement> kDefaultFollowingWidgetPlacements = [
  PtiloMeWidgetPlacement(
    id: PtiloFollowingWidgetIds.recommendedArtists,
    span: WidgetSpan.full4x1,
    surfaceStyle: WidgetSurfaceStyle.borderless,
    chromeMode: WidgetChromeMode.minimal,
    shapeToken: 'clover4Leaf',
  ),
];

/// 兼容旧名：直接复用 Venire 全项目共用的 [VenireWidgetPlacement]。
typedef PtiloMeWidgetPlacement = VenireWidgetPlacement;

/// 我的页面默认 4 列非对称 Bento 拼合（9 枚均配互不重复的全局 M3E 形状令牌，零重复视觉模板）。
const List<PtiloMeWidgetPlacement> kDefaultMeWidgetPlacements = [
  PtiloMeWidgetPlacement(
    id: PtiloMeWidgetIds.library,
    span: WidgetSpan.medium2x2,
    surfaceStyle: WidgetSurfaceStyle.borderless,
    chromeMode: WidgetChromeMode.ambient,
    shapeToken: 'heart',
  ),
  PtiloMeWidgetPlacement(
    id: PtiloMeWidgetIds.downloads,
    span: WidgetSpan.wide2x1,
    surfaceStyle: WidgetSurfaceStyle.tinted,
    chromeMode: WidgetChromeMode.ambient,
    shapeToken: 'pill',
  ),
  PtiloMeWidgetPlacement(
    id: PtiloMeWidgetIds.statistics,
    span: WidgetSpan.compact1x1,
    surfaceStyle: WidgetSurfaceStyle.expressiveShape,
    chromeMode: WidgetChromeMode.ambient,
    shapeToken: 'cookie9Sided',
  ),
  PtiloMeWidgetPlacement(
    id: PtiloMeWidgetIds.followingArtists,
    span: WidgetSpan.compact1x1,
    surfaceStyle: WidgetSurfaceStyle.expressiveShape,
    chromeMode: WidgetChromeMode.ambient,
    shapeToken: 'clover4Leaf',
  ),
  PtiloMeWidgetPlacement(
    id: PtiloMeWidgetIds.appearance,
    span: WidgetSpan.medium2x2,
    surfaceStyle: WidgetSurfaceStyle.tinted,
    chromeMode: WidgetChromeMode.ambient,
    shapeToken: 'puffy',
  ),
  PtiloMeWidgetPlacement(
    id: PtiloMeWidgetIds.cardStyle,
    span: WidgetSpan.wide2x1,
    surfaceStyle: WidgetSurfaceStyle.tinted,
    chromeMode: WidgetChromeMode.ambient,
    shapeToken: 'slanted',
  ),
  PtiloMeWidgetPlacement(
    id: PtiloMeWidgetIds.dockNav,
    span: WidgetSpan.wide2x1,
    surfaceStyle: WidgetSurfaceStyle.card,
    chromeMode: WidgetChromeMode.ambient,
    shapeToken: 'clamShell',
  ),
  PtiloMeWidgetPlacement(
    id: PtiloMeWidgetIds.systemQuick,
    span: WidgetSpan.wide2x1,
    surfaceStyle: WidgetSurfaceStyle.borderless,
    chromeMode: WidgetChromeMode.ambient,
    shapeToken: 'pentagon',
  ),
  PtiloMeWidgetPlacement(
    id: PtiloMeWidgetIds.quickReview,
    span: WidgetSpan.wide2x1,
    surfaceStyle: WidgetSurfaceStyle.tinted,
    chromeMode: WidgetChromeMode.ambient,
    shapeToken: 'fan',
  ),
];

/// 「搜索 (Search)」超级看板小组件标准 ID（对齐 CMP `PtiloSearchWidgetCatalog.kt`）。
abstract final class PtiloSearchWidgetIds {
  static const String searchBar = 'search_bar';
  static const String presetBar = 'search_preset_bar';
  static const String historyPinned = 'search_history_pinned';
  static const String favoriteTags = 'search_favorite_tags';
  static const String trendingTags = 'search_trending_tags';

  static const List<String> all = [
    searchBar,
    presetBar,
    historyPinned,
    favoriteTags,
    trendingTags,
  ];
}

/// 搜索超级看板默认布局（1:1 对齐 CMP `DEFAULT_SEARCH_WIDGET_PLACEMENTS`），与其他看板共用持久化契约。
const List<VenireWidgetPlacement> kDefaultSearchWidgetPlacements = [
  VenireWidgetPlacement(
    id: 'search_bar',
    span: WidgetSpan.expanded4x2,
    surfaceStyle: WidgetSurfaceStyle.tinted,
    chromeMode: WidgetChromeMode.ambient,
  ),
  VenireWidgetPlacement(
    id: 'search_preset_bar',
    span: WidgetSpan.wide2x1,
    surfaceStyle: WidgetSurfaceStyle.transparent,
    chromeMode: WidgetChromeMode.ambient,
  ),
  VenireWidgetPlacement(
    id: 'search_history_pinned',
    span: WidgetSpan.wide2x1,
    surfaceStyle: WidgetSurfaceStyle.tinted,
    chromeMode: WidgetChromeMode.minimal,
  ),
  VenireWidgetPlacement(
    id: 'search_favorite_tags',
    span: WidgetSpan.full4x1,
    surfaceStyle: WidgetSurfaceStyle.borderless,
    chromeMode: WidgetChromeMode.minimal,
  ),
  VenireWidgetPlacement(
    id: 'search_trending_tags',
    span: WidgetSpan.expanded4x2,
    surfaceStyle: WidgetSurfaceStyle.borderless,
    chromeMode: WidgetChromeMode.minimal,
  ),
];
