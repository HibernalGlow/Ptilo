import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:flutter/foundation.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

import 'ptilo_qjs_site_plugins.dart';
import 'ptilo_rust_external_sources.dart';

/// 参照 Rossi `plugin_version_utils.dart` 的版本比较规则：
/// - 返回正数表示 [leftRaw] > [rightRaw]，负数表示更小，0 表示相等；
/// - 数字段按整数比较，字母段按字典序比较，数字段大于字母段。
int comparePtiloPluginVersion(String leftRaw, String rightRaw) {
  final left = _tokenizeVersion(leftRaw);
  final right = _tokenizeVersion(rightRaw);
  final max = left.length > right.length ? left.length : right.length;
  for (var i = 0; i < max; i++) {
    final l = i < left.length ? left[i] : 0;
    final r = i < right.length ? right[i] : 0;
    if (l is int && r is int) {
      if (l != r) return l.compareTo(r);
      continue;
    }
    if (l is String && r is String) {
      final cmp = l.compareTo(r);
      if (cmp != 0) return cmp;
      continue;
    }
    if (l is int && r is String) return 1;
    if (l is String && r is int) return -1;
  }
  return 0;
}

List<Object> _tokenizeVersion(String raw) {
  var normalized = raw.trim();
  if (normalized.isEmpty) return const <Object>[0];
  if (normalized.length >= 2 &&
      (normalized.startsWith('v') || normalized.startsWith('V')) &&
      RegExp(r'[0-9A-Za-z]').hasMatch(normalized[1])) {
    normalized = normalized.substring(1);
  }
  final parts = RegExp(r'[0-9]+|[A-Za-z]+')
      .allMatches(normalized)
      .map((m) => m.group(0)!)
      .toList();
  if (parts.isEmpty) return <Object>[normalized.toLowerCase()];
  return parts.map((p) => int.tryParse(p) ?? p.toLowerCase()).toList();
}

/// 持久化层抽象（默认走 `SharedPreferences`，测试可注入内存存储）。
abstract interface class PtiloQjsSiteOverrideStore {
  Future<Map<String, String>> readAllOverrides();
  Future<void> writeOverride(String sourceKey, String jsonPayload);
  Future<void> deleteOverride(String sourceKey);
  Future<Map<String, String>> readAllCustomUpdateUrls();
  Future<void> writeCustomUpdateUrl(String sourceKey, String url);
}

final class SharedPrefsPtiloQjsSiteOverrideStore
    implements PtiloQjsSiteOverrideStore {
  static const _indexKey = 'ptilo.qjs_site_override.v1.index';
  static const _itemPrefix = 'ptilo.qjs_site_override.v1.item.';
  static const _urlsKey = 'ptilo.qjs_site_override.v1.update_urls';

  @override
  Future<Map<String, String>> readAllOverrides() async {
    try {
      final prefs = await SharedPreferences.getInstance();
      final keys = prefs.getStringList(_indexKey) ?? const <String>[];
      final out = <String, String>{};
      for (final key in keys) {
        final raw = prefs.getString('$_itemPrefix$key');
        if (raw != null && raw.trim().isNotEmpty) {
          out[key] = raw;
        }
      }
      return out;
    } catch (_) {
      return const <String, String>{};
    }
  }

  @override
  Future<void> writeOverride(String sourceKey, String jsonPayload) async {
    final prefs = await SharedPreferences.getInstance();
    final keys = (prefs.getStringList(_indexKey) ?? const <String>[]).toSet();
    keys.add(sourceKey);
    await prefs.setString('$_itemPrefix$sourceKey', jsonPayload);
    await prefs.setStringList(_indexKey, keys.toList()..sort());
  }

  @override
  Future<void> deleteOverride(String sourceKey) async {
    final prefs = await SharedPreferences.getInstance();
    final keys = (prefs.getStringList(_indexKey) ?? const <String>[]).toSet();
    keys.remove(sourceKey);
    await prefs.remove('$_itemPrefix$sourceKey');
    await prefs.setStringList(_indexKey, keys.toList()..sort());
  }

  @override
  Future<Map<String, String>> readAllCustomUpdateUrls() async {
    try {
      final prefs = await SharedPreferences.getInstance();
      final raw = prefs.getString(_urlsKey);
      if (raw == null || raw.trim().isEmpty) return const <String, String>{};
      final decoded = jsonDecode(raw);
      if (decoded is! Map) return const <String, String>{};
      return <String, String>{
        for (final entry in decoded.entries)
          if (entry.key is String && entry.value is String)
            entry.key as String: (entry.value as String).trim(),
      };
    } catch (_) {
      return const <String, String>{};
    }
  }

  @override
  Future<void> writeCustomUpdateUrl(String sourceKey, String url) async {
    final prefs = await SharedPreferences.getInstance();
    final map = Map<String, String>.from(await readAllCustomUpdateUrls());
    final trimmed = url.trim();
    if (trimmed.isEmpty) {
      map.remove(sourceKey);
    } else {
      map[sourceKey] = trimmed;
    }
    await prefs.setString(_urlsKey, jsonEncode(map));
  }
}

/// 测试专用内存存储。
final class MemoryPtiloQjsSiteOverrideStore
    implements PtiloQjsSiteOverrideStore {
  final Map<String, String> overrides = {};
  final Map<String, String> customUpdateUrls = {};

  @override
  Future<Map<String, String>> readAllOverrides() async =>
      Map<String, String>.of(overrides);

  @override
  Future<void> writeOverride(String sourceKey, String jsonPayload) async {
    overrides[sourceKey] = jsonPayload;
  }

  @override
  Future<void> deleteOverride(String sourceKey) async {
    overrides.remove(sourceKey);
  }

  @override
  Future<Map<String, String>> readAllCustomUpdateUrls() async =>
      Map<String, String>.of(customUpdateUrls);

  @override
  Future<void> writeCustomUpdateUrl(String sourceKey, String url) async {
    final trimmed = url.trim();
    if (trimmed.isEmpty) {
      customUpdateUrls.remove(sourceKey);
    } else {
      customUpdateUrls[sourceKey] = trimmed;
    }
  }
}

