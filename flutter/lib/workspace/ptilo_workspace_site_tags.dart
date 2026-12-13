part of 'ptilo_workspace_controller.dart';

String tagSourceKey(String source) {
  final id = source.trim().toLowerCase().replaceFirst(
    RegExp(r'^(booru|prisma)\.'),
    '',
  );
  return switch (id) {
    '' => 'pixiv',
    'pawarchive' => 'pawchive',
    _ => id,
  };
}

extension PtiloWorkspaceSiteTags on PtiloWorkspaceController {
  Future<PtiloArtworkItem?> pixivTagCover(String tag) async {
    final page = await client.searchIllustrations(
      query: tag,
      searchTarget: 'exact_match_for_tags',
      sort: 'date_desc',
      r18Mode: 'exclude',
      limit: 10,
    );
    return _mapSummaries(page.items)
        .where(
          (art) =>
              art.previewUrl.isNotEmpty &&
              !art.isR18 &&
              !isArtworkMuted(art) &&
              !isBlockedByAiShield(art) &&
              art.tags.any((name) => name.toLowerCase() == tag.toLowerCase()),
        )
        .firstOrNull;
  }

  Map<String, String> get tagSites => {
    'pixiv': 'Pixiv',
    for (final s in sourceRegistry.all)
      if (s.descriptor.id != 'all_prisma')
        tagSourceKey(s.descriptor.id): s.descriptor.displayName,
  };

  Set<String> tagsForSite(String source, {bool muted = false}) {
    final id = tagSourceKey(source);
    final owner = workspace;
    if (id == 'pixiv') {
      return muted ? owner.mutedTags.toSet() : owner.favoriteTags;
    }
    return owner._siteTags[id]?[muted ? 'muted' : 'favorites'] ?? const {};
  }

  Future<Map> _tagCall(String method, Map<String, Object?> params) async {
    final reply = await client.transport.invoke(method, params);
    if (!reply.ok || reply.result is! Map) {
      throw StateError(reply.error?.message ?? method);
    }
    final data = reply.result as Map;
    return (data['data'] ?? data) as Map;
  }

  Future<void> loadSiteTags() async {
    final owner = workspace;
    final generation = ++owner._tagGeneration;
    final data = await _tagCall('tags.sites.list', {});
    if (owner._disposed || generation != owner._tagGeneration) return;
    final sites = data['sites'] as Map;
    owner._siteTags
      ..clear()
      ..addAll({
        for (final e in sites.entries)
          e.key as String: {
            for (final k in ['favorites', 'muted'])
              k: ((e.value as Map)[k] as List? ?? [])
                  .whereType<String>()
                  .toSet(),
          },
      });
    owner._notifyWorkspaceListeners();
  }

  Future<void> _queueTagWrite(Future<void> Function() operation) {
    final owner = workspace;
    final result = owner._tagWrites.then((_) => operation());
    owner._tagWrites = result.catchError((Object error) {
      owner.lastBackendError = '$error';
      if (!owner._disposed) owner._notifyWorkspaceListeners();
    });
    return result;
  }

  Future<void> toggleSiteTag(String source, String tag, {bool muted = false}) =>
      setSiteTag(source, tag, muted: muted).catchError((Object _) {});

  Future<void> setSiteTag(
    String source,
    String tag, {
    required bool muted,
    bool? enabled,
  }) => _queueTagWrite(() async {
    final id = tagSourceKey(source);
    final clean = tag.trim();
    if (clean.isEmpty) return;
    final before = tagsForSite(id, muted: muted);
    final next = enabled ?? !before.contains(clean);
    if (before.contains(clean) == next) return;
    final kind = muted ? 'muted' : 'favorites';
    final data = await _tagCall('tags.sites.set', {
      'sourceId': id,
      'kind': kind,
      'tag': clean,
      'enabled': next,
    });
    await workspace._applySiteTags(id, kind, data);
  });

  Future<void> mergeSiteTags(
    String source,
    String target,
    Map<String, String> selected, {
    required bool muted,
  }) => _queueTagWrite(() async {
    final kind = muted ? 'muted' : 'favorites';
    final data = await _tagCall('tags.sites.merge', {
      'sourceId': source,
      'targetId': target,
      'kind': kind,
      'selected': selected,
    });
    await workspace._applySiteTags(target, kind, data);
  });

  Future<void> _applySiteTags(String id, String kind, Map data) async {
    if (_disposed) return;
    if (data['sourceId'] != id || data['kind'] != kind) {
      throw StateError('Unexpected tag response');
    }
    _tagGeneration++;
    final tags = (data['tags'] as List).cast<String>().toSet();
    if (id == 'pixiv') {
      if (kind == 'favorites') {
        favoriteTags
          ..clear()
          ..addAll(tags);
      } else {
        mutedTags = tags.toList();
        if (stateStore.revision > 0) await _safeCall(syncCruxStateShadow);
      }
      scheduleDebouncedCloudAutoSync();
    } else {
      (_siteTags[id] ??= {})[kind] = tags;
    }
    if (!_disposed) _notifyWorkspaceListeners();
  }

  Future<Map<String, List<String>>> tagCandidates(
    String source,
    String target,
    Iterable<String> tags, {
    bool wiki = false,
  }) async {
    final data = await _tagCall('booru.tag_candidates', {
      'sourceId': source,
      'targetId': target,
      'tags': tags.toList(),
      'wiki': wiki,
    });
    return {
      for (final e in (data['candidates'] as Map).entries)
        e.key as String: (e.value as List).cast<String>(),
    };
  }

  Future<void> saveDanbooruTag(String tag, String login) async {
    final creds = sourceRegistry.credentialsFor('danbooru');
    if (login.isEmpty ||
        login != creds.username ||
        creds.apiKey.isEmpty ||
        creds.customBaseUrl.trim().isNotEmpty) {
      throw StateError('Check Danbooru account');
    }
    final data = await _tagCall('booru.save_tag_search', {
      'tag': tag,
      'targetId': 'danbooru',
      'login': login,
      'apiKey': creds.apiKey,
    });
    if (data['saved'] != true) throw StateError('Unconfirmed');
  }
}
