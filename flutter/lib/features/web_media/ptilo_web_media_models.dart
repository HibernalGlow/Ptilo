import 'package:flutter/material.dart';
import 'package:venire_media_player/venire_media_player.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';

enum PtiloWebMediaKind { image, animatedImage, video }

/// Credentials in [headers] are transient scan data. They must only be copied
/// into an in-memory reader session and must never be attached to a work model.
final class PtiloWebMediaItem {
  PtiloWebMediaItem({
    required this.url,
    required this.kind,
    required this.pageUrl,
    required this.pageTitle,
    this.referer,
    this.posterUrl,
    this.mimeType,
    Map<String, String> headers = const <String, String>{},
    this.drmProtected = false,
    this.mseOnly = false,
    this.rejection,
    this.rejectionDetail,
  }) : _headers = headers.isEmpty ? null : Map<String, String>.from(headers);

  final String url;
  final PtiloWebMediaKind kind;
  final String pageUrl;
  final String pageTitle;
  final String? referer;
  final String? posterUrl;
  final String? mimeType;
  Map<String, String>? _headers;
  bool _headersReleased = false;

  /// In-memory scan headers. Read only until [releaseTransientHeaders].
  Map<String, String> get headers {
    if (_headersReleased) return const <String, String>{};
    final headers = _headers;
    if (headers == null || headers.isEmpty) return const <String, String>{};
    return Map<String, String>.unmodifiable(headers);
  }

  void releaseTransientHeaders() {
    _headersReleased = true;
    _headers?.clear();
    _headers = null;
  }

  final bool drmProtected;
  final bool mseOnly;
  final WebMediaTransferRejection? rejection;
  final String? rejectionDetail;

  WebMediaSourceAssessment get assessment => assessWebMediaSource(
    url,
    mimeType: mimeType,
    drmProtected: drmProtected,
    mseOnly: mseOnly,
    headers: headers,
    pageReferer: referer,
  );

  WebMediaTransferRejection? get effectiveRejection =>
      rejection ?? assessment.rejection;

  bool get transferable =>
      effectiveRejection == null && assessment.transferable;

  String localizedRejectionReason(BuildContext context) {
    final reason = effectiveRejection;
    if (reason == null) {
      final detail = rejectionDetail?.trim();
      return detail == null || detail.isEmpty
          ? context.t.ptilo.web_media_reason_unavailable
          : detail;
    }
    return switch (reason) {
      WebMediaTransferRejection.empty => context.t.ptilo.web_media_reason_empty,
      WebMediaTransferRejection.blobUrl =>
        context.t.ptilo.web_media_reason_blob,
      WebMediaTransferRejection.mediaStreamUrl =>
        context.t.ptilo.web_media_reason_media_stream,
      WebMediaTransferRejection.dataUrl =>
        context.t.ptilo.web_media_reason_data_url,
      WebMediaTransferRejection.drmProtected =>
        context.t.ptilo.web_media_reason_drm,
      WebMediaTransferRejection.mseOnly => context.t.ptilo.web_media_reason_mse,
      WebMediaTransferRejection.unsupportedScheme =>
        context.t.ptilo.web_media_reason_unsupported_scheme,
    };
  }
}

final class PtiloWebMediaScanResult {
  const PtiloWebMediaScanResult({
    required this.items,
    this.pageUrl,
    this.pageTitle = '',
    this.downloadOnSend = false,
    this.releaseTransientHeaders,
  });

  final List<PtiloWebMediaItem> items;
  final String? pageUrl;
  final String pageTitle;
  final bool downloadOnSend;

  /// Releases the browser collection's in-memory headers after they have been
  /// copied into Ptilo's temporary Reader session, or when mapping is rejected.
  final VoidCallback? releaseTransientHeaders;

  void releaseSourceHeaders() {
    for (final item in items) {
      item.releaseTransientHeaders();
    }
    releaseTransientHeaders?.call();
  }

  List<PtiloWebMediaItem> get transferableItems =>
      items.where((item) => item.transferable).toList(growable: false);

  List<PtiloWebMediaItem> get rejectedItems =>
      items.where((item) => !item.transferable).toList(growable: false);
}

Future<void> showPtiloWebMediaRejectionDialog(
  BuildContext context,
  List<PtiloWebMediaItem> rejectedItems,
) async {
  if (rejectedItems.isEmpty) return;
  await showDialog<void>(
    context: context,
    builder: (dialogContext) => AlertDialog(
      title: Text(dialogContext.t.ptilo.web_media_rejections_title),
      content: ConstrainedBox(
        constraints: const BoxConstraints(maxWidth: 520, maxHeight: 420),
        child: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              for (var index = 0; index < rejectedItems.length; index++) ...[
                if (index > 0) const Divider(height: 12),
                Builder(
                  builder: (context) {
                    final item = rejectedItems[index];
                    final mediaType = switch (item.kind) {
                      PtiloWebMediaKind.image =>
                        context.t.ptilo.web_media_image,
                      PtiloWebMediaKind.animatedImage =>
                        context.t.ptilo.web_media_animated_image,
                      PtiloWebMediaKind.video =>
                        context.t.ptilo.web_media_video,
                    };
                    return ListTile(
                      dense: true,
                      leading: Icon(
                        item.kind == PtiloWebMediaKind.video
                            ? Icons.video_file_outlined
                            : Icons.image_not_supported_outlined,
                      ),
                      title: Text(
                        context.t.ptilo.web_media_rejected_indexed(
                          ph1: index + 1,
                          ph2: mediaType,
                        ),
                      ),
                      subtitle: Text(item.localizedRejectionReason(context)),
                    );
                  },
                ),
              ],
            ],
          ),
        ),
      ),
      actions: [
        TextButton(
          onPressed: () => Navigator.of(dialogContext).pop(),
          child: Text(dialogContext.t.ptilo.web_media_acknowledge),
        ),
      ],
    ),
  );
}
