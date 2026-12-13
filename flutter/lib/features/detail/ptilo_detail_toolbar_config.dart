import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_presentation.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

/// 作品详情页布局与工具区持久化键名。
const String kPtiloDetailCustomizationKey = 'detail.toolbarCustomization';

/// 作品详情页所处的页面/工作区上下文 ID（用于按场景独立覆盖配置）。
abstract final class PtiloDetailContextIds {
  static const String recommend = 'recommend';
  static const String following = 'following';
  static const String quickReview = 'quickReview';
  static const String artist = 'artist';
  static const String discover = 'discover';
  static const String search = 'search';
  static const String ranking = 'ranking';
  static const String library = 'library';
  static const String other = 'other';

  static const List<String> all = [
    recommend,
    following,
    quickReview,
    artist,
    discover,
    search,
    ranking,
    library,
  ];

  static String labelOf(String contextId) => switch (contextId) {
    recommend => '推荐',
    following => '动态',
    quickReview => '快速回顾',
    artist => '画师页',
    discover => '发现',
    search => '搜索',
    ranking => '榜单',
    library => '收藏',
    _ => '其他页面',
  };

  static String fromMainTab(PtiloTab tab) => switch (tab) {
    PtiloTab.recommend => recommend,
    PtiloTab.discover => discover,
    PtiloTab.following => following,
    PtiloTab.quickReview => quickReview,
    PtiloTab.search => search,
    PtiloTab.ranking => ranking,
    PtiloTab.library || PtiloTab.keep || PtiloTab.watchLater => library,
    _ => other,
  };

  static String fromBubble(WorkspaceBubbleItem item) {
    if (item.kind == WorkspaceBubbleKind.artist) return artist;
    if (item.kind == WorkspaceBubbleKind.custom &&
        item.customKind == 'search_query') {
      return search;
    }
    if (item.kind == WorkspaceBubbleKind.specialPanel) {
      return switch (item.specialPanelKind) {
        SpecialPanelKind.quickReview => quickReview,
        SpecialPanelKind.search || SpecialPanelKind.localRanking => search,
        SpecialPanelKind.recommendedArtists => following,
        _ => other,
      };
    }
    return other;
  }
}

/// 作品详情页窗口/模式控制工具条的可自定义动作 ID
/// （不干涉原第一行「作者·推荐 / 阅读 / 更多」胶囊）。
abstract final class PtiloDetailToolbarActionIds {
  static const String pin = 'pin';
  static const String bubble = 'bubble';
  static const String layout = 'layout';
  static const String danmaku = 'danmaku';
  static const String close = 'close';
  static const String customize = 'customize';

  static const List<String> all = [
    pin,
    bubble,
    layout,
    danmaku,
    close,
    customize,
  ];

  static String labelOf(String id) => switch (id) {
    pin => '固定 / 悬浮',
    bubble => '转为悬浮气泡',
    layout => '展开方式',
    danmaku => '画布弹幕',
    close => '关闭详情',
    customize => '自定义工具区',
    _ => id,
  };
}

enum PtiloDetailTabsMode { inline, hover, belowImage, module }

/// 详情多标签的外观：封面/标题组合与密度。
enum PtiloDetailTabsStyle { standard, compact, coverOnly, labelOnly }

/// 图片详情页可自定义排序的 Bento 模块 ID。
abstract final class PtiloDetailModuleIds {
  static const String tabs = 'tabs';
  static const String identity = 'identity';
  static const String tags = 'tags';
  static const String comments = 'comments';
  static const String artistMore = 'artistMore';
  static const String related = 'related';
  static const String stats = 'stats';

  static const List<String> defaultOrder = [
    identity,
    tags,
    comments,
    artistMore,
    related,
    stats,
  ];

  static const withTabs = [tabs, ...defaultOrder];

  static String labelOf(String id) => switch (id) {
    identity => '标题与作者操作',
    tags => '作品标签',
    comments => '作品评论',
    artistMore => '画师更多作品',
    related => '相关推荐',
    stats => '统计、简介与原网址',
    _ => id,
  };

  static String subtitleOf(String id) => switch (id) {
    identity => '标题、画师关注、收藏、下载与翻译按钮',
    tags => '标签搜索、收藏/屏蔽与多选批处理',
    comments => '作品评论预览与全部评论入口',
    artistMore => '同画师其他作品与相关画师推荐',
    related => '相似作品推荐与专注瀑布流',
    stats => '收藏/浏览/页数/分辨率/作品 ID 复制与原网址跳转',
    _ => '',
  };
}

