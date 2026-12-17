import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/web_media/ptilo_web_media_models.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_media_player/venire_media_player.dart';

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  test(
    'media DTO classifies images, animation, video, and rejection causes',
    () {
      final items = [
        PtiloWebMediaItem(
          url: 'https://cdn.example.test/a.jpg',
          kind: PtiloWebMediaKind.image,
          pageUrl: 'https://example.test/post',
          pageTitle: 'Post',
          referer: 'https://example.test/post',
        ),
        PtiloWebMediaItem(
          url: 'https://cdn.example.test/a.gif',
          kind: PtiloWebMediaKind.animatedImage,
          pageUrl: 'https://example.test/post',
          pageTitle: 'Post',
        ),
        PtiloWebMediaItem(
          url: 'https://cdn.example.test/a.mp4',
          kind: PtiloWebMediaKind.video,
          pageUrl: 'https://example.test/post',
          pageTitle: 'Post',
          mimeType: 'video/mp4',
        ),
        PtiloWebMediaItem(
          url: 'blob:https://example.test/media-id',
          kind: PtiloWebMediaKind.video,
          pageUrl: 'https://example.test/post',
          pageTitle: 'Post',
        ),
        PtiloWebMediaItem(
          url: 'https://cdn.example.test/stream',
          kind: PtiloWebMediaKind.video,
          pageUrl: 'https://example.test/post',
          pageTitle: 'Post',
          drmProtected: true,
        ),
        PtiloWebMediaItem(
          url: 'https://cdn.example.test/mse',
          kind: PtiloWebMediaKind.video,
          pageUrl: 'https://example.test/post',
          pageTitle: 'Post',
          mseOnly: true,
        ),
      ];
      final result = PtiloWebMediaScanResult(
        items: items,
        pageUrl: 'https://example.test/post',
        pageTitle: 'Post',
      );

      expect(result.transferableItems, hasLength(3));
      expect(result.transferableItems.map((item) => item.kind), [
        PtiloWebMediaKind.image,
        PtiloWebMediaKind.animatedImage,
        PtiloWebMediaKind.video,
      ]);
      expect(result.rejectedItems.map((item) => item.effectiveRejection), [
        WebMediaTransferRejection.blobUrl,
        WebMediaTransferRejection.drmProtected,
        WebMediaTransferRejection.mseOnly,
      ]);
    },
  );

  testWidgets('blob, DRM, and MSE refusals show user-facing reasons', (
    tester,
  ) async {
    final rejected = [
      PtiloWebMediaItem(
        url: 'blob:https://example.test/id',
        kind: PtiloWebMediaKind.video,
        pageUrl: 'https://example.test/post',
        pageTitle: 'Post',
      ),
      PtiloWebMediaItem(
        url: 'https://cdn.example.test/protected.mp4',
        kind: PtiloWebMediaKind.video,
        pageUrl: 'https://example.test/post',
        pageTitle: 'Post',
        drmProtected: true,
      ),
      PtiloWebMediaItem(
        url: 'https://cdn.example.test/mse',
        kind: PtiloWebMediaKind.video,
        pageUrl: 'https://example.test/post',
        pageTitle: 'Post',
        mseOnly: true,
      ),
    ];
    await tester.pumpWidget(
      TranslationProvider(
        child: MaterialApp(
          home: Builder(
            builder: (context) => Scaffold(
              body: TextButton(
                onPressed: () =>
                    showPtiloWebMediaRejectionDialog(context, rejected),
                child: const Text('show'),
              ),
            ),
          ),
        ),
      ),
    );
    await tester.tap(find.text('show'));
    await tester.pumpAndSettle();

    expect(find.textContaining('blob 地址'), findsOneWidget);
    expect(find.textContaining('DRM 保护'), findsOneWidget);
    expect(find.textContaining('MSE 提供'), findsOneWidget);
  });
}
