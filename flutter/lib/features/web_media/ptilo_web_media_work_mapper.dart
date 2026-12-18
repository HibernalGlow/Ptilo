import 'package:flutter/material.dart';
import 'package:venire_contracts/venire_contracts.dart' show WebMediaSession;
import 'package:venire_media_player/venire_media_player.dart'
    show sanitizeMediaRequestHeaders;

import '../../core/ptilo_workspace_models.dart';
import '../detail/ptilo_artist_and_tag_badges.dart';
import 'ptilo_web_media_models.dart';

/// Ephemeral webpage work plus source metadata for the active detail session.
final class PtiloWebMediaWork {
  PtiloWebMediaWork({
    required this.artwork,
    required this.pageUrl,
    required this.items,
  });

  final PtiloArtworkItem artwork;
  final session = WebMediaSession();
  final String pageUrl;
  final List<PtiloWebMediaItem> items;
}

/// Holds only the active, temporary webpage work. Call [release] when the
/// detail or Reader session closes. It is never serialized or logged.
final class PtiloWebMediaWorkRegistry {
  PtiloWebMediaWorkRegistry._();

  static final PtiloWebMediaWorkRegistry instance =
      PtiloWebMediaWorkRegistry._();

  final Map<String, PtiloWebMediaWork> _works = <String, PtiloWebMediaWork>{};
  final Map<String, Map<String, Map<String, String>>> _readerHeadersByMediaUrl =
      <String, Map<String, Map<String, String>>>{};
  final Map<String, List<Map<String, String>>> _readerHeaderLeases =
      <String, List<Map<String, String>>>{};

  static String keyFor(PtiloArtworkItem artwork) =>
      '${artwork.sourceId}:${artwork.id}';

  PtiloWebMediaWork? lookup(PtiloArtworkItem artwork) =>
      _works[keyFor(artwork)];

  void register(
    PtiloWebMediaWork work, {
    required Map<String, Map<String, String>> readerHeadersByMediaUrl,
  }) {
    final key = keyFor(work.artwork);
    if (_works.containsKey(key)) releaseByKey(key);
    _works[key] = work;
    _readerHeadersByMediaUrl[key] = readerHeadersByMediaUrl;
  }

  void release(PtiloArtworkItem artwork) {
    releaseByKey(keyFor(artwork));
  }

  void releaseByKey(String key) {
    final work = _works.remove(key);
    if (work == null) return;
    _clearWorkHeaders(work);
    final credentials = _readerHeadersByMediaUrl.remove(key);
    if (credentials != null) {
      for (final headers in credentials.values) {
        headers.clear();
      }
    }
    for (final headers in _readerHeaderLeases.remove(key) ?? const []) {
      headers.clear();
    }
  }

  /// Webpage credentials are never placed in collection-wide headers because
  /// those headers can flow into durable download records. Use the resolver.
  Map<String, String> readerHeadersFor(PtiloArtworkItem artwork) =>
      <String, String>{};

  /// Returns a temporary header lease for the exact media URL that requested
  /// it. Otoban has already read Cookie for that URI, and exact URL matching
  /// prevents the value from crossing to another selected media origin.
  Map<String, String> resolveReaderHeadersFor(
    PtiloArtworkItem artwork,
    String mediaUrl,
  ) {
    if (artwork.sourceId != 'webpage') return <String, String>{};
    final key = keyFor(artwork);
    final work = _works[key];
    final targetKey = mediaUrlKey(mediaUrl);
    if (work == null || targetKey == null) return <String, String>{};
    final stored = _readerHeadersByMediaUrl[key]?[targetKey];
    if (stored == null || stored.isEmpty) return <String, String>{};
    final lease = Map<String, String>.from(stored);
    _readerHeaderLeases
        .putIfAbsent(key, () => <Map<String, String>>[])
        .add(lease);
    return lease;
  }

  void _clearWorkHeaders(PtiloWebMediaWork work) {
    work.session.close();
    for (final item in work.items) {
      item.releaseTransientHeaders();
    }
  }

  @visibleForTesting
  void clearForTest() {
    for (final work in _works.values) {
      _clearWorkHeaders(work);
    }
    _works.clear();
    for (final headersByUrl in _readerHeadersByMediaUrl.values) {
      for (final headers in headersByUrl.values) {
        headers.clear();
      }
    }
    _readerHeadersByMediaUrl.clear();
    for (final leases in _readerHeaderLeases.values) {
      for (final headers in leases) {
        headers.clear();
      }
    }
    _readerHeaderLeases.clear();
  }

  static String? mediaUrlKey(String rawUrl) {
    final uri = Uri.tryParse(rawUrl.trim());
    if (uri == null ||
        (uri.scheme != 'http' && uri.scheme != 'https') ||
        uri.host.isEmpty ||
        uri.userInfo.isNotEmpty) {
      return null;
    }
    return uri.removeFragment().toString();
  }
}

abstract final class PtiloWebMediaWorkMapper {
  // A replay of the same selection in another window must never replace a
  // live Reader session, even if page and media URLs are identical.
  static int _nextSession = 0;

