import 'dart:convert';
import 'dart:io';

import 'package:flutter/material.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_diagnostics/venire_diagnostics.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_flutter/core/ptilo_source_capability_registry.dart';

import '../web_media/ptilo_web_media_work_mapper.dart';

export '../web_media/ptilo_web_media_detail_lifecycle.dart'
    show PtiloWebMediaDetailLifecycle;

/// Virtual URL prefix passed to RossiReader for Pixiv ugoira works so the
/// reader resolves the Rust-encoded animated GIF on demand.
const String kPtiloUgoiraSchemePrefix = 'ptilo-ugoira://';

/// 直接将作品移交 Rossi 阅读器打开的回调签名。
typedef PtiloRossiHandoffCallback = Future<void> Function(
  PtiloArtworkItem art, {
  int page,
});

/// 向 Ptilo 子树广播「直接移交 Rossi 阅读器」入口，使所有作品卡片与下载卡片的右键/长按菜单
/// 无需先进入详情页即可一键打开 Rossi 阅读器。
class PtiloRossiHandoffScope extends InheritedWidget {
  const PtiloRossiHandoffScope({
    super.key,
    required this.onOpenInRossi,
    required super.child,
  });

  final PtiloRossiHandoffCallback onOpenInRossi;

  static PtiloRossiHandoffCallback? maybeOf(BuildContext context) => context
      .dependOnInheritedWidgetOfExactType<PtiloRossiHandoffScope>()
      ?.onOpenInRossi;

  @override
  bool updateShouldNotify(PtiloRossiHandoffScope oldWidget) =>
      onOpenInRossi != oldWidget.onOpenInRossi;
}

/// Builds a canonical virtual ugoira page URL for RossiReader handoff.
String ptiloUgoiraPageUrl(int illustId) => '$kPtiloUgoiraSchemePrefix$illustId';

/// Coordinates in-flight deduplication and disk cache lookup for Pixiv ugoira GIFs.
final class PtiloUgoiraGifCoordinator {
  PtiloUgoiraGifCoordinator._();

  static final PtiloUgoiraGifCoordinator instance =
      PtiloUgoiraGifCoordinator._();

  final Map<int, String> _gifPathByIllustId = {};
  final Map<int, Future<String?>> _inFlight = {};

  String? peekCachedGifPath(int illustId) {
    final path = _gifPathByIllustId[illustId];
    if (path != null && File(path).existsSync()) return path;
    if (path != null) _gifPathByIllustId.remove(illustId);
    return null;
  }

  Future<String?> resolveToLocalGifPath(PtiloCoreClient client, int illustId) {
    if (illustId <= 0) return Future.value(null);
    final existing = peekCachedGifPath(illustId);
    if (existing != null) return Future.value(existing);
    final active = _inFlight[illustId];
    if (active != null) return active;

    late final Future<String?> future;
    future = () async {
      try {
        final data = await client.resolveUgoiraGif(illustId);
        final gifPath = (data['gifPath'] as String?)?.trim() ?? '';
        if (gifPath.isNotEmpty && File(gifPath).existsSync()) {
          _gifPathByIllustId[illustId] = gifPath;
          return gifPath;
        }
        return null;
      } catch (error, stackTrace) {
        VenireLogHub.instance.recordError(
          error,
          stackTrace,
          message: 'Ugoira GIF 解析失败 (#$illustId)',
          tag: 'ugoira.resolve',
        );
        return null;
      } finally {
        if (identical(_inFlight[illustId], future)) {
          _inFlight.remove(illustId);
        }
      }
    }();
    _inFlight[illustId] = future;
    return future;
  }

  void invalidateGifPath(int illustId) {
    _gifPathByIllustId.remove(illustId);
  }

  @visibleForTesting
  void resetForTest() {
    _gifPathByIllustId.clear();
    _inFlight.clear();
  }
}

