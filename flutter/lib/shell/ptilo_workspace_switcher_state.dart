import '../workspace/ptilo_site_protocol.dart';

import 'dart:developer' as developer;

import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';

import 'package:ptilo_flutter/shell/ptilo_site_archetype.dart';

/// CMP 原版 `FeatureId` 完整枚举常量（与 `vendor/ptilo` Kotlin & Rust `workspace_registry.rs` 1:1 对齐）。
abstract final class PtiloWorkspaceFeatureIds {
  static const gallery = 'GALLERY';
  static const detail = 'DETAIL';
  static const search = 'SEARCH';
  static const tagExplorer = 'TAG_EXPLORER';
  static const collection = 'COLLECTION';
  static const download = 'DOWNLOAD';
  static const history = 'HISTORY';
  static const pixivFollowing = 'PIXIV_FOLLOWING';
  static const pixivRanking = 'PIXIV_RANKING';
  static const pixivNovel = 'PIXIV_NOVEL';
  static const booruSiteManager = 'BOORU_SITE_MANAGER';
  static const booruPools = 'BOORU_POOLS';

  static const List<String> all = [
    gallery,
    detail,
    search,
    tagExplorer,
    collection,
    download,
    history,
    pixivFollowing,
    pixivRanking,
    pixivNovel,
    booruSiteManager,
    booruPools,
  ];

  static const List<String> defaultCustom = [
    gallery,
    detail,
    search,
    collection,
    download,
    history,
  ];

  static String labelOf(String id) => switch (id) {
    gallery => '图库浏览',
    detail => '作品详情',
    search => '搜索',
    tagExplorer => '标签探索',
    collection => '收藏与留存',
    download => '下载中心',
    history => '浏览历史',
    pixivFollowing => '画师关注',
    pixivRanking => 'Pixiv 榜单',
    pixivNovel => '轻小说',
    booruSiteManager => 'Booru 站点管理',
    booruPools => 'Booru 图集池',
    _ => id,
  };
}

/// CMP 原版 `SourceScope` 枚举（`SINGLE` / `MULTIPLE` / `ALL_ENABLED`）。
abstract final class PtiloWorkspaceGalleryScopes {
  static const single = 'SINGLE';
  static const multiple = 'MULTIPLE';
  static const allEnabled = 'ALL_ENABLED';

  static const List<String> all = [single, multiple, allEnabled];

  static String labelOf(String scope) => switch (scope.toUpperCase()) {
    single => '单图源（Single）',
    multiple => '多图源（Multiple）',
    _ => '全部已启用（AllEnabled）',
  };
}

/// Immutable Dart view model mirroring Rust `workspace_registry::WorkspaceDefinition`
/// (1:1 with CMP `org.ptilo.core.domain.workspace.WorkspaceDefinition`).
@immutable
final class PtiloWorkspaceDef {
  const PtiloWorkspaceDef({
    required this.id,
    required this.name,
    this.icon = 'PT',
    this.subtitle = '',
    this.providers = const [],
    this.features = const [],
    this.visibleTabNames = const [],
    this.homeTabName = 'RECOMMEND',
    this.defaultGalleryScope = PtiloWorkspaceGalleryScopes.allEnabled,
    this.defaultSearchInstanceId,
    this.accentColorArgb = 0,
    this.builtIn = false,
    this.pinned = false,
    this.lastUsedAt = 0,
  });

  final String id;
  final String name;
  final String icon;
  final String subtitle;
  final List<Map<String, Object?>> providers;
  final List<String> features;
  final List<String> visibleTabNames;
  final String homeTabName;
  final String defaultGalleryScope;
  final String? defaultSearchInstanceId;
  final int accentColorArgb;
  final bool builtIn;
  final bool pinned;
  final int lastUsedAt;

  Color? get resolvedAccentColor =>
      accentColorArgb != 0 ? Color(accentColorArgb) : null;

  bool hasFeature(String featureId) =>
      features.isEmpty ||
      features.any((f) => f.toUpperCase() == featureId.toUpperCase());

  bool hasProviderInstance(String instanceId) => enabledInstanceIds.any(
    (id) => id.toLowerCase() == instanceId.toLowerCase(),
  );

  bool get hasPixiv => hasProviderInstance('pixiv');

  /// 站点即空间：是否为单站点空间（零混流摩擦）。
  bool get isSingleSite => enabledInstanceIds.length <= 1;

  bool get isTelegram => id == 'telegram' && providers.isEmpty;
  bool get isX => id == 'x' && providers.isEmpty;
  bool get isStandaloneSite => isTelegram || isX;

