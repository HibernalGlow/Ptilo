import 'dart:async';
import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';

import '../../../core/ptilo_x_client.dart';
import '../../settings/ptilo_settings_store.dart';

/// Mirrors Flare's `SearchDiscoverPresenter.kt` + `SearchHistoryPresenter.kt`:
/// Explore Trends (`discoverHashtags`), Recommended Users (`discoverUsers`),
/// persisted local search history, and multi-tab search (`Top`, `Latest`, `People`, `Media`).
final class XSearchDiscoverPresenter extends ChangeNotifier {
  static const _historyKey = 'x.search.history.v1';
  static const _maxHistory = 15;

  XSearchDiscoverPresenter({required this.client, this.settingsStore}) {
    _history = _restoreHistory();
  }

  final PtiloXClient client;
  final PtiloSettingsStore? settingsStore;

  List<String> _history = const [];
  List<PtiloXPayload> _trends = const [];
  List<PtiloXPayload> _recommendedUsers = const [];
  bool _loadingDiscover = false;
  bool _discoverLoaded = false;

  String _product = 'Top';
  List<PtiloXPayload> _results = const [];
  String? _nextCursor;
  bool _searching = false;
  String? _errorCode;

  List<String> get history => _history;
  List<PtiloXPayload> get trends => _trends;
  List<PtiloXPayload> get recommendedUsers => _recommendedUsers;
  bool get loadingDiscover => _loadingDiscover;
  String get product => _product;
  List<PtiloXPayload> get results => _results;
  bool get hasMore => _nextCursor != null && _nextCursor!.isNotEmpty;
  bool get searching => _searching;
  String? get errorCode => _errorCode;

  String _codeOf(Object error) =>
      error is PtiloBridgeError ? error.code : 'X_UNKNOWN';

  Future<void> ensureDiscoverLoaded() async {
    if (_discoverLoaded || _loadingDiscover) return;
    await refreshDiscover();
  }

  Future<void> refreshDiscover() async {
    if (_loadingDiscover) return;
    _loadingDiscover = true;
    _errorCode = null;
    notifyListeners();
    try {
      final results = await Future.wait([
        client.discoverHashtags(),
        client.discoverUsers(),
      ]);
      _trends = results[0];
      _recommendedUsers = results[1];
      _discoverLoaded = true;
    } catch (e) {
      _errorCode = _codeOf(e);
    } finally {
      _loadingDiscover = false;
      notifyListeners();
    }
  }

  void setProduct(String product) {
    if (_product == product) return;
    _product = product;
    notifyListeners();
  }

  void recordHistory(String query) {
    final trimmed = query.trim();
    if (trimmed.isEmpty) return;
    _history = [
      trimmed,
      ..._history.where((e) => e.toLowerCase() != trimmed.toLowerCase()),
    ].take(_maxHistory).toList(growable: false);
    _persistHistory();
    notifyListeners();
  }

  void removeHistory(String query) {
    _history = _history.where((e) => e != query).toList(growable: false);
    _persistHistory();
    notifyListeners();
  }

  void clearHistory() {
    if (_history.isEmpty) return;
    _history = const [];
    _persistHistory();
    notifyListeners();
  }

  List<String> _restoreHistory() {
    final raw = settingsStore?.stringValue(_historyKey, '') ?? '';
    if (raw.isEmpty) return const [];
    try {
      final decoded = jsonDecode(raw);
      if (decoded is! List) return const [];
      return decoded
          .map((e) => e.toString().trim())
          .where((e) => e.isNotEmpty)
          .take(_maxHistory)
          .toList(growable: false);
    } catch (_) {
      return const [];
    }
  }

  void _persistHistory() {
    final store = settingsStore;
    if (store == null) return;
    unawaited(store.setValue(_historyKey, jsonEncode(_history)));
  }

  Future<void> search(String query, {bool append = false}) async {
    final trimmed = query.trim();
    if (trimmed.isEmpty || _searching) return;
    if (!append) recordHistory(trimmed);
    final cursor = append ? _nextCursor : null;
    if (append && (cursor == null || cursor.isEmpty)) return;
    _searching = true;
    _errorCode = null;
    if (!append) {
      _results = const [];
      _nextCursor = null;
    }
    notifyListeners();
    try {
      final page = _product == 'People'
          ? await client.searchUsers(trimmed, cursor: cursor)
          : await client.searchPosts(
              trimmed,
              product: _product,
              cursor: cursor,
            );
      final rows = (page['items'] as List? ?? const [])
          .whereType<Map>()
          .map((m) => Map<String, Object?>.from(m))
          .toList(growable: false);
      _results = append ? [..._results, ...rows] : rows;
      _nextCursor = page['nextCursor'] as String?;
    } catch (e) {
      _errorCode = _codeOf(e);
    } finally {
      _searching = false;
      notifyListeners();
    }
  }
}