/// 构造 Ptilo → Rossi 阅读器会话委托（ADR-0015）：
/// 默认不写入 Rossi 本地漫画历史，将收藏 / Keep / 稍后再看 / 下载原图 / 打开画师 / 标签搜图回传 Ptilo 纯血 Kotlin Core。
ReaderSessionDelegate buildPtiloReaderSessionDelegate(
  PtiloWorkspaceController controller,
  PtiloArtworkItem art, {
  ValueChanged<String>? onOpenTag,
  Future<void> Function()? onReaderClosed,
}) {
  // 外部来源的数字 nativeId 不得匹配同号 Pixiv 保留 / 稍后再看条目。
  final pixivIds =
      controller.sourceCapabilities.isPixivBacked(art.sourceId) &&
      art.numericId > 0;
  return ReaderSessionDelegate(
    persistInHostHistory: false,
    initialBookmarked: controller.bookmarkedIds.contains(art.id),
    initialKept: pixivIds && controller.keptIds.contains(art.numericId),
    initialWatchLater:
        pixivIds &&
        controller.watchLaterItems.any((e) => e.workId == art.numericId),
    onToggleBookmark: () async {
      await controller.toggleBookmark(art);
      return controller.bookmarkedIds.contains(art.id);
    },
    onToggleKeep: pixivIds
        ? () async {
            await controller.toggleKeep(art);
            return controller.keptIds.contains(art.numericId);
          }
        : null,
    onToggleWatchLater: pixivIds
        ? () async {
            await controller.toggleWatchLater(art);
            return controller.watchLaterItems.any(
              (e) => e.workId == art.numericId,
            );
          }
        : null,
    onDownload: () async {
      await controller.enqueueDownload(art);
      return true;
    },
    onOpenAuthor: () =>
        controller.openArtistBubble(art.artistId, art.artistName),
    onOpenTag: onOpenTag,
    onOpenInBubble: () => controller.pinArtworkToBubble(art),
    onReaderClosed: onReaderClosed,
  );
}

