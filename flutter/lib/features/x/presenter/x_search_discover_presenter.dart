import 'package:flutter/foundation.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';

import '../../../core/ptilo_x_client.dart';

/// Mirrors Flare's `SearchDiscoverPresenter.kt`:
/// Explore Trends (`discoverHashtags`), Recommended Users (`discoverUsers`),
/// and multi-tab search (`Top`, `Latest`, `People`, `Media`).
final class XSearchDiscoverPresenter extends ChangeNotifier {
  XSearchDiscoverPresenter({required this.client});

  final PtiloXClient client;

  List<PtiloXPayload> _trends = const [];
  List<PtiloXPayload> _recommendedUsers = const [];
  bool _loadingDiscover = false;
  bool _discoverLoaded = false;

  String _product = 'Top';
  List<PtiloXPayload> _results = const [];
  String? _nextCursor;
  bool _searching = false;
  String? _errorCode;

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

  Future<void> search(String query, {bool append = false}) async {
    final trimmed = query.trim();
    if (trimmed.isEmpty || _searching) return;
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
