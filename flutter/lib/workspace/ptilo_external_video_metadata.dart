import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_media_player/venire_media_player.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

import '../core/ptilo_workspace_models.dart';

List<CreatorPostAttachment> ptiloExternalAttachments(Object? raw) => [
  if (raw is List)
    for (final item in raw)
      if (item is Map && item['url'] is String)
        CreatorPostAttachment(
          name: (item['name'] as String?) ?? '',
          url: item['url'] as String,
          kind: (item['kind'] as String?) ?? '',
          sizeBytes: (item['sizeBytes'] as num?)?.toInt() ?? 0,
          previewUrl: (item['previewUrl'] as String?) ?? '',
          previewOnly: item['previewOnly'] == true,
        ),
];

bool ptiloIsExternalVideoUrl(String url) {
  final uri = Uri.tryParse(url);
  return uri != null &&
      (uri.scheme == 'https' || uri.scheme == 'http') &&
      (isVideoName(uri.path) ||
          const {'m3u8', 'mpd'}.contains(extensionLower(uri.path)));
}

Set<String> ptiloExternalVideoUrls(MediaWork work) => _externalVideoUrls(
  attachments: work.attachments,
  primaryFileType: work.primaryFileType,
  originalUrl: work.originalUrl,
  pageUrls: work.resolvedPageUrls,
);

Set<String> _externalVideoUrls({
  required List<CreatorPostAttachment> attachments,
  required String primaryFileType,
  required String originalUrl,
  required List<String> pageUrls,
}) =>
    {
      for (final attachment in attachments)
        if (attachment.kind == 'video') attachment.url,
      if (primaryFileType == 'video' &&
          (attachments.isEmpty ||
              attachments.any(
                (item) => item.url == originalUrl && item.kind == 'video',
              )))
        originalUrl,
      ...pageUrls.where(ptiloIsExternalVideoUrl),
    }..removeWhere((url) {
      final uri = Uri.tryParse(url);
      return uri == null ||
          !uri.hasAuthority ||
          (uri.scheme != 'https' && uri.scheme != 'http') ||
          attachments.any((item) => item.url == url && item.previewOnly);
    });

/// Media returned by the external post detail, including files absent from saved rows.
final class PtiloExternalDetailMedia {
  PtiloExternalDetailMedia._({
    required List<String> pageUrls,
    required List<CreatorPostAttachment> attachments,
    required String primaryFileType,
    required String originalUrl,
    required this.headers,
  }) : videoUrls = _externalVideoUrls(
         attachments: attachments,
         primaryFileType: primaryFileType,
         originalUrl: originalUrl,
         pageUrls: pageUrls,
       ),
       imagePages = [
         for (final url in pageUrls)
           if (!ptiloIsExternalVideoUrl(url) &&
               !(primaryFileType == 'video' && url == originalUrl) &&
               !attachments.any(
                 (item) => item.url == url && item.kind == 'video',
               ))
             url,
       ];

  factory PtiloExternalDetailMedia.fromJson(
    Map<String, Object?> detail,
    List<String> pages,
  ) {
    final headers = detail['mediaHeaders'];
    return PtiloExternalDetailMedia._(
      pageUrls: pages,
      attachments: ptiloExternalAttachments(detail['attachments']),
      primaryFileType: (detail['primaryFileType'] as String?) ?? '',
      originalUrl: (detail['originalUrl'] as String?) ?? '',
      headers: {
        if (headers is Map)
          for (final entry in headers.entries)
            if (entry.key is String && entry.value is String)
              entry.key as String: entry.value as String,
      },
    );
  }

  factory PtiloExternalDetailMedia.fromWork(
    MediaWork work,
    List<String> pages,
  ) => PtiloExternalDetailMedia._(
    pageUrls: pages,
    attachments: work.attachments,
    primaryFileType: work.primaryFileType,
    originalUrl: work.originalUrl,
    headers: work.mediaHeaders,
  );

  final Set<String> videoUrls;
  final List<String> imagePages;
  final Map<String, String> headers;

  List<String> get pages => [...imagePages, ...videoUrls];
}

Future<
  ({
    PtiloIllustDetail detail,
    PtiloExternalDetailMedia media,
    String? sourceUrl,
  })?
>
ptiloFetchRustExternalDetail({
  required PtiloCoreClient client,
  required String engine,
  required PtiloArtworkItem artwork,
  required SourceSiteCredentials credentials,
  required String? baseUrl,
}) async {
  final payload = await client.fetchExternalPostDetailRust(
    engine: engine,
    sourceId: artwork.sourceId,
    baseUrl: baseUrl,
    postId: artwork.id,
    apiKey: credentials.apiKey,
    userId: credentials.userId,
    login: credentials.username,
    cookie: credentials.cookie,
  );
  if (payload['nativeId'] != artwork.id) return null;
  final summary = PtiloIllustSummary.fromJson({
    ...payload,
    if (payload['tags'] case List tags when tags.isEmpty) 'tags': artwork.tags,
  });
  final media = PtiloExternalDetailMedia.fromJson(payload, summary.pageUrls);
  return (
    detail: PtiloIllustDetail(
      summary: summary,
      caption: (payload['caption'] as String?) ?? artwork.caption,
      pageUrls: media.imagePages,
    ),
    media: media,
    sourceUrl: payload['sourceUrl'] as String?,
  );
}
