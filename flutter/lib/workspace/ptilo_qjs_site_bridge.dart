import 'dart:convert';
import 'dart:collection';

import 'ptilo_site_protocol.dart';

import 'package:ptilo_flutter/workspace/ptilo_external_work_mapper.dart';
import 'package:ptilo_flutter/workspace/ptilo_qjs_site_plugins.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

/// Ptilo 外站请求到共享 QuickJS 宿主（`VenireQjsSitePluginRegistry`）的统一桥接层：
/// - 在 Venire 与独立版 Ptilo 中，`RossiModule` 会把唯一的 `rquickjs` 引擎注册到
///   `VenireQjsPluginHostRegistry`，从而让 Booru / Pawchive 站点脚本直接运行在 QuickJS 上；
/// - 在无原生库的 Widget 测试或未注册对应站点脚本时，返回 `null`，由调用方无缝回退既有 Rust 路径。
final class PtiloQjsSiteBridge {
  const PtiloQjsSiteBridge._();

  static PtiloSettingsStore? _networkSettingsStore;
  static final _settingsStoreOwners =
      LinkedHashMap<PtiloSettingsStore, Set<Object>>.identity();

  static void attachNetworkSettingsStore(
    PtiloSettingsStore store, {
    Object? owner,
  }) {
    final registrations = _settingsStoreOwners.putIfAbsent(
      store,
      () => <Object>{},
    );
    registrations.add(owner ?? store);
    _networkSettingsStore = store;
  }

  static void detachNetworkSettingsStore(
    PtiloSettingsStore store, {
    Object? owner,
  }) {
    final registrations = _settingsStoreOwners[store];
    registrations?.remove(owner ?? store);
    if (registrations?.isEmpty ?? false) _settingsStoreOwners.remove(store);
    if (identical(_networkSettingsStore, store) &&
        !_settingsStoreOwners.containsKey(store)) {
      _networkSettingsStore = _settingsStoreOwners.isEmpty
          ? null
          : _settingsStoreOwners.keys.last;
    }
  }

  static Map<String, Object?>? _networkProfile(String sourceId) {
    final raw = _networkSettingsStore?.stringValue(
      'network.sitePolicies',
      '{}',
    );
    if (raw == null) return null;
    try {
      final decoded = jsonDecode(raw);
      if (decoded is! Map) return null;
      final normalized = sourceId.trim().toLowerCase();
      final profile = decoded.entries
          .where((entry) => entry.key is String)
          .where(
            (entry) => (entry.key as String).trim().toLowerCase() == normalized,
          )
          .map((entry) => entry.value)
          .firstOrNull;
      if (profile is! Map) return null;
      return <String, Object?>{
        for (final entry in profile.entries)
          if (entry.key is String) entry.key as String: entry.value,
      };
    } on FormatException {
      return null;
    }
  }

  static void ensureBuiltInPluginsRegistered([
    VenireQjsSitePluginRegistry? registry,
  ]) => registerPtiloBuiltInQjsSitePlugins(registry);

  static bool canHandle(
    String sourceId, {
    VenireQjsSitePluginRegistry? registry,
  }) {
    final reg = registry ?? VenireQjsSitePluginRegistry.instance;
    ensureBuiltInPluginsRegistered(reg);
    return reg.hasAvailableHost && reg.hasPluginForSource(sourceId);
  }

  static bool supports(String sourceId, String method) =>
      PtiloSiteProtocol.forSource(sourceId).capabilities.contains(method);

  static Future<Map<String, Object?>?> invokeCapability({
    required String sourceId,
    required SourceSiteCredentials credentials,
    required String? baseUrl,
    required String method,
    required Map<String, Object?> arguments,
    VenireQjsSitePluginRegistry? registry,
  }) async {
    if (!supports(sourceId, method)) {
      return null;
    }
    final reg = registry ?? VenireQjsSitePluginRegistry.instance;
    try {
      if (!canHandle(sourceId, registry: reg)) return null;
      return await reg.invokeSite(
        sourceId: sourceId,
        fnPath: method,
        args: {
          ...arguments,
          ..._credentialArgs(credentials, baseUrl: baseUrl),
        },
        siteNetworkProfile: _networkProfile(sourceId),
        taskGroupKey: 'ptilo_site:$sourceId:$method',
      );
    } catch (_) {
      // Never repeat a write after an ambiguous transport failure.
      if (method == 'toggleFavorite' || method == 'toggleFollow') rethrow;
      return null;
    }
  }

  static Future<Map<String, Object?>?> creator(
    ContentSourceRegistry sources,
    String sourceId, {
    required String service,
    required String creatorId,
    required String method,
  }) => invokeCapability(
    sourceId: sourceId,
    credentials: sources.credentialsFor(sourceId),
    baseUrl: sources.byId(sourceId)?.descriptor.baseUrl,
    method: method,
    arguments: {'service': service, 'creatorId': creatorId},
  );

  static List<MediaWork> creatorWorks(
    ContentSourceRegistry sources,
    Object? items,
    String sourceId,
  ) => mapPtiloRustExternalItems(
    sources,
    items,
    fallbackSourceId: sourceId,
    fallbackDisplayName:
        sources.byId(sourceId)?.descriptor.displayName ?? sourceId,
  );

