import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:ptilo_flutter/features/reader/ptilo_reader_handoff.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

/// 功能开关设置键：是否将 Rossi 中已启用的 Breeze 漫画插件作为站点接入 Ptilo。
/// 默认关闭（`false`），关闭时零 Rossi 运行时初始化开销且站点列表不展示 Breeze 插件。
const String kPtiloEnableRossiBreezeSitesKey =
    'sites.enableRossiBreezePlugins';

bool isPtiloRossiBreezeSitesEnabled(PtiloSettingsStore? store) =>
    store?.boolValue(kPtiloEnableRossiBreezeSitesKey, false) ?? false;

/// 将单个 Rossi Breeze 插件适配为 Ptilo 可直接消费的标准 [ContentSource]。
final class PtiloBreezeContentSource implements ContentSource {
  PtiloBreezeContentSource({
    required this.summary,
    required this.bridge,
  }) : descriptor = ContentSourceDescriptor(
         id: summary.sourceId,
         displayName: summary.name.trim().isNotEmpty
             ? summary.name.trim()
             : summary.pluginId,
         baseUrl: '',
         originProvider: 'rossi.breeze',
         description: summary.description.trim().isNotEmpty
             ? summary.description.trim()
             : 'Rossi · Breeze 漫画插件',
         category: ContentSourceCategory.manga,
         capabilities: const ProviderCapabilities(
           tagSearch: CapabilitySupport.native,
           tagAutocomplete: CapabilitySupport.unsupported,
           chapterNavigation: CapabilitySupport.native,
         ),
         accentColorHex: 0xFF7C3AED,
         zeroBasedPagination: false,
       );

  final BreezePluginSummary summary;
  final VenireBreezePluginBridge bridge;

  @override
  final ContentSourceDescriptor descriptor;

  final Map<String, Map<String, Object?>> _cursorExternByKey = {};

  String _cursorKey(String mode, String key, int page) => '$mode::$key::$page';

  @override
  TranslatedSiteQuery translateQuery(
    SourceSearchQuery query, {
    SourceSiteCredentials? credentials,
  }) => TranslatedSiteQuery(
    sourceId: descriptor.id,
    effectiveBaseUrl: '',
    wireQuery: query.query.trim(),
    requestPreview: query.query.trim(),
  );

  @override
  Future<SourceSearchResult> search(
    SourceSearchQuery query, {
    SourceSiteCredentials? credentials,
  }) async {
    final trimmed = query.query.trim();
    final page = query.page <= 0 ? 1 : query.page;
    final prevExtern = page > 1
        ? (_cursorExternByKey[_cursorKey(
                trimmed.isEmpty ? 'home' : 'search',
                trimmed,
                page - 1,
              )] ??
              const <String, Object?>{})
        : const <String, Object?>{};

    final BreezeComicListPage result;
    if (trimmed.isEmpty) {
      result = await bridge.fetchHomeTabPage(
        pluginId: summary.pluginId,
        tabId: 'latest',
        page: page,
        extern: prevExtern,
      );
    } else {
      result = await bridge.searchComics(
        pluginId: summary.pluginId,
        keyword: trimmed,
        page: page,
        extern: prevExtern,
      );
    }

    if (result.nextExtern.isNotEmpty) {
      _cursorExternByKey[_cursorKey(
            trimmed.isEmpty ? 'home' : 'search',
            trimmed,
            page,
          )] =
          result.nextExtern;
    }

    return SourceSearchResult(
      sourceId: descriptor.id,
      translated: translateQuery(query, credentials: credentials),
      works: result.items,
      hasNextPage: result.hasNextPage,
    );
  }

  @override
  Future<List<String>> autocompleteTags(
    String prefix, {
    int limit = 10,
  }) async => const [];

  @override
  Future<MediaWork?> fetchWorkDetail(String workId) =>
      bridge.fetchComicDetail(pluginId: summary.pluginId, comicId: workId);
}

/// 监听功能开关与 [VenireBreezePluginBridgeRegistry]，自动把已启用的 Breeze 插件
/// 同步注册到 Ptilo 的 [ContentSourceRegistry]，关闭开关时彻底卸载。
final class PtiloBreezeSiteSyncService {
  PtiloBreezeSiteSyncService({
    required this.settingsStore,
    required this.sourceRegistry,
    VenireBreezePluginBridgeRegistry? bridgeRegistry,
  }) : _bridgeRegistry =
           bridgeRegistry ?? VenireBreezePluginBridgeRegistry.instance;

  final PtiloSettingsStore settingsStore;
  final ContentSourceRegistry sourceRegistry;
  final VenireBreezePluginBridgeRegistry _bridgeRegistry;

  final Set<String> _registeredSourceIds = {};
  StreamSubscription<void>? _pluginsSub;
  VenireBreezePluginBridge? _subscribedBridge;
  bool _attached = false;
  bool _disposed = false;
  int _syncGeneration = 0;

  void attach() {
    if (_attached || _disposed) return;
    _attached = true;
    settingsStore.addListener(_onStateChanged);
    _bridgeRegistry.addListener(_onStateChanged);
    unawaited(syncNow());
  }

  void detach() {
    if (!_attached) return;
    _attached = false;
    settingsStore.removeListener(_onStateChanged);
    _bridgeRegistry.removeListener(_onStateChanged);
    _clearPluginSubscription();
    _unregisterAll();
  }

  void dispose() {
    _disposed = true;
    detach();
  }

  void _onStateChanged() {
    if (_disposed) return;
    unawaited(syncNow());
  }

  void _clearPluginSubscription() {
    unawaited(_pluginsSub?.cancel());
    _pluginsSub = null;
    _subscribedBridge = null;
  }

