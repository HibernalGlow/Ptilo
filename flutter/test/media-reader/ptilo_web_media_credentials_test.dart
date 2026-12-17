import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/web_media/ptilo_web_media_detail_lifecycle.dart';
import 'package:ptilo_flutter/features/web_media/ptilo_web_media_models.dart';
import 'package:ptilo_flutter/features/web_media/ptilo_web_media_work_mapper.dart';

void main() {
  tearDown(() => PtiloWebMediaWorkRegistry.instance.clearForTest());

  test('two selections of the same page release independently', () {
    const url = 'https://cdn.example.test/image.jpg';
    PtiloWebMediaWork selection(String value) => PtiloWebMediaWorkMapper.create(
      PtiloWebMediaScanResult(items: [
        PtiloWebMediaItem(
          url: url,
          pageUrl: 'https://example.test/1',
          pageTitle: 'Article',
          kind: PtiloWebMediaKind.image,
          headers: {'Cookie': 'session=$value'},
        ),
      ]),
      colorScheme: const ColorScheme.light(),
    )!;
    final registry = PtiloWebMediaWorkRegistry.instance;
    final a = selection('first');
    final b = selection('second');
    final first = registry.resolveReaderHeadersFor(a.artwork, url);
    final second = registry.resolveReaderHeadersFor(b.artwork, url);
    expect(first['Cookie'], 'session=first');
    registry.release(a.artwork);
    expect(first, isEmpty);
    expect(second['Cookie'], 'session=second');
    expect(registry.lookup(b.artwork), same(b));
    registry.release(b.artwork);
    expect(second, isEmpty);
  });

  test('credentials stay per-media and release with the temporary work', () {
    var sourceReleased = false;
    final scan = PtiloWebMediaScanResult(
      pageUrl: 'https://example.test/article',
      pageTitle: 'Article',
      releaseTransientHeaders: () => sourceReleased = true,
      items: [
        PtiloWebMediaItem(
          url: 'https://img-cdn.example.test/one.jpg',
          kind: PtiloWebMediaKind.image,
          pageUrl: 'https://example.test/article',
          pageTitle: 'Article',
          referer: 'https://example.test/article',
          headers: {
            'Cookie': 'image_session=secret-image',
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
            'Cookie': 'video_session=secret-video',
            'User-Agent': 'Browser UA',
          },
        ),
      ],
    );
    final work = PtiloWebMediaWorkMapper.create(
      scan,
      colorScheme: ColorScheme.fromSeed(seedColor: Colors.teal),
    )!;
    final registry = PtiloWebMediaWorkRegistry.instance;
    final collectionHeaders = registry.readerHeadersFor(work.artwork);
    final imageHeaders = registry.resolveReaderHeadersFor(
      work.artwork,
      'https://img-cdn.example.test/one.jpg',
    );
    final videoHeaders = registry.resolveReaderHeadersFor(
      work.artwork,
      'https://video-cdn.example.test/clip.mp4',
    );

    expect(sourceReleased, isTrue);
    expect(work.artwork.mediaHeaders, isEmpty);
    expect(collectionHeaders, isEmpty);
    expect(imageHeaders['Cookie'], 'image_session=secret-image');
    expect(videoHeaders['Cookie'], 'video_session=secret-video');
    expect(
      registry.resolveReaderHeadersFor(
        work.artwork,
        'https://video-cdn.example.test/other.mp4',
      ),
      isEmpty,
    );
    expect(work.toString(), isNot(contains('secret-')));

    registry.release(work.artwork);

    expect(imageHeaders, isEmpty);
    expect(videoHeaders, isEmpty);
    expect(collectionHeaders, isEmpty);
    expect(work.items.every((item) => item.headers.isEmpty), isTrue);
    expect(
      registry.resolveReaderHeadersFor(
        work.artwork,
        'https://img-cdn.example.test/one.jpg',
      ),
      isEmpty,
    );
  });

  testWidgets('closing the detail lifecycle releases its webpage credentials', (
    tester,
  ) async {
    final work = PtiloWebMediaWorkMapper.create(
      PtiloWebMediaScanResult(
        pageUrl: 'https://example.test/article',
        items: [
          PtiloWebMediaItem(
            url: 'https://cdn.example.test/image.jpg',
            kind: PtiloWebMediaKind.image,
            pageUrl: 'https://example.test/article',
            pageTitle: 'Article',
            headers: {'Cookie': 'session=detail-secret'},
          ),
        ],
      ),
      colorScheme: ColorScheme.fromSeed(seedColor: Colors.teal),
    )!;

    await tester.pumpWidget(
      MaterialApp(
        home: PtiloWebMediaDetailLifecycle(
          artworks: [work.artwork],
          child: const SizedBox.expand(),
        ),
      ),
    );
    expect(
      PtiloWebMediaWorkRegistry.instance.resolveReaderHeadersFor(
        work.artwork,
        'https://cdn.example.test/image.jpg',
      )['Cookie'],
      'session=detail-secret',
    );

    await tester.pumpWidget(const MaterialApp(home: SizedBox.shrink()));

    expect(PtiloWebMediaWorkRegistry.instance.lookup(work.artwork), isNull);
    expect(work.items.single.headers, isEmpty);
  });
}
