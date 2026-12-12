import 'package:venire_media_player/venire_media_player.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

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

Set<String> ptiloExternalVideoUrls(MediaWork work) =>
    {
      for (final attachment in work.attachments)
        if (attachment.kind == 'video' && !attachment.previewOnly)
          attachment.url,
      if (work.primaryFileType == 'video' &&
          work.originalUrl.isNotEmpty &&
          (work.attachments.isEmpty ||
              work.attachments.any(
                (attachment) =>
                    attachment.url == work.originalUrl &&
                    attachment.kind == 'video' &&
                    !attachment.previewOnly,
              )))
        work.originalUrl,
      for (final url in work.resolvedPageUrls)
        if (ptiloIsExternalVideoUrl(url) &&
            !work.attachments.any(
              (attachment) => attachment.url == url && attachment.previewOnly,
            ))
          url,
    }..removeWhere((url) {
      final uri = Uri.tryParse(url);
      return uri == null ||
          !uri.hasAuthority ||
          (uri.scheme != 'https' && uri.scheme != 'http');
    });