/// 单个外部 QuickJS 站点覆盖记录（持久化 JSON 模型）。
final class PtiloQjsSiteOverrideRecord {
  const PtiloQjsSiteOverrideRecord({
    required this.sourceId,
    required this.pluginId,
    required this.runtimeName,
    required this.version,
    required this.bundleJs,
    required this.displayName,
    required this.description,
    required this.archetype,
    required this.updatedAt,
    this.manifestJson,
    this.npmName = '',
    this.updateUrl = '',
    this.sourceLabel = '',
    this.aliases = const [],
    this.capabilities = const [],
  });

  final String sourceId;
  final String pluginId;
  final String runtimeName;
  final String version;
  final String bundleJs;
  final String displayName;
  final String description;
  final String archetype;
  final DateTime updatedAt;
  final String? manifestJson;
  final String npmName;
  final String updateUrl;
  final String sourceLabel;
  final List<String> aliases;
  final List<String> capabilities;

  Map<String, Object?> toJson() => <String, Object?>{
    'sourceId': sourceId,
    'pluginId': pluginId,
    'runtimeName': runtimeName,
    'version': version,
    'bundleJs': bundleJs,
    'displayName': displayName,
    'description': description,
    'archetype': archetype,
    'updatedAt': updatedAt.toUtc().toIso8601String(),
    if (manifestJson != null) 'manifestJson': manifestJson,
    'npmName': npmName,
    'updateUrl': updateUrl,
    'sourceLabel': sourceLabel,
    'aliases': aliases,
    'capabilities': capabilities,
  };

  static PtiloQjsSiteOverrideRecord? fromJson(Map<String, Object?> map) {
    final sourceId = (map['sourceId']?.toString() ?? '').trim();
    final pluginId = (map['pluginId']?.toString() ?? '').trim();
    final runtimeName = (map['runtimeName']?.toString() ?? '').trim();
    final bundleJs = (map['bundleJs']?.toString() ?? '').trim();
    if (sourceId.isEmpty || pluginId.isEmpty || bundleJs.isEmpty) {
      return null;
    }
    return PtiloQjsSiteOverrideRecord(
      sourceId: sourceId,
      pluginId: pluginId,
      runtimeName: runtimeName.isNotEmpty
          ? runtimeName
          : 'ptilo_site_${sourceId.replaceAll(RegExp(r'[^a-zA-Z0-9_]'), '_')}',
      version: (map['version']?.toString() ?? '0.0.0').trim(),
      bundleJs: bundleJs,
      displayName: (map['displayName']?.toString() ?? sourceId).trim(),
      description: (map['description']?.toString() ?? '').trim(),
      archetype: (map['archetype']?.toString() ?? 'booru').trim(),
      updatedAt:
          DateTime.tryParse(map['updatedAt']?.toString() ?? '')?.toUtc() ??
          DateTime.now().toUtc(),
      manifestJson: map['manifestJson']?.toString(),
      npmName: (map['npmName']?.toString() ?? '').trim(),
      updateUrl: (map['updateUrl']?.toString() ?? '').trim(),
      sourceLabel: (map['sourceLabel']?.toString() ?? '').trim(),
      aliases: map['aliases'] is List
          ? (map['aliases'] as List).whereType<String>().toList(growable: false)
          : const <String>[],
      capabilities: map['capabilities'] is List
          ? (map['capabilities'] as List)
                .whereType<String>()
                .toList(growable: false)
          : const <String>[],
    );
  }

  VenireQjsSitePlugin toPlugin({VenireQjsSitePlugin? builtIn}) {
    final caps = capabilities.toSet();
    final supportsPopular =
        caps.contains('popular') || (builtIn?.supportsPopular ?? false);
    final supportsAutocomplete =
        caps.contains('autocomplete') ||
        (builtIn?.supportsAutocomplete ?? false);
    final supportsRemoteFavorite =
        caps.contains('toggleFavorite') ||
        (builtIn?.supportsRemoteFavorite ?? false);
    final supportsRemoteFollow =
        caps.contains('toggleFollow') ||
        (builtIn?.supportsRemoteFollow ?? false);
    final supportsComments =
        caps.contains('getComments') || (builtIn?.supportsComments ?? false);
    final supportsNotes =
        caps.contains('getNotes') || (builtIn?.supportsNotes ?? false);
    final supportsRelated =
        caps.contains('getRelated') || (builtIn?.supportsRelated ?? false);

    final category = archetype == 'creator_archive'
        ? ContentSourceCategory.creatorArchive
        : (builtIn?.descriptor.category ?? ContentSourceCategory.booru);
    final descriptor = ContentSourceDescriptor(
      id: builtIn?.descriptor.id ?? sourceId,
      displayName: displayName.isNotEmpty
          ? displayName
          : (builtIn?.descriptor.displayName ?? sourceId),
      category: category,
      baseUrl: builtIn?.descriptor.baseUrl ?? '',
      originProvider: 'ptilo_qjs_override',
      description: description.isNotEmpty
          ? description
          : (builtIn?.descriptor.description ?? '$displayName QuickJS 外部站点插件'),
      capabilities: ProviderCapabilities(
        tagSearch: CapabilitySupport.native,
        tagAutocomplete: supportsAutocomplete
            ? CapabilitySupport.native
            : CapabilitySupport.unsupported,
        ranking: supportsPopular
            ? CapabilitySupport.native
            : CapabilitySupport.unsupported,
        creatorArchives: category == ContentSourceCategory.creatorArchive
            ? CapabilitySupport.native
            : CapabilitySupport.unsupported,
        multiAttachments: category == ContentSourceCategory.creatorArchive
            ? CapabilitySupport.native
            : CapabilitySupport.unsupported,
      ),
      accentColorHex: builtIn?.descriptor.accentColorHex ?? 0xFF6750A4,
      defaultNsfw: builtIn?.descriptor.defaultNsfw ?? false,
    );

    final mergedAliases = <String>{
      sourceId,
      ...aliases,
      if (builtIn != null) ...builtIn.aliases,
    }.toList(growable: false);

    return VenireQjsSitePlugin(
      pluginId: builtIn?.pluginId ?? pluginId,
      sourceId: builtIn?.sourceId ?? sourceId,
      runtimeName: builtIn?.runtimeName ?? runtimeName,
      version: version,
      bundleJs: bundleJs,
      descriptor: descriptor,
      archetype: archetype.isNotEmpty
          ? archetype
          : (builtIn?.archetype ?? 'booru'),
      aliases: mergedAliases,
      supportsPopular: supportsPopular,
      supportsAutocomplete: supportsAutocomplete,
      supportsRemoteFavorite: supportsRemoteFavorite,
      supportsRemoteFollow: supportsRemoteFollow,
      supportsComments: supportsComments,
      supportsNotes: supportsNotes,
      supportsRelated: supportsRelated,
      manifestJson: manifestJson,
      npmName: npmName,
      updateUrl: updateUrl,
      isExternalOverride: true,
      overrideSourceLabel: sourceLabel,
      updatedAt: updatedAt,
    );
  }
}