  /// 独立消息/社交站点没有图库提供方，不能回落到默认 Pixiv 原型。
  PtiloSiteArchetype get archetype => isTelegram
      ? PtiloSiteArchetype.messaging
      : isX
      ? PtiloSiteArchetype.social
      : resolvePtiloSiteArchetypeFromInstances(enabledInstanceIds);

  /// 切换器角标文案：单站直接显示原型短标签，兼容旧版多源空间显示源数量。
  String get switcherBadgeText =>
      isSingleSite ? archetype.shortBadge : '${enabledInstanceIds.length}源';

  factory PtiloWorkspaceDef.fromSiteTemplate(
    PtiloSitePresetTemplate tpl, {
    String? idOverride,
    bool builtIn = false,
    bool pinned = false,
  }) => PtiloWorkspaceDef(
    id: idOverride ?? tpl.id,
    name: tpl.name,
    icon: tpl.icon,
    subtitle: tpl.subtitle,
    providers: [
      if (!tpl.archetype.isStandaloneSite)
        {
          'providerId': tpl.providerId,
          'instanceId': tpl.instanceId,
          'enabled': true,
        },
    ],
    features: switch (tpl.archetype) {
      PtiloSiteArchetype.messaging ||
      PtiloSiteArchetype.social => const [PtiloWorkspaceFeatureIds.search],
      PtiloSiteArchetype.pixiv => const [
        PtiloWorkspaceFeatureIds.gallery,
        PtiloWorkspaceFeatureIds.detail,
        PtiloWorkspaceFeatureIds.search,
        PtiloWorkspaceFeatureIds.tagExplorer,
        PtiloWorkspaceFeatureIds.collection,
        PtiloWorkspaceFeatureIds.download,
        PtiloWorkspaceFeatureIds.history,
        PtiloWorkspaceFeatureIds.pixivFollowing,
        PtiloWorkspaceFeatureIds.pixivRanking,
        PtiloWorkspaceFeatureIds.pixivNovel,
      ],
      PtiloSiteArchetype.creatorArchive => const [
        PtiloWorkspaceFeatureIds.gallery,
        PtiloWorkspaceFeatureIds.detail,
        PtiloWorkspaceFeatureIds.search,
        PtiloWorkspaceFeatureIds.collection,
        PtiloWorkspaceFeatureIds.download,
        PtiloWorkspaceFeatureIds.history,
        PtiloWorkspaceFeatureIds.pixivFollowing,
      ],
      PtiloSiteArchetype.booru => const [
        PtiloWorkspaceFeatureIds.gallery,
        PtiloWorkspaceFeatureIds.detail,
        PtiloWorkspaceFeatureIds.search,
        PtiloWorkspaceFeatureIds.tagExplorer,
        PtiloWorkspaceFeatureIds.collection,
        PtiloWorkspaceFeatureIds.download,
        PtiloWorkspaceFeatureIds.history,
        PtiloWorkspaceFeatureIds.booruSiteManager,
        PtiloWorkspaceFeatureIds.booruPools,
      ],
      PtiloSiteArchetype.comic => const [
        PtiloWorkspaceFeatureIds.gallery,
        PtiloWorkspaceFeatureIds.detail,
        PtiloWorkspaceFeatureIds.search,
        PtiloWorkspaceFeatureIds.collection,
        PtiloWorkspaceFeatureIds.download,
        PtiloWorkspaceFeatureIds.history,
      ],
    },
    homeTabName:
        !tpl.archetype.isStandaloneSite &&
            (tpl.archetype == PtiloSiteArchetype.comic ||
                PtiloSiteProtocol.forSource(tpl.instanceId).home.isNotEmpty)
        ? 'RECOMMEND'
        : tpl.archetype.defaultHomeTabName,
    defaultGalleryScope: PtiloWorkspaceGalleryScopes.single,
    defaultSearchInstanceId: tpl.archetype.isStandaloneSite
        ? null
        : tpl.instanceId,
    accentColorArgb: tpl.accentColorArgb,
    builtIn: builtIn,
    pinned: pinned,
  );

  String? resolveDefaultSearchInstanceId() {
    final enabled = enabledInstanceIds;
    final pref = defaultSearchInstanceId?.trim();
    if (pref != null && pref.isNotEmpty && enabled.contains(pref)) {
      return pref;
    }
    return enabled.isEmpty ? null : enabled.first;
  }

