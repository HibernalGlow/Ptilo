import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_media_player/venire_media_player.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

import '../core/ptilo_workspace_models.dart';
import 'ptilo_qjs_site_bridge.dart';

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
        if (attachment.kind == 'video' && !attachment.previewOnly)
          attachment.url,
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
    required this.sampleUrl,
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
      sampleUrl: (detail['sampleUrl'] as String?)?.trim() ?? '',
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
    sampleUrl: work.sampleUrl.trim(),
    headers: work.mediaHeaders,
  );

  final Set<String> videoUrls;
  final List<String> imagePages;
  final String sampleUrl;
  final Map<String, String> headers;

  /// 阅读器与原图链路使用的完整原图/视频页列表。
  List<String> get pages => [...imagePages, ...videoUrls];

  /// 详情页展示使用的媒体列表：单图且存在 `sampleUrl` 时优先展示次一级高清预览图，避免详情页直拉超大原图。
  List<String> get detailPages {
    if (imagePages.length == 1 &&
        sampleUrl.isNotEmpty &&
        !videoUrls.contains(sampleUrl) &&
        !ptiloIsExternalVideoUrl(sampleUrl)) {
      return [sampleUrl, ...videoUrls];
    }
    return pages;
  }
}

Future<
  ({
    PtiloIllustDetail detail,
    Map<String, Object?> payload,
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
  final site = await PtiloQjsSiteBridge.invokeCapability(
    sourceId: artwork.sourceId,
    credentials: credentials,
    baseUrl: baseUrl,
    method: 'getDetail',
    arguments: {'postId': artwork.id},
  );
  final payload = site?['nativeId'] == artwork.id
      ? site!
      : await client.fetchExternalPostDetailRust(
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
  // The shared summary has numeric IDs. Keep site handles in the raw payload.
  int summaryId(Object? id, int fallback) => switch (id) {
    num value => value.toInt(),
    String value => int.tryParse(value) ?? fallback,
    _ => fallback,
  };
  final summary = PtiloIllustSummary.fromJson({
    ...payload,
    'id': summaryId(payload['id'], artwork.numericId),
    'authorId': summaryId(payload['authorId'], artwork.numericArtistId),
    if (payload['tags'] case List tags when tags.isEmpty) 'tags': artwork.tags,
  });
  final media = PtiloExternalDetailMedia.fromJson(payload, summary.pageUrls);
  return (
    payload: payload,
    detail: PtiloIllustDetail(
      summary: summary,
      caption: (payload['caption'] as String?) ?? artwork.caption,
      pageUrls: media.imagePages,
    ),
    media: media,
    sourceUrl: payload['sourceUrl'] as String?,
  );
}
