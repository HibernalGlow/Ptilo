import 'dart:async';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_widget_board/venire_widget_board.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';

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

  static const List<String> all = [
    hotTags,
    hottest,
    monthly,
    latest,
    pixivision,
  ];
}

const List<PtiloMeWidgetPlacement> kDefaultDiscoverWidgetPlacements = [
  PtiloMeWidgetPlacement(
    id: PtiloDiscoverWidgetIds.hottest,
    span: WidgetSpan.medium2x2,
    surfaceStyle: WidgetSurfaceStyle.borderless,
    chromeMode: WidgetChromeMode.minimal,
  ),
  PtiloMeWidgetPlacement(
    id: PtiloDiscoverWidgetIds.hotTags,
    span: WidgetSpan.wide2x1,
    surfaceStyle: WidgetSurfaceStyle.borderless,
    chromeMode: WidgetChromeMode.ambient,
  ),
  PtiloMeWidgetPlacement(
    id: PtiloDiscoverWidgetIds.latest,
    span: WidgetSpan.wide2x1,
    surfaceStyle: WidgetSurfaceStyle.tinted,
    chromeMode: WidgetChromeMode.minimal,
  ),
  PtiloMeWidgetPlacement(
    id: PtiloDiscoverWidgetIds.monthly,
    span: WidgetSpan.medium2x2,
    surfaceStyle: WidgetSurfaceStyle.tinted,
    chromeMode: WidgetChromeMode.minimal,
  ),
  PtiloMeWidgetPlacement(
    id: PtiloDiscoverWidgetIds.pixivision,
    span: WidgetSpan.medium2x2,
    surfaceStyle: WidgetSurfaceStyle.borderless,
    chromeMode: WidgetChromeMode.minimal,
  ),
];

/// 兼容旧名：直接复用 Venire 全项目共用的 [VenireWidgetPlacement]。
typedef PtiloMeWidgetPlacement = VenireWidgetPlacement;

/// 桌面 4 列非对称 Bento 拼合（ADR-0027：融合异形 Ambient 徽章、无边框画布与柔和色调岛，0 空隙）。
const List<PtiloMeWidgetPlacement> kDefaultMeWidgetPlacements = [
  PtiloMeWidgetPlacement(
    id: PtiloMeWidgetIds.library,
    span: WidgetSpan.medium2x2,
    surfaceStyle: WidgetSurfaceStyle.borderless,
    chromeMode: WidgetChromeMode.minimal,
  ),
  PtiloMeWidgetPlacement(
    id: PtiloMeWidgetIds.downloads,
    span: WidgetSpan.wide2x1,
    surfaceStyle: WidgetSurfaceStyle.tinted,
    chromeMode: WidgetChromeMode.minimal,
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
    chromeMode: WidgetChromeMode.minimal,
  ),
  PtiloMeWidgetPlacement(
    id: PtiloMeWidgetIds.cardStyle,
    span: WidgetSpan.wide2x1,
    surfaceStyle: WidgetSurfaceStyle.borderless,
    chromeMode: WidgetChromeMode.minimal,
  ),
  PtiloMeWidgetPlacement(
    id: PtiloMeWidgetIds.dockNav,
    span: WidgetSpan.wide2x1,
    chromeMode: WidgetChromeMode.minimal,
  ),
  PtiloMeWidgetPlacement(
    id: PtiloMeWidgetIds.systemQuick,
    span: WidgetSpan.wide2x1,
    chromeMode: WidgetChromeMode.minimal,
  ),
  PtiloMeWidgetPlacement(
    id: PtiloMeWidgetIds.quickReview,
    span: WidgetSpan.wide2x1,
    surfaceStyle: WidgetSurfaceStyle.tinted,
    chromeMode: WidgetChromeMode.minimal,
  ),
];

const ptiloCompleteBatchAdvancesKey = 'ptiloExtensions.completeBatchAdvances';

