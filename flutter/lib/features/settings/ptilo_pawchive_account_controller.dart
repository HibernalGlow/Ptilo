// Pawchive 账号与收藏同步（Dart 实现）。
//
// TODO(ADR-0018, 可选): 后续可迁移到 `vendor/ptilo/rust` pawchive crate 经 FRB 暴露，
// 届时本文件只保留 UI 状态与安全存储桥接。

import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:module_prisma/module_prisma.dart';
import 'package:venire_secure_store/venire_secure_store.dart';

import 'package:ptilo_flutter/features/settings/ptilo_pawchive_creator_index.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';

typedef PtiloPawchiveWorkImport = ({int added, int existing, int skipped});

const ptiloPawchiveCookieKey = 'ptilo.pawchive.cookie';
const ptiloPawchiveUserKey = 'pawchive.username';
const ptiloPawchiveCreatorsKey = 'pawchive.favoriteCreators';

/// 导入后的创作者以 Ptilo 画师 handle 形式保存：`booru:pawchive:<service>:<id>`。
String ptiloPawchiveHandle(String service, String id) =>
    'booru:pawchive:$service:$id';

class PtiloPawchiveAccountController extends ChangeNotifier {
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

  bool busy = false;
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

  Future<bool> restore() => _run(() async {
    loggedIn = false;
    final cookie = await secureStore.read(ptiloPawchiveCookieKey);
    if (cookie == null || cookie.isEmpty) return;
    await service.fetchFavorites(cookie: cookie);
    loggedIn = true;
  });

  Future<bool> _run(Future<void> Function() body) async {
    if (_disposed || busy) return false;
    busy = true;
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
      busy = false;
      _publish();
    }
  }

  void _publish() {
    if (!_disposed) notifyListeners();
  }

  @override
  void dispose() {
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
    loggedIn = true;
  }

  Future<bool> logout() => _run(() async {
    await secureStore.delete(ptiloPawchiveCookieKey);
    loggedIn = false;
  });

  /// 从 Pawchive 拉取收藏并合并到本地（只增不删）。
  Future<bool> importFavorites() => _run(() async {
    final cookie = await _cookie();
    await _merge(await service.fetchFavorites(cookie: cookie));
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
  });

  Future<bool> toggleLocalCreator({
    required String service,
    required String id,
    required String name,
  }) => _run(() async {
    final handle = ptiloPawchiveHandle(service, id);
    final next = creators;
    final previousCount = next.length;
    next.removeWhere((c) => c.handle.toLowerCase() == handle.toLowerCase());
    if (next.length == previousCount) next.add((handle: handle, name: name));
    await _saveCreators(next);
  });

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
    final list = List.of(creators);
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
    await _saveCreators(list, username: username);
    lastImported = added;
  }

  Future<void> _saveCreators(
    List<({String handle, String name})> creators, {
    String? username,
  }) async {
    final encoded = ptiloEncodePawchiveCreators(creators);
    final saved = await settingsStore.setValues({
      ptiloPawchiveCreatorsKey: encoded,
      ptiloPawchiveUserKey: ?username,
    }, optimistic: false);
    if (!saved) throw const _PawchivePersistenceFailure();
    ptiloParsePawchiveCreators(encoded);
  }
}

class _PawchivePersistenceFailure implements Exception {
  const _PawchivePersistenceFailure();
}