  static Map<String, Object?> _credentialArgs(
    SourceSiteCredentials creds, {
    String? baseUrl,
  }) {
    final effectiveBase = creds.customBaseUrl.trim().isNotEmpty
        ? creds.customBaseUrl.trim()
        : (baseUrl ?? '');
    return <String, Object?>{
      if (effectiveBase.isNotEmpty) 'baseUrl': effectiveBase,
      if (creds.apiKey.isNotEmpty) 'apiKey': creds.apiKey,
      if (creds.userId.isNotEmpty) 'userId': creds.userId,
      if (creds.username.isNotEmpty) 'login': creds.username,
      if (creds.cookie.isNotEmpty) 'cookie': creds.cookie,
    };
  }

  static Future<({List<MediaWork> items, bool hasNextPage})?> searchOrPopular({
    required ContentSourceRegistry sourceRegistry,
    required String sourceId,
    required SourceSiteCredentials credentials,
    required int page,
    required String query,
    required String sort,
    required List<String> ratings,
    String? baseUrl,
    String? popularRange,
    String? popularDate,
    String? creatorService,
    String? taskGroupKey,
    VenireQjsSitePluginRegistry? registry,
  }) async {
    if (!canHandle(sourceId, registry: registry)) return null;
    final reg = registry ?? VenireQjsSitePluginRegistry.instance;
    final plugin = reg.bySourceId(sourceId);
    if (plugin == null) return null;
    if (popularRange != null && !plugin.supportsPopular) return null;

    final fnPath = popularRange != null ? 'popular' : 'search';
    final sw = Stopwatch()..start();
    final res = await reg.invokeSite(
      sourceId: sourceId,
      fnPath: fnPath,
      args: <String, Object?>{
        ..._credentialArgs(credentials, baseUrl: baseUrl),
        'sourceId': sourceId,
        'page': page,
        'query': query,
        'sort': sort,
        'ratings': ratings,
        'range': ?popularRange,
        'date': ?popularDate,
        'creatorService': ?creatorService,
      },
      siteNetworkProfile: _networkProfile(sourceId),
      taskGroupKey: taskGroupKey ?? 'ptilo_search:$sourceId',
    );
    if (res?['errorCode'] == 'tag_limit') throw const PtiloTagLimitException();
    if (res == null) return null;
    if (res['items'] is! List) return null;
    final hasNext = (res['hasNext'] ?? res['hasNextPage']) == true;
    final source = sourceRegistry.byId(sourceId);
    final mapped = mapPtiloRustExternalItems(
      sourceRegistry,
      [
        for (final row in res['items'] as List)
          if (row is Map)
            {...row, 'sourceId': source?.descriptor.id ?? plugin.sourceId},
      ],
      fallbackSourceId: sourceId,
      fallbackDisplayName:
          source?.descriptor.displayName ?? plugin.descriptor.displayName,
    );
    assert(() {
      // ignore: avoid_print
      print(
        '[PtiloQjs] $sourceId.$fnPath(page=$page) -> '
        '${mapped.length} items (hasNext=$hasNext) '
        'in ${sw.elapsedMilliseconds}ms',
      );
      return true;
    }());
    return (items: mapped, hasNextPage: hasNext);
  }

  static Future<List<String>?> autocompleteTags({
    required String sourceId,
    required SourceSiteCredentials credentials,
    required String query,
    String? baseUrl,
    int limit = 20,
    VenireQjsSitePluginRegistry? registry,
  }) async {
    if (!canHandle(sourceId, registry: registry)) return null;
    final reg = registry ?? VenireQjsSitePluginRegistry.instance;
    final plugin = reg.bySourceId(sourceId);
    if (plugin == null || !plugin.supportsAutocomplete) return null;

    final res = await reg.invokeSite(
      sourceId: sourceId,
      fnPath: 'autocomplete',
      args: <String, Object?>{
        ..._credentialArgs(credentials, baseUrl: baseUrl),
        'sourceId': sourceId,
        'query': query,
        'limit': limit,
      },
      siteNetworkProfile: _networkProfile(sourceId),
      taskGroupKey: 'ptilo_autocomplete:$sourceId',
    );
    final rawItems = res?['items'];
    if (rawItems is! List) return null;
    return [
      for (final e in rawItems)
        if (e is Map &&
            ((e['name'] as String?) ?? (e['label'] as String?) ?? '')
                .isNotEmpty)
          (e['name'] as String?) ?? (e['label'] as String?)!,
    ];
  }

  static Future<Map<String, Object?>?> buildCanonicalWebLinks({
    required String sourceId,
    required SourceSiteCredentials credentials,
    String? baseUrl,
    String? postId,
    String? tag,
    String? artist,
    VenireQjsSitePluginRegistry? registry,
  }) async {
    if (!canHandle(sourceId, registry: registry)) return null;
    final reg = registry ?? VenireQjsSitePluginRegistry.instance;
    return reg.invokeSite(
      sourceId: sourceId,
      fnPath: 'buildWebLinks',
      args: <String, Object?>{
        ..._credentialArgs(credentials, baseUrl: baseUrl),
        'sourceId': sourceId,
        'postId': ?postId,
        'tag': ?tag,
        'artist': ?artist,
      },
      siteNetworkProfile: _networkProfile(sourceId),
    );
  }
}

final class PtiloTagLimitException implements Exception {
  const PtiloTagLimitException();
  @override
  String toString() => 'tag_limit';
}