/// 单个作用域（全局默认或某上下文独立覆盖）的作品详情页完整配置。
@immutable
class PtiloDetailZoneConfig {
  const PtiloDetailZoneConfig({
    this.presentationStyle = PtiloDetailPresentationStyle.sidePanel,
    this.sidebarSide = PtiloDetailSidebarSide.right,
    this.sidebarPinned = true,
    this.sidebarWidth = 420.0,
    this.autoAdaptForNarrowWidth = true,
    this.narrowWidthFallbackStyle = PtiloDetailPresentationStyle.floatingCenter,
    this.compactButtons = false,
    this.showDragHandle = true,
    this.showDragOut = false,
    this.toolbarActions = defaultToolbarActions,
    this.tabsMode = PtiloDetailTabsMode.inline,
    this.tabsStyle = PtiloDetailTabsStyle.standard,
    this.tabsMaxWidth = defaultTabsMaxWidth,
    this.moduleOrder = PtiloDetailModuleIds.defaultOrder,
  });

  static const double defaultTabsMaxWidth = 176;
  static const double minTabsMaxWidth = 120;
  static const double maxTabsMaxWidth = 280;

  final PtiloDetailPresentationStyle presentationStyle;
  final PtiloDetailSidebarSide sidebarSide;
  final bool sidebarPinned;
  final double sidebarWidth;
  final bool autoAdaptForNarrowWidth;
  final PtiloDetailPresentationStyle narrowWidthFallbackStyle;
  final bool compactButtons;
  final bool showDragHandle;
  final bool showDragOut;
  final List<PtiloHeaderItemRule> toolbarActions;
  final List<String> moduleOrder;
  final PtiloDetailTabsMode tabsMode;
  final PtiloDetailTabsStyle tabsStyle;
  final double tabsMaxWidth;

  /// 标签最大宽度（限制在 [minTabsMaxWidth]–[maxTabsMaxWidth]）。
  double get effectiveTabsMaxWidth =>
      tabsMaxWidth.clamp(minTabsMaxWidth, maxTabsMaxWidth).toDouble();

  static const List<PtiloHeaderItemRule> defaultToolbarActions = [
    PtiloHeaderItemRule(
      id: PtiloDetailToolbarActionIds.pin,
      placement: PtiloHeaderItemPlacement.visible,
    ),
    PtiloHeaderItemRule(
      id: PtiloDetailToolbarActionIds.bubble,
      placement: PtiloHeaderItemPlacement.visible,
    ),
    PtiloHeaderItemRule(
      id: PtiloDetailToolbarActionIds.layout,
      placement: PtiloHeaderItemPlacement.visible,
    ),
    PtiloHeaderItemRule(
      id: PtiloDetailToolbarActionIds.danmaku,
      placement: PtiloHeaderItemPlacement.overflow,
    ),
    PtiloHeaderItemRule(
      id: PtiloDetailToolbarActionIds.close,
      placement: PtiloHeaderItemPlacement.overflow,
    ),
    PtiloHeaderItemRule(
      id: PtiloDetailToolbarActionIds.customize,
      placement: PtiloHeaderItemPlacement.overflow,
    ),
  ];

  static const PtiloDetailZoneConfig globalDefault = PtiloDetailZoneConfig();

  String get legacyPresentationWire => switch (presentationStyle) {
    PtiloDetailPresentationStyle.floatingCenter => 'floating_center',
    PtiloDetailPresentationStyle.domeSheet => 'dome_expand',
    PtiloDetailPresentationStyle.sidePanel =>
      sidebarSide == PtiloDetailSidebarSide.left
          ? 'docked_left'
          : 'docked_right',
  };

