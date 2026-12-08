// Pawchive 账号与收藏同步（Dart 实现）。
//
// TODO(ADR-0018, 可选): 后续可迁移到 `vendor/ptilo/rust` pawchive crate 经 FRB 暴露，
// 届时本文件只保留 UI 状态与安全存储桥接。

import 'package:flutter/foundation.dart';
import 'package:module_prisma/module_prisma.dart';
import 'package:venire_secure_store/venire_secure_store.dart';

import 'package:ptilo_flutter/features/settings/ptilo_pawchive_creator_index.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';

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
  }) : secureStore = secureStore ?? FlutterVenireSecureStore(),
       service = service ?? PawchiveAccountService();

  final PtiloSettingsStore settingsStore;
  final VenireSecureStore secureStore;
  final PawchiveAccountService service;

  bool busy = false;
  bool loggedIn = false;
  PawchiveAccountError? lastError;
  int lastImported = 0;
  int lastPushed = 0;

  String get username => settingsStore.stringValue(ptiloPawchiveUserKey, '');

  /// 已保存的创作者（handle + 名字，去重、保序）。
  List<({String handle, String name})> get creators =>
      ptiloParsePawchiveCreators(
        settingsStore.stringValue(ptiloPawchiveCreatorsKey, '[]'),
      );

  List<String> get creatorHandles => [for (final c in creators) c.handle];

  Future<void> restore() async {
    loggedIn =
        ((await secureStore.read(ptiloPawchiveCookieKey)) ?? '').isNotEmpty;
    notifyListeners();
  }

  Future<bool> _run(Future<void> Function() body) async {
    busy = true;
    lastError = null;
    notifyListeners();
    try {
      await body();
      return true;
    } on PawchiveAccountException catch (e) {
      lastError = e.kind;
      if (e.kind == PawchiveAccountError.sessionExpired) {
        await secureStore.delete(ptiloPawchiveCookieKey);
        loggedIn = false;
      }
      return false;
    } finally {
      busy = false;
      notifyListeners();
    }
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
    await secureStore.write(ptiloPawchiveCookieKey, s.cookie);
    await settingsStore.setValue(ptiloPawchiveUserKey, s.username);
    loggedIn = true;
    await _merge(s.favorites);
  }

  Future<void> logout() async {
    await secureStore.delete(ptiloPawchiveCookieKey);
    loggedIn = false;
    notifyListeners();
  }

  /// 从 Pawchive 拉取收藏并合并到本地（只增不删）。
  Future<bool> importFavorites() => _run(() async {
    final cookie = await _cookie();
    await _merge(await service.fetchFavorites(cookie: cookie));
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

  Future<String> _cookie() async {
    final c = await secureStore.read(ptiloPawchiveCookieKey) ?? '';
    if (c.isEmpty) {
      throw const PawchiveAccountException(PawchiveAccountError.sessionExpired);
    }
    return c;
  }

  Future<void> _merge(List<PawchiveFavoriteCreator> remote) async {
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
    lastImported = added;
    await settingsStore.setValue(
      ptiloPawchiveCreatorsKey,
      ptiloEncodePawchiveCreators(list),
    );
    ptiloParsePawchiveCreators(ptiloEncodePawchiveCreators(list));
  }
}