/// 参照 Rossi `PluginInstallService` / `PluginCloudUpdateService` 实现的
/// Ptilo QuickJS 站点插件外部更新与覆盖服务：
/// - 支持本地文件覆盖（`.js` / `.cjs` / `.br` 与无后缀内容嗅探）
/// - 支持网络直链覆盖（GitHub 代理降级 + HTML 误页拦截 + Brotli 解压）
/// - 支持自身更新通道同步（`npmName` 多镜像源 + `updateUrl` GitHub Release / 直链）
/// - 支持随时一键恢复编译时内置基线，且不污染云同步设置快照。
final class PtiloQjsSiteOverrideService extends ChangeNotifier {
  PtiloQjsSiteOverrideService({
    PtiloQjsSiteOverrideStore? store,
    VenireQjsSitePluginRegistry? registry,
    ContentSourceRegistry? sourceRegistry,
  }) : _store = store ?? SharedPrefsPtiloQjsSiteOverrideStore(),
       _registry = registry ?? VenireQjsSitePluginRegistry.instance,
       _sourceRegistry = sourceRegistry ?? ContentSourceRegistry.instance;

  static final PtiloQjsSiteOverrideService instance =
      PtiloQjsSiteOverrideService();

  static const _cdnMirrors = [
    'https://jsdelivr.topthink.com/',
    'https://cdn.jsdmirror.com/',
    'https://cdn.jsdmirror.cn/',
    'https://www.webcache.cn/',
    'https://jsd.onmicrosoft.cn/',
    'https://cdn.jsdelivr.net/',
  ];

  static const _ghProxyMirrors = [
    'https://v4.gh-proxy.org/',
    'https://gh-proxy.org/',
    'https://v6.gh-proxy.org/',
    'https://cdn.gh-proxy.org/',
  ];

  final PtiloQjsSiteOverrideStore _store;
  final VenireQjsSitePluginRegistry _registry;
  final ContentSourceRegistry _sourceRegistry;

  final Map<String, PtiloQjsSiteOverrideRecord> _records = {};
  final Map<String, String> _customUpdateUrls = {};
  bool _hydrated = false;
  bool _syncing = false;
  Future<void>? _hydrating;

  bool get isSyncing => _syncing;

  bool get hydrated => _hydrated;

  Map<String, PtiloQjsSiteOverrideRecord> get overrides =>
      Map.unmodifiable(_records);

  PtiloQjsSiteOverrideRecord? overrideFor(String sourceId) =>
      _records[VenireQjsSitePluginRegistry.normalizeSourceKey(sourceId)];

  bool hasOverride(String sourceId) => overrideFor(sourceId) != null;

  String customUpdateUrlFor(String sourceId) =>
      _customUpdateUrls[VenireQjsSitePluginRegistry.normalizeSourceKey(
        sourceId,
      )] ??
      '';

  /// 解析当前站点生效的更新通道（优先用户自定义 updateUrl，其次覆盖/内置脚本自带的 npmName / updateUrl）。
  ({String npmName, String updateUrl}) resolveUpdateChannel(String sourceId) {
    final key = VenireQjsSitePluginRegistry.normalizeSourceKey(sourceId);
    final customUrl = (_customUpdateUrls[key] ?? '').trim();
    final record = _records[key];
    final active = _registry.bySourceId(key);
    final npmName = (record?.npmName.trim().isNotEmpty == true)
        ? record!.npmName.trim()
        : (active?.npmName.trim() ?? '');
    final updateUrl = customUrl.isNotEmpty
        ? customUrl
        : (record?.updateUrl.trim().isNotEmpty == true)
        ? record!.updateUrl.trim()
        : (active?.updateUrl.trim() ?? '');
    return (npmName: npmName, updateUrl: updateUrl);
  }

  /// 启动时从本地持久化存储水合所有外部覆盖脚本并注册到 QuickJS 站点注册表。
  Future<void> hydrate() => _hydrating ??= _hydrateInternal();