/// Ptilo 设置真源状态机：
/// 通过 Ptilo 后端读取和写入 `settings.export` / `settings.import` / `settings.set` / `settings.get`，
/// 禁止仅在 Dart 内存中维护假状态。
class PtiloSettingsStore extends ChangeNotifier {
  PtiloSettingsStore({required this.client});

  final PtiloCoreClient client;
  VoidCallback? onSettingsPersisted;

  bool _hydrated = false;
  bool _loading = false;
  bool _disposed = false;
  String? _lastError;
  String? _lastDiagnosticsJson;
  bool _runningDiagnostics = false;

  void _safeNotify() {
    if (!_disposed) notifyListeners();
  }

  @override
  void dispose() {
    _disposed = true;
    super.dispose();
  }

  /// 与 Kotlin `PtiloSettings` 同构的强类型键值缓存（按 CLI key + JSON 快照双向同步）。
  final Map<String, Object?> _rawSnapshot = <String, Object?>{};
  final Map<String, String> _kvCache = <String, String>{};
  Future<void> _settingsWrites = Future.value();
  Map<String, Object>? _changesDuringHydrate;

  List<PtiloMeWidgetPlacement> _mePlacements = List.of(
    kDefaultMeWidgetPlacements,
  );
  List<PtiloMeWidgetPlacement> _discoverPlacements = List.of(
    kDefaultDiscoverWidgetPlacements,
  );

  bool get hydrated => _hydrated;
  bool get loading => _loading;
  String? get lastError => _lastError;
  String? get lastDiagnosticsJson => _lastDiagnosticsJson;
  bool get runningDiagnostics => _runningDiagnostics;
  List<PtiloMeWidgetPlacement> get mePlacements =>
      List.unmodifiable(_mePlacements);
  List<PtiloMeWidgetPlacement> get discoverPlacements =>
      List.unmodifiable(_discoverPlacements);

  /// 便捷读取：先查 KV，再查 JSON 快照，最后回落默认值。
  String stringValue(String key, String fallback) {
    final kv = _kvCache[key];
    if (kv != null && kv.isNotEmpty) return kv;
    final fromJson = _readNested(key);
    if (fromJson is String && fromJson.isNotEmpty) return fromJson;
    if (fromJson != null) return _encodeKvValue(fromJson);
    return fallback;
  }

  bool boolValue(String key, bool fallback) {
    final kv = _kvCache[key];
    if (kv != null) {
      if (kv.toLowerCase() == 'true') return true;
      if (kv.toLowerCase() == 'false') return false;
    }
    final fromJson = _readNested(key);
    if (fromJson is bool) return fromJson;
    if (fromJson is String) {
      if (fromJson.toLowerCase() == 'true') return true;
      if (fromJson.toLowerCase() == 'false') return false;
    }
    return fallback;
  }

  int intValue(String key, int fallback) {
    final kv = _kvCache[key];
    if (kv != null) {
      final parsed = int.tryParse(kv);
      if (parsed != null) return parsed;
    }
    final fromJson = _readNested(key);
    if (fromJson is num) return fromJson.toInt();
    if (fromJson is String) {
      final parsed = int.tryParse(fromJson);
      if (parsed != null) return parsed;
    }
    return fallback;
  }

  double doubleValue(String key, double fallback) {
    final kv = _kvCache[key];
    if (kv != null) {
      final parsed = double.tryParse(kv);
      if (parsed != null) return parsed;
    }
    final fromJson = _readNested(key);
    if (fromJson is num) return fromJson.toDouble();
    if (fromJson is String) {
      final parsed = double.tryParse(fromJson);
      if (parsed != null) return parsed;
    }
    return fallback;
  }

  bool hasKey(String key) =>
      _kvCache.containsKey(key) || _readNested(key) != null;