  /// 按「站点原型 + 全局资产脊柱」声明式门控导航 Tab：
  /// - 站点浏览 Tab 由 [archetype] 决定（消灭硬编码站名 if-else）；
  /// - 若用户在高级设置里显式指定了 `visibleTabNames`，优先按白名单过滤；
  /// - 兼容旧版多源工作空间的 `features` 门控。
  bool get hasPluginHome =>
      !isStandaloneSite &&
      isSingleSite &&
      (archetype == PtiloSiteArchetype.comic ||
          PtiloSiteProtocol.forSource(
            resolveDefaultSearchInstanceId(),
          ).home.isNotEmpty);

  bool allowsTabName(String tabName) {
    final upper = tabName.toUpperCase();
    final arch = archetype;
    if (isStandaloneSite) return arch.allowsTabName(upper);
    if (upper == 'RECOMMEND' && hasPluginHome) {
      return visibleTabNames.isEmpty ||
          visibleTabNames.any((t) => t.toUpperCase() == upper);
    }
    if (providers.isNotEmpty &&
        !arch.allowsTabName(upper, allowDiscoverForLegacy: !isSingleSite)) {
      return false;
    }
    if (visibleTabNames.isNotEmpty) {
      return visibleTabNames.any((t) => t.toUpperCase() == upper);
    }
    if (PtiloSiteArchetype.isGlobalSpineTabName(upper)) {
      if (features.isEmpty) return true;
      return switch (upper) {
        'LIBRARY' => hasFeature(PtiloWorkspaceFeatureIds.collection),
        'DOWNLOADS' => hasFeature(PtiloWorkspaceFeatureIds.download),
        _ => true,
      };
    }
    if (arch == PtiloSiteArchetype.creatorArchive && upper == 'FOLLOWING') {
      return true;
    }
    if (features.isEmpty) return true;
    return switch (upper) {
      'FOLLOWING' => hasFeature(PtiloWorkspaceFeatureIds.pixivFollowing),
      'RANKING' => hasFeature(PtiloWorkspaceFeatureIds.pixivRanking),
      'SEARCH' => hasFeature(PtiloWorkspaceFeatureIds.search),
      _ => true,
    };
  }

  List<String> get enabledInstanceIds {
    final out = <String>[];
    final seen = <String>{};
    for (final p in providers) {
      if (p['enabled'] == false) continue;
      final id = p['instanceId']?.toString().trim() ?? '';
      if (id.isNotEmpty && seen.add(id)) out.add(id);
    }
    return out;
  }

  PtiloWorkspaceDef copyWith({
    String? id,
    String? name,
    String? icon,
    String? subtitle,
    List<Map<String, Object?>>? providers,
    List<String>? features,
    List<String>? visibleTabNames,
    String? homeTabName,
    String? defaultGalleryScope,
    String? defaultSearchInstanceId,
    int? accentColorArgb,
    bool? builtIn,
    bool? pinned,
    int? lastUsedAt,
  }) {
    return PtiloWorkspaceDef(
      id: id ?? this.id,
      name: name ?? this.name,
      icon: icon ?? this.icon,
      subtitle: subtitle ?? this.subtitle,
      providers: providers ?? this.providers,
      features: features ?? this.features,
      visibleTabNames: visibleTabNames ?? this.visibleTabNames,
      homeTabName: homeTabName ?? this.homeTabName,
      defaultGalleryScope: defaultGalleryScope ?? this.defaultGalleryScope,
      defaultSearchInstanceId:
          defaultSearchInstanceId ?? this.defaultSearchInstanceId,
      accentColorArgb: accentColorArgb ?? this.accentColorArgb,
      builtIn: builtIn ?? this.builtIn,
      pinned: pinned ?? this.pinned,
      lastUsedAt: lastUsedAt ?? this.lastUsedAt,
    );
  }

  /// 移除指定图源实例并自动修复 `defaultSearchInstanceId`（对齐 CMP `withRemovedInstance`）。
  PtiloWorkspaceDef withRemovedInstance(String instanceId) {
    final remaining = [
      for (final p in providers)
        if (p['instanceId']?.toString() != instanceId) p,
    ];
    final nextDefault =
        (defaultSearchInstanceId != null &&
            defaultSearchInstanceId != instanceId)
        ? defaultSearchInstanceId
        : remaining
              .where((p) => p['enabled'] != false)
              .map((p) => p['instanceId']?.toString())
              .whereType<String>()
              .firstOrNull;
    return copyWith(providers: remaining, defaultSearchInstanceId: nextDefault);
  }

  /// 复制当前空间为新的自定义空间（保留全部绑定、特性与导航配置）。
  PtiloWorkspaceDef duplicateAsCustom({String? newId}) {
    final ts = DateTime.now().millisecondsSinceEpoch;
    return copyWith(
      id: newId ?? 'ws_copy_$ts',
      name: '$name 副本',
      builtIn: false,
      pinned: false,
      lastUsedAt: ts,
    );
  }

