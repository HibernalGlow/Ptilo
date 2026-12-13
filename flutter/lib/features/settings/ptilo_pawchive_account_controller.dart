// Pawchive 账号与收藏同步（Dart 实现）。
//
// TODO(ADR-0018, 可选): 后续可迁移到 `vendor/ptilo/rust` pawchive crate 经 FRB 暴露，
// 届时本文件只保留 UI 状态与安全存储桥接。

import 'dart:async';
import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:module_prisma/module_prisma.dart';
import 'package:venire_secure_store/venire_secure_store.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';
import 'package:ptilo_flutter/workspace/ptilo_qjs_site_bridge.dart';

import 'package:ptilo_flutter/features/settings/ptilo_pawchive_creator_index.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';

typedef PtiloPawchiveWorkImport = ({int added, int existing, int skipped});

const ptiloPawchiveCookieKey = 'ptilo.pawchive.cookie';
const ptiloPawchiveUserKey = 'pawchive.username';
const ptiloPawchiveCreatorsKey = 'pawchive.favoriteCreators';
const _remoteCreatorsKey = 'pawchive.syncedCreatorHandles';

/// 导入后的创作者以 Ptilo 画师 handle 形式保存：`booru:pawchive:<service>:<id>`。
String ptiloPawchiveHandle(String service, String id) =>
    'booru:pawchive:$service:$id';

class PtiloPawchiveAccountController extends ChangeNotifier {
  static final _bound = Expando<PtiloPawchiveAccountController>();
  static PtiloPawchiveAccountController? forStore(PtiloSettingsStore store) =>
      _bound[store];
  void bindWorkspace() => _bound[settingsStore] = this;

  PtiloPawchiveAccountController({
    required this.settingsStore,
    VenireSecureStore? secureStore,
    PawchiveAccountService? service,
  }) : secureStore =
           secureStore ??
           FlutterVenireSecureStore.withMacOsLoginKeychainFallback(),
       service = service ?? PawchiveAccountService();

  final PtiloSettingsStore settingsStore;
  final VenireSecureStore secureStore;
  final PawchiveAccountService service;

  Completer<void>? _active;
  bool get busy => _active != null;
  int _sessionRevision = 0;
  final _pending = <String, Future<bool>>{};
  bool loggedIn = false;
  PawchiveAccountError? lastError;
  bool localFailure = false;
  int lastImported = 0;
  int lastPushed = 0;
  bool _disposed = false;

  String get username => settingsStore.stringValue(ptiloPawchiveUserKey, '');

  /// 已保存的创作者（handle + 名字，去重、保序）。
  List<({String handle, String name})> get creators =>
      ptiloParsePawchiveCreators(
        settingsStore.stringValue(ptiloPawchiveCreatorsKey, '[]'),
      );

  List<String> get creatorHandles => [for (final c in creators) c.handle];

  Set<String> get _synced {
    final data = settingsStore.stringValue(_remoteCreatorsKey, '[]');
    try {
      final ids = jsonDecode(data);
      if (ids is List) return ids.whereType<String>().toSet();
    } on FormatException {
      // Invalid previous snapshot cannot establish a remote deletion.
    }
    return {};
  }

  Future<bool> restore() => _run(() async {
    loggedIn = false;
    final cookie = await secureStore.read(ptiloPawchiveCookieKey);
    if (cookie == null || cookie.isEmpty) return;
    await _merge(await _fetchCreators(cookie));
    loggedIn = true;
  });

  Future<bool> _run(Future<void> Function() body) async {
    if (_disposed || busy) return false;
    final active = _active = Completer<void>();
    lastError = null;
    localFailure = false;
    // Restore also runs from initState, before the card subscribes.
    _publish();
    try {
      await body();
      return true;
    } on PawchiveAccountException catch (e) {
      lastError = e.kind;
      if (e.kind == PawchiveAccountError.sessionExpired) {
        _sessionRevision++;
        loggedIn = false;
        try {
          await secureStore.delete(ptiloPawchiveCookieKey);
        } on PlatformException {
          // Keep the expired status even when keychain cleanup fails.
        } on MissingPluginException {
          // The stale cookie will still fail verification on the next restore.
        }
      }
      return false;
    } on PlatformException {
      localFailure = true;
      return false;
    } on MissingPluginException {
      localFailure = true;
      return false;
    } on _PawchivePersistenceFailure {
      localFailure = true;
      return false;
    } finally {
      _active = null;
      active.complete();
      _publish();
    }
  }

  void _publish() {
    if (!_disposed) notifyListeners();
  }

  @override
  void dispose() {
    if (forStore(settingsStore) == this) _bound[settingsStore] = null;
    _disposed = true;
    super.dispose();
  }

