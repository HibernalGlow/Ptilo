import 'dart:async';
import 'dart:convert';

import 'package:flutter/foundation.dart';

import '../../../core/ptilo_x_client.dart';
import '../../settings/ptilo_settings_store.dart';

/// Mirrors Flare's `ActiveAccountPresenter.kt`:
/// Tracks known X account identities and their browser profile / session slots
/// in `PtiloSettingsStore`, enabling quick switching between multiple X accounts.
final class XAccountSlot {
  const XAccountSlot({
    required this.id,
    required this.handle,
    required this.name,
    this.profileImageUrl,
    this.browserProfileId,
    this.sessionFingerprint,
  });

  final String id;
  final String handle;
  final String name;
  final String? profileImageUrl;
  final String? browserProfileId;
  final String? sessionFingerprint;

  Map<String, Object?> toJson() => {
    'id': id,
    'handle': handle,
    'name': name,
    if (profileImageUrl != null) 'profileImageUrl': profileImageUrl,
    if (sessionFingerprint != null) 'sessionFingerprint': sessionFingerprint,
    if (browserProfileId != null) 'browserProfileId': browserProfileId,
  };

  static XAccountSlot? fromJson(Object? raw) {
    if (raw is! Map) return null;
    final id = raw['id']?.toString() ?? '';
    final handle = raw['handle']?.toString() ?? '';
    if (id.isEmpty && handle.isEmpty) return null;
    return XAccountSlot(
      id: id,
      handle: handle,
      name: raw['name']?.toString() ?? handle,
      profileImageUrl: raw['profileImageUrl']?.toString(),
      sessionFingerprint: raw['sessionFingerprint']?.toString(),
      browserProfileId: raw['browserProfileId']?.toString(),
    );
  }
}

final class XAccountsPresenter extends ChangeNotifier {
  static const _accountsKey = 'x.accounts.slots.v1';

  XAccountsPresenter({this.settingsStore}) {
    _slots = _restore();
  }

  final PtiloSettingsStore? settingsStore;
  List<XAccountSlot> _slots = const [];

  List<XAccountSlot> get slots => _slots;

  void recordActiveAccount(
    PtiloXPayload account, {
    String? browserProfileId,
    String? sessionFingerprint,
  }) {
    final id = account['id']?.toString() ?? '';
    final handle = account['handle']?.toString() ?? '';
    if (id.isEmpty && handle.isEmpty) return;
    final next = XAccountSlot(
      id: id,
      handle: handle,
      name: account['name']?.toString() ?? handle,
      profileImageUrl: account['profileImageUrl']?.toString(),
      sessionFingerprint: sessionFingerprint,
      browserProfileId:
          browserProfileId ??
          _slots
              .where((s) => s.id == id || s.handle == handle)
              .map((s) => s.browserProfileId)
              .firstOrNull,
    );
    _slots = [
      next,
      ..._slots.where((s) => s.id != id && s.handle != handle),
    ];
    _persist();
    notifyListeners();
  }

  void removeSlot(String idOrHandle) {
    _slots = _slots
        .where((s) => s.id != idOrHandle && s.handle != idOrHandle)
        .toList(growable: false);
    _persist();
    notifyListeners();
  }

  List<XAccountSlot> _restore() {
    final raw = settingsStore?.stringValue(_accountsKey, '') ?? '';
    if (raw.isEmpty) return const [];
    try {
      final decoded = jsonDecode(raw);
      if (decoded is! List) return const [];
      return decoded
          .map(XAccountSlot.fromJson)
          .whereType<XAccountSlot>()
          .toList(growable: false);
    } catch (_) {
      return const [];
    }
  }

  void _persist() {
    final store = settingsStore;
    if (store == null) return;
    unawaited(
      store.setValue(
        _accountsKey,
        jsonEncode([for (final s in _slots) s.toJson()]),
      ),
    );
  }
}
