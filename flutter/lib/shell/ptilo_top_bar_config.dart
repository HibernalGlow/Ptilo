import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/shell/ptilo_site_archetype.dart';

/// 顶部功能区持久化键名。
const String kPtiloTopBarCustomizationKey = 'navigation.topBarCustomization';

/// 各页面上下文 ID（用于独立覆盖顶部功能区配置）。
abstract final class PtiloTopBarPageIds {
  static const String recommend = 'recommend';
  static const String discover = 'discover';
  static const String following = 'following';
  static const String search = 'search';
  static const String archiveHome = 'archiveHome';
  static const String archiveFollowing = 'archiveFollowing';
  static const String booruHome = 'booruHome';
  static const String quickReview = 'quickReview';
  static const String ranking = 'ranking';
  static const String library = 'library';
  static const String keep = 'keep';
  static const String watchLater = 'watchLater';
  static const String stats = 'stats';
  static const String downloads = 'downloads';
  static const String me = 'me';
  static const String settings = 'settings';
  static const String artist = 'artist';
  static const String telegram = 'telegram';
  static const String x = 'x';

  static const List<String> all = [
    recommend,
    discover,
    following,
    search,
    archiveHome,
    archiveFollowing,
    booruHome,
    quickReview,
    ranking,
    library,
    keep,
    watchLater,
    stats,
    downloads,
    me,
    settings,
    artist,
    telegram,
    x,
  ];

  /// 按站点原型解析外站首页上下文 ID：同类网站（Archive 一类 / Booru 一类）共享同一页配置。
  static String siteHomeForArchetype(PtiloSiteArchetype archetype) =>
      switch (archetype) {
        PtiloSiteArchetype.creatorArchive => archiveHome,
        PtiloSiteArchetype.booru => booruHome,
        PtiloSiteArchetype.comic => booruHome,
        PtiloSiteArchetype.messaging => telegram,
        PtiloSiteArchetype.social => x,
        PtiloSiteArchetype.pixiv => recommend,
      };

  static String labelOf(String pageId) => switch (pageId) {
    recommend => '推荐',
    discover => '发现',
    following => '关注动态',
    search => '搜索',
    archiveHome => '归档首页',
    archiveFollowing => '归档关注',
    booruHome => 'Booru 首页',
    quickReview => '快速回顾',
    ranking => '榜单',
    library => '收藏',
    keep => '本地留存',
    watchLater => '收件 · 稍后再看',
    stats => '数据中心',
    downloads => '下载中心',
    me => '我的',
    settings => '设置',
    artist => '画师主页',
    telegram => 'Telegram',
    x => 'X',
    _ => pageId,
  };
}

/// 顶栏右上角通用快捷动作 ID。
abstract final class PtiloTopBarActionIds {
  /// 工作区气泡虚位：当气泡摆位设为「嵌入顶部功能区」且存在活跃气泡时在此渲染。
  static const String bubble = 'bubble';
  static const String uiMode = 'uiMode';
  static const String search = 'search';
  static const String sync = 'sync';
  static const String settings = 'settings';
  static const String quickReview = 'quickReview';
  static const String refresh = 'refresh';
  static const String customize = 'customize';
  static const String resumeProgress = 'resumeProgress';
  static const String jumpPage = 'jumpPage';

  static const List<String> all = [
    bubble,
    uiMode,
    sync,
    settings,
    search,
    quickReview,
    refresh,
  ];
}

/// 分段 Tab 显示模式。
enum PtiloTopBarTabMode {
  /// 展开 Tab：所有项均显示图标 + 文字。
  expanded,

  /// 紧凑 Tab：所有项仅显示图标。
  compact,

  /// 仅选中展开：当前选中项显示图标 + 文字，未选中项仅显示图标。
  selectedOnly;

  String get label => switch (this) {
    expanded => '展开',
    compact => '紧凑',
    selectedOnly => '仅选中展开',
  };

