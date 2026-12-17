import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/reader/ptilo_reader_handoff.dart';
import 'package:ptilo_flutter/features/web_media/ptilo_web_media_models.dart';
import 'package:ptilo_flutter/features/web_media/ptilo_web_media_work_mapper.dart';

void main() {
  tearDown(() => PtiloWebMediaWorkRegistry.instance.clearForTest());

  test(
    'OpenMediaRequest preserves webpage order and resolves scoped headers',
    () async {
      final work = PtiloWebMediaWorkMapper.create(
        PtiloWebMediaScanResult(
          pageUrl: 'https://example.test/article',
          pageTitle: 'Article',
          items: [
            PtiloWebMediaItem(
              url: 'https://img-cdn.example.test/one.jpg',
              kind: PtiloWebMediaKind.image,
              pageUrl: 'https://example.test/article',
              pageTitle: 'Article',
              referer: 'https://example.test/article',
              headers: {
                'Cookie': 'image_session=image-secret',
                'User-Agent': 'Browser UA',
              },
            ),
            PtiloWebMediaItem(
              url: 'https://video-cdn.example.test/clip.mp4',
              kind: PtiloWebMediaKind.video,
              pageUrl: 'https://example.test/article',
              pageTitle: 'Article',
              referer: 'https://example.test/article',
              headers: {
                'Cookie': 'video_session=video-secret',
                'User-Agent': 'Browser UA',
              },
            ),
            PtiloWebMediaItem(
              url: 'https://img-cdn.example.test/three.gif',
              kind: PtiloWebMediaKind.animatedImage,
              pageUrl: 'https://example.test/article',
              pageTitle: 'Article',
              referer: 'https://example.test/article',
              headers: {'User-Agent': 'Browser UA'},
            ),
          ],
        ),
        colorScheme: ColorScheme.fromSeed(seedColor: Colors.teal),
      )!;

      final request = buildPtiloMediaRequest(art: work.artwork)!;
      final imageHeaders = await request.mediaHeadersResolver!.call(
        'https://img-cdn.example.test/one.jpg',
      );
      final videoHeaders = await request.mediaHeadersResolver!.call(
        'https://video-cdn.example.test/clip.mp4',
      );

      expect(request.pageUrls, [
        'https://img-cdn.example.test/one.jpg',
        'https://video-cdn.example.test/clip.mp4',
        'https://img-cdn.example.test/three.gif',
      ]);
      expect(request.headers, isEmpty);
      expect(imageHeaders?['Cookie'], 'image_session=image-secret');
      expect(videoHeaders?['Cookie'], 'video_session=video-secret');
      expect(imageHeaders?['Cookie'], isNot(videoHeaders?['Cookie']));

      await request.sessionDelegate!.onReaderClosed!.call();

      expect(imageHeaders, isEmpty);
      expect(videoHeaders, isEmpty);
      expect(work.items.every((item) => item.headers.isEmpty), isTrue);
      expect(
        await request.mediaHeadersResolver!.call(
          'https://img-cdn.example.test/one.jpg',
        ),
        isEmpty,
      );
    },
  );
}