  Object? _readNested(String dottedKey) {
    if (_rawSnapshot.containsKey(dottedKey)) {
      return _rawSnapshot[dottedKey];
    }
    final parts = dottedKey.split('.');
    Object? cur = _rawSnapshot;
    for (final p in parts) {
      if (cur is String && cur.trimLeft().startsWith('{')) {
        try {
          cur = jsonDecode(cur);
        } catch (_) {
          return null;
        }
      }
      if (cur is Map && cur.containsKey(p)) {
        cur = cur[p];
      } else {
        return null;
      }
    }
    return cur;
  }

  static void _writeNested(
    Map<String, Object?> snapshot,
    String dottedKey,
    Object? value,
  ) {
    snapshot.remove(dottedKey);
    final parts = dottedKey.split('.');
    if (parts.isEmpty) return;
    Map<String, Object?> cur = snapshot;
    for (var i = 0; i < parts.length - 1; i++) {
      final key = parts[i];
      final existing = cur[key];
      if (existing is Map<String, Object?>) {
        cur = existing;
      } else {
        final next = <String, Object?>{};
        cur[key] = next;
        cur = next;
      }
    }
    cur[parts.last] = value;
  }

  /// 启动或进入设置/我的页面时从 Ptilo 后端拉取完整 `PtiloSettings` JSON 快照。
  Future<void> hydrate() async {
    if (_loading) return;
    _loading = true;
    _lastError = null;
    final localChanges = _changesDuringHydrate = {};
    scheduleMicrotask(_safeNotify);
    try {
      await _settingsWrites;
      final exported = await client.exportSettingsJson();
      if (exported.trim().isNotEmpty) {
        final decoded = jsonDecode(exported);
        if (decoded is Map) {
          final map = decoded.cast<String, Object?>();
          _rawSnapshot
            ..clear()
            ..addAll(map);
          _kvCache.clear();
          _flattenIntoKvCache(map);
          _cacheRoomAliases(map);
          _restoreMePlacementsFromSnapshot();
        }
      }
      await _hydrateMePlacementsFromRust();
      for (final key in const [
        'ui.theme',
        'ui.language',
        ptiloCompleteBatchAdvancesKey,
        'appearance.activeThemePresetId',
        'appearance.themePackId',
        'appearance.appTheme',
        'appearance.blackTheme',
        'network.directConnect',
        'network.useSecureDns',
        'network.imageHostMode',
        'network.direct_connect',
        'network.secure_dns',
        'network.image_host_mode',
        'download.concurrent',
        'download.dir',
      ]) {
        try {
          final v = await client.getSetting(key);
          if (v != null) _kvCache[key] = v;
        } catch (_) {}
      }
      _hydrated = true;
    } catch (e) {
      _lastError = e.toString();
    } finally {
      _changesDuringHydrate = null;
      _cacheChanges(localChanges);
      _loading = false;
      _safeNotify();
    }
  }

  Future<void> setValue(String key, Object value) async {
    await setValues({key: value});
  }

  void _cacheChanges(Map<String, Object> changes) {
    for (final entry in changes.entries) {
      _kvCache[entry.key] = _encodeKvValue(entry.value);
      _writeNested(_rawSnapshot, entry.key, entry.value);
    }
  }