  static PtiloTopBarTabMode fromWire(Object? raw) => switch (raw) {
    'expanded' => expanded,
    'compact' => compact,
    'selectedOnly' => selectedOnly,
    _ => compact,
  };
}

/// 连续按钮组中单个按钮的显示位置。
enum PtiloHeaderItemPlacement {
  /// 直接显示在连续按钮组中。
  visible,

  /// 收入尾部「更多 (···)」菜单中。
  overflow,

  /// 完全隐藏。
  hidden;

  String get label => switch (this) {
    visible => '显示',
    overflow => '更多',
    hidden => '隐藏',
  };

  static PtiloHeaderItemPlacement fromWire(Object? raw) => switch (raw) {
    'visible' => visible,
    'overflow' => overflow,
    'hidden' => hidden,
    _ => visible,
  };
}

/// 单个按钮项的排序与显示规则。
@immutable
class PtiloHeaderItemRule {
  const PtiloHeaderItemRule({
    required this.id,
    required this.placement,
    this.shaped = false,
  });

  final String id;
  final PtiloHeaderItemPlacement placement;
  final bool shaped;

  PtiloHeaderItemRule copyWith({
    String? id,
    PtiloHeaderItemPlacement? placement,
    bool? shaped,
  }) => PtiloHeaderItemRule(
    id: id ?? this.id,
    placement: placement ?? this.placement,
    shaped: shaped ?? this.shaped,
  );

  Map<String, Object?> toJson() => {
    'id': id,
    'placement': placement.name,
    'shaped': shaped,
  };

  factory PtiloHeaderItemRule.fromJson(Map<String, Object?> json) =>
      PtiloHeaderItemRule(
        id: (json['id'] as String?) ?? '',
        placement: PtiloHeaderItemPlacement.fromWire(json['placement']),
        shaped: json['shaped'] as bool? ?? false,
      );

  @override
  bool operator ==(Object other) =>
      other is PtiloHeaderItemRule &&
      other.id == id &&
      other.placement == placement &&
      other.shaped == shaped;

  @override
  int get hashCode => Object.hash(id, placement, shaped);
}

/// 单个作用域（全局默认或某页面独立覆盖）的顶部功能区完整配置。
@immutable
class PtiloTopBarZoneConfig {
  const PtiloTopBarZoneConfig({
    this.showSearchBox = false,
    this.mergeHeaderRows = true,
    this.tabDisplayMode = PtiloTopBarTabMode.compact,
    this.topBarActions = defaultTopBarActions,
    this.pageActions = const [],
  });

  /// 是否在右上角顶栏嵌入内联搜索框。
  final bool showSearchBox;

  /// 是否将下方 Tab 组与页面操作按钮组合并到同一行。
  final bool mergeHeaderRows;

  /// 下方分段 Tab 显示形态（展开 / 紧凑 / 仅选中展开）。
  final PtiloTopBarTabMode tabDisplayMode;

  /// 右上角顶栏连续按钮组的排序与显隐/更多分配。
  final List<PtiloHeaderItemRule> topBarActions;

  /// 当前页面下方连续按钮组的排序与显隐/更多分配。
  final List<PtiloHeaderItemRule> pageActions;

  static const List<PtiloHeaderItemRule> defaultTopBarActions = [
    PtiloHeaderItemRule(
      id: PtiloTopBarActionIds.bubble,
      placement: PtiloHeaderItemPlacement.visible,
    ),
    PtiloHeaderItemRule(
      id: PtiloTopBarActionIds.uiMode,
      placement: PtiloHeaderItemPlacement.visible,
    ),
    PtiloHeaderItemRule(
      id: PtiloTopBarActionIds.sync,
      placement: PtiloHeaderItemPlacement.visible,
    ),
    PtiloHeaderItemRule(
      id: PtiloTopBarActionIds.settings,
      placement: PtiloHeaderItemPlacement.visible,
    ),
    PtiloHeaderItemRule(
      id: PtiloTopBarActionIds.search,
      placement: PtiloHeaderItemPlacement.hidden,
    ),
    PtiloHeaderItemRule(
      id: PtiloTopBarActionIds.quickReview,
      placement: PtiloHeaderItemPlacement.hidden,
    ),
    PtiloHeaderItemRule(
      id: PtiloTopBarActionIds.refresh,
      placement: PtiloHeaderItemPlacement.hidden,
    ),
  ];

