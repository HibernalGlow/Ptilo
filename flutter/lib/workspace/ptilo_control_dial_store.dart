import 'dart:async';
import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';

/// Ptilo 通用轮盘与底栏配置存储（泛型复用：快速回顾、气泡工作区等共享同一套 Rust SQLite + 云同步存储）。
class PtiloDialConfigStore<T> extends ChangeNotifier {
  PtiloDialConfigStore({
    required this.settingKey,
    required this.prefsKey,
    required this.defaults,
    required this.encodeAction,
    required this.decodeAction,
    required this.noneAction,
    this.includeLegacySlots = false,
  }) : _bindings = defaults;

  final String settingKey;
  final String prefsKey;
  final VenireControlDialBindings<T> defaults;
  final String Function(T action) encodeAction;
  final T Function(String? raw, T fallback) decodeAction;
  final T noneAction;
  final bool includeLegacySlots;

  PtiloSettingsStore? _settingsStore;
  VenireControlDialBindings<T> _bindings;
  bool _hydrated = false;

  VenireControlDialBindings<T> get bindings => _bindings;

  @protected
  PtiloSettingsStore? get settingsStore => _settingsStore;

  @protected
  bool get isHydrated => _hydrated;

  @protected
  void markHydrated() {
    _hydrated = true;
  }

  Map<String, Object> encodeBindings(VenireControlDialBindings<T> b) =>
      b.toJson(
        encodeAction: encodeAction,
        includeLegacySlots: includeLegacySlots,
        fallbackNone: noneAction,
      );

  VenireControlDialBindings<T> decodeBindings(Map<String, dynamic> map) =>
      VenireControlDialBindings.fromJson<T>(
        map,
        defaults: defaults,
        decodeAction: decodeAction,
        noneAction: noneAction,
      );

  void attachSettingsStore(PtiloSettingsStore store) {
    if (identical(_settingsStore, store)) {
      syncFromSettingsStore(store);
      return;
    }
    _settingsStore = store;
    syncFromSettingsStore(store);
  }

  void detachSettingsStore(PtiloSettingsStore store) {
    if (identical(_settingsStore, store)) {
      _settingsStore = null;
    }
  }

  /// 从 Rust `PtiloSettingsStore` 同步配置；子类可覆写以附加同步字段。
  @mustCallSuper
  bool syncBindingsFromSettingsStore(PtiloSettingsStore store) {
    final raw = store.stringValue(settingKey, '');
    if (raw.isEmpty) return false;
    try {
      final decoded = jsonDecode(raw);
      if (decoded is Map) {
        final next = decodeBindings(decoded.cast<String, dynamic>());
        if (jsonEncode(encodeBindings(next)) !=
            jsonEncode(encodeBindings(_bindings))) {
          _bindings = next;
          return true;
        }
      }
    } catch (_) {}
    return false;
  }

  void syncFromSettingsStore(PtiloSettingsStore store) {
    if (syncBindingsFromSettingsStore(store)) {
      notifyListeners();
    }
  }

  /// 从 `SharedPreferences` 兜底恢复配置（无 Rust store 或尚未水合时）。
  @protected
  Future<bool> hydrateBindingsFromPrefs(SharedPreferences prefs) async {
    final raw = prefs.getString(prefsKey);
    if (raw == null || raw.isEmpty) return false;
    try {
      final decoded = jsonDecode(raw);
      if (decoded is Map<String, dynamic>) {
        _bindings = decodeBindings(decoded);
        return true;
      }
    } catch (_) {}
    return false;
  }

  Future<void> ensureHydrated() async {
    final store = _settingsStore;
    if (store != null && store.hydrated) {
      syncFromSettingsStore(store);
      _hydrated = true;
      return;
    }
    if (_hydrated) return;
    _hydrated = true;
    try {
      final prefs = await SharedPreferences.getInstance();
      if (await hydrateBindingsFromPrefs(prefs)) {
        notifyListeners();
      }
    } catch (_) {
      // 离线/单测无 SharedPreferences 插件时静默保留默认配置。
    }
  }

  void updateBindings(VenireControlDialBindings<T> next) {
    _bindings = next;
    notifyListeners();
    final encoded = jsonEncode(encodeBindings(next));
    final store = _settingsStore;
    if (store != null) {
      unawaited(store.setValue(settingKey, encoded));
    }
    unawaited(persistStringFallback(prefsKey, encoded));
  }

  void reset() => updateBindings(defaults);

  @protected
  Future<void> persistStringFallback(String key, String value) async {
    try {
      final prefs = await SharedPreferences.getInstance();
      await prefs.setString(key, value);
    } catch (_) {}
  }

  @protected
  Future<void> persistBoolFallback(String key, bool value) async {
    try {
      final prefs = await SharedPreferences.getInstance();
      await prefs.setBool(key, value);
    } catch (_) {}
  }
}
