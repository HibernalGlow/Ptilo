import 'package:venire_source_contracts/venire_source_contracts.dart';

import 'ptilo_external_engine_resolver.dart';
import 'ptilo_external_video_metadata.dart';

const _bogusArtistTokens = {
  'unknown',
  'unknown_artist',
  'artist_unknown',
  'artist_request',
  'anonymous_artist',
};

bool _isPlaceholderArtist(
  String raw, {
  required String cleanSid,
  required String canonicalSite,
  String? engine,
}) {
  final lower = raw.trim().toLowerCase();
  if (lower.isEmpty) return true;
  if (_bogusArtistTokens.contains(lower)) return true;
  if (lower == cleanSid.toLowerCase() || lower == canonicalSite) return true;
  if (engine != null && engine.isNotEmpty && lower == engine.toLowerCase()) {
    return true;
  }
  return false;
}

/// Pawchive 系创作者需完整 handle `booru:<site>:<service>:<id>`，
/// 普通 Booru 画师使用规范站点键 `booru:<canonicalSite>:<artistTag>`，
/// 避免 Safebooru / Rule34 / Yande.re / Konachan 等站点全部折叠到 `gelbooru`/`moebooru`。
String _externalArtistHandle(String sid, Map<String, Object?> m) {
  final raw = '${m['authorNativeId'] ?? m['authorId'] ?? ''}'.trim();
  final cleanSid = sid.trim();
  if (cleanSid.isEmpty || cleanSid == 'pixiv') return raw;
  if (raw.startsWith('booru:')) return raw;
  final canonicalSite = ptiloCanonicalSiteKey(cleanSid);
  final service = (m['creatorService'] as String?)?.trim() ?? '';
  final engine = ptiloResolveRustEngineForSource(cleanSid);
  if (_isPlaceholderArtist(
    raw,
    cleanSid: cleanSid,
    canonicalSite: canonicalSite,
    engine: engine,
  )) {
    return '';
  }
  const pawchiveEngines = {
    'pawchive',
    'pawarchive',
    'kemono',
    'coomer',
    'creator_archive',
  };
  if (service.isNotEmpty &&
      (pawchiveEngines.contains(canonicalSite) ||
          (engine != null && pawchiveEngines.contains(engine.toLowerCase())))) {
    return 'booru:$canonicalSite:$service:$raw';
  }
  final handleSite = canonicalSite.isNotEmpty ? canonicalSite : cleanSid;
  return 'booru:$handleSite:$raw';
}