  PtiloDetailZoneConfig copyWith({
    PtiloDetailPresentationStyle? presentationStyle,
    PtiloDetailSidebarSide? sidebarSide,
    bool? sidebarPinned,
    double? sidebarWidth,
    bool? autoAdaptForNarrowWidth,
    PtiloDetailPresentationStyle? narrowWidthFallbackStyle,
    bool? compactButtons,
    bool? showDragHandle,
    bool? showDragOut,
    List<PtiloHeaderItemRule>? toolbarActions,
    List<String>? moduleOrder,
    PtiloDetailTabsMode? tabsMode,
    PtiloDetailTabsStyle? tabsStyle,
    double? tabsMaxWidth,
  }) => PtiloDetailZoneConfig(
    presentationStyle: presentationStyle ?? this.presentationStyle,
    sidebarSide: sidebarSide ?? this.sidebarSide,
    sidebarPinned: sidebarPinned ?? this.sidebarPinned,
    sidebarWidth: (sidebarWidth ?? this.sidebarWidth).clamp(280.0, 820.0),
    autoAdaptForNarrowWidth:
        autoAdaptForNarrowWidth ?? this.autoAdaptForNarrowWidth,
    narrowWidthFallbackStyle:
        narrowWidthFallbackStyle ?? this.narrowWidthFallbackStyle,
    compactButtons: compactButtons ?? this.compactButtons,
    showDragHandle: showDragHandle ?? this.showDragHandle,
    showDragOut: showDragOut ?? this.showDragOut,
    toolbarActions: toolbarActions ?? this.toolbarActions,
    moduleOrder: moduleOrder ?? this.moduleOrder,
    tabsMode: tabsMode ?? this.tabsMode,
    tabsStyle: tabsStyle ?? this.tabsStyle,
    tabsMaxWidth: (tabsMaxWidth ?? this.tabsMaxWidth)
        .clamp(minTabsMaxWidth, maxTabsMaxWidth)
        .toDouble(),
  );

  // Keep the saved slot even while the tab row is outside the module editor.
  PtiloDetailZoneConfig reorderModules(List<String> order) {
    final slot = moduleOrder.indexOf(PtiloDetailModuleIds.tabs);
    if (tabsMode == PtiloDetailTabsMode.module || slot < 0) {
      return copyWith(moduleOrder: order);
    }
    final next = List.of(order)
      ..insert(slot.clamp(0, order.length), PtiloDetailModuleIds.tabs);
    return copyWith(moduleOrder: next);
  }

  /// 规范化模块顺序：过滤无效/重复项并补全所有默认模块。
  List<String> normalizedModuleOrder({List<String>? availableIds}) {
    availableIds ??= tabsMode == PtiloDetailTabsMode.module
        ? PtiloDetailModuleIds.withTabs
        : PtiloDetailModuleIds.defaultOrder;
    final valid = availableIds.toSet();
    final out = <String>[];
    final seen = <String>{};
    for (final id in moduleOrder) {
      if (valid.contains(id) && seen.add(id)) {
        out.add(id);
      }
    }
    if (valid.contains(PtiloDetailModuleIds.tabs) &&
        seen.add(PtiloDetailModuleIds.tabs)) {
      out.insert(0, PtiloDetailModuleIds.tabs);
    }
    for (final id in availableIds) {
      if (seen.add(id)) {
        out.add(id);
      }
    }
    return out;
  }

  List<PtiloHeaderItemRule> normalizedToolbarRules({
    List<String> availableIds = PtiloDetailToolbarActionIds.all,
  }) {
    final defaultById = {for (final r in defaultToolbarActions) r.id: r};
    final valid = availableIds.toSet();
    final out = <PtiloHeaderItemRule>[];
    final seen = <String>{};
    for (final r in toolbarActions) {
      if (valid.contains(r.id) && seen.add(r.id)) {
        out.add(r);
      }
    }
    for (final id in availableIds) {
      if (seen.add(id)) {
        out.add(
          defaultById[id] ??
              PtiloHeaderItemRule(
                id: id,
                placement: PtiloHeaderItemPlacement.overflow,
              ),
        );
      }
    }
    return out;
  }

  Map<String, Object?> toJson() => {
    'presentationStyle': presentationStyle.name,
    'sidebarSide': sidebarSide.name,
    'sidebarPinned': sidebarPinned,
    'sidebarWidth': sidebarWidth.round(),
    'autoAdaptForNarrowWidth': autoAdaptForNarrowWidth,
    'narrowWidthFallbackStyle': narrowWidthFallbackStyle.name,
    'compactButtons': compactButtons,
    'showDragHandle': showDragHandle,
    'showDragOut': showDragOut,
    'toolbarActions': [for (final r in toolbarActions) r.toJson()],
    'tabsMode': tabsMode.name,
    'tabsStyle': tabsStyle.name,
    'tabsMaxWidth': effectiveTabsMaxWidth.round(),
    'moduleOrder': normalizedModuleOrder(
      availableIds: moduleOrder.contains(PtiloDetailModuleIds.tabs)
          ? PtiloDetailModuleIds.withTabs
          : null,
    ),
  };