  factory PtiloWorkspaceDef.fromJson(Map<String, Object?> json) {
    final nav = json['navigation'] is Map
        ? Map<String, Object?>.from(json['navigation'] as Map)
        : const <String, Object?>{};
    final prefs = json['preferences'] is Map
        ? Map<String, Object?>.from(json['preferences'] as Map)
        : const <String, Object?>{};
    final rawProviders = json['providers'] is List
        ? (json['providers'] as List)
              .whereType<Map>()
              .map(Map<String, Object?>.from)
              .toList(growable: false)
        : const <Map<String, Object?>>[];
    final rawFeatures = json['features'] is List
        ? (json['features'] as List).map((e) => e.toString()).toList()
        : const <String>[];
    final rawVisibleTabs = nav['visibleTabNames'] is List
        ? (nav['visibleTabNames'] as List).map((e) => e.toString()).toList()
        : const <String>[];
    final id = json['id']?.toString() ?? 'ptilo';
    var name = json['name']?.toString() ?? 'Pixiv';
    var icon = json['icon']?.toString() ?? 'PX';
    if (id == 'ptilo' && name.trim().toLowerCase() == 'ptilo') {
      name = 'Pixiv';
      if (icon.trim().toUpperCase() == 'PT') {
        icon = 'PX';
      }
    }
    return PtiloWorkspaceDef(
      id: id,
      name: name,
      icon: icon,
      subtitle: json['subtitle']?.toString() ?? '',
      providers: rawProviders,
      features: rawFeatures,
      visibleTabNames: rawVisibleTabs,
      homeTabName: nav['homeTabName']?.toString() ?? 'RECOMMEND',
      defaultGalleryScope:
          prefs['defaultGalleryScope']?.toString() ??
          PtiloWorkspaceGalleryScopes.allEnabled,
      defaultSearchInstanceId: prefs['defaultSearchInstanceId']?.toString(),
      accentColorArgb: (prefs['accentColorArgb'] as num?)?.toInt() ?? 0,
      builtIn: json['builtIn'] == true,
      pinned: json['pinned'] == true,
      lastUsedAt: (json['lastUsedAt'] as num?)?.toInt() ?? 0,
    );
  }

  Map<String, Object?> toJson() => {
    'id': id,
    'name': name,
    'icon': icon,
    'subtitle': subtitle,
    'providers': providers,
    'features': features,
    'navigation': {
      'visibleTabNames': visibleTabNames,
      'homeTabName': homeTabName,
    },
    'preferences': {
      'defaultGalleryScope': defaultGalleryScope,
      if (defaultSearchInstanceId != null)
        'defaultSearchInstanceId': defaultSearchInstanceId,
      'accentColorArgb': accentColorArgb,
    },
    'builtIn': builtIn,
    'pinned': pinned,
    'lastUsedAt': lastUsedAt,
  };