  Future<bool> loginWithPassword(String user, String password) =>
      _run(() async {
        final s = await service.loginWithCredentials(
          username: user,
          password: password,
        );
        await _accept(s);
      });

  Future<bool> loginWithCookie(String cookie, {String user = ''}) =>
      _run(() async {
        final s = await service.loginWithCookie(cookie: cookie, username: user);
        await _accept(s);
      });

  Future<void> _accept(PawchiveSession s) async {
    final previous = await secureStore.read(ptiloPawchiveCookieKey);
    await secureStore.write(ptiloPawchiveCookieKey, s.cookie);
    try {
      if (await secureStore.read(ptiloPawchiveCookieKey) != s.cookie) {
        throw const _PawchivePersistenceFailure();
      }
      await _merge(s.favorites, username: s.username);
    } catch (_) {
      if (previous == null || previous.isEmpty) {
        await secureStore.delete(ptiloPawchiveCookieKey);
      } else {
        await secureStore.write(ptiloPawchiveCookieKey, previous);
      }
      rethrow;
    }
    _sessionRevision++;
    loggedIn = true;
  }

  Future<bool> logout() => _run(() async {
    await secureStore.delete(ptiloPawchiveCookieKey);
    _sessionRevision++;
    loggedIn = false;
    await _merge(const [], username: '');
  });

  /// Preserve local-only creators while reconciling the last remote snapshot.
  Future<bool> importFavorites() => _run(() async {
    final cookie = await _cookie();
    await _merge(await _fetchCreators(cookie));
  });

  PtiloPawchiveWorkImport? lastWorkImport;
  int _workImportRevision = 0;
  int get workImportRevision => _workImportRevision;

  Future<bool> importWorkFavorites() => _run(() async {
    lastWorkImport = null;
    final response = await settingsStore.client.transport.invoke(
      'pawchive.import_post_favorites',
      {'session': PawchiveAccountService.normalizeCookie(await _cookie())},
    );
    if (response.error?.code == 'storage') {
      throw const _PawchivePersistenceFailure();
    }
    final result = response.result;
    final data = result is Map ? result['data'] : null;
    if (!response.ok || data is! Map) {
      throw const PawchiveAccountException(PawchiveAccountError.server);
    }
    if (data['sessionExpired'] == true) {
      throw const PawchiveAccountException(PawchiveAccountError.sessionExpired);
    }
    if (data case {
      'added': final int added,
      'existing': final int existing,
      'skipped': final int skipped,
    }) {
      lastWorkImport = (added: added, existing: existing, skipped: skipped);
      _workImportRevision++;
    } else {
      throw const PawchiveAccountException(PawchiveAccountError.server);
    }
  });

  /// 把本地有、远端没有的创作者推送收藏。
  Future<bool> pushFavorites() => _run(() async {
    final cookie = await _cookie();
    final local = <({String service, String id})>[];
    for (final h in creatorHandles) {
      final p = h.split(':');
      if (p.length >= 4 && p[1] == 'pawchive') {
        local.add((service: p[2], id: p.sublist(3).join(':')));
      }
    }
    lastPushed = await service.pushMissing(cookie: cookie, local: local);
    await _merge(await _fetchCreators(cookie));
  });

  // The account card authenticates at the official origin. Its session must
  // never be forwarded to a separately configured browsing mirror.
  Future<Map<String, Object?>?> _invoke(
    String cookie,
    String method,
    Map<String, Object?> arguments,
  ) => PtiloQjsSiteBridge.invokeCapability(
    sourceId: 'pawchive',
    credentials: SourceSiteCredentials(
      cookie: 'session=${PawchiveAccountService.normalizeCookie(cookie)}',
    ),
    baseUrl: PawchiveAccountService.defaultBaseUrl,
    method: method,
    arguments: arguments,
  );

  Future<List<PawchiveFavoriteCreator>> _fetchCreators(String cookie) async {
    final result = await _invoke(cookie, 'getFavorites', {'type': 'artist'});
    if (result == null) return service.fetchFavorites(cookie: cookie);
    final rows = result['items'];
    if (rows is! List ||
        result['hasNext'] == true ||
        result['hasNextPage'] == true) {
      throw const PawchiveAccountException(PawchiveAccountError.server);
    }
    final remote = PawchiveAccountService.parseFavorites(
      jsonEncode(rows),
      PawchiveAccountService.defaultBaseUrl,
    );
    if (remote.length != rows.length) {
      throw const PawchiveAccountException(PawchiveAccountError.server);
    }
    return remote;
  }