  Future<void> _hydrateInternal() async {
    try {
      registerPtiloBuiltInQjsSitePlugins(_registry);
      final rawOverrides = await _store.readAllOverrides();
      final rawUrls = await _store.readAllCustomUpdateUrls();
      _customUpdateUrls
        ..clear()
        ..addAll(rawUrls);
      _records.clear();
      for (final entry in rawOverrides.entries) {
        try {
          final decoded = jsonDecode(entry.value);
          if (decoded is! Map) continue;
          final record = PtiloQjsSiteOverrideRecord.fromJson(
            decoded.cast<String, Object?>(),
          );
          if (record == null) continue;
          final key = VenireQjsSitePluginRegistry.normalizeSourceKey(
            record.sourceId,
          );
          _records[key] = record;
          final builtIn = _registry.builtInBySourceId(key);
          final plugin = record.toPlugin(builtIn: builtIn);
          _registry.applyOverride(plugin);
          _ensureSourceDescriptorRegistered(plugin);
        } catch (_) {
          // 忽略损坏的单条覆盖记录，避免阻断其余站点。
        }
      }
      _hydrated = true;
      notifyListeners();
    } finally {
      _hydrating = null;
    }
  }

  Future<void> setCustomUpdateUrl(String sourceId, String url) async {
    final key = VenireQjsSitePluginRegistry.normalizeSourceKey(sourceId);
    if (key.isEmpty) return;
    final trimmed = url.trim();
    if (trimmed.isEmpty) {
      _customUpdateUrls.remove(key);
    } else {
      _customUpdateUrls[key] = trimmed;
    }
    await _store.writeCustomUpdateUrl(key, trimmed);
    notifyListeners();
  }

  /// 从本地文件字节导入或覆盖站点脚本（对齐 Rossi `installFromLocalBytes`：
  /// 支持 `.js` / `.cjs` / `.br`，并对无后缀/系统改后缀文件执行 Brotli → UTF-8 嗅探）。
  Future<PtiloQjsSiteOverrideRecord> installFromLocalBytes(
    List<int> bytes, {
    required String fileName,
    String? expectedSourceId,
    String? expectedPluginId,
  }) async {
    if (bytes.isEmpty) {
      throw StateError('所选插件文件为空');
    }
    final lowerName = fileName.toLowerCase();
    final String script;
    if (lowerName.endsWith('.js') || lowerName.endsWith('.cjs')) {
      script = utf8.decode(bytes, allowMalformed: true);
    } else if (lowerName.endsWith('.br')) {
      script = await _decodeScriptBytes(bytes, shouldUseBrotli: true);
    } else {
      String? decoded;
      try {
        decoded = await _decodeScriptBytes(bytes, shouldUseBrotli: true);
      } catch (_) {
        decoded = null;
      }
      decoded ??= utf8.decode(bytes, allowMalformed: true);
      if (decoded.trim().isEmpty || !decoded.contains('getInfo')) {
        throw StateError('不支持的插件文件格式：$fileName（请提供 .js / .cjs / .br 插件脚本）');
      }
      script = decoded;
    }

    return installFromScript(
      script,
      sourceLabel: '本地文件: $fileName',
      expectedSourceId: expectedSourceId,
      expectedPluginId: expectedPluginId,
    );
  }

  /// 从任意网络 URL 下载并覆盖/安装站点脚本（对齐 Rossi `installFromNetworkUrl`）。
  Future<PtiloQjsSiteOverrideRecord> installFromNetworkUrl(
    String rawUrl, {
    String? expectedSourceId,
    String? expectedPluginId,
    bool saveAsCustomUpdateUrl = false,
  }) async {
    final resolvedUrl = rawUrl.trim();
    if (resolvedUrl.isEmpty) {
      throw StateError('URL 不能为空');
    }
    final uri = Uri.tryParse(resolvedUrl);
    if (uri == null || !(uri.scheme == 'http' || uri.scheme == 'https')) {
      throw StateError('仅支持 http:// 或 https:// 地址');
    }

    final payload = await _downloadAssetWithFallback(resolvedUrl);
    final script = await _decodeDownloadedScript(payload);
    final record = await installFromScript(
      script,
      sourceLabel: '网络地址: $resolvedUrl',
      expectedSourceId: expectedSourceId,
      expectedPluginId: expectedPluginId,
    );
    if (saveAsCustomUpdateUrl) {
      await setCustomUpdateUrl(record.sourceId, resolvedUrl);
    }
    return record;
  }