  /// 站点即空间默认预设（1 站点 = 1 空间，对齐 Rust `default_preset_workspaces()`）：
  /// Pixiv（社交算法流）+ Pawchive（创作者归档）+ Danbooru / Yande.re（Booru 原型）。
  static List<PtiloWorkspaceDef> defaultPresets() => const [
    PtiloWorkspaceDef(
      id: 'ptilo',
      name: 'Pixiv',
      icon: 'PX',
      subtitle: 'Pixiv 独立空间',
      providers: [
        {'providerId': 'pixiv', 'instanceId': 'pixiv', 'enabled': true},
      ],
      features: [
        PtiloWorkspaceFeatureIds.gallery,
        PtiloWorkspaceFeatureIds.detail,
        PtiloWorkspaceFeatureIds.search,
        PtiloWorkspaceFeatureIds.tagExplorer,
        PtiloWorkspaceFeatureIds.collection,
        PtiloWorkspaceFeatureIds.download,
        PtiloWorkspaceFeatureIds.history,
        PtiloWorkspaceFeatureIds.pixivFollowing,
        PtiloWorkspaceFeatureIds.pixivRanking,
        PtiloWorkspaceFeatureIds.pixivNovel,
      ],
      homeTabName: 'RECOMMEND',
      defaultGalleryScope: PtiloWorkspaceGalleryScopes.single,
      defaultSearchInstanceId: 'pixiv',
      builtIn: true,
      pinned: true,
    ),
    PtiloWorkspaceDef(
      id: 'pawchive',
      name: 'Pawchive',
      icon: 'PW',
      subtitle: '创作者归档 · Fanbox / Patreon',
      providers: [
        {'providerId': 'pawchive', 'instanceId': 'pawchive', 'enabled': true},
      ],
      features: [
        PtiloWorkspaceFeatureIds.gallery,
        PtiloWorkspaceFeatureIds.detail,
        PtiloWorkspaceFeatureIds.search,
        PtiloWorkspaceFeatureIds.collection,
        PtiloWorkspaceFeatureIds.download,
        PtiloWorkspaceFeatureIds.history,
        PtiloWorkspaceFeatureIds.pixivFollowing,
      ],
      homeTabName: 'RECOMMEND',
      defaultGalleryScope: PtiloWorkspaceGalleryScopes.single,
      defaultSearchInstanceId: 'pawchive',
      accentColorArgb: 0xFFC05621,
      builtIn: true,
    ),
    PtiloWorkspaceDef(
      id: 'danbooru',
      name: 'Danbooru',
      icon: 'DB',
      subtitle: '高精度标签 · Booru 原型',
      providers: [
        {
          'providerId': 'danbooru_v2',
          'instanceId': 'booru.danbooru',
          'enabled': true,
        },
      ],
      features: [
        PtiloWorkspaceFeatureIds.gallery,
        PtiloWorkspaceFeatureIds.detail,
        PtiloWorkspaceFeatureIds.search,
        PtiloWorkspaceFeatureIds.tagExplorer,
        PtiloWorkspaceFeatureIds.collection,
        PtiloWorkspaceFeatureIds.download,
        PtiloWorkspaceFeatureIds.history,
        PtiloWorkspaceFeatureIds.booruSiteManager,
        PtiloWorkspaceFeatureIds.booruPools,
      ],
      homeTabName: 'RECOMMEND',
      defaultGalleryScope: PtiloWorkspaceGalleryScopes.single,
      defaultSearchInstanceId: 'booru.danbooru',
      accentColorArgb: 0xFF2B6CB0,
      builtIn: true,
    ),
    PtiloWorkspaceDef(
      id: 'yandere',
      name: 'Yande.re',
      icon: 'YD',
      subtitle: '高清原图 · Booru 原型',
      providers: [
        {
          'providerId': 'moebooru',
          'instanceId': 'booru.yandere',
          'enabled': true,
        },
      ],
      features: [
        PtiloWorkspaceFeatureIds.gallery,
        PtiloWorkspaceFeatureIds.detail,
        PtiloWorkspaceFeatureIds.search,
        PtiloWorkspaceFeatureIds.tagExplorer,
        PtiloWorkspaceFeatureIds.collection,
        PtiloWorkspaceFeatureIds.download,
        PtiloWorkspaceFeatureIds.history,
        PtiloWorkspaceFeatureIds.booruSiteManager,
        PtiloWorkspaceFeatureIds.booruPools,
      ],
      homeTabName: 'SEARCH',
      defaultGalleryScope: PtiloWorkspaceGalleryScopes.single,
      defaultSearchInstanceId: 'booru.yandere',
      accentColorArgb: 0xFFB83254,
      builtIn: true,
    ),
  ];
}

/// FRB-backed controller mirroring CMP `WorkspaceSettings` + `WorkspaceStateStore`.
/// All mutations go through Rust `workspace.*` RPCs over FRB (single source of truth),
/// with seamless offline preset fallback so desktop/mobile/tests always stay functional.
final class PtiloWorkspaceRegistryController extends ChangeNotifier {
  PtiloWorkspaceRegistryController({required this.client}) {
    workspaces = PtiloWorkspaceDef.defaultPresets();
    orderedWorkspaces = _sortOrdered(workspaces, activeWorkspaceId);
  }

  final PtiloCoreClient client;
  String? _windowPinnedWorkspaceId;
  bool _disposed = false;

  String activeWorkspaceId = 'ptilo';
  List<PtiloWorkspaceDef> workspaces = const [];
  List<PtiloWorkspaceDef> orderedWorkspaces = const [];
  List<String> categoryOrder = const [];
  Set<String> hiddenSiteKeys = const {};
  final Map<String, Map<String, Object?>> _localSessions = {};
  bool loading = false;

  void _notifyIfAlive() {
    if (!_disposed) notifyListeners();
  }

  @override
  void dispose() {
    _disposed = true;
    super.dispose();
  }

  List<String> get effectiveCategoryOrder {
    final result = <String>[];
    for (final id in categoryOrder) {
      final normalized = id.trim().toLowerCase();
      if (kPtiloSiteCategoryOrder.contains(normalized) &&
          !result.contains(normalized)) {
        result.add(normalized);
      }
    }
    for (final id in kPtiloSiteCategoryOrder) {
      if (!result.contains(id)) result.add(id);
    }
    return List.unmodifiable(result);
  }

