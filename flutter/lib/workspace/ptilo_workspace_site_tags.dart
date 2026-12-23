part of 'ptilo_workspace_controller.dart';

const String kPtiloBooruSharedTagSource = 'booru';

/// 共享 Danbooru/Booru 通用英文下划线标签词典的站点集合。
const Set<String> kPtiloSharedBooruTagSites = {
  'danbooru',
  'aibooru',
  'gelbooru',
  'safebooru',
  'yandere',
  'konachan',
  'sankaku',
  'rule34',
  'xbooru',
  'realbooru',
  'tbib',
  'hypnohub',
  'lolibooru',
  'atfbooru',
};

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

bool isSharedBooruTagSite(String source) {
  final id = tagSourceKey(source);
  return id == kPtiloBooruSharedTagSource ||
      kPtiloSharedBooruTagSites.contains(id);
}

/// 在瀑布流 / 详情页直接收藏或屏蔽标签时的写入桶：
/// Booru 同词典站点统一写入 `booru` 共享桶，一次收藏即可在所有 Booru 站点生效。
String tagWriteSourceKey(String source) {
  final id = tagSourceKey(source);
  if (kPtiloSharedBooruTagSites.contains(id)) {
    return kPtiloBooruSharedTagSource;
  }
  return id;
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
    kPtiloBooruSharedTagSource: 'Booru 通用词典',
    for (final s in sourceRegistry.all)
      if (s.descriptor.id != 'all_prisma')
        tagSourceKey(s.descriptor.id): s.descriptor.displayName,
  };

  /// 返回单个站点自身存储的标签集合（不含共享桶合并，供按站点管理面板精确展示）。
  Set<String> tagsForSite(String source, {bool muted = false}) {
    final id = tagSourceKey(source);
    final owner = workspace;
    if (id == 'pixiv') {
      return muted ? owner.mutedTags.toSet() : owner.favoriteTags;
    }
    return owner._siteTags[id]?[muted ? 'muted' : 'favorites'] ?? const {};
  }

  /// 返回站点在瀑布流、搜索结果与详情页实际生效的收藏/屏蔽标签：
  /// Booru 同词典站点自动合并 `booru` 共享桶与单站独立标签。
  Set<String> effectiveTagsForSite(String source, {bool muted = false}) {
    final id = tagSourceKey(source);
    final own = tagsForSite(id, muted: muted);
    if (!kPtiloSharedBooruTagSites.contains(id)) return own;
    final shared = tagsForSite(kPtiloBooruSharedTagSource, muted: muted);
    if (shared.isEmpty) return own;
    if (own.isEmpty) return shared;
    return {...shared, ...own};
  }

  /// 返回指定站点的标签白名单规则列表（只读视图，实际匹配由 Rust 引擎执行）。
  List<PtiloAllowTagRule> allowTagsForSite(String source) {
    final id = tagSourceKey(source);
    return workspace.allowTagRules
        .where((r) => tagSourceKey(r.sourceId) == id)
        .toList(growable: false);
  }

  Future<void> refreshAllowTags() async {
    final owner = workspace;
    final rules = await client.listAllowTags();
    if (owner._disposed) return;
    owner.allowTagRules = rules;
    owner._notifyWorkspaceListeners();
  }

  /// 写入前委托 Rust `mute.check_conflicts` 执行两层冲突判定。
  Future<List<PtiloTagConflictHit>> checkTagRuleConflicts({
    required String source,
    required String tag,
    required bool incomingAllow,
    int filterMode = 0,
    String? oldTag,
    int? oldFilterMode,
  }) async {
    final clean = tag.trim();
    if (clean.isEmpty) return const [];
    final id = tagSourceKey(source);
    try {
      return await client.checkTagConflicts(
        sourceId: id,
        tag: clean,
        incomingAllow: incomingAllow,
        filterMode: filterMode,
        oldTag: oldTag,
        oldFilterMode: oldFilterMode,
      );
    } catch (_) {
      return const [];
    }
  }

  Future<void> addAllowTagRule(
    String source,
    String tag, {
    int filterMode = 0,
    bool enabled = true,
  }) => _queueTagWrite(() async {
    final id = tagSourceKey(source);
    final clean = tag.trim();
    if (clean.isEmpty) return;
    await client.addAllowTag(
      clean,
      sourceId: id,
      filterMode: filterMode,
      enabled: enabled,
    );
    await refreshAllowTags();
    workspace.scheduleDebouncedCloudAutoSync();
  });

  Future<void> toggleAllowTagRule(PtiloAllowTagRule rule, bool enabled) =>
      _queueTagWrite(() async {
        await client.updateAllowTag(
          sourceId: tagSourceKey(rule.sourceId),
          oldTag: rule.tagName,
          oldFilterMode: rule.filterMode,
          enabled: enabled,
        );
        await refreshAllowTags();
        workspace.scheduleDebouncedCloudAutoSync();
      });

  Future<void> removeAllowTagRule(PtiloAllowTagRule rule) =>
      _queueTagWrite(() async {
        await client.removeAllowTag(
          rule.tagName,
          sourceId: tagSourceKey(rule.sourceId),
          filterMode: rule.filterMode,
        );
        await refreshAllowTags();
        workspace.scheduleDebouncedCloudAutoSync();
      });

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
    owner._tagHistorySites
      ..clear()
      ..addAll(
        (data['historySites'] as List? ?? const []).whereType<String>(),
      );
    owner._defaultTagSyncTargets
      ..clear()
      ..addAll(
        (data['defaultTargets'] as List? ?? const []).whereType<String>(),
      );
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

  /// 按已有本地翻译词典，批量同步源站点标签到目标站点（默认同步有过搜索历史的站点，
  /// 且 Booru 同词典站点自动合并写入 `booru` 共享桶）。
  Future<Map<String, Object?>> syncAllSiteTags({
    String source = 'pixiv',
    bool muted = false,
    List<String>? targets,
    bool shareBooruDialect = true,
    bool dryRun = false,
    bool autoSelectFirst = false,
  }) async {
    Map<String, Object?>? response;
    await _queueTagWrite(() async {
      final raw = await _tagCall('tags.sites.sync_all', {
        'sourceId': tagSourceKey(source),
        'kind': muted ? 'muted' : 'favorites',
        if (targets != null && targets.isNotEmpty) 'targets': targets,
        'shareBooruDialect': shareBooruDialect,
        'dryRun': dryRun,
        'autoSelectFirst': autoSelectFirst,
      });
      response = raw.cast<String, Object?>();
      if (!dryRun) {
        await loadSiteTags();
      }
    });
    return response ?? const {};
  }

  /// 导出所有站点收藏/屏蔽标签到本地 JSON 文件（默认 `~/.freya/projects/ptilo/site_favorite_tags.json`），
  /// 便于直接手改或交给 Agent 编辑后再导入。
  Future<Map<String, Object?>> exportSiteTagsFile({String? path}) async {
    final raw = await _tagCall('tags.sites.export_file', {
      if (path != null && path.trim().isNotEmpty) 'path': path.trim(),
    });
    return raw.cast<String, Object?>();
  }

  /// 从本地 JSON 文件导入站点收藏/屏蔽标签并刷新工作区状态。
  Future<Map<String, Object?>> importSiteTagsFile({
    String? path,
    bool replace = false,
  }) async {
    Map<String, Object?>? response;
    await _queueTagWrite(() async {
      final raw = await _tagCall('tags.sites.import_file', {
        if (path != null && path.trim().isNotEmpty) 'path': path.trim(),
        'replace': replace,
      });
      response = raw.cast<String, Object?>();
      await loadSiteTags();
    });
    return response ?? const {};
  }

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