OpenMediaRequest? buildPtiloMediaRequest({
  required PtiloArtworkItem art,
  PtiloIllustDetail? detail,
  PtiloCoreClient? client,
  int page = 0,
  ReaderSessionDelegate? sessionDelegate,
  MediaReaderCollection? collection,
  PtiloSourceCapabilityRegistry? sourceCapabilities,
  Iterable<String> videoUrls = const [],
  List<String> pageUrlsOverride = const [],
  ExternalImageFileResolver? imageFileResolver,
  ReaderPlaybackHandoff? playbackHandoff,
  ReaderPlaybackSurface? playbackSurface,
}) {
  final isUgoira =
      art.mediaType == PtiloMediaLens.ugoira ||
      (detail?.summary.isUgoira ?? false);
  // 普通来源保持既有的图片/视频顺序归一化；网页媒体直接保留浏览器选择顺序。
  final isWebpageWork = art.sourceId == 'webpage';
  final videos = videoUrls.isEmpty ? art.videoUrls : videoUrls.toSet();
  final basePages = pageUrlsOverride.isNotEmpty
      ? pageUrlsOverride
      : (detail != null && detail.pageUrls.isNotEmpty)
      ? detail.pageUrls
      : art.resolvedMediaUrls;
  final rawPageUrls = isWebpageWork
      ? List<String>.of(basePages)
      : [
          for (final url in basePages)
            if (!videos.contains(url)) url,
          for (final url in basePages)
            if (videos.contains(url)) url,
          for (final url in videos)
            if (!basePages.contains(url)) url,
        ];
  final fallbackCoverUrl = rawPageUrls.isNotEmpty
      ? rawPageUrls.first
      : art.previewUrl;
  // Rust ugoira resolution uses Pixiv illust ids; external numeric nativeIds
  // must never be rewritten into Pixiv ugoira URLs.
  final isPixivWork =
      sourceCapabilities?.isPixivBacked(art.sourceId) ??
      art.sourceId == 'pixiv';
  final canResolveUgoiraViaRust =
      isUgoira &&
      isPixivWork &&
      art.numericId > 0 &&
      client != null &&
      client.isLiveKotlinDaemon;
  final pageUrls = canResolveUgoiraViaRust
      ? <String>[ptiloUgoiraPageUrl(art.numericId)]
      : rawPageUrls;

  if (pageUrls.isEmpty) return null;

  final customHeaders = isWebpageWork || art.mediaHeaders.isEmpty
      ? null
      : art.mediaHeaders;
  final headerProbeUrl = fallbackCoverUrl.isNotEmpty
      ? fallbackCoverUrl
      : pageUrls.first;
  final effectiveHeaders = isWebpageWork
      ? PtiloWebMediaWorkRegistry.instance.readerHeadersFor(art)
      : PtiloAsyncImage.effectiveNetworkHeadersFor(
          headerProbeUrl,
          headers: customHeaders,
        );
  Future<Map<String, String>> resolveHeadersForMedia(String mediaUrl) async =>
      isWebpageWork
      ? PtiloWebMediaWorkRegistry.instance.resolveReaderHeadersFor(
          art,
          mediaUrl,
        )
      : effectiveHeaders;
  final baseSessionDelegate = sessionDelegate ?? const ReaderSessionDelegate();
  final readerSessionDelegate = isWebpageWork
      ? _webpageReaderSessionDelegate(art, baseSessionDelegate)
      : baseSessionDelegate;
  Future<List<String?>>? downloadedPages;
  Future<List<String?>> loadDownloadedPages(PtiloCoreClient client) async {
    try {
      return await client.findDownloadedIllustrationPages(
        art.numericId,
        pageUrls,
      );
    } catch (_) {
      // A missing/older source index must not block normal reading.
      downloadedPages = null;
      return const [];
    }
  }

  Future<List<Map<Object?, Object?>>>? downloadedExternalAssets;
  Future<List<Map<Object?, Object?>>> loadDownloadedExternalAssets(
    PtiloCoreClient client,
  ) async {
    try {
      final result = await client.getSharedWorkMetadata(
        source: art.sourceId,
        workId: art.id,
      );
      final raw = result?['assets'];
      if (raw is List) {
        return raw.whereType<Map<Object?, Object?>>().toList(growable: false);
      }
      return const [];
    } catch (_) {
      downloadedExternalAssets = null;
      return const [];
    }
  }

  Future<String?> resolveDownloadedExternalPath(
    PtiloCoreClient client, {
    required String url,
    required int pageIndex,
    required bool isVideo,
  }) async {
    final assets = await (downloadedExternalAssets ??=
        loadDownloadedExternalAssets(client));
    String? candidate;
    for (final asset in assets) {
      final path = asset['path'];
      if (path is! String || path.trim().isEmpty) continue;
      if (isVideo && asset['kind'] != 'video') continue;
      if (asset['sourceUrl'] == url) {
        candidate = path.trim();
        break;
      }
    }
    if (candidate == null && !isVideo && pageIndex >= 0) {
      final slot = 'p$pageIndex';
      for (final asset in assets) {
        final path = asset['path'];
        if (path is String && path.trim().isNotEmpty && asset['slot'] == slot) {
          candidate = path.trim();
          break;
        }
      }
    }
    if (candidate == null && isVideo) {
      for (final asset in assets) {
        final path = asset['path'];
        if (path is String &&
            path.trim().isNotEmpty &&
            asset['kind'] == 'video') {
          candidate = path.trim();
          break;
        }
      }
    }
    if (candidate == null) return null;
    final file = File(candidate);
    if (await file.exists() && await file.length() > 0) return candidate;
    return null;
  }

  String? peekCachedLocalSync(String candidateUrl) {
    final trimmed = PtiloAsyncImage.normalizeRemoteUrl(candidateUrl);
    if (trimmed.isEmpty || videos.contains(trimmed)) return null;
    final coordinator = PtiloImageCacheCoordinator.instance;
    final directMem = coordinator.peekCachedPath(trimmed);
    if (directMem != null) {
      final file = File(directMem);
      if (file.existsSync() && file.lengthSync() > 0) return directMem;
    }
    final headersForCandidate = isWebpageWork
        ? effectiveHeaders
        : PtiloAsyncImage.effectiveNetworkHeadersFor(
            trimmed,
            headers: customHeaders,
          );
    final extHit = coordinator.peekExternalPathSync(
      trimmed,
      headersForCandidate,
      fallbackEmptyHeaders: true,
    );
    if (extHit != null) return extHit;
    if (headersForCandidate != effectiveHeaders) {
      return coordinator.peekExternalPathSync(
        trimmed,
        effectiveHeaders,
        fallbackEmptyHeaders: true,
      );
    }
    return null;
  }

  final page0ThumbCandidates = <String>[
    for (final raw in [
      art.sampleUrl,
      art.cardThumbnailUrl,
      art.previewUrl,
      if (art.pagePreviewUrls.isNotEmpty) art.pagePreviewUrls.first,
      if (pageUrls.isNotEmpty) pageUrls.first,
    ])
      if (raw.trim().isNotEmpty) raw.trim(),
  ];
  final pageThumbnailPaths = <int, String>{};
  for (var i = 0; i < pageUrls.length; i++) {
    final pageUrl = pageUrls[i];
    if (videos.contains(pageUrl)) continue;
    final candidates = i == 0
        ? page0ThumbCandidates
        : <String>[
            if (i < art.pagePreviewUrls.length &&
                art.pagePreviewUrls[i].trim().isNotEmpty)
              art.pagePreviewUrls[i].trim(),
            pageUrl,
          ];
    final seen = <String>{};
    for (final candidate in candidates) {
      if (!seen.add(candidate)) continue;
      final hit = peekCachedLocalSync(candidate);
      if (hit != null) {
        pageThumbnailPaths[i] = hit;
        break;
      }
    }
  }

  Future<String?> resolveCachedThumbnailOnly(String url) async {
    final ordered = <String>[
      if (url.trim().isNotEmpty) url.trim(),
      ...page0ThumbCandidates,
    ];
    final seen = <String>{};
    final coordinator = PtiloImageCacheCoordinator.instance;
    for (final candidate in ordered) {
      final trimmed = PtiloAsyncImage.normalizeRemoteUrl(candidate);
      if (trimmed.isEmpty || videos.contains(trimmed) || !seen.add(trimmed)) {
        continue;
      }
      final direct = await coordinator.existingPath(trimmed);
      if (direct != null) return direct;
      final headersForCandidate = await resolveHeadersForMedia(trimmed);
      final hit = await coordinator.existingExternalPath(
        trimmed,
        headersForCandidate,
        fallbackEmptyHeaders: true,
      );
      if (hit != null) return hit;
    }
    return null;
  }

  return OpenMediaRequest(
    sourceId: art.sourceId,
    uri: 'ptilo://illust/${art.id}',
    title: art.title,
    initialPage: page.clamp(0, pageUrls.length - 1),
    pageUrls: pageUrls,
    pageThumbnailPaths: pageThumbnailPaths,
    videoUrls: videos,
    headers: effectiveHeaders,
    webMediaSession: isWebpageWork
        ? PtiloWebMediaWorkRegistry.instance.lookup(art)?.session
        : null,
    mediaHeadersResolver: isWebpageWork
        ? (mediaUrl) => PtiloWebMediaWorkRegistry.instance
              .resolveReaderHeadersFor(art, mediaUrl)
        : null,
    thumbnailFileResolver: resolveCachedThumbnailOnly,
    imageFileResolver:
        imageFileResolver ??
        (url) async {
          // 视频页不强制先下载再播放：已下载过的优先直接播本地，否则交回 null
          // 让阅读器在线流式播放（边看边存模式下由后台下载队列静默保存）。
          if (videos.contains(url)) {
            if (isWebpageWork || client == null) return null;
            return resolveDownloadedExternalPath(
              client,
              url: url,
              pageIndex: pageUrls.indexOf(url),
              isVideo: true,
            );
          }
          // 外部站点（含 X / Telegram / Booru）优先直读已下载完成的本地文件。
          if (client != null &&
              !isWebpageWork &&
              !isPixivWork &&
              art.id.trim().isNotEmpty) {
            final downloaded = await resolveDownloadedExternalPath(
              client,
              url: url,
              pageIndex: pageUrls.indexOf(url),
              isVideo: false,
            );
            if (downloaded != null) return downloaded;
          }
          // 详情页已落盘的原图优先，无论 Kotlin 守护进程是否在线。
          final requestHeaders = await resolveHeadersForMedia(url);
          final native =
              !isWebpageWork &&
              client != null &&
              client.isLiveKotlinDaemon &&
              PtiloAsyncImage.shouldUseKotlinImageCache(
                url,
                headers: customHeaders,
              );
          final diskHit = native
              ? await PtiloImageCacheCoordinator.instance.existingPath(url)
              : await PtiloImageCacheCoordinator.instance.existingExternalPath(
                  url,
                  requestHeaders,
                  fallbackEmptyHeaders: true,
                );
          if (diskHit != null) return diskHit;
          if (client == null || !client.isLiveKotlinDaemon) {
            if (url.startsWith(kPtiloUgoiraSchemePrefix)) return null;
            final lower = url.trim().toLowerCase();
            if (!lower.startsWith('http://') && !lower.startsWith('https://')) {
              return null;
            }
            return PtiloImageCacheCoordinator.instance.resolveWithHeaders(
              url,
              requestHeaders,
            );
          }
          if (!isUgoira && isPixivWork && art.numericId > 0) {
            final index = pageUrls.indexOf(url);
            if (index >= 0) {
              final paths = await (downloadedPages ??= loadDownloadedPages(
                client,
              ));
              if ((index < paths.length ? paths[index] : null)
                  case final String path) {
                final file = File(path);
                if (await file.exists() && await file.length() > 0) return path;
              }
            }
          }
          if (url.startsWith(kPtiloUgoiraSchemePrefix)) {
            final id = int.tryParse(
              url.substring(kPtiloUgoiraSchemePrefix.length),
            );
            if (id != null && id > 0) {
              final gifPath = await PtiloUgoiraGifCoordinator.instance
                  .resolveToLocalGifPath(client, id);
              if (gifPath != null) return gifPath;
            }
            if (fallbackCoverUrl.isNotEmpty &&
                PtiloAsyncImage.shouldUseKotlinImageCache(
                  fallbackCoverUrl,
                  headers: customHeaders,
                )) {
              return PtiloImageCacheCoordinator.instance.resolveToLocalPath(
                client,
                fallbackCoverUrl,
              );
            }
            return null;
          }
          if (isWebpageWork ||
              !PtiloAsyncImage.shouldUseKotlinImageCache(
                url,
                headers: customHeaders,
              )) {
            // 外部来源：与详情页共用同一次带 headers 的落盘下载。
            return PtiloImageCacheCoordinator.instance.resolveWithHeaders(
              url,
              requestHeaders,
            );
          }
          return PtiloImageCacheCoordinator.instance.resolveToLocalPath(
            client,
            url,
          );
        },
    artistName: art.artistName,
    coverUrl: art.cardThumbnailUrl.isNotEmpty
        ? art.cardThumbnailUrl
        : art.previewUrl,
    tags: art.tags,
    collection: collection,
    sessionDelegate: readerSessionDelegate,
    playbackHandoff: playbackHandoff,
    playbackSurface: playbackSurface,
  );
}