  bool isSiteHidden(String canonicalKey) =>
      hiddenSiteKeys.contains(canonicalKey.trim().toLowerCase());

  PtiloWorkspaceDef? get activeWorkspace {
    for (final w in workspaces) {
      if (w.id == activeWorkspaceId) return w;
    }
    return workspaces.isEmpty ? null : workspaces.first;
  }

  static List<PtiloWorkspaceDef> _sortOrdered(
    List<PtiloWorkspaceDef> list,
    String activeId,
  ) {
    final copy = List<PtiloWorkspaceDef>.from(list);
    copy.sort((a, b) {
      final pinCmp = (b.pinned ? 1 : 0).compareTo(a.pinned ? 1 : 0);
      if (pinCmp != 0) return pinCmp;
      final activeCmp = (b.id == activeId ? 1 : 0).compareTo(
        a.id == activeId ? 1 : 0,
      );
      if (activeCmp != 0) return activeCmp;
      return b.lastUsedAt.compareTo(a.lastUsedAt);
    });
    return List.unmodifiable(copy);
  }

  void _applyPayload(Map<String, Object?> data) {
    if (_disposed) return;
    final nextActive = data['activeWorkspaceId']?.toString();
    if (_windowPinnedWorkspaceId != null) {
      activeWorkspaceId = _windowPinnedWorkspaceId!;
    } else if (nextActive != null && nextActive.isNotEmpty) {
      activeWorkspaceId = nextActive;
    }
    final rawAll = data['workspaces'];
    if (rawAll is List && rawAll.isNotEmpty) {
      workspaces = rawAll
          .whereType<Map>()
          .map((m) => PtiloWorkspaceDef.fromJson(Map<String, Object?>.from(m)))
          .toList(growable: false);
    }
    final rawOrdered = data['orderedWorkspaces'];
    if (rawOrdered is List && rawOrdered.isNotEmpty) {
      orderedWorkspaces = rawOrdered
          .whereType<Map>()
          .map((m) => PtiloWorkspaceDef.fromJson(Map<String, Object?>.from(m)))
          .toList(growable: false);
    } else {
      orderedWorkspaces = _sortOrdered(workspaces, activeWorkspaceId);
    }
    if (_windowPinnedWorkspaceId case final pinnedId?
        when workspaces.any((workspace) => workspace.id == pinnedId)) {
      activeWorkspaceId = pinnedId;
      orderedWorkspaces = _sortOrdered(workspaces, activeWorkspaceId);
    }
    final rawCategoryOrder = data['categoryOrder'];
    if (rawCategoryOrder is List) {
      categoryOrder = List.unmodifiable(
        rawCategoryOrder
            .map((e) => e.toString().trim().toLowerCase())
            .where((e) => e.isNotEmpty),
      );
    }
    final rawHiddenSites = data['hiddenSiteKeys'];
    if (rawHiddenSites is List) {
      hiddenSiteKeys = Set.unmodifiable(
        rawHiddenSites
            .map((e) => e.toString().trim().toLowerCase())
            .where((e) => e.isNotEmpty),
      );
    }
    _notifyIfAlive();
  }

  Future<void> refresh() async {
    if (_disposed) return;
    loading = true;
    _notifyIfAlive();
    try {
      final data = await client.listWorkspaces();
      if (_disposed) return;
      if (data.isNotEmpty) {
        _applyPayload(data);
      }
    } catch (_) {
      if (workspaces.isEmpty) {
        workspaces = PtiloWorkspaceDef.defaultPresets();
      }
      orderedWorkspaces = _sortOrdered(workspaces, activeWorkspaceId);
    } finally {
      loading = false;
      _notifyIfAlive();
    }
  }

  Future<void> saveSession(
    String workspaceId,
    Map<String, Object?> snapshot, {
    String? sessionKey,
  }) async {
    final storageKey = sessionKey?.trim().isNotEmpty == true
        ? sessionKey!.trim()
        : workspaceId;
    if (workspaceId.isEmpty || storageKey.isEmpty) return;
    if (workspaceId == 'telegram') {
      snapshot = {
        'home': PtiloSiteArchetype.messaging.defaultHomeTabName,
        ...snapshot,
      };
    } else if (workspaceId == 'x') {
      snapshot = {
        'home': PtiloSiteArchetype.social.defaultHomeTabName,
        ...snapshot,
      };
    }
    _localSessions[storageKey] = Map<String, Object?>.from(snapshot);
    try {
      await client.saveWorkspaceSession(
        workspaceId: storageKey,
        snapshot: snapshot,
      );
    } catch (_) {}
  }