  factory PtiloDetailZoneConfig.fromJson(Map<String, Object?> json) {
    final style = switch (json['presentationStyle']) {
      'floatingCenter' ||
      'floating_center' => PtiloDetailPresentationStyle.floatingCenter,
      'domeSheet' || 'dome_expand' => PtiloDetailPresentationStyle.domeSheet,
      _ => PtiloDetailPresentationStyle.sidePanel,
    };
    final side = switch (json['sidebarSide']) {
      'left' => PtiloDetailSidebarSide.left,
      _ => PtiloDetailSidebarSide.right,
    };
    final fallbackStyle = switch (json['narrowWidthFallbackStyle']) {
      'domeSheet' || 'dome_expand' => PtiloDetailPresentationStyle.domeSheet,
      _ => PtiloDetailPresentationStyle.floatingCenter,
    };
    final rawWidth = json['sidebarWidth'];
    final width = switch (rawWidth) {
      num n => n.toDouble().clamp(280.0, 820.0),
      _ => 420.0,
    };
    List<PtiloHeaderItemRule> rules = defaultToolbarActions;
    final rawRules = json['toolbarActions'];
    if (rawRules is List) {
      final parsed = <PtiloHeaderItemRule>[];
      final seen = <String>{};
      for (final item in rawRules.whereType<Map>()) {
        final rule = PtiloHeaderItemRule.fromJson(item.cast<String, Object?>());
        if (rule.id.isNotEmpty && seen.add(rule.id)) {
          parsed.add(rule);
        }
      }
      if (parsed.isNotEmpty) rules = parsed;
    }
    List<String> moduleOrder = PtiloDetailModuleIds.defaultOrder;
    final rawOrder = json['moduleOrder'];
    if (rawOrder is List) {
      final valid = PtiloDetailModuleIds.withTabs.toSet();
      final parsedOrder = <String>[];
      final seenOrder = <String>{};
      for (final item in rawOrder.whereType<String>()) {
        if (valid.contains(item) && seenOrder.add(item)) {
          parsedOrder.add(item);
        }
      }
      for (final id in PtiloDetailModuleIds.defaultOrder) {
        if (seenOrder.add(id)) parsedOrder.add(id);
      }
      if (parsedOrder.isNotEmpty) moduleOrder = parsedOrder;
    }
    return PtiloDetailZoneConfig(
      presentationStyle: style,
      sidebarSide: side,
      sidebarPinned: json['sidebarPinned'] as bool? ?? true,
      sidebarWidth: width,
      autoAdaptForNarrowWidth: json['autoAdaptForNarrowWidth'] as bool? ?? true,
      narrowWidthFallbackStyle: fallbackStyle,
      compactButtons: json['compactButtons'] as bool? ?? false,
      showDragHandle: json['showDragHandle'] as bool? ?? true,
      showDragOut: json['showDragOut'] as bool? ?? false,
      toolbarActions: rules,
      tabsMode:
          PtiloDetailTabsMode.values
              .where((mode) => mode.name == json['tabsMode'])
              .firstOrNull ??
          PtiloDetailTabsMode.inline,
      tabsStyle:
          PtiloDetailTabsStyle.values
              .where((style) => style.name == json['tabsStyle'])
              .firstOrNull ??
          PtiloDetailTabsStyle.standard,
      tabsMaxWidth: switch (json['tabsMaxWidth']) {
        num n =>
          n.toDouble().clamp(minTabsMaxWidth, maxTabsMaxWidth).toDouble(),
        _ => defaultTabsMaxWidth,
      },
      moduleOrder: moduleOrder,
    );
  }