ReaderSessionDelegate _webpageReaderSessionDelegate(
  PtiloArtworkItem art,
  ReaderSessionDelegate delegate,
) => ReaderSessionDelegate(
  persistInHostHistory: delegate.persistInHostHistory,
  initialBookmarked: delegate.initialBookmarked,
  initialKept: delegate.initialKept,
  initialWatchLater: delegate.initialWatchLater,
  onProgressChanged: delegate.onProgressChanged,
  onReaderClosed: () async {
    try {
      await delegate.onReaderClosed?.call();
    } finally {
      PtiloWebMediaWorkRegistry.instance.release(art);
    }
  },
  onToggleBookmark: delegate.onToggleBookmark,
  onToggleKeep: delegate.onToggleKeep,
  onToggleWatchLater: delegate.onToggleWatchLater,
  // Webpage work is session-only and must not be persisted as a download task.
  onDownload: null,
  onOpenAuthor: delegate.onOpenAuthor,
  onOpenTag: delegate.onOpenTag,
  onOpenInBubble: delegate.onOpenInBubble,
  marksSync: delegate.marksSync,
);

/// Standalone opens the Rossi component locally. An embedded Ptilo panel
/// dispatches directly to the Rossi workspace reader lane.
Future<CapabilityResult?> handoffIllustToRossi({
  required BuildContext context,
  required CapabilityDispatcher dispatcher,
  required PtiloArtworkItem art,
  bool inSwimlane = false,
  PtiloIllustDetail? detail,
  PtiloCoreClient? client,
  int page = 0,
  ReaderSessionDelegate? sessionDelegate,
  MediaReaderCollection? collection,
  Iterable<String> videoUrls = const [],
  List<String> pageUrlsOverride = const [],
  ExternalImageFileResolver? imageFileResolver,
  OpenMediaRequest? requestOverride,
  ReaderPlaybackHandoff? playbackHandoff,
  ReaderPlaybackSurface? playbackSurface,
}) async {
  final request =
      requestOverride ??
      buildPtiloMediaRequest(
        art: art,
        detail: detail,
        client: client,
        page: page,
        sessionDelegate: sessionDelegate,
        collection: collection,
        videoUrls: videoUrls,
        pageUrlsOverride: pageUrlsOverride,
        imageFileResolver: imageFileResolver,
        playbackHandoff: playbackHandoff,
        playbackSurface: playbackSurface,
      );
  if (request == null) {
    if (context.mounted) {
      VenireToast.show(
        context,
        context
            .t
            .ptilo
            .this_artwork_has_no_original_image_url_yet_the_reader_cannot_be_opened,
        tone: VenireTone.warning,
      );
    }
    return null;
  }

  // 双模式呈现（ADR-0015）：
  // 1. 泳道模式（Ptilo 嵌在 Rossi 泳道面板内）：经 dispatcher 触发 Rossi 的
  //    openReaderInLane，直接在旁边的中央阅读器泳道打开，不遮挡 Ptilo 面板；
  // 2. 独立全屏/手机模式：在 Ptilo 当前路由栈内原地直接渲染 VenireImageReaderHost
  //    （即 Rossi ComicReadPage 组件，携带完整操作绑定与阅读设置），不离开 Ptilo。
  final shell = inSwimlane ? null : VenireShellScope.maybeOf(context);
  final hasEmbeddedImageReader =
      shell != null &&
      shell.registeredModules.any(
        (m) => m is VenireEmbeddedImageReaderProvider,
      );

  if (hasEmbeddedImageReader && context.mounted) {
    await Navigator.of(context).push<void>(
      MaterialPageRoute<void>(
        builder: (routeContext) {
          final host = VenireImageReaderHost(request: request);
          return VenireShellScope.maybeOf(routeContext) != null
              ? host
              : VenireShellScope(controller: shell, child: host);
        },
      ),
    );
    return const CapabilityResult.ok(handledByModuleId: 'rossi');
  }

  final res = await dispatcher.dispatch(request);
  if (context.mounted && (!inSwimlane || !res.success)) {
    VenireToast.show(
      context,
      res.success
          ? t.ptilo
                .handed_off_to_res_handledbymoduleid_reader_opened_art_title_page_page_1_losslessly(
                  ph1: res.handledByModuleId ?? '',
                  ph2: art.title,
                  ph3: request.initialPage + 1,
                )
          : t.ptilo.reader_module_not_loaded_res_errormessage(
              ph1: res.errorMessage ?? '',
            ),
      tone: res.success ? VenireTone.success : VenireTone.error,
    );
  }
  return res;
}