  /// Write in tap order. Confirmed saves can wait for the backend before
  /// publishing the patch to listeners.
  Future<bool> setValues(
    Map<String, Object> changes, {
    bool optimistic = true,
    bool allowSnapshotFallback = true,
  }) {
    final patch = Map<String, Object>.of(changes);
    void publish() {
      _changesDuringHydrate?.addAll(patch);
      _cacheChanges(patch);
    }

        if (optimistic) {
          publish();
          if (patch.keys.any((k) => k.startsWith('network.'))) {
            PtiloImageCacheCoordinator.instance.clearFailures();
          }
        }
    final write = _settingsWrites.then((_) async {
      try {
        final unsupported = <String, Object>{};
        for (final entry in patch.entries) {
          try {
            await client.setSetting(entry.key, _encodeKvValue(entry.value));
          } on PtiloBridgeError catch (e) {
            if (!allowSnapshotFallback ||
                (e.code != 'INVALID_ARGUMENT' && e.code != 'NOT_FOUND')) {
              rethrow;
            }
            unsupported[entry.key] = entry.value;
          }
        }
        if (unsupported.isNotEmpty) {
          // The legacy Kotlin KV API only exposes a whitelist. Merge into its
          // latest export, never import stale or partially hydrated UI state.
          final snapshot = jsonDecode(
            await client.exportSettingsJson(),
          ) as Map<String, Object?>;
          final isRoomSnapshot = _isRoomSnapshot(snapshot['ptiloExtensions']);
          for (final entry in unsupported.entries) {
            if (isRoomSnapshot) {
              _writeRoomSetting(snapshot, entry.key, entry.value);
            } else {
              _writeNested(snapshot, entry.key, entry.value);
            }
          }
          await client.importSettingsJson(jsonEncode(snapshot));
        }
        _lastError = null;
        if (!optimistic) {
          publish();
          _safeNotify();
        }
        if (patch.keys.any((k) => k.startsWith('network.'))) {
          PtiloImageCacheCoordinator.instance.clearFailures();
        }
        if (!_disposed &&
            patch.keys.any((k) => !k.startsWith('cloudSync.'))) {
          onSettingsPersisted?.call();
        }
        return true;
      } catch (e) {
        _lastError = e.toString();
        final failure = e is PtiloBridgeError ? e.code : e.runtimeType;
        debugPrint('Ptilo settings write failed ($failure)');
        _safeNotify();
        return false;
      }
    });
    _settingsWrites = write.then((_) {});
    if (optimistic) _safeNotify();
    return write;
  }

  Future<void> flushSettingsWrites() => _settingsWrites;

  // settings.export expands JSON stored in the KV table into typed values.
  // Dart's List.toString() is not JSON (it omits the string quotes).
  static String _encodeKvValue(Object value) =>
      value is List || value is Map ? jsonEncode(value) : value.toString();

  static const _roomDockLists = {
    'dockTabOrder',
    'dockHiddenTabs',
    'desktopActionIds',
    'mobileDockTabOrder',
    'mobileDockHiddenTabs',
    'mobileActionIds',
  };
  static const _roomDockPrefix = 'venire_navigation_';
  static const _roomDockListVersion = 'v1';

  static bool _isRoomSnapshot(Object? extensions) =>
      extensions is Map && extensions.containsKey('appTheme');

  void _cacheRoomAliases(Map<String, Object?> snapshot) {
    final extensions = snapshot['ptiloExtensions'];
    if (!_isRoomSnapshot(extensions)) return;
    final room = extensions as Map;
    for (final field in const [
      'activeThemePresetId',
      'themePackId',
      'appTheme',
      'blackTheme',
    ]) {
      final value = room[field];
      if (value != null) {
        _kvCache.putIfAbsent('appearance.$field', () => _encodeKvValue(value));
      }
    }
    if (room['sidebarExpanded'] case final bool expanded) {
      _kvCache.putIfAbsent('navigation.sidebarExpanded', () => '$expanded');
    }
    if (room['tabOrders'] case final Map orders) {
      for (final field in _roomDockLists) {
        final value = orders['$_roomDockPrefix$field'];
        if (value case [_roomDockListVersion, ...final List<Object?> ids]) {
          _kvCache.putIfAbsent('navigation.$field', () => jsonEncode(ids));
        }
      }
    }
  }

  static void _writeRoomSetting(
    Map<String, Object?> snapshot,
    String key,
    Object value,
  ) {
    if (key.startsWith('appearance.')) {
      key = key.replaceFirst('appearance.', 'ptiloExtensions.');
    } else if (key == 'navigation.sidebarExpanded') {
      key = 'ptiloExtensions.sidebarExpanded';
    } else if (key.startsWith('navigation.')) {
      final field = key.substring('navigation.'.length);
      if (_roomDockLists.contains(field)) {
        // Layouts contain Flutter-only IDs. Use namespaced entries in the
        // existing Room tabOrders contract, leaving CMP layouts untouched.
        // Room drops empty tabOrders entries; the marker preserves [] vs absent.
        final ids = value is String ? jsonDecode(value) : value;
        key = 'ptiloExtensions.tabOrders.$_roomDockPrefix$field';
        value = [_roomDockListVersion, ...(ids as List).cast<String>()];
      }
    }
    _writeNested(snapshot, key, value);
  }