  /// 从旧版零散设置键迁移构建默认配置。
  factory PtiloDetailZoneConfig.fromLegacyStore(PtiloSettingsStore? store) {
    if (store == null) return globalDefault;
    final rawStyle = store.stringValue(
      'cards.detailPresentationStyle',
      store.stringValue('appearance.detailPresentation', ''),
    );
    final style = switch (rawStyle) {
      'floating_center' => PtiloDetailPresentationStyle.floatingCenter,
      'dome_expand' => PtiloDetailPresentationStyle.domeSheet,
      _ => PtiloDetailPresentationStyle.sidePanel,
    };
    final side =
        (store.stringValue(
                  'cards.detailSidebarSide',
                  store.stringValue('appearance.detailSidebarSide', 'right'),
                ) ==
                'left' ||
            rawStyle == 'docked_left')
        ? PtiloDetailSidebarSide.left
        : PtiloDetailSidebarSide.right;
    final pinned = store.boolValue(
      'cards.detailSidebarPinned',
      store.boolValue('appearance.detailSidebarPinned', true),
    );
    final width = store
        .doubleValue(
          'cards.detailSidebarWidthDp',
          store.doubleValue('detail.sidebarWidth', 420.0),
        )
        .clamp(280.0, 820.0);
    final autoAdapt = store.boolValue(
      'cards.detailAutoAdaptNarrowWidth',
      store.boolValue('detail.autoAdaptForNarrowWidth', true),
    );
    final fallbackStyle = switch (store.stringValue(
      'cards.detailNarrowWidthFallbackStyle',
      store.stringValue('detail.narrowWidthFallbackStyle', 'floating_center'),
    )) {
      'domeSheet' || 'dome_expand' => PtiloDetailPresentationStyle.domeSheet,
      _ => PtiloDetailPresentationStyle.floatingCenter,
    };
    final compact = store.boolValue('cards.detailOverlayCompactButtons', false);
    final showBubble = store.boolValue('cards.detailShowBubbleButton', true);
    final showStyle = store.boolValue('cards.detailShowStyleButton', true);
    final hideClose = store.boolValue('cards.detailHideTopCloseButton', false);

    final rules = [
      for (final r in defaultToolbarActions)
        switch (r.id) {
          PtiloDetailToolbarActionIds.bubble => r.copyWith(
            placement: showBubble
                ? PtiloHeaderItemPlacement.visible
                : PtiloHeaderItemPlacement.overflow,
          ),
          PtiloDetailToolbarActionIds.layout => r.copyWith(
            placement: showStyle
                ? PtiloHeaderItemPlacement.visible
                : PtiloHeaderItemPlacement.overflow,
          ),
          PtiloDetailToolbarActionIds.close => r.copyWith(
            placement: hideClose
                ? PtiloHeaderItemPlacement.overflow
                : r.placement,
          ),
          _ => r,
        },
    ];
    return PtiloDetailZoneConfig(
      presentationStyle: style,
      sidebarSide: side,
      sidebarPinned: pinned,
      sidebarWidth: width,
      autoAdaptForNarrowWidth: autoAdapt,
      narrowWidthFallbackStyle: fallbackStyle,
      compactButtons: compact,
      toolbarActions: rules,
    );
  }

  @override
  bool operator ==(Object other) =>
      other is PtiloDetailZoneConfig &&
      other.presentationStyle == presentationStyle &&
      other.sidebarSide == sidebarSide &&
      other.sidebarPinned == sidebarPinned &&
      other.sidebarWidth == sidebarWidth &&
      other.autoAdaptForNarrowWidth == autoAdaptForNarrowWidth &&
      other.narrowWidthFallbackStyle == narrowWidthFallbackStyle &&
      other.compactButtons == compactButtons &&
      other.showDragHandle == showDragHandle &&
      other.showDragOut == showDragOut &&
      other.tabsMode == tabsMode &&
      other.tabsStyle == tabsStyle &&
      other.tabsMaxWidth == tabsMaxWidth &&
      listEquals(other.toolbarActions, toolbarActions) &&
      listEquals(other.moduleOrder, moduleOrder);

  @override
  int get hashCode => Object.hash(
    presentationStyle,
    sidebarSide,
    sidebarPinned,
    sidebarWidth,
    autoAdaptForNarrowWidth,
    narrowWidthFallbackStyle,
    compactButtons,
    showDragHandle,
    showDragOut,
    tabsMode,
    tabsStyle,
    tabsMaxWidth,
    Object.hashAll(toolbarActions),
    Object.hashAll(moduleOrder),
  );
}

/// 作品详情页全局默认 + 按上下文覆盖配置。
@immutable
class PtiloDetailCustomization {
  const PtiloDetailCustomization({
    this.defaultConfig = PtiloDetailZoneConfig.globalDefault,
    this.contextOverrides = const {},
  });

  final PtiloDetailZoneConfig defaultConfig;
  final Map<String, PtiloDetailZoneConfig> contextOverrides;

  static const PtiloDetailCustomization empty = PtiloDetailCustomization();

  bool hasOverride(String contextId) => contextOverrides.containsKey(contextId);