  /// 校验脚本、提取 `getInfo()` 元数据、持久化并热替换 QuickJS 运行时。
  Future<PtiloQjsSiteOverrideRecord> installFromScript(
    String script, {
    required String sourceLabel,
    String? expectedSourceId,
    String? expectedPluginId,
  }) async {
    final normalizedScript = script.trim();
    if (normalizedScript.isEmpty) {
      throw StateError('插件脚本内容为空（$sourceLabel）');
    }
    if (_isHtmlDocumentText(normalizedScript)) {
      throw StateError('远端返回了网页而非插件脚本');
    }

    registerPtiloBuiltInQjsSitePlugins(_registry);
    final info = await _inspectBundleInfo(normalizedScript);
    final resolvedUuid = _readStringField(info, 'uuid');
    if (resolvedUuid.isEmpty) {
      throw StateError('getInfo 返回缺少 uuid');
    }
    final resolvedVersion = _readStringField(info, 'version').isNotEmpty
        ? _readStringField(info, 'version')
        : '0.0.0';
    final npmName = _readStringField(info, 'npmName');
    final updateUrl = _readStringField(info, 'updateUrl');
    final name = _readStringField(info, 'name');
    final describe = _readStringField(info, 'describe');

    final expectedKey = expectedSourceId == null
        ? ''
        : VenireQjsSitePluginRegistry.normalizeSourceKey(expectedSourceId);
    final builtInByExpected = expectedKey.isNotEmpty
        ? _registry.builtInBySourceId(expectedKey)
        : null;
    final expectedId = (expectedPluginId?.trim().isNotEmpty == true)
        ? expectedPluginId!.trim()
        : (builtInByExpected?.pluginId ?? '');

    if (expectedId.isNotEmpty &&
        resolvedUuid != expectedId &&
        VenireQjsSitePluginRegistry.normalizeSourceKey(resolvedUuid) !=
            expectedKey) {
      throw StateError('插件 id 不一致，期望=$expectedId，实际=$resolvedUuid');
    }

    final matchedBuiltIn =
        builtInByExpected ?? _findBuiltInByPluginId(resolvedUuid);
    final resolvedSourceId = expectedKey.isNotEmpty
        ? (matchedBuiltIn?.sourceId ?? expectedKey)
        : (matchedBuiltIn?.sourceId ?? _deriveSourceIdFromUuid(resolvedUuid));

    String? manifestJson;
    var archetype = matchedBuiltIn?.archetype ?? 'booru';
    final capabilities = <String>{};

    final rawFunctions = info['functions'];
    if (rawFunctions is List) {
      capabilities.addAll(rawFunctions.whereType<String>());
    }
    final rawPtilo = info['ptilo'] ?? info['manifest'];
    if (rawPtilo is Map) {
      final ptiloMap = rawPtilo.cast<String, Object?>();
      if (ptiloMap['apiVersion'] != 1 || ptiloMap['capabilities'] is! List) {
        throw StateError('插件 getInfo().ptilo 清单无效（要求 apiVersion: 1 与 capabilities 列表）');
      }
      capabilities.addAll(
        (ptiloMap['capabilities'] as List).whereType<String>(),
      );
      final rawArchetype = ptiloMap['archetype']?.toString().trim() ?? '';
      if (rawArchetype.isNotEmpty) archetype = rawArchetype;
      manifestJson = jsonEncode(ptiloMap);
    }

    final record = PtiloQjsSiteOverrideRecord(
      sourceId: resolvedSourceId,
      pluginId: matchedBuiltIn?.pluginId ?? resolvedUuid,
      runtimeName:
          matchedBuiltIn?.runtimeName ??
          'ptilo_site_${resolvedSourceId.replaceAll(RegExp(r'[^a-zA-Z0-9_]'), '_')}',
      version: resolvedVersion,
      bundleJs: normalizedScript,
      displayName: name.isNotEmpty
          ? name
          : (matchedBuiltIn?.descriptor.displayName ?? resolvedSourceId),
      description: describe.isNotEmpty
          ? describe
          : (matchedBuiltIn?.descriptor.description ?? ''),
      archetype: archetype,
      updatedAt: DateTime.now().toUtc(),
      manifestJson: manifestJson,
      npmName: npmName,
      updateUrl: updateUrl,
      sourceLabel: sourceLabel,
      aliases: matchedBuiltIn?.aliases ?? [resolvedSourceId],
      capabilities: capabilities.toList(growable: false),
    );

    final key = VenireQjsSitePluginRegistry.normalizeSourceKey(
      record.sourceId,
    );
    await _store.writeOverride(key, jsonEncode(record.toJson()));
    _records[key] = record;

    final plugin = record.toPlugin(builtIn: matchedBuiltIn);
    await _registry.applyOverrideAndReload(plugin);
    _ensureSourceDescriptorRegistered(plugin);
    notifyListeners();
    return record;
  }

  /// 按 Rossi 自身更新通道规则检查并同步更新指定站点（支持 `npmName` 多镜像与 `updateUrl` GitHub Release / 直链）。
  /// 返回 `true` 表示已下载并应用了新版本，`false` 表示已是最新。
  Future<bool> syncFromUpdateChannel(
    String sourceId, {
    bool forceWhenSameVersion = false,
  }) async {
    registerPtiloBuiltInQjsSitePlugins(_registry);
    final key = VenireQjsSitePluginRegistry.normalizeSourceKey(sourceId);
    final active = _registry.bySourceId(key);
    if (active == null) {
      throw StateError('未找到对应的 QuickJS 站点插件：$sourceId');
    }
    final channel = resolveUpdateChannel(key);
    final npmName = channel.npmName;
    final updateUrl = channel.updateUrl;
    final hasCustomUpdateUrl = (_customUpdateUrls[key] ?? '').trim().isNotEmpty;
    if (npmName.isEmpty && updateUrl.isEmpty) {
      throw StateError('该站点未配置 npmName 或更新地址（updateUrl）');
    }

    // 1. 若用户未手动覆盖 customUpdateUrl，则 npmName 通道优先（对齐 Rossi `fetchSelfChannelLatestVersion`）
    if (npmName.isNotEmpty && !hasCustomUpdateUrl) {
      final remoteVersion = await _withNetworkRetry(
        () => _fetchNpmLatestVersion(npmName),
      );
      if (!forceWhenSameVersion &&
          comparePtiloPluginVersion(remoteVersion, active.version) <= 0) {
        return false;
      }
      final script = await _withNetworkRetry(
        () => _downloadFromNpmOrGitHub(
          npmName: npmName,
          remoteVersion: remoteVersion,
          updateUrl: updateUrl,
        ),
      );
      await installFromScript(
        script,
        sourceLabel: '通道同步: $npmName@$remoteVersion',
        expectedSourceId: active.sourceId,
        expectedPluginId: active.pluginId,
      );
      return true;
    }

    // 2. GitHub Release API 通道
    if (_looksLikeGitHubReleaseApiUrl(updateUrl)) {
      final release = await _withNetworkRetry(
        () => _fetchJsonMapWithFallback(updateUrl),
      );
      final tagName = (release['tag_name']?.toString().trim().isNotEmpty == true)
          ? release['tag_name']!.toString().trim()
          : (release['name']?.toString().trim() ?? '');
      if (tagName.isEmpty) {
        throw StateError('Release 响应缺少 tag_name/name：$updateUrl');
      }
      if (!forceWhenSameVersion &&
          comparePtiloPluginVersion(tagName, active.version) <= 0) {
        return false;
      }
      final asset = _pickPreferredReleaseAsset(release['assets']);
      if (asset == null) {
        throw StateError('未找到可安装资源（仅支持 .cjs.br、.cjs 或 .js）');
      }
      final downloadUrl =
          asset['browser_download_url']?.toString().trim() ?? '';
      if (downloadUrl.isEmpty) {
        throw StateError('Release 资产缺少 browser_download_url');
      }
      final payload = await _withNetworkRetry(
        () => _downloadAssetWithFallback(downloadUrl),
      );
      final script = await _decodeDownloadedScript(payload);
      await installFromScript(
        script,
        sourceLabel: '通道同步: $tagName',
        expectedSourceId: active.sourceId,
        expectedPluginId: active.pluginId,
      );
      return true;
    }

    // 3. 直链脚本通道（下载并校验版本后覆盖）
    final payload = await _withNetworkRetry(
      () => _downloadAssetWithFallback(updateUrl),
    );
    final script = await _decodeDownloadedScript(payload);
    final info = await _inspectBundleInfo(script);
    final remoteVersion = _readStringField(info, 'version');
    if (!forceWhenSameVersion &&
        remoteVersion.isNotEmpty &&
        comparePtiloPluginVersion(remoteVersion, active.version) <= 0) {
      return false;
    }
    await installFromScript(
      script,
      sourceLabel: '通道同步: $updateUrl',
      expectedSourceId: active.sourceId,
      expectedPluginId: active.pluginId,
    );
    return true;
  }