  void _flattenIntoKvCache(Map<String, Object?> map, [String prefix = '']) {
    for (final entry in map.entries) {
      final key = prefix.isEmpty ? entry.key : '$prefix.${entry.key}';
      final val = entry.value;
      if (val == null || entry.key == 'ptiloAccount') continue;
      if (val is Map) {
        _flattenIntoKvCache(val.cast<String, Object?>(), key);
      } else if (key.contains('.')) {
        _kvCache[key] = _encodeKvValue(val);
      }
    }
  }

  /// 导出完整 JSON 字符串（供备份与恢复分区使用；`includeAccount` 默认 false 为显式 opt-in）。
  Future<String> exportFullJson({bool includeAccount = false}) async {
    try {
      if (includeAccount) {
        final resp = await client.transport.invoke('settings.export', {
          'includeAccount': true,
        });
        final res = resp.result;
        if (res is Map) {
          final data = res['data'] is Map ? res['data'] as Map : res;
          final raw = data['json'] as String?;
          if (raw != null && raw.trim().isNotEmpty) return raw;
        }
      }
      final raw = await client.exportSettingsJson();
      if (raw.trim().isNotEmpty) return raw;
    } catch (_) {}
    return const JsonEncoder.withIndent('  ').convert(_rawSnapshot);
  }

  /// 导入完整 JSON 字符串至 Rust 后端并重新拉取（兼容原版 Ptilo / Shaft 完整导出快照）。
  Future<bool> importFullJson(String rawJson) async {
    final outcome = await importFullJsonDetailed(rawJson);
    return outcome.ok;
  }

  /// 导入完整 JSON 并返回结构化结果：
  /// - 完整设置（含顶层字段、`ptiloExtensions`、搜索预设、Booru 站点、WebDAV 配置与小组件布局）
  ///   交由 Rust `settings.import`（Shaft 兼容解码 + 范围 clamp）解析持久化；
  /// - 若 JSON 中携带 `ptiloAccount.refreshToken`，单独提取返回给上层通过 `auth.login_refresh_token`
  ///   恢复 Pixiv 登录态，避免把账号凭据残留在普通设置快照内存里。
  Future<({bool ok, String? accountRefreshToken, String? error})>
  importFullJsonDetailed(String rawJson) async {
    try {
      final decoded = jsonDecode(rawJson);
      if (decoded is! Map) {
        return (
          ok: false,
          accountRefreshToken: null,
          error: t.ptilo.the_json_root_node_must_be_an_object_map,
        );
      }
      final map = decoded.cast<String, Object?>();
      String? refreshToken;
      final account = map['ptiloAccount'];
      if (account is Map) {
        final rawToken = account['refreshToken'];
        if (rawToken is String && rawToken.trim().isNotEmpty) {
          refreshToken = rawToken.trim();
        }
      }
      await client.importSettingsJson(rawJson);
      // 优先以 Rust 后端标准化后的快照覆盖本地缓存，确保字段清洗与默认值对齐。
      final normalized = await _tryExportSnapshot();
      final nextMap =
          normalized ??
          (Map<String, Object?>.from(map)..remove('ptiloAccount'));
      _rawSnapshot
        ..clear()
        ..addAll(nextMap);
      _kvCache.clear();
      _flattenIntoKvCache(nextMap);
      _cacheRoomAliases(nextMap);
      _restoreMePlacementsFromSnapshot();
      PtiloImageCacheCoordinator.instance.clearFailures();
      _lastError = null;
      _safeNotify();
      return (ok: true, accountRefreshToken: refreshToken, error: null);
    } catch (e) {
      _lastError = e.toString();
      _safeNotify();
      return (ok: false, accountRefreshToken: null, error: e.toString());
    }
  }