List<MediaWork> mapPtiloRustExternalItems(
  ContentSourceRegistry sourceRegistry,
  Object? rawItems, {
  required String fallbackSourceId,
  required String fallbackDisplayName,
}) {
  if (rawItems is! List) return const [];
  final out = <MediaWork>[];
  for (final entry in rawItems) {
    if (entry is! Map) continue;
    final m = entry.cast<String, Object?>();
    final sid = (m['sourceId'] as String?) ?? fallbackSourceId;
    final srcDesc = sourceRegistry.byId(sid)?.descriptor;
    final displayName = srcDesc?.displayName ?? fallbackDisplayName;
    final artistHandle = _externalArtistHandle(sid, m);
    final cleanSid = sid.trim();
    final canonicalSite = ptiloCanonicalSiteKey(cleanSid);
    final engine = ptiloResolveRustEngineForSource(cleanSid);
    final rawAuthorName = ((m['authorName'] as String?) ?? '').trim();
    final resolvedAuthorName =
        !_isPlaceholderArtist(
          rawAuthorName,
          cleanSid: cleanSid,
          canonicalSite: canonicalSite,
          engine: engine,
        )
        ? rawAuthorName
        : '';
    final nativeId = '${m['nativeId'] ?? m['id'] ?? ''}';
    if (nativeId.isEmpty) continue;
    final w = (m['width'] as num?)?.toDouble() ?? 0;
    final h = (m['height'] as num?)?.toDouble() ?? 0;
    final ratio = (w > 0 && h > 0) ? (w / h).clamp(0.35, 3.0) : 0.0;
    final pageUrls = [
      if (m['pageUrls'] is List)
        for (final u in m['pageUrls'] as List)
          if (u is String && u.isNotEmpty) u,
    ];
    final originalUrl = (m['originalUrl'] as String?) ?? '';
    final sampleUrl = (m['sampleUrl'] as String?)?.trim() ?? '';
    final primaryFileType = (m['primaryFileType'] as String?) ?? '';
    final attachments = ptiloExternalAttachments(m['attachments']);
    final previewUrl = (m['previewUrl'] as String?) ?? originalUrl;
    final headers = <String, String>{};
    if (m['mediaHeaders'] is Map) {
      (m['mediaHeaders'] as Map).forEach((k, v) {
        if (k is String && v is String) headers[k] = v;
      });
    }
    final tags = [
      if (m['tags'] is List)
        for (final t in m['tags'] as List)
          if (t is String && t.isNotEmpty) t,
    ];
    out.add(
      MediaWork(
        id: nativeId,
        sourceId: sid,
        sourceDisplayName: displayName,
        category: srcDesc?.category ?? ContentSourceCategory.booru,
        kind: primaryFileType == 'video' || primaryFileType == 'audio'
            ? MediaWorkKind.audioVideo
            : pageUrls.length > 1
            ? MediaWorkKind.imageGallery
            : MediaWorkKind.singleImage,
        title: ((m['title'] as String?) ?? '').isNotEmpty
            ? m['title'] as String
            : '$displayName #$nativeId',
        artistId: artistHandle,
        artistName: resolvedAuthorName,
        artistAvatarUrl: (m['authorAvatarUrl'] as String?) ?? '',
        tags: tags,
        tagGroups: {
          if (m['tagGroups'] case final Map groups)
            for (final entry in groups.entries)
              if (entry.value case final List values)
                entry.key.toString(): values
                    .whereType<String>()
                    .where((s) => s.isNotEmpty)
                    .toSet()
                    .toList(),
        },
        width: (m['width'] as num?)?.toInt(),
        height: (m['height'] as num?)?.toInt(),
        fileSize: (m['fileSize'] as num?)?.toInt(),
        originUrl: m['originUrl'] as String? ?? '',
        uploaderName: m['uploaderName'] as String? ?? '',
        publishedAt: DateTime.tryParse('${m['publishedAt'] ?? ''}'),
        isAi: m['isAi'] == true || tags.contains('ai-generated'),
        aspectRatio: ratio,
        pageCount: (m['pageCount'] as num?)?.toInt() ?? 1,
        score: (m['score'] as num?)?.toInt() ?? 0,
        bookmarkCount: (m['totalBookmarks'] as num?)?.toInt() ?? 0,
        md5: (m['md5'] as String?) ?? '',
        rating: switch (m['rating']) {
          'sensitive' => ContentRating.sensitive,
          'questionable' || 'q' => ContentRating.questionable,
          'explicit' => ContentRating.explicit,
          _ =>
            m['isR18'] == true ? ContentRating.explicit : ContentRating.general,
        },
        previewUrl: previewUrl,
        sampleUrl: sampleUrl,
        originalUrl: originalUrl,
        primaryFileType: primaryFileType,
        attachments: attachments,
        pageUrls: pageUrls.isNotEmpty
            ? pageUrls
            : (originalUrl.isNotEmpty ? [originalUrl] : const []),
        mediaHeaders: headers,
        description: (m['caption'] as String?) ?? '',
        sourceUrl: (m['sourceUrl'] as String?) ?? '',
        accentTopHex: srcDesc?.accentColorHex ?? 0xFF356859,
        accentBottomHex: 0xFF162E27,
      ),
    );
  }
  return out;
}
