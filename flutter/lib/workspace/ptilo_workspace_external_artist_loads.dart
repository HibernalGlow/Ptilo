part of 'ptilo_workspace_controller.dart';

/// Pawchive-family creator sub-resources (ADR-0026 M1).
enum PtiloExternalArtistSection { tags, links, announcements }

/// Caches for external creator sub-resources, kept out of the controller body
/// so the controller stays under the 1000-line limit.
class PtiloExternalArtistCaches {
  final Map<String, List<Map<String, Object?>>> tags = {};
  final Map<String, List<Map<String, Object?>>> links = {};
  final Map<String, List<Map<String, Object?>>> announcements = {};
  final Set<(String, PtiloExternalArtistSection)> loading = {};
  final Set<(String, PtiloExternalArtistSection)> failed = {};
  final Map<String, PtiloArtistMixState> mix = {};
  final Map<String, PtiloArtistIdentitySnapshot> identities = {};
  final Set<String> identityLoading = {};

  Map<String, List<Map<String, Object?>>> cacheFor(
    PtiloExternalArtistSection section,
  ) => switch (section) {
    PtiloExternalArtistSection.tags => tags,
    PtiloExternalArtistSection.links => links,
    PtiloExternalArtistSection.announcements => announcements,
  };
}

extension PtiloWorkspaceExternalArtistLoads on PtiloWorkspaceController {
  /// `booru:<engine>:<service>:<creatorId>` → creator handle, or null.
  ({String engine, String service, String creatorId})? externalCreatorHandle(
    String artistId,
  ) {
    if (!artistId.startsWith('booru:')) return null;
    final parts = artistId.split(':');
    if (parts.length < 2) return null;
    final handle = _pawchiveCreatorHandle(parts[1], parts);
    if (handle == null) return null;
    return (
      engine: parts[1],
      service: handle.service,
      creatorId: handle.creatorId,
    );
  }

  bool isExternalArtistLoading(
    String artistId,
    PtiloExternalArtistSection section,
  ) => externalArtistCaches.loading.contains((artistId, section));

  bool hasExternalArtistFailed(
    String artistId,
    PtiloExternalArtistSection section,
  ) => externalArtistCaches.failed.contains((artistId, section));

  List<Map<String, Object?>> externalArtistSection(
    String artistId,
    PtiloExternalArtistSection section,
  ) => externalArtistCaches.cacheFor(section)[artistId] ?? const [];

  Future<void> loadExternalArtistSection(
    String artistId,
    PtiloExternalArtistSection section, {
    bool forceRefresh = false,
  }) async {
    if (!isLiveBackend) return;
    final handle = externalCreatorHandle(artistId);
    if (handle == null) return;
    final caches = externalArtistCaches;
    final key = (artistId, section);
    final cache = caches.cacheFor(section);
    if (caches.loading.contains(key) ||
        (!forceRefresh && cache.containsKey(artistId))) {
      return;
    }
    caches.loading.add(key);
    caches.failed.remove(key);
    _notifyWorkspaceListeners();
    try {
      final method = switch (section) {
        PtiloExternalArtistSection.tags => 'pawchive.creator_tags',
        PtiloExternalArtistSection.links => 'pawchive.creator_links',
        PtiloExternalArtistSection.announcements =>
          'pawchive.creator_announcements',
      };
      final result = await PtiloQjsSiteBridge.creator(
        sourceRegistry,
        handle.engine,
        service: handle.service,
        creatorId: handle.creatorId,
        method: switch (section) {
          PtiloExternalArtistSection.tags => 'creatorTags',
          PtiloExternalArtistSection.links => 'creatorLinks',
          PtiloExternalArtistSection.announcements => 'creatorAnnouncements',
        },
      );
      final resp = result?['items'] is List
          ? null
          : await _safeCall(
              () => client.transport.invoke(method, {
                'engine': handle.engine,
                'sourceId': handle.engine,
                'service': handle.service,
                'artistId': handle.creatorId,
              }),
            );
      if (_disposed) return;
      final raw = resp?.result is Map
          ? ((resp!.result as Map)['data'] ?? resp.result)
          : null;
      final items = result?['items'] ?? (raw is Map ? raw['items'] : raw);
      if (items is List) {
        cache[artistId] = [
          for (final m in items.whereType<Map>()) Map<String, Object?>.from(m),
        ];
        if (section == PtiloExternalArtistSection.links) {
          unawaited(resolveArtistIdentity(artistId, fetchRemote: false));
        }
      } else {
        caches.failed.add(key);
      }
    } finally {
      caches.loading.remove(key);
      if (!_disposed) _notifyWorkspaceListeners();
    }
  }
}