  Future<Map<String, Object?>?> _tryExportSnapshot() async {
    try {
      final exported = await client.exportSettingsJson();
      if (exported.trim().isEmpty) return null;
      final decoded = jsonDecode(exported);
      if (decoded is Map) return decoded.cast<String, Object?>();
    } catch (_) {}
    return null;
  }

  /// 运行 Rust 四维网络诊断（`network.diagnose`，GAP-NET-005），回环模式不支持时回退 `system.diagnostics`。
  Future<void> runDiagnostics() async {
    if (_runningDiagnostics) return;
    _runningDiagnostics = true;
    notifyListeners();
    try {
      Map<String, Object?> payload;
      try {
        payload = await client.diagnoseNetworkRust();
      } catch (_) {
        final resp = await client.transport.invoke('system.diagnostics');
        payload = resp.result is Map<String, Object?>
            ? resp.result! as Map<String, Object?>
            : {'ok': resp.ok, 'error': resp.error?.message};
      }
      _lastDiagnosticsJson = const JsonEncoder.withIndent('  ')
          .convert(payload);
    } catch (e) {
      _lastDiagnosticsJson = t.ptilo.diagnostic_call_failed_e(ph1: e);
    } finally {
      _runningDiagnostics = false;
      notifyListeners();
    }
  }

  /// 更新「我的」小组件布局并通过 Rust 一等小组件 RPC 持久化（GAP-SET-003）。
  Future<void> updateMePlacements(List<PtiloMeWidgetPlacement> next) async {
    _mePlacements = List.of(next);
    await _persistWidgetBoards();
  }

  Future<void> resetMePlacements() =>
      updateMePlacements(kDefaultMeWidgetPlacements);

  /// 更新「发现」小组件布局，与「我的」共用同一套看板持久化契约。
  Future<void> updateDiscoverPlacements(
    List<PtiloMeWidgetPlacement> next,
  ) async {
    _discoverPlacements = List.of(next);
    await _persistWidgetBoards();
  }

  Future<void> resetDiscoverPlacements() =>
      updateDiscoverPlacements(kDefaultDiscoverWidgetPlacements);

  Future<void> _persistWidgetBoards() async {
    final meJson = _mePlacements
        .map((e) => e.toJson())
        .toList(growable: false);
    final discoverJson = _discoverPlacements
        .map((e) => e.toJson())
        .toList(growable: false);
    _writeNested(
      _rawSnapshot,
      'ptiloExtensions.widgetBoards.me.items',
      meJson,
    );
    _writeNested(
      _rawSnapshot,
      'ptiloExtensions.widgetBoards.discover.items',
      discoverJson,
    );
    notifyListeners();
    final boardPayload = jsonEncode({
      'widgetBoards': {
        'me': {'items': meJson},
        'discover': {'items': discoverJson},
      },
    });
    try {
      final response = await client.transport.invoke(
        'sync.widget_boards.import',
        {'json': boardPayload},
      );
      if (response.ok) {
        if (!_disposed) onSettingsPersisted?.call();
        return;
      }
    } catch (_) {
      // Some compatibility hosts only support settings import.
    }
    await setValues({
      'ptiloExtensions.widgetBoards.me.items': meJson,
      'ptiloExtensions.widgetBoards.discover.items': discoverJson,
    });
  }

  Future<void> _hydrateMePlacementsFromRust() async {
    try {
      final resp = await client.transport.invoke('sync.widget_boards.export');
      final res = resp.result;
      String? raw;
      if (res is Map) {
        final data = res['data'] is Map ? res['data'] as Map : res;
        raw = data['json'] as String?;
      }
      if (raw != null && raw.trim().isNotEmpty) {
        final decoded = jsonDecode(raw);
        if (decoded is Map) {
          final boards = decoded['widgetBoards'] is Map
              ? decoded['widgetBoards'] as Map
              : decoded;
          final me = boards['me'];
          if (me is Map && me['items'] is List) {
            _applyParsedMePlacements(me['items'] as List);
          }
          final discover = boards['discover'];
          if (discover is Map && discover['items'] is List) {
            _applyParsedDiscoverPlacements(discover['items'] as List);
          }
        }
      }
    } catch (_) {}
  }

