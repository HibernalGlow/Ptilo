import 'dart:convert';

import 'package:venire_secure_store/venire_secure_store.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';

/// Per-site login credentials kept only in the OS keychain (aligned with
/// Prisma `CredentialStore`). The SQLite settings store never holds secrets.
final class PtiloSiteCredentialVault {
  PtiloSiteCredentialVault({required this.secureStore, required this.registry});

  static const _prefix = 'ptilo.site.';
  static const _legacyFields = ['username', 'apiKey', 'cookie'];

  final VenireSecureStore secureStore;
  final ContentSourceRegistry registry;

  Future<Map<String, String>> read(String siteId) async {
    try {
      final raw = await secureStore.read('$_prefix$siteId');
      if (raw == null || raw.isEmpty) return const {};
      final decoded = jsonDecode(raw);
      if (decoded is! Map) return const {};
      return decoded.map((k, v) => MapEntry(k.toString(), v.toString()));
    } catch (_) {
      return const {};
    }
  }

  /// Saves credentials and applies them to the live registry immediately.
  Future<void> save(
    String siteId, {
    String? username,
    String? apiKey,
    String? userId,
    String? cookie,
  }) async {
    final next = Map<String, String>.of(await read(siteId));
    void put(String k, String? v) {
      if (v == null) return;
      final t = v.trim();
      t.isEmpty ? next.remove(k) : next[k] = t;
    }

    put('username', username);
    put('apiKey', apiKey);
    put('userId', userId);
    put('cookie', cookie);
    if (next.isEmpty) {
      await secureStore.delete('$_prefix$siteId');
    } else {
      await secureStore.write('$_prefix$siteId', jsonEncode(next));
    }
    _apply(siteId, next);
  }

  Future<void> clear(String siteId) async {
    await secureStore.delete('$_prefix$siteId');
    _apply(siteId, const {});
  }

  /// Startup: migrate legacy plaintext values, then hydrate every registered site.
  Future<void> hydrate({PtiloSettingsStore? legacyStore}) async {
    for (final source in registry.all) {
      final id = source.descriptor.id;
      if (legacyStore != null) await _migrateLegacy(id, legacyStore);
      _apply(id, await read(id));
    }
  }

  Future<void> _migrateLegacy(String id, PtiloSettingsStore store) async {
    final legacy = <String, String>{
      for (final f in _legacyFields)
        f: store.stringValue('booru.site.$id.$f', '').trim(),
    }..removeWhere((_, v) => v.isEmpty);
    if (legacy.isEmpty) return;
    final current = await read(id);
    await save(
      id,
      username: current['username'] ?? legacy['username'],
      apiKey: current['apiKey'] ?? legacy['apiKey'],
      cookie: current['cookie'] ?? legacy['cookie'],
    );
    for (final f in legacy.keys) {
      await store.setValue('booru.site.$id.$f', '');
    }
  }

  void _apply(String id, Map<String, String> v) {
    final curr = registry.credentialsFor(id);
    registry.updateCredentials(
      id,
      curr.copyWith(
        username: v['username'] ?? '',
        apiKey: v['apiKey'] ?? '',
        userId: v['userId'] ?? '',
        cookie: v['cookie'] ?? '',
      ),
    );
  }
}