  static PtiloWebMediaWork? create(
    PtiloWebMediaScanResult result, {
    required ColorScheme colorScheme,
  }) {
    try {
      return _createWork(result, colorScheme: colorScheme);
    } finally {
      result.releaseSourceHeaders();
    }
  }

  static PtiloWebMediaWork? _createWork(
    PtiloWebMediaScanResult result, {
    required ColorScheme colorScheme,
  }) {
    final selected = result.transferableItems;
    if (selected.isEmpty) return null;
    final firstPageUrl = result.pageUrl?.trim().isNotEmpty == true
        ? result.pageUrl!.trim()
        : selected.first.pageUrl.trim();
    final pageUri = Uri.tryParse(firstPageUrl);
    if (pageUri == null ||
        (pageUri.scheme != 'http' && pageUri.scheme != 'https') ||
        pageUri.host.isEmpty ||
        pageUri.userInfo.isNotEmpty) {
      return null;
    }
    final title = result.pageTitle.trim().isNotEmpty
        ? result.pageTitle.trim()
        : (selected.first.pageTitle.trim().isNotEmpty
              ? selected.first.pageTitle.trim()
              : pageUri.host);
    final urls = selected
        .map((item) => item.url.trim())
        .toList(growable: false);
    final id = 'web_${++_nextSession}';
    final videos = <String>{
      for (var index = 0; index < selected.length; index++)
        if (selected[index].kind == PtiloWebMediaKind.video) urls[index],
    };
    final animatedImages = <String>{
      for (var index = 0; index < selected.length; index++)
        if (selected[index].kind == PtiloWebMediaKind.animatedImage)
          urls[index],
    };
    final previews = <String>[
      for (final item in selected)
        item.posterUrl?.trim().isNotEmpty == true
            ? item.posterUrl!.trim()
            : (item.kind == PtiloWebMediaKind.video ? '' : item.url.trim()),
    ];
    final previewUrl = previews.firstWhere(
      (url) => url.isNotEmpty,
      orElse: () => '',
    );
    final artwork = PtiloArtworkItem(
      id: id,
      title: title,
      translatedTitle: title,
      artistId: 'webpage:${pageUri.host}',
      artistName: pageUri.host,
      translatedArtistName: pageUri.host,
      width: 0,
      height: 0,
      pageCount: urls.length,
      bookmarkCount: 0,
      tags: const <String>[],
      topColor: colorScheme.surfaceContainerHighest,
      bottomColor: colorScheme.surfaceContainerLow,
      artistStatus: const ArtistStatusSnapshot(
        state: ArtistRelationshipState.neutral,
      ),
      previewUrl: previewUrl,
      pagePreviewUrls: previews,
      pageUrls: urls,
      mediaType: urls.length > 1 ? PtiloMediaLens.manga : PtiloMediaLens.illust,
      sourceId: 'webpage',
      // Request credentials and Referer stay in the ephemeral registry below.
      mediaHeaders: const <String, String>{},
      videoUrls: videos,
      animatedGifUrls: animatedImages,
    );
    final credentialsByMediaUrl = <String, Map<String, String>>{};
    final immutableItems = List<PtiloWebMediaItem>.unmodifiable([
      for (final item in selected)
        () {
          final credentials = _safeHeadersForWork(item);
          final mediaKey = PtiloWebMediaWorkRegistry.mediaUrlKey(item.url);
          if (mediaKey != null && credentials.isNotEmpty) {
            credentialsByMediaUrl[mediaKey] = credentials;
          }
          return PtiloWebMediaItem(
            url: item.url,
            kind: item.kind,
            pageUrl: item.pageUrl,
            pageTitle: item.pageTitle,
            referer: item.referer,
            posterUrl: item.posterUrl,
            mimeType: item.mimeType,
            // Credentials live only in the registry's private session map.
            headers: const <String, String>{},
          );
        }(),
    ]);
    final work = PtiloWebMediaWork(
      artwork: artwork,
      pageUrl: firstPageUrl,
      items: immutableItems,
    );
    PtiloWebMediaWorkRegistry.instance.register(
      work,
      readerHeadersByMediaUrl: credentialsByMediaUrl,
    );
    return work;
  }

  static Map<String, String> _safeHeadersForWork(PtiloWebMediaItem item) {
    final mediaUri = Uri.tryParse(item.url.trim());
    if (mediaUri == null ||
        (mediaUri.scheme != 'http' && mediaUri.scheme != 'https') ||
        mediaUri.host.isEmpty ||
        mediaUri.userInfo.isNotEmpty) {
      return <String, String>{};
    }
    final referer = item.referer?.trim().isNotEmpty == true
        ? item.referer!.trim()
        : item.pageUrl.trim();
    return Map<String, String>.from(
      sanitizeMediaRequestHeaders(
        item.headers,
        fallbackReferer: referer,
        readerSessionOnly: true,
        mediaUri: mediaUri,
      ),
    );
  }
}