  void _unregisterAll() {
    if (_registeredSourceIds.isEmpty) return;
    final ids = List<String>.of(_registeredSourceIds);
    _registeredSourceIds.clear();
    for (final id in ids) {
      sourceRegistry.unregister(id);
    }
  }

  Future<void> syncNow({bool refresh = false}) async {
    if (_disposed) return;
    final gen = ++_syncGeneration;
    final enabled = isPtiloRossiBreezeSitesEnabled(settingsStore);
    final bridge = _bridgeRegistry.bridge;
    if (!enabled || bridge == null) {
      _clearPluginSubscription();
      _unregisterAll();
      return;
    }

    if (!identical(_subscribedBridge, bridge)) {
      _clearPluginSubscription();
      _subscribedBridge = bridge;
      _pluginsSub = bridge.onPluginsChanged.listen((_) {
        if (!_disposed) unawaited(syncNow(refresh: false));
      });
    }

    List<BreezePluginSummary> plugins;
    try {
      plugins = await bridge.listEnabledPlugins(refresh: refresh);
    } catch (error) {
      debugPrint('PtiloBreezeSiteSyncService.syncNow failed: $error');
      return;
    }
    if (_disposed || gen != _syncGeneration) return;
    if (!isPtiloRossiBreezeSitesEnabled(settingsStore)) {
      _unregisterAll();
      return;
    }

    final nextIds = <String>{};
    final toRegister = <ContentSource>[];
    for (final summary in plugins) {
      if (!summary.isEnabled || summary.pluginId.trim().isEmpty) continue;
      final source = PtiloBreezeContentSource(summary: summary, bridge: bridge);
      nextIds.add(source.descriptor.id);
      toRegister.add(source);
    }

    for (final staleId in List<String>.of(_registeredSourceIds)) {
      if (!nextIds.contains(staleId)) {
        sourceRegistry.unregister(staleId);
        _registeredSourceIds.remove(staleId);
      }
    }
    if (toRegister.isNotEmpty) {
      sourceRegistry.registerAll(toRegister);
      _registeredSourceIds.addAll(nextIds);
    }
  }
}

/// 通过 [VenireBreezePluginBridge] 解析 `venire-breeze://pic?d=...` 虚拟图地址，
/// 直接复用 Rossi 插件 `fetchImageBytes`、本地缓存与 JM 反混淆。
Future<String?> resolvePtiloBreezePictureUrl(
  String url, {
  VenireBreezePluginBridgeRegistry? registry,
}) async {
  final ref = VenireBreezePictureUrl.tryDecode(url);
  if (ref == null) return null;
  final bridge = (registry ?? VenireBreezePluginBridgeRegistry.instance).bridge;
  if (bridge == null) return null;
  return bridge.resolvePictureFile(ref);
}

/// 为 Breeze 漫画章节构造可交给 Rossi 阅读器的 [OpenMediaRequest]（含多章节目录切换）。
Future<OpenMediaRequest?> buildPtiloBreezeChapterReadRequest({
  required PtiloArtworkItem art,
  required MediaWork work,
  required int chapterIndex,
  required PtiloWorkspaceController controller,
  ValueChanged<String>? onOpenTag,
  VenireBreezePluginBridgeRegistry? bridgeRegistry,
}) async {
  final pluginId = extractVenireBreezePluginId(art.sourceId);
  final bridge =
      (bridgeRegistry ?? VenireBreezePluginBridgeRegistry.instance).bridge;
  if (pluginId == null || bridge == null || work.chapters.isEmpty) return null;

  final safeIndex = chapterIndex.clamp(0, work.chapters.length - 1);
  final targetChapter = work.chapters[safeIndex];
  final pagesResult = await bridge.fetchChapterPages(
    pluginId: pluginId,
    comicId: work.id,
    chapter: targetChapter,
  );
  if (pagesResult.pages.isEmpty) return null;

  Future<String?> resolveImage(String url) =>
      resolvePtiloBreezePictureUrl(url, registry: bridgeRegistry);

  final sessionDelegate = buildPtiloReaderSessionDelegate(
    controller,
    art,
    onOpenTag: onOpenTag,
  );

  OpenMediaRequest makeRequestForPages(
    MediaChapterSummary ch,
    BreezeChapterPagesResult res, {
    MediaReaderCollection? collection,
  }) => OpenMediaRequest(
    sourceId: art.sourceId,
    uri: 'ptilo://breeze/$pluginId/${work.id}/${ch.chapterId}',
    title: '${work.title} · ${res.title}',
    initialPage: 0,
    pageUrls: [for (final p in res.pages) p.pictureUrl],
    imageFileResolver: resolveImage,
    thumbnailFileResolver: resolveImage,
    artistName: work.artistName,
    coverUrl: work.previewUrl,
    tags: work.tags,
    collection: collection,
    sessionDelegate: sessionDelegate,
  );

  final chapterEntries = <MediaReaderChapter>[
    for (var i = 0; i < work.chapters.length; i++)
      MediaReaderChapter(
        key: '${work.id}:${work.chapters[i].chapterId}',
        title: work.chapters[i].title.isNotEmpty
            ? work.chapters[i].title
            : '第 ${i + 1} 话',
        resolve: () async {
          if (i == safeIndex) {
            return makeRequestForPages(targetChapter, pagesResult);
          }
          final ch = work.chapters[i];
          final chPages = await bridge.fetchChapterPages(
            pluginId: pluginId,
            comicId: work.id,
            chapter: ch,
          );
          return makeRequestForPages(ch, chPages);
        },
      ),
  ];

  final collection = work.chapters.length > 1
      ? MediaReaderCollection(
          title: work.title,
          chapters: chapterEntries,
          loadFailedLabel: '章节加载失败',
        )
      : null;

  return makeRequestForPages(
    targetChapter,
    pagesResult,
    collection: collection,
  );
}