  /// Pins this registry instance to one workspace without changing the shared
  /// backend's global active workspace. Windowed hosts use one registry per
  /// view and may refresh the shared workspace list independently.
  void pinActiveWorkspace(String workspaceId) {
    final normalizedId = workspaceId.trim();
    if (normalizedId.isEmpty) return;
    _windowPinnedWorkspaceId = normalizedId;
    activeWorkspaceId = normalizedId;
    orderedWorkspaces = _sortOrdered(workspaces, activeWorkspaceId);
    notifyListeners();
  }

  bool get hasPinnedActiveWorkspace => _windowPinnedWorkspaceId != null;

  Future<Map<String, Object?>> getSession(
    String workspaceId, {
    String? sessionKey,
  }) async {
    final storageKey = sessionKey?.trim().isNotEmpty == true
        ? sessionKey!.trim()
        : workspaceId;
    try {
      final remote = await client.getWorkspaceSession(storageKey);
      if (remote.isNotEmpty && remote.length > 1) {
        _localSessions[storageKey] = remote;
        return remote;
      }
    } catch (_) {}
    return _localSessions[storageKey] ?? const {};
  }

  Future<Map<String, Object?>?> switchTo(
    String workspaceId, {
    Map<String, Object?>? currentSessionSnapshot,
  }) async {
    final prevId = activeWorkspaceId;
    if (currentSessionSnapshot != null && prevId.isNotEmpty) {
      await saveSession(prevId, currentSessionSnapshot);
    }
    try {
      final data = await client.switchWorkspace(workspaceId);
      if (data.isNotEmpty) {
        _applyPayload(data);
        return await getSession(workspaceId);
      }
    } catch (error, stack) {
      developer.log(
        'switchWorkspace failed, falling back to local switch',
        name: 'PtiloWorkspaceRegistry',
        error: error,
        stackTrace: stack,
      );
    }
    if (workspaces.any((w) => w.id == workspaceId)) {
      final now = DateTime.now().millisecondsSinceEpoch;
      activeWorkspaceId = workspaceId;
      workspaces = [
        for (final w in workspaces)
          w.id == workspaceId ? w.copyWith(lastUsedAt: now) : w,
      ];
      orderedWorkspaces = _sortOrdered(workspaces, activeWorkspaceId);
      notifyListeners();
      return await getSession(workspaceId);
    }
    return null;
  }

  Future<void> upsert(
    PtiloWorkspaceDef def, {
    bool preserveActiveWorkspace = false,
  }) async {
    if (_disposed) return;
    final previousActiveWorkspaceId = activeWorkspaceId;
    try {
      final data = await client.upsertWorkspace(def.toJson());
      if (_disposed) return;
      if (data.isNotEmpty) {
        _applyPayload(data);
        if (preserveActiveWorkspace && _windowPinnedWorkspaceId == null) {
          activeWorkspaceId = previousActiveWorkspaceId;
          orderedWorkspaces = _sortOrdered(workspaces, activeWorkspaceId);
          notifyListeners();
        }
        return;
      }
    } catch (_) {}
    final exists = workspaces.any((w) => w.id == def.id);
    workspaces = exists
        ? [for (final w in workspaces) w.id == def.id ? def : w]
        : [...workspaces, def];
    orderedWorkspaces = _sortOrdered(workspaces, activeWorkspaceId);
    notifyListeners();
  }

  Future<void> duplicateWorkspace(String workspaceId) async {
    final target = workspaces.where((w) => w.id == workspaceId).firstOrNull;
    if (target == null) return;
    await upsert(target.duplicateAsCustom());
  }

  Future<void> delete(String workspaceId) async {
    if (workspaces.length <= 1) return;
    try {
      final data = await client.deleteWorkspace(workspaceId);
      if (data.isNotEmpty) {
        _applyPayload(data);
        return;
      }
    } catch (_) {}
    final remaining = workspaces
        .where((w) => w.id != workspaceId)
        .toList(growable: false);
    if (remaining.isEmpty) return;
    workspaces = remaining;
    if (activeWorkspaceId == workspaceId) {
      activeWorkspaceId = remaining.first.id;
    }
    orderedWorkspaces = _sortOrdered(workspaces, activeWorkspaceId);
    notifyListeners();
  }