  static const PtiloTopBarZoneConfig globalDefault = PtiloTopBarZoneConfig();

  PtiloTopBarZoneConfig copyWith({
    bool? showSearchBox,
    bool? mergeHeaderRows,
    PtiloTopBarTabMode? tabDisplayMode,
    List<PtiloHeaderItemRule>? topBarActions,
    List<PtiloHeaderItemRule>? pageActions,
  }) => PtiloTopBarZoneConfig(
    showSearchBox: showSearchBox ?? this.showSearchBox,
    mergeHeaderRows: mergeHeaderRows ?? this.mergeHeaderRows,
    tabDisplayMode: tabDisplayMode ?? this.tabDisplayMode,
    topBarActions: topBarActions ?? this.topBarActions,
    pageActions: pageActions ?? this.pageActions,
  );

  Map<String, Object?> toJson() => {
    'showSearchBox': showSearchBox,
    'mergeHeaderRows': mergeHeaderRows,
    'tabDisplayMode': tabDisplayMode.name,
    'topBarActions': [for (final r in topBarActions) r.toJson()],
    'pageActions': [for (final r in pageActions) r.toJson()],
  };

  factory PtiloTopBarZoneConfig.fromJson(Map<String, Object?> json) {
    List<PtiloHeaderItemRule> parseRules(
      Object? raw,
      List<PtiloHeaderItemRule> fallback,
    ) {
      if (raw is! List) return fallback;
      final out = <PtiloHeaderItemRule>[];
      final seen = <String>{};
      for (final item in raw.whereType<Map>()) {
        final rule = PtiloHeaderItemRule.fromJson(
          item.cast<String, Object?>(),
        );
        if (rule.id.isNotEmpty && seen.add(rule.id)) {
          out.add(rule);
        }
      }
      return out.isEmpty ? fallback : out;
    }

    return PtiloTopBarZoneConfig(
      showSearchBox: json['showSearchBox'] as bool? ?? false,
      mergeHeaderRows: json['mergeHeaderRows'] as bool? ?? true,
      tabDisplayMode: PtiloTopBarTabMode.fromWire(json['tabDisplayMode']),
      topBarActions: parseRules(json['topBarActions'], defaultTopBarActions),
      pageActions: parseRules(json['pageActions'], const []),
    );
  }

  /// 将配置规则与当前页面实际可用按钮列表对齐，保证新增按钮不会丢失、无效按钮自动剔除。
  List<PtiloHeaderItemRule> normalizedRules({
    required List<PtiloHeaderItemRule> configured,
    required List<({String id, PtiloHeaderItemPlacement defaultPlacement})>
    available,
  }) {
    final byId = {for (final r in configured) r.id: r};
    final validIds = {for (final a in available) a.id};
    final result = <PtiloHeaderItemRule>[];
    final seen = <String>{};
    for (final rule in configured) {
      if (validIds.contains(rule.id) && seen.add(rule.id)) {
        result.add(rule);
      }
    }
    for (final item in available) {
      if (seen.add(item.id)) {
        result.add(
          byId[item.id] ??
              PtiloHeaderItemRule(
                id: item.id,
                placement: item.defaultPlacement,
              ),
        );
      }
    }
    return result;
  }

  @override
  bool operator ==(Object other) =>
      other is PtiloTopBarZoneConfig &&
      other.showSearchBox == showSearchBox &&
      other.mergeHeaderRows == mergeHeaderRows &&
      other.tabDisplayMode == tabDisplayMode &&
      listEquals(other.topBarActions, topBarActions) &&
      listEquals(other.pageActions, pageActions);