/// 构造 Ptilo → Fushi 小说阅读器会话委托（ADR-0015）：
/// 收藏 / Keep / 稍后再看 / 作者主页 / 标签搜索 / 阅读进度自动持久化到 Rust `reader_progress.save`。
ReaderSessionDelegate buildPtiloNovelSessionDelegate(
  PtiloWorkspaceController controller, {
  required String novelId,
  required String title,
  String authorId = '',
  String authorName = '',
  PtiloArtworkItem? artwork,
  bool initialBookmarked = false,
  ValueChanged<String>? onOpenTag,
}) {
  final parsedId = int.tryParse(novelId) ?? 0;
  final isPixivNovel =
      artwork == null ||
      controller.sourceCapabilities.isPixivBacked(artwork.sourceId);
  final numericId = isPixivNovel ? parsedId : 0;
  final effectiveArt =
      artwork ??
      PtiloArtworkItem(
        id: novelId,
        title: title,
        translatedTitle: title,
        artistId: authorId.isNotEmpty ? authorId : 'artist:0',
        artistName: authorName,
        translatedArtistName: authorName,
        artistStatus: const ArtistStatusSnapshot(
          state: ArtistRelationshipState.neutral,
        ),
        mediaType: PtiloMediaLens.novel,
        tags: const [],
        width: 600,
        height: 800,
        pageCount: 1,
        bookmarkCount: 0,
        topColor: const Color(0xFF3E4A61),
        bottomColor: const Color(0xFF1F2430),
      );
  final accountId = controller.activeAccountId;
  return ReaderSessionDelegate(
    persistInHostHistory: false,
    initialBookmarked:
        initialBookmarked || controller.bookmarkedIds.contains(novelId),
    initialKept: numericId > 0 && controller.keptIds.contains(numericId),
    initialWatchLater:
        numericId > 0 &&
        controller.watchLaterItems.any((e) => e.workId == numericId),
    onProgressChanged: (pageIndex, totalPages) {
      if (!controller.isLiveBackend) return;
      final ratio = totalPages > 1
          ? (pageIndex / (totalPages - 1)).clamp(0.0, 1.0)
          : 1.0;
      controller.client
          .saveReaderProgress(
            accountId: accountId,
            workKey: 'novel:$novelId',
            workType: 'novel',
            position: pageIndex,
            total: totalPages,
            scrollRatio: ratio,
          )
          .catchError((_) {});
      if (controller.stateStore.revision > 0) {
        controller.stateStore
            .updateNovelProgress(
              novelId: 'novel:$novelId',
              chapterIndex: 0,
              charOffset: pageIndex,
              totalChars: totalPages > 0 ? totalPages : null,
              progress: ratio,
            )
            .catchError((_) => controller.stateStore.current);
      }
    },
    marksSync: controller.isLiveBackend
        ? ReaderMarksSync(
            loadBookmarks: () async => [
              for (final row in await controller.client.listReaderBookmarks(
                accountId: accountId,
                workKey: 'novel:$novelId',
              ))
                ?_decodeMark(row['label']),
            ],
            loadHighlights: () async => [
              for (final row in await controller.client.listReaderHighlights(
                accountId: accountId,
                workKey: 'novel:$novelId',
              ))
                ?_decodeMark(row['note']),
            ],
            saveBookmark: (m) => controller.client.addReaderBookmarkWithId(
              accountId: accountId,
              workKey: 'novel:$novelId',
              bookmarkId: '${m['id']}',
              position: (m['charOffset'] as num?)?.toInt() ?? 0,
              label: jsonEncode(m),
              excerpt: '${m['excerpt'] ?? ''}',
            ),
            removeBookmark: (id) => controller.client.removeReaderBookmark(
              accountId: accountId,
              workKey: 'novel:$novelId',
              bookmarkId: '$id',
            ),
            saveHighlight: (m) => controller.client.saveReaderHighlight(
              accountId: accountId,
              workKey: 'novel:$novelId',
              highlightId: '${m['id']}',
              chapterIndex: (m['chapterIndex'] as num?)?.toInt() ?? 0,
              charOffset: (m['charOffset'] as num?)?.toInt() ?? 0,
              anchor: '${m['anchor'] ?? ''}',
              quote: '${m['quote'] ?? ''}',
              color: '${m['color'] ?? 'amber'}',
              style: '${m['style'] ?? 'fill'}',
              note: jsonEncode(m),
            ),
            removeHighlight: (id) => controller.client.removeReaderHighlight(
              accountId: accountId,
              workKey: 'novel:$novelId',
              highlightId: '$id',
            ),
          )
        : null,
    onToggleBookmark: () async {
      await controller.toggleBookmark(effectiveArt);
      return controller.bookmarkedIds.contains(novelId);
    },
    onToggleKeep: numericId > 0
        ? () async {
            await controller.toggleKeep(effectiveArt);
            return controller.keptIds.contains(numericId);
          }
        : null,
    onToggleWatchLater: numericId > 0
        ? () async {
            await controller.toggleWatchLater(effectiveArt);
            return controller.watchLaterItems.any((e) => e.workId == numericId);
          }
        : null,
    onOpenAuthor: authorId.isNotEmpty
        ? () => controller.openArtistBubble(authorId, authorName)
        : null,
    onOpenTag: onOpenTag,
  );
}

