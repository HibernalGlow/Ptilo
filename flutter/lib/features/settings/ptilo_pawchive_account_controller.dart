// Pawchive 账号与收藏同步（Dart 实现）。
//
// TODO(ADR-0018, 可选): 后续可迁移到 `vendor/ptilo/rust` pawchive crate 经 FRB 暴露，
// 届时本文件只保留 UI 状态与安全存储桥接。
import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:module_prisma/module_prisma.dart';
import 'package:venire_secure_store/venire_secure_store.dart';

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

  /// 已保存的 handle 列表（去重、保序）。
  List<String> get creatorHandles {
    final raw = settingsStore.stringValue(ptiloPawchiveCreatorsKey, '[]');
    try {
      final v = jsonDecode(raw);
      if (v is List) return [for (final e in v) '$e'];
    } catch (_) {}
    return const [];
  }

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
    final list = List.of(creatorHandles);
    final seen = {for (final h in list) h.toLowerCase()};
    var added = 0;
    for (final r in remote) {
      final h = ptiloPawchiveHandle(r.service, r.id);
      if (seen.add(h.toLowerCase())) {
        list.add(h);
        added++;
      }
    }
    lastImported = added;
    await settingsStore.setValue(ptiloPawchiveCreatorsKey, jsonEncode(list));
  }
}