  PtiloDetailZoneConfig resolveForContext(String contextId) =>
      contextOverrides[contextId] ?? defaultConfig;

  PtiloDetailCustomization withDefault(PtiloDetailZoneConfig next) =>
      PtiloDetailCustomization(
        defaultConfig: next,
        contextOverrides: contextOverrides,
      );

  PtiloDetailCustomization withContextOverride(
    String contextId,
    PtiloDetailZoneConfig next,
  ) => PtiloDetailCustomization(
    defaultConfig: defaultConfig,
    contextOverrides: {...contextOverrides, contextId: next},
  );

  PtiloDetailCustomization clearContextOverride(String contextId) {
    if (!contextOverrides.containsKey(contextId)) return this;
    final next = Map<String, PtiloDetailZoneConfig>.of(contextOverrides)
      ..remove(contextId);
    return PtiloDetailCustomization(
      defaultConfig: defaultConfig,
      contextOverrides: next,
    );
  }

  /// 若当前上下文已启用独立覆盖，则写回该上下文；否则更新全局默认。
  PtiloDetailCustomization updateEffectiveForContext(
    String contextId,
    PtiloDetailZoneConfig Function(PtiloDetailZoneConfig current) transform,
  ) {
    if (hasOverride(contextId)) {
      return withContextOverride(
        contextId,
        transform(contextOverrides[contextId]!),
      );
    }
    return withDefault(transform(defaultConfig));
  }

  Map<String, Object?> toJson() => {
    'version': 1,
    'default': defaultConfig.toJson(),
    'contexts': {
      for (final entry in contextOverrides.entries)
        entry.key: entry.value.toJson(),
    },
  };

  factory PtiloDetailCustomization.fromJson(Map<String, Object?> json) {
    final defaultRaw = json['default'];
    final defaultConfig = defaultRaw is Map
        ? PtiloDetailZoneConfig.fromJson(defaultRaw.cast<String, Object?>())
        : PtiloDetailZoneConfig.globalDefault;
    final contextsRaw = json['contexts'];
    final overrides = <String, PtiloDetailZoneConfig>{};
    if (contextsRaw is Map) {
      for (final entry in contextsRaw.entries) {
        final key = entry.key.toString();
        final value = entry.value;
        if (key.isNotEmpty && value is Map) {
          overrides[key] = PtiloDetailZoneConfig.fromJson(
            value.cast<String, Object?>(),
          );
        }
      }
    }
    return PtiloDetailCustomization(
      defaultConfig: defaultConfig,
      contextOverrides: overrides,
    );
  }
}

/// 从 [PtiloSettingsStore] 读取作品详情页自定义配置（兼容旧版零散键迁移）。
PtiloDetailCustomization loadPtiloDetailCustomization(
  PtiloSettingsStore? store,
) {
  if (store == null) return PtiloDetailCustomization.empty;
  final raw = store.stringValue(kPtiloDetailCustomizationKey, '').trim();
  if (raw.isEmpty) {
    return PtiloDetailCustomization(
      defaultConfig: PtiloDetailZoneConfig.fromLegacyStore(store),
    );
  }
  try {
    final decoded = jsonDecode(raw);
    if (decoded is Map) {
      return PtiloDetailCustomization.fromJson(decoded.cast<String, Object?>());
    }
  } catch (_) {}
  return PtiloDetailCustomization(
    defaultConfig: PtiloDetailZoneConfig.fromLegacyStore(store),
  );
}

/// 持久化作品详情页自定义配置，并同步全局默认到旧版键位保证兼容。
Future<bool> savePtiloDetailCustomization(
  PtiloSettingsStore store,
  PtiloDetailCustomization customization, {
  bool optimistic = true,
}) {
  final def = customization.defaultConfig;
  return store.setValues({
    kPtiloDetailCustomizationKey: jsonEncode(customization.toJson()),
    'cards.detailPresentationStyle': def.legacyPresentationWire,
    'cards.detailSidebarSide': def.sidebarSide.name,
    'cards.detailSidebarPinned': def.sidebarPinned,
    'cards.detailSidebarWidthDp': def.sidebarWidth.round(),
    'cards.detailAutoAdaptNarrowWidth': def.autoAdaptForNarrowWidth,
    'cards.detailNarrowWidthFallbackStyle': def.narrowWidthFallbackStyle.name,
    'detail.sidebarWidth': def.sidebarWidth.round(),
  }, optimistic: optimistic);
}