/// 构造 Fushi 小说内嵌插图的 Rust 缓存解析器（优先走 `media.fetch_image` 直连磁盘缓存）。
ExternalImageFileResolver? buildPtiloNovelImageResolver(
  PtiloCoreClient? client,
) {
  if (client == null || !client.isLiveKotlinDaemon) return null;
  return (url) {
    if (!PtiloAsyncImage.shouldUseKotlinImageCache(url)) {
      return Future.value(null);
    }
    return PtiloImageCacheCoordinator.instance.resolveToLocalPath(client, url);
  };
}

/// Resolve a zero-based page before mounting the reader. A failed lookup
/// falls back to the first page and does not itself trigger a write.
Future<int> loadPtiloNovelInitialPage(
  PtiloCoreClient client,
  String workKey, {
  required int accountId,
}) async {
  try {
    final saved = await client
        .getReaderProgress(accountId: accountId, workKey: workKey)
        .timeout(const Duration(seconds: 2));
    return (saved?['position'] as num?)?.toInt() ?? 0;
  } catch (_) {
    return 0;
  }
}

/// 小说阅读器委派（ADR-0004 / ADR-0015）：
/// 经 `OpenNovelRequest` 移交 Fushi 小说阅读器，正文字段由 Rust `novel.read` 提供，
/// 并自动传递 Rust 缓存图片解析器、Pixiv Referer、阅读进度回传与会话委托，消除双重 AppBar。
Future<CapabilityResult?> handoffNovelToFushi({
  required BuildContext context,
  required CapabilityDispatcher dispatcher,
  required String novelId,
  required String title,
  required String contentText,
  String? authorName,
  String? description,
  String? seriesId,
  String? seriesTitle,
  int? initialPage,
  int accountId = 0,
  List<String> tags = const [],
  Map<String, String> embeddedImageUrls = const {},
  PtiloCoreClient? client,
  ReaderSessionDelegate? sessionDelegate,
  String? prevChapterTitle,
  String? nextChapterTitle,
  VoidCallback? onOpenPrevChapter,
  VoidCallback? onOpenNextChapter,
  VoidCallback? onOpenSeriesToc,
  Future<void> Function()? onExportTxt,
  VoidCallback? onOpenMergeStudio,
}) async {
  final trimmed = contentText.trim();
  if (trimmed.isEmpty) {
    if (context.mounted) {
      VenireToast.show(
        context,
        t
            .ptilo
            .this_novel_has_not_loaded_its_body_text_the_novel_reader_cannot_be_handed_off_yet,
        tone: VenireTone.warning,
      );
    }
    return null;
  }

  final page =
      initialPage ??
      (client != null && client.isLiveKotlinDaemon
          ? await loadPtiloNovelInitialPage(
              client,
              'novel:$novelId',
              accountId: accountId,
            )
          : 0);
  if (!context.mounted) return null;

  final request = OpenNovelRequest(
    sourceId: 'pixiv',
    uri: 'ptilo://novel/$novelId',
    title: title,
    contentText: trimmed,
    authorName: authorName,
    description: description,
    seriesId: seriesId,
    seriesTitle: seriesTitle,
    initialPage: page,
    tags: tags,
    headers: const {'Referer': 'https://www.pixiv.net/'},
    embeddedImageUrls: embeddedImageUrls,
    imageFileResolver: buildPtiloNovelImageResolver(client),
    prevChapterTitle: prevChapterTitle,
    nextChapterTitle: nextChapterTitle,
    onOpenPrevChapter: onOpenPrevChapter,
    onOpenNextChapter: onOpenNextChapter,
    onOpenSeriesToc: onOpenSeriesToc,
    onExportTxt: onExportTxt,
    onOpenMergeStudio: onOpenMergeStudio,
    sessionDelegate:
        sessionDelegate ??
        const ReaderSessionDelegate(persistInHostHistory: false),
  );

  final shell = VenireShellScope.maybeOf(context);
  final hasEmbeddedNovelReader =
      shell != null &&
      shell.registeredModules.any(
        (m) => m is VenireEmbeddedNovelReaderProvider,
      );
  if (hasEmbeddedNovelReader && context.mounted) {
    await Navigator.of(context).push<void>(
      MaterialPageRoute<void>(
        builder: (routeContext) {
          final page = Scaffold(body: VenireNovelReaderHost(request: request));
          return VenireShellScope.maybeOf(routeContext) != null
              ? page
              : VenireShellScope(controller: shell, child: page);
        },
      ),
    );
    return const CapabilityResult.ok(handledByModuleId: 'fushi');
  }

  final res = await dispatcher.dispatch(request);
  if (context.mounted) {
    VenireToast.show(
      context,
      res.success
          ? t.ptilo
                .handed_off_to_res_handledbymoduleid_novel_reader_opened_title(
                  ph1: res.handledByModuleId ?? '',
                  ph2: title,
                )
          : t.ptilo.novel_reader_module_not_loaded_res_errormessage(
              ph1: res.errorMessage ?? '',
            ),
      tone: res.success ? VenireTone.success : VenireTone.error,
    );
  }
  return res;
}

/// Night Reader mark JSON stored alongside the Ptilo row.
Map<String, Object?>? _decodeMark(Object? raw) {
  if (raw is! String || raw.isEmpty) return null;
  try {
    final v = jsonDecode(raw);
    return v is Map ? v.cast<String, Object?>() : null;
  } catch (_) {
    return null;
  }
}