  void _restoreMePlacementsFromSnapshot() {
    final raw = _readNested('ptiloExtensions.widgetBoards.me.items');
    if (raw is List && raw.isNotEmpty) {
      _applyParsedMePlacements(raw);
    }
    final discoverRaw = _readNested('ptiloExtensions.widgetBoards.discover.items');
    if (discoverRaw is List && discoverRaw.isNotEmpty) {
      _applyParsedDiscoverPlacements(discoverRaw);
    } else {
      final legacyOrder = stringValue('discover.shelfModuleOrder', '');
      if (legacyOrder.trim().isNotEmpty) {
        try {
          final decoded = jsonDecode(legacyOrder);
          if (decoded is List) {
            final defaultsById = {
              for (final d in kDefaultDiscoverWidgetPlacements) d.id: d,
            };
            final migrated = <PtiloMeWidgetPlacement>[];
            final seen = <String>{};
            for (final id in decoded.whereType<String>()) {
              final def = defaultsById[id];
              if (def != null && seen.add(id)) migrated.add(def);
            }
            for (final def in kDefaultDiscoverWidgetPlacements) {
              if (seen.add(def.id)) migrated.add(def);
            }
            if (migrated.isNotEmpty) _discoverPlacements = migrated;
          }
        } catch (_) {}
      }
    }
  }

  void _applyParsedMePlacements(List<dynamic> raw) {
    final parsed = _parseBoardPlacements(
      raw,
      allowedIds: PtiloMeWidgetIds.all,
      defaults: kDefaultMeWidgetPlacements,
    );
    if (parsed.isNotEmpty) {
      _mePlacements = parsed;
    }
  }

  void _applyParsedDiscoverPlacements(List<dynamic> raw) {
    final parsed = _parseBoardPlacements(
      raw,
      allowedIds: PtiloDiscoverWidgetIds.all,
      defaults: kDefaultDiscoverWidgetPlacements,
    );
    if (parsed.isNotEmpty) {
      _discoverPlacements = parsed;
    }
  }

  List<PtiloMeWidgetPlacement> _parseBoardPlacements(
    List<dynamic> raw, {
    required List<String> allowedIds,
    required List<PtiloMeWidgetPlacement> defaults,
  }) {
    final defaultsById = {for (final d in defaults) d.id: d};
    final parsed = <PtiloMeWidgetPlacement>[];
    final seen = <String>{};
    for (final entry in raw) {
      if (entry is Map) {
        final map = entry.cast<String, Object?>();
        var p = PtiloMeWidgetPlacement.fromJson(map);
        // 旧版持久化快照未包含 ADR-0027 外观字段时，继承新版默认无边框/异形/Ambient 风格，同时保留用户跨度与顺序。
        final def = defaultsById[p.id];
        if (def != null) {
          final hasExplicitStyle = map.containsKey('surfaceStyle');
          final hasExplicitChrome = map.containsKey('chromeMode');
          final hasExplicitShape = map.containsKey('shapeToken');
          if (!hasExplicitStyle || !hasExplicitChrome) {
            p = p.copyWith(
              surfaceStyle: hasExplicitStyle ? p.surfaceStyle : def.surfaceStyle,
              chromeMode: hasExplicitChrome ? p.chromeMode : def.chromeMode,
              shapeToken: hasExplicitShape ? p.shapeToken : def.shapeToken,
            );
          }
        }
        if (allowedIds.contains(p.id) && seen.add(p.id)) {
          parsed.add(p);
        }
      }
    }
    for (final def in defaults) {
      if (seen.add(def.id)) parsed.add(def);
    }
    return parsed;
  }
}
