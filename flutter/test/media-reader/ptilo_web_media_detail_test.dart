import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/web_media/ptilo_web_media_models.dart';
import 'package:ptilo_flutter/features/web_media/ptilo_web_media_selection.dart';
import 'package:ptilo_flutter/features/web_media/ptilo_web_media_work_mapper.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));
  tearDown(() => PtiloWebMediaWorkRegistry.instance.clearForTest());

  testWidgets(
    'selection reports rejected media and produces ordered detail slots',
    (tester) async {
      PtiloWebMediaWork? openedWork;
      final result = PtiloWebMediaScanResult(
        pageUrl: 'https://example.test/story',
        pageTitle: 'Story media',
        items: [
          PtiloWebMediaItem(
            url: 'https://cdn.example.test/first.jpg',
            kind: PtiloWebMediaKind.image,
            pageUrl: 'https://example.test/story',
            pageTitle: 'Story media',
          ),
          PtiloWebMediaItem(
            url: 'https://video.example.test/clip.mp4',
            kind: PtiloWebMediaKind.video,
            pageUrl: 'https://example.test/story',
            pageTitle: 'Story media',
            posterUrl: 'https://cdn.example.test/clip-poster.jpg',
          ),
          PtiloWebMediaItem(
            url: 'https://video.example.test/protected.m3u8',
            kind: PtiloWebMediaKind.video,
            pageUrl: 'https://example.test/story',
            pageTitle: 'Story media',
            drmProtected: true,
          ),
        ],
      );

      await tester.pumpWidget(
        TranslationProvider(
          child: MaterialApp(
            home: Builder(
              builder: (context) => Scaffold(
                body: Center(
                  child: FilledButton(
                    onPressed: () async {
                      openedWork = await presentPtiloWebMediaSelection(
                        context,
                        result,
                      );
                    },
                    child: const Text('Open detail'),
                  ),
                ),
              ),
            ),
          ),
        ),
      );

      await tester.tap(find.text('Open detail'));
      await tester.pumpAndSettle();

      expect(find.text('无法移交的媒体'), findsOneWidget);
      expect(find.text('该媒体受 DRM 保护，无法交给 Reader。'), findsOneWidget);
      expect(openedWork, isNull);

      await tester.tap(find.text('知道了'));
      await tester.pumpAndSettle();

      final work = openedWork!;
      final slots = work.artwork.resolvedMediaSlots;
      expect(work.artwork.sourceId, 'webpage');
      expect(work.artwork.resolvedMediaUrls, [
        'https://cdn.example.test/first.jpg',
        'https://video.example.test/clip.mp4',
      ]);
      expect(slots.map((slot) => slot.isVideo), [false, true]);
      expect(slots[1].previewUrl, 'https://cdn.example.test/clip-poster.jpg');
      expect(
        slots.any((slot) => slot.mediaUrl.endsWith('protected.m3u8')),
        isFalse,
      );
    },
  );
}