  Future<void> _setRemote(
    String cookie,
    String serviceId,
    String id,
    bool target,
  ) async {
    try {
      final reply = await _invoke(cookie, 'toggleFollow', {
        'service': serviceId,
        'creatorId': id,
        'following': target,
      });
      final ok = reply != null
          ? reply['following'] == target
          : await service.setFavorite(
              cookie: cookie,
              service: serviceId,
              creatorId: id,
              favorite: target,
            );
      if (ok) return;
    } on PawchiveAccountException catch (e) {
      if (e.kind == PawchiveAccountError.sessionExpired) rethrow;
    } catch (_) {
      // The write may already have reached the server. Only read back.
    }
    final actual = await _fetchCreators(cookie);
    if (actual.any((c) => c.service == serviceId && c.id == id) != target) {
      throw const PawchiveAccountException(PawchiveAccountError.server);
    }
  }

  Future<bool> toggleLocalCreator({
    required String service,
    required String id,
    required String name,
  }) => toggleCreatorFavorite(service: service, id: id, name: name);

  Future<bool> toggleCreatorFavorite({
    required String service,
    required String id,
    required String name,
  }) {
    final handle = ptiloPawchiveHandle(service, id);
    final key = handle.toLowerCase();
    return _pending.putIfAbsent(key, () {
      final revision = _sessionRevision;
      final target = !creatorHandles.any((h) => h.toLowerCase() == key);
      return _setCreatorFavorite(
        service,
        id,
        name,
        handle,
        target,
        revision,
      ).whenComplete(() {
        _pending.remove(key);
      });
    });
  }

  Future<bool> _setCreatorFavorite(
    String service,
    String id,
    String name,
    String handle,
    bool target,
    int revision,
  ) async {
    // Preserve the action the user saw even if restore changes the list.
    while (_active != null) {
      await _active!.future;
    }
    if (_disposed || revision != _sessionRevision) return false;
    return _run(() async {
      final next = creators;
      if (next.any((c) => c.handle.toLowerCase() == handle.toLowerCase()) ==
          target)
        return;
      next.removeWhere((c) => c.handle.toLowerCase() == handle.toLowerCase());
      final cookie = await secureStore.read(ptiloPawchiveCookieKey);
      final synced = _synced;
      if (cookie != null && cookie.trim().isNotEmpty) {
        await _setRemote(cookie, service, id, target);
        loggedIn = true;
        if (target) {
          synced.add(handle);
        } else {
          synced.remove(handle);
        }
      } else {
        loggedIn = false;
        synced.remove(handle);
      }
      if (target) next.add((handle: handle, name: name));
      await _saveCreators(next, synced: synced);
    });
  }

  Future<String> _cookie() async {
    final c = await secureStore.read(ptiloPawchiveCookieKey) ?? '';
    if (c.isEmpty) {
      throw const PawchiveAccountException(PawchiveAccountError.sessionExpired);
    }
    return c;
  }

  Future<void> _merge(
    List<PawchiveFavoriteCreator> remote, {
    String? username,
  }) async {
    final previous = _synced;
    final snapshot = {
      for (final c in remote) ptiloPawchiveHandle(c.service, c.id),
    };
    final list = creators
        .where(
          (entry) =>
              !previous.contains(entry.handle) ||
              snapshot.contains(entry.handle),
        )
        .toList();
    final index = {
      for (var i = 0; i < list.length; i++) list[i].handle.toLowerCase(): i,
    };
    var added = 0;
    for (final r in remote) {
      final h = ptiloPawchiveHandle(r.service, r.id);
      final i = index[h.toLowerCase()];
      if (i == null) {
        index[h.toLowerCase()] = list.length;
        list.add((handle: h, name: r.name));
        added++;
      } else if (list[i].name.isEmpty && r.name.isNotEmpty) {
        list[i] = (handle: list[i].handle, name: r.name); // backfill legacy
      }
    }
    if (username != null ||
        !setEquals(previous, snapshot) ||
        ptiloEncodePawchiveCreators(list) !=
            ptiloEncodePawchiveCreators(creators)) {
      await _saveCreators(list, username: username, synced: snapshot);
    }
    lastImported = added;
  }

  Future<void> _saveCreators(
    List<({String handle, String name})> creators, {
    String? username,
    required Set<String> synced,
  }) async {
    final encoded = ptiloEncodePawchiveCreators(creators);
    final saved = await settingsStore.setValues({
      ptiloPawchiveCreatorsKey: encoded,
      _remoteCreatorsKey: jsonEncode(synced.toList()..sort()),
      ptiloPawchiveUserKey: ?username,
    }, optimistic: false);
    if (!saved) throw const _PawchivePersistenceFailure();
    ptiloParsePawchiveCreators(encoded);
  }
}

class _PawchivePersistenceFailure implements Exception {
  const _PawchivePersistenceFailure();
}