  /// 批量检查并同步所有已配置更新通道的 QuickJS 站点。
  Future<({int checked, int updated, int failed, List<String> errors})>
  syncAllFromUpdateChannels() async {
    if (_syncing) {
      return (checked: 0, updated: 0, failed: 0, errors: const <String>[]);
    }
    _syncing = true;
    notifyListeners();
    try {
      registerPtiloBuiltInQjsSitePlugins(_registry);
      var checked = 0;
      var updated = 0;
      var failed = 0;
      final errors = <String>[];
      for (final plugin in _registry.all) {
        final channel = resolveUpdateChannel(plugin.sourceId);
        if (channel.npmName.isEmpty && channel.updateUrl.isEmpty) continue;
        checked++;
        try {
          final didUpdate = await syncFromUpdateChannel(plugin.sourceId);
          if (didUpdate) updated++;
        } catch (e) {
          failed++;
          errors.add(
            '${plugin.descriptor.displayName}: ${normalizeErrorMessage(e)}',
          );
        }
      }
      return (
        checked: checked,
        updated: updated,
        failed: failed,
        errors: errors,
      );
    } finally {
      _syncing = false;
      notifyListeners();
    }
  }

  /// 移除外部覆盖并恢复到编译时内置站点插件。
  Future<bool> revertToBuiltIn(String sourceId) async {
    final key = VenireQjsSitePluginRegistry.normalizeSourceKey(sourceId);
    final existed = _records.remove(key) != null;
    await _store.deleteOverride(key);
    final removedFromRegistry = await _registry.removeOverrideAndReload(key);
    if (existed || removedFromRegistry) {
      notifyListeners();
      return true;
    }
    return false;
  }

  void _ensureSourceDescriptorRegistered(VenireQjsSitePlugin plugin) {
    if (_sourceRegistry.byId(plugin.sourceId) == null) {
      _sourceRegistry.registerAll([PtiloRustExternalSource(plugin.descriptor)]);
    }
  }

  VenireQjsSitePlugin? _findBuiltInByPluginId(String uuid) {
    for (final plugin in ptiloSiteManifests.keys) {
      if (plugin.pluginId == uuid) return plugin;
    }
    return null;
  }

  String _deriveSourceIdFromUuid(String uuid) {
    final cleaned = uuid.trim().toLowerCase();
    if (cleaned.startsWith('ptilo.site.')) {
      return cleaned.substring('ptilo.site.'.length);
    }
    return cleaned.replaceAll(RegExp(r'[^a-z0-9_]+'), '_');
  }

  Future<Map<String, Object?>> _inspectBundleInfo(String bundleJs) async {
    final host = _registry.activeHost;
    if (host == null || !host.isAvailable) {
      throw StateError('QuickJS 运行时宿主当前不可用，无法校验插件脚本');
    }
    if (host is VenireQjsPluginUpdateHost) {
      return host.inspectBundleInfo(bundleJs);
    }
    // 兼容仅实现基础 VenireQjsPluginHost 的测试替身：使用临时一次性 runtime 校验。
    final probeRuntime =
        'ptilo_probe_${DateTime.now().microsecondsSinceEpoch}';
    try {
      await host.ensureBundle(
        runtimeName: probeRuntime,
        bundleName: 'probe@$probeRuntime',
        bundleJs: bundleJs,
        forceReplace: true,
      );
      return await host.callJson(
        runtimeName: probeRuntime,
        sourceId: probeRuntime,
        fnPath: 'getInfo',
        args: const <String, Object?>{},
      );
    } finally {
      try {
        await host.dropRuntime(probeRuntime);
      } catch (_) {}
    }
  }

