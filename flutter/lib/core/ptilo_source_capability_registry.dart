import 'package:ptilo_bridge/ptilo_bridge.dart';

/// Flutter-side cache of the Rust `source.capabilities` registry (design D1).
///
/// Rust is the single source of truth; this only caches and looks up.
/// Pixiv is registered in the same table — there is no special path.
/// Unknown sources resolve to a conservative read-only default and never
/// fall back to Pixiv capabilities.
final class PtiloSourceCapabilityRegistry {
  PtiloSourceCapabilityRegistry();

  final Map<String, PtiloSourceCapabilities> _bySource = {};
  final Map<String, PtiloSourceCapabilities> _byService = {};
  bool _loaded = false;

  bool get isLoaded => _loaded;

  List<PtiloSourceCapabilities> get all =>
      List.unmodifiable(_bySource.values);

  static String normalize(String raw) {
    var id = raw.trim().toLowerCase();
    for (final prefix in const ['booru.', 'prisma.']) {
      if (id.startsWith(prefix)) id = id.substring(prefix.length);
    }
    return id;
  }

  /// Replaces the cache with [items] (as returned by the RPC).
  void replaceAll(Iterable<PtiloSourceCapabilities> items) {
    _bySource.clear();
    _byService.clear();
    for (final c in items) {
      final key = normalize(c.sourceId);
      final svc = c.service;
      if (svc == null || svc.isEmpty) {
        _bySource[key] = c;
      } else {
        _byService['$key/${svc.toLowerCase()}'] = c;
      }
    }
    _loaded = true;
  }

  /// Pulls the registry over the existing async FRB/RPC transport.
  /// On failure the previous cache is kept and the error is rethrown.
  Future<void> load(PtiloCoreClient client) async {
    replaceAll(await client.getSourceCapabilities());
  }

  /// Capabilities for [sourceId] (optionally narrowed by creator [service]).
  PtiloSourceCapabilities of(String sourceId, {String? service}) {
    final key = normalize(sourceId);
    if (service != null && service.isNotEmpty) {
      final hit = _byService['$key/${service.toLowerCase()}'];
      if (hit != null) return hit;
    }
    return _bySource[key] ?? unknown(sourceId);
  }

  /// True only for sources served by the Pixiv RPCs (numeric ids, Pixiv
  /// bookmark / download endpoints). Before the registry loads, falls back
  /// to the literal id so Pixiv keeps working offline.
  bool isPixivBacked(String sourceId) => _loaded
      ? of(sourceId).isPixiv
      : normalize(sourceId) == 'pixiv';

  bool contains(String sourceId) => _bySource.containsKey(normalize(sourceId));

  /// Display name from the registry; falls back to the raw id, never 'Pixiv'.
  String displayNameOf(String sourceId) {
    final c = _bySource[normalize(sourceId)];
    if (c != null && c.displayName.isNotEmpty) return c.displayName;
    return sourceId.trim();
  }

  /// Conservative default: local-only, no remote RPCs.
  static PtiloSourceCapabilities unknown(String sourceId) =>
      PtiloSourceCapabilities(
        sourceId: sourceId.trim(),
        engine: '',
        displayName: sourceId.trim(),
        search: true,
        detail: true,
        bookmark: const PtiloBookmarkCaps(local: true),
      );
}