  @override
  int get hashCode => Object.hash(
    showSearchBox,
    mergeHeaderRows,
    tabDisplayMode,
    Object.hashAll(topBarActions),
    Object.hashAll(pageActions),
  );
}

/// 顶部功能区全局默认 + 按页面上下文覆盖配置。
@immutable
class PtiloTopBarCustomization {
  const PtiloTopBarCustomization({
    this.defaultConfig = PtiloTopBarZoneConfig.globalDefault,
    this.pageOverrides = const {},
  });

  final PtiloTopBarZoneConfig defaultConfig;
  final Map<String, PtiloTopBarZoneConfig> pageOverrides;

  static const PtiloTopBarCustomization empty = PtiloTopBarCustomization();

  bool hasOverride(String pageId) => pageOverrides.containsKey(pageId);

  /// 按上下文解析页面生效配置：存在该页面独立覆盖则使用覆盖，否则继承全局默认。
  PtiloTopBarZoneConfig resolveForPage(String pageId) =>
      pageOverrides[pageId] ?? defaultConfig;

  PtiloTopBarCustomization withDefault(PtiloTopBarZoneConfig next) =>
      PtiloTopBarCustomization(
        defaultConfig: next,
        pageOverrides: pageOverrides,
      );

  PtiloTopBarCustomization withPageOverride(
    String pageId,
    PtiloTopBarZoneConfig next,
  ) => PtiloTopBarCustomization(
    defaultConfig: defaultConfig,
    pageOverrides: {...pageOverrides, pageId: next},
  );

  PtiloTopBarCustomization clearPageOverride(String pageId) {
    if (!pageOverrides.containsKey(pageId)) return this;
    final next = Map<String, PtiloTopBarZoneConfig>.of(pageOverrides)
      ..remove(pageId);
    return PtiloTopBarCustomization(
      defaultConfig: defaultConfig,
      pageOverrides: next,
    );
  }

  Map<String, Object?> toJson() => {
    'version': 1,
    'default': defaultConfig.toJson(),
    'pages': {
      for (final entry in pageOverrides.entries)
        entry.key: entry.value.toJson(),
    },
  };

  factory PtiloTopBarCustomization.fromJson(Map<String, Object?> json) {
    final defaultRaw = json['default'];
    final defaultConfig = defaultRaw is Map
        ? PtiloTopBarZoneConfig.fromJson(defaultRaw.cast<String, Object?>())
        : PtiloTopBarZoneConfig.globalDefault;
    final pagesRaw = json['pages'];
    final overrides = <String, PtiloTopBarZoneConfig>{};
    if (pagesRaw is Map) {
      for (final entry in pagesRaw.entries) {
        final key = entry.key.toString();
        final value = entry.value;
        if (key.isNotEmpty && value is Map) {
          overrides[key] = PtiloTopBarZoneConfig.fromJson(
            value.cast<String, Object?>(),
          );
        }
      }
    }
    return PtiloTopBarCustomization(
      defaultConfig: defaultConfig,
      pageOverrides: overrides,
    );
  }
}

/// 从 [PtiloSettingsStore] 读取顶部功能区自定义配置。
PtiloTopBarCustomization loadPtiloTopBarCustomization(
  PtiloSettingsStore? store,
) {
  if (store == null) return PtiloTopBarCustomization.empty;
  final raw = store.stringValue(kPtiloTopBarCustomizationKey, '').trim();
  if (raw.isEmpty) return PtiloTopBarCustomization.empty;
  try {
    final decoded = jsonDecode(raw);
    if (decoded is Map) {
      return PtiloTopBarCustomization.fromJson(
        decoded.cast<String, Object?>(),
      );
    }
  } catch (_) {}
  return PtiloTopBarCustomization.empty;
}

/// 将顶部功能区自定义配置持久化至 [PtiloSettingsStore]。
Future<void> savePtiloTopBarCustomization(
  PtiloSettingsStore store,
  PtiloTopBarCustomization customization,
) => store.setValue(
  kPtiloTopBarCustomizationKey,
  jsonEncode(customization.toJson()),
);