  Future<String> _decodeScriptBytes(
    List<int> bytes, {
    required bool shouldUseBrotli,
  }) async {
    if (bytes.isEmpty) return '';
    if (!shouldUseBrotli) {
      return utf8.decode(bytes, allowMalformed: true);
    }
    final host = _registry.activeHost;
    if (host is VenireQjsPluginUpdateHost) {
      try {
        final decoded = await host.decompressBrotli(bytes);
        return utf8.decode(decoded, allowMalformed: true);
      } catch (e) {
        throw StateError('插件 Brotli 文件解压失败，可能已损坏或不是有效的压缩包：$e');
      }
    }
    throw StateError('当前 QuickJS 宿主不支持 Brotli (.br) 解压，请改用 .cjs / .js 脚本');
  }

  Future<String> _decodeDownloadedScript(
    VenireQjsRemoteFetchResponse payload,
  ) async {
    if (payload.body.isEmpty) return '';
    final lowerUrl = payload.url.toLowerCase();
    final contentEncoding =
        (payload.header('content-encoding') ?? '').toLowerCase();
    final shouldUseBrotli =
        lowerUrl.endsWith('.br') || contentEncoding.contains('br');
    final script = await _decodeScriptBytes(
      payload.body,
      shouldUseBrotli: shouldUseBrotli,
    );
    if (script.trim().isNotEmpty && _isHtmlDocumentText(script)) {
      throw StateError('远端返回了网页而非插件脚本：${payload.url}');
    }
    return script;
  }

  Future<VenireQjsRemoteFetchResponse> _downloadAssetWithFallback(
    String sourceUrl,
  ) async {
    final candidates = _buildUrlCandidates(sourceUrl);
    Object? lastError;
    for (final candidate in candidates) {
      try {
        final response = await _fetchBytes(
          candidate,
          headers: const {'Accept': '*/*'},
        );
        if (response.body.isEmpty) {
          lastError = StateError('空响应：$candidate');
          continue;
        }
        if (_looksLikeHtmlResponse(response)) {
          lastError = StateError('远端返回了网页而非插件脚本：$candidate');
          continue;
        }
        return response;
      } catch (e) {
        lastError = e;
      }
    }
    throw StateError('插件资源下载失败：$lastError');
  }

  Future<Map<String, Object?>> _fetchJsonMapWithFallback(
    String sourceUrl,
  ) async {
    final candidates = _buildUrlCandidates(sourceUrl);
    Object? lastError;
    for (final candidate in candidates) {
      try {
        final response = await _fetchBytes(
          candidate,
          headers: const {'Accept': 'application/json'},
        );
        final decoded = jsonDecode(
          utf8.decode(response.body, allowMalformed: true),
        );
        if (decoded is Map) return decoded.cast<String, Object?>();
        lastError = StateError('远端返回的 JSON 不是对象：$candidate');
      } catch (e) {
        lastError = e;
      }
    }
    throw StateError('远端 JSON 拉取失败：$lastError');
  }

  Future<String> _fetchNpmLatestVersion(String npmName) async {
    final encoded = Uri.encodeComponent(npmName.trim());
    final candidates = <({String url, String Function(Map<String, Object?>) read})>[
      (
        url: 'https://registry.npmmirror.com/$encoded',
        read: (m) => _nestedString(m, 'dist-tags', 'latest'),
      ),
      (
        url: 'https://data.jsdelivr.com/v1/package/npm/$encoded',
        read: (m) => _nestedString(m, 'tags', 'latest'),
      ),
      (
        url: 'https://registry.npmjs.org/$encoded',
        read: (m) => _nestedString(m, 'dist-tags', 'latest'),
      ),
    ];
    Object? lastError;
    for (final candidate in candidates) {
      try {
        final resp = await _fetchBytes(
          candidate.url,
          headers: const {'Accept': 'application/json'},
        );
        final decoded = jsonDecode(
          utf8.decode(resp.body, allowMalformed: true),
        );
        if (decoded is Map) {
          final latest = candidate.read(decoded.cast<String, Object?>()).trim();
          if (latest.isNotEmpty) return latest;
        }
      } catch (e) {
        lastError = e;
      }
    }
    throw StateError('无法获取 npm latest 版本：$npmName ($lastError)');
  }

  Future<String> _downloadFromNpmOrGitHub({
    required String npmName,
    required String remoteVersion,
    required String updateUrl,
  }) async {
    if (npmName.isNotEmpty) {
      for (final ext in const ['.cjs.br', '.cjs']) {
        final assetPath =
            'npm/$npmName@$remoteVersion/dist/$npmName.bundle$ext';
        for (final mirror in _cdnMirrors) {
          final url = '$mirror$assetPath';
          try {
            final payload = await _downloadAssetWithFallback(url);
            final script = (await _decodeDownloadedScript(payload)).trim();
            if (script.isNotEmpty) return script;
          } catch (_) {}
        }
      }
    }
    if (updateUrl.isNotEmpty) {
      if (_looksLikeGitHubReleaseApiUrl(updateUrl)) {
        final release = await _fetchJsonMapWithFallback(updateUrl);
        final asset = _pickPreferredReleaseAsset(release['assets']);
        final downloadUrl =
            asset?['browser_download_url']?.toString().trim() ?? '';
        if (downloadUrl.isNotEmpty) {
          final payload = await _downloadAssetWithFallback(downloadUrl);
          return (await _decodeDownloadedScript(payload)).trim();
        }
      } else {
        final payload = await _downloadAssetWithFallback(updateUrl);
        return (await _decodeDownloadedScript(payload)).trim();
      }
    }
    throw StateError('所有下载通道均失败：$npmName@$remoteVersion');
  }