  Future<void> move(int fromIndex, int toIndex) async {
    if (fromIndex < 0 ||
        toIndex < 0 ||
        fromIndex >= workspaces.length ||
        toIndex >= workspaces.length ||
        fromIndex == toIndex) {
      return;
    }
    try {
      final data = await client.moveWorkspace(
        fromIndex: fromIndex,
        toIndex: toIndex,
      );
      if (data.isNotEmpty) {
        _applyPayload(data);
        return;
      }
    } catch (_) {}
    final mutable = List<PtiloWorkspaceDef>.from(workspaces);
    final item = mutable.removeAt(fromIndex);
    mutable.insert(toIndex, item);
    workspaces = List.unmodifiable(mutable);
    orderedWorkspaces = _sortOrdered(workspaces, activeWorkspaceId);
    notifyListeners();
  }

  Future<void> togglePin(String workspaceId) async {
    try {
      final data = await client.toggleWorkspacePin(workspaceId);
      if (data.isNotEmpty) {
        _applyPayload(data);
        return;
      }
    } catch (_) {}
    workspaces = [
      for (final w in workspaces)
        w.id == workspaceId ? w.copyWith(pinned: !w.pinned) : w,
    ];
    orderedWorkspaces = _sortOrdered(workspaces, activeWorkspaceId);
    notifyListeners();
  }

  Future<void> removeProviderInstanceEverywhere(String instanceId) async {
    final trimmed = instanceId.trim();
    if (trimmed.isEmpty) return;
    try {
      final resp = await client.transport.invoke('workspace.remove_instance', {
        'instanceId': trimmed,
      });
      if (resp.ok && resp.result is Map) {
        final data = (resp.result as Map)['data'];
        if (data is Map) {
          _applyPayload(data.cast<String, Object?>());
          return;
        }
      }
    } catch (_) {}
    workspaces = [for (final w in workspaces) w.withRemovedInstance(trimmed)];
    orderedWorkspaces = _sortOrdered(workspaces, activeWorkspaceId);
    notifyListeners();
  }

  Future<void> setCategoryOrder(List<String> order) async {
    final normalized = <String>[];
    for (final id in order) {
      final key = id.trim().toLowerCase();
      if (key.isNotEmpty && !normalized.contains(key)) {
        normalized.add(key);
      }
    }
    try {
      final resp = await client.transport.invoke(
        'workspace.set_category_order',
        {'categoryOrder': normalized},
      );
      if (resp.ok && resp.result is Map) {
        final data = (resp.result as Map)['data'];
        if (data is Map) {
          _applyPayload(data.cast<String, Object?>());
          return;
        }
      }
    } catch (_) {}
    categoryOrder = List.unmodifiable(normalized);
    notifyListeners();
  }

  Future<void> moveCategory(int fromIndex, int toIndex) async {
    final current = List<String>.from(effectiveCategoryOrder);
    if (fromIndex < 0 ||
        toIndex < 0 ||
        fromIndex >= current.length ||
        toIndex >= current.length ||
        fromIndex == toIndex) {
      return;
    }
    final item = current.removeAt(fromIndex);
    current.insert(toIndex, item);
    await setCategoryOrder(current);
  }

  Future<void> toggleSiteHidden(String canonicalKey, {bool? hidden}) async {
    final normalized = canonicalKey.trim().toLowerCase();
    if (normalized.isEmpty) return;
    try {
      final resp = await client.transport.invoke(
        'workspace.toggle_hidden_site',
        {'siteKey': normalized, 'hidden': ?hidden},
      );
      if (resp.ok && resp.result is Map) {
        final data = (resp.result as Map)['data'];
        if (data is Map) {
          _applyPayload(data.cast<String, Object?>());
          return;
        }
      }
    } catch (_) {}
    final next = Set<String>.from(hiddenSiteKeys);
    final targetHidden = hidden ?? !next.contains(normalized);
    if (targetHidden) {
      next.add(normalized);
    } else {
      next.remove(normalized);
    }
    hiddenSiteKeys = Set.unmodifiable(next);
    notifyListeners();
  }

  Future<void> resetPresets() async {
    try {
      final resp = await client.transport.invoke('workspace.reset_presets');
      if (resp.ok && resp.result is Map) {
        final data = (resp.result as Map)['data'];
        if (data is Map) {
          _applyPayload(data.cast<String, Object?>());
          return;
        }
      }
    } catch (_) {}
    final byId = {for (final w in workspaces) w.id: w};
    for (final preset in PtiloWorkspaceDef.defaultPresets()) {
      byId[preset.id] = preset;
    }
    workspaces = byId.values.toList(growable: false);
    orderedWorkspaces = _sortOrdered(workspaces, activeWorkspaceId);
    notifyListeners();
  }
}