  Future<VenireQjsRemoteFetchResponse> _fetchBytes(
    String url, {
    Map<String, String> headers = const {},
  }) async {
    final host = _registry.activeHost;
    if (host is VenireQjsPluginUpdateHost) {
      return host.fetchRemoteBytes(url, headers: headers);
    }
    final client = HttpClient()
      ..connectionTimeout = const Duration(seconds: 12);
    try {
      final request = await client.getUrl(Uri.parse(url));
      headers.forEach(request.headers.set);
      final response = await request.close().timeout(
        const Duration(seconds: 30),
      );
      final bytes = await consolidateHttpClientResponseBytes(response);
      if (response.statusCode < 200 || response.statusCode >= 300) {
        throw HttpException('HTTP ${response.statusCode}', uri: Uri.parse(url));
      }
      final outHeaders = <String, String>{};
      response.headers.forEach((name, values) {
        if (values.isNotEmpty) outHeaders[name] = values.join(', ');
      });
      return VenireQjsRemoteFetchResponse(
        status: response.statusCode,
        url: url,
        body: bytes,
        headers: outHeaders,
      );
    } finally {
      client.close(force: true);
    }
  }

  Future<T> _withNetworkRetry<T>(Future<T> Function() action) async {
    const maxAttempts = 3;
    Object? lastError;
    for (var attempt = 1; attempt <= maxAttempts; attempt++) {
      try {
        return await action();
      } catch (e) {
        lastError = e;
        if (!_isNetworkRetryableError(e) || attempt >= maxAttempts) {
          rethrow;
        }
        await Future<void>.delayed(Duration(milliseconds: 400 * attempt));
      }
    }
    throw StateError('网络错误，重试次数用尽：$lastError');
  }

  static List<String> _buildUrlCandidates(String sourceUrl) {
    final uri = Uri.tryParse(sourceUrl);
    final result = <String>[];
    if (uri != null &&
        (uri.host == 'raw.githubusercontent.com' ||
            uri.host == 'github.com' ||
            uri.host == 'www.github.com')) {
      for (final mirror in _ghProxyMirrors) {
        result.add('$mirror$sourceUrl');
      }
    }
    result.add(sourceUrl);
    return result.toSet().toList(growable: false);
  }

  static bool _looksLikeGitHubReleaseApiUrl(String url) {
    final uri = Uri.tryParse(url);
    if (uri == null) return false;
    return uri.host.toLowerCase() == 'api.github.com' &&
        uri.path.toLowerCase().contains('/releases');
  }

  static Map<String, Object?>? _pickPreferredReleaseAsset(Object? rawAssets) {
    if (rawAssets is! List) return null;
    final assets = rawAssets
        .whereType<Map>()
        .map((m) => m.cast<String, Object?>())
        .where(
          (m) =>
              (m['browser_download_url']?.toString().trim().isNotEmpty ??
                  false) &&
              (m['name']?.toString().trim().isNotEmpty ?? false),
        )
        .toList();
    Map<String, Object?>? byExt(String ext) {
      for (final asset in assets) {
        final name = asset['name']?.toString().toLowerCase().trim() ?? '';
        if (name.endsWith(ext)) return asset;
      }
      return null;
    }

    return byExt('.cjs.br') ?? byExt('.cjs') ?? byExt('.js');
  }

  static String _readStringField(Map<String, Object?> info, String key) {
    final direct = info[key]?.toString().trim() ?? '';
    if (direct.isNotEmpty) return direct;
    final data = info['data'];
    if (data is Map) {
      return data[key]?.toString().trim() ?? '';
    }
    return '';
  }

  static String _nestedString(
    Map<String, Object?> map,
    String outer,
    String inner,
  ) {
    final nested = map[outer];
    if (nested is Map) {
      return nested[inner]?.toString() ?? '';
    }
    return '';
  }

  static bool _isHtmlDocumentText(String text) {
    final lower = text.trimLeft().toLowerCase();
    return lower.startsWith('<!doctype html') ||
        lower.startsWith('<html') ||
        lower.startsWith('<head') ||
        lower.startsWith('<body');
  }

  static bool _looksLikeHtmlResponse(VenireQjsRemoteFetchResponse response) {
    final ct = (response.header('content-type') ?? '').toLowerCase();
    final declaresHtml =
        ct.contains('text/html') || ct.contains('application/xhtml');
    final prefixLen = response.body.length > 2048 ? 2048 : response.body.length;
    final prefix = utf8.decode(
      response.body.sublist(0, prefixLen),
      allowMalformed: true,
    );
    if (_isHtmlDocumentText(prefix)) return true;
    return declaresHtml && prefix.trimLeft().startsWith('<');
  }

  static bool _isNetworkRetryableError(Object error) {
    if (error is TimeoutException ||
        error is SocketException ||
        error is HandshakeException) {
      return true;
    }
    final lower = error.toString().toLowerCase();
    if (lower.contains('rate limit') || lower.contains('too many requests')) {
      return true;
    }
    const nonRetryable = [
      '远端返回了网页',
      'http 404',
      'http 401',
      'http 403',
      'getinfo',
      '缺少 uuid',
      'id 不一致',
      '脚本内容为空',
      '不支持的插件文件格式',
    ];
    for (final marker in nonRetryable) {
      if (lower.contains(marker)) return false;
    }
    return lower.contains('socketexception') ||
        lower.contains('timed out') ||
        lower.contains('timeout') ||
        lower.contains('connection reset') ||
        lower.contains('connection refused') ||
        lower.contains('network');
  }

  static String normalizeErrorMessage(Object error) {
    var text = error.toString().trim();
    const prefixes = [
      'Bad state: ',
      'Exception: ',
      'FormatException: ',
      'Invalid argument(s): ',
    ];
    for (final prefix in prefixes) {
      if (text.startsWith(prefix)) {
        text = text.substring(prefix.length).trim();
      }
    }
    return text.isEmpty ? '操作失败' : text;
  }
}
