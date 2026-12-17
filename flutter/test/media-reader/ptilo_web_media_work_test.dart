import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/web_media/ptilo_web_media_models.dart';
import 'package:ptilo_flutter/features/web_media/ptilo_web_media_work_mapper.dart';
import 'package:ptilo_flutter/core/ptilo_workspace_models.dart';

void main() {
  tearDown(() => PtiloWebMediaWorkRegistry.instance.clearForTest());

  test(
    'maps mixed selection in browser order with credentials off artwork',
    () {
      final scan = PtiloWebMediaScanResult(
        pageUrl: 'https://example.test/posts/42',
        pageTitle: 'Media article',
        items: [
          PtiloWebMediaItem(
            url: 'https://cdn.example.test/one.jpg',
            kind: PtiloWebMediaKind.image,
            pageUrl: 'https://example.test/posts/42',
            pageTitle: 'Media article',
            referer: 'https://example.test/posts/42',
            headers: {
              'Cookie': 'secret=image-cookie',
              'User-Agent': 'Browser UA',
            },
          ),
          PtiloWebMediaItem(
            url: 'https://video.example.test/clip.mp4',
            kind: PtiloWebMediaKind.video,
            pageUrl: 'https://example.test/posts/42',
            pageTitle: 'Media article',
            posterUrl: 'https://cdn.example.test/clip-poster.jpg',
            referer: 'https://example.test/posts/42',
            headers: {'Cookie': 'secret=video-cookie'},
          ),
          PtiloWebMediaItem(
            url: 'https://cdn.example.test/three.gif',
            kind: PtiloWebMediaKind.animatedImage,
            pageUrl: 'https://example.test/posts/42',
            pageTitle: 'Media article',
          ),
        ],
      );
      final work = PtiloWebMediaWorkMapper.create(
        scan,
        colorScheme: ColorScheme.fromSeed(seedColor: Colors.teal),
      );

      expect(work, isNotNull);
      final artwork = work!.artwork;
      expect(artwork.sourceId, 'webpage');
      expect(artwork.title, 'Media article');
      expect(artwork.pageUrls, [
        'https://cdn.example.test/one.jpg',
        'https://video.example.test/clip.mp4',
        'https://cdn.example.test/three.gif',
      ]);
      expect(artwork.videoUrls, {'https://video.example.test/clip.mp4'});
      expect(artwork.animatedGifUrls, {'https://cdn.example.test/three.gif'});
      expect(
        artwork.pagePreviewUrls[1],
        'https://cdn.example.test/clip-poster.jpg',
      );
      expect(artwork.mediaHeaders, isEmpty);
      expect(work.pageUrl, 'https://example.test/posts/42');
      expect(work.items.first.referer, 'https://example.test/posts/42');
      expect(work.items.first.headers, isEmpty);
      expect(
        PtiloWebMediaWorkRegistry.instance.resolveReaderHeadersFor(
          artwork,
          'https://cdn.example.test/one.jpg',
        )['Cookie'],
        'secret=image-cookie',
      );
      expect(PtiloWebMediaWorkRegistry.instance.lookup(artwork), same(work));
      final repeated = PtiloWebMediaWorkMapper.create(
        scan,
        colorScheme: ColorScheme.fromSeed(seedColor: Colors.teal),
      );
      expect(repeated!.artwork.id, isNot(artwork.id));
      expect(PtiloWebMediaWorkRegistry.instance.lookup(artwork), same(work));
      PtiloWebMediaWorkRegistry.instance.release(artwork);
      expect(work.items.first.headers, isEmpty);
      expect(PtiloWebMediaWorkRegistry.instance.lookup(artwork), isNull);
    },
  );

  test(
    'does not create work with no transferable items or invalid page URL',
    () {
      final rejected = PtiloWebMediaScanResult(
        pageUrl: 'https://example.test',
        items: [
          PtiloWebMediaItem(
            url: 'blob:https://example.test/id',
            kind: PtiloWebMediaKind.video,
            pageUrl: 'https://example.test',
            pageTitle: 'Page',
          ),
        ],
      );
      expect(
        PtiloWebMediaWorkMapper.create(
          rejected,
          colorScheme: ColorScheme.fromSeed(seedColor: Colors.teal),
        ),
        isNull,
      );
      final invalidPage = PtiloWebMediaScanResult(
        pageUrl: 'file:///tmp/page.html',
        items: [
          PtiloWebMediaItem(
            url: 'https://cdn.example.test/image.jpg',
            kind: PtiloWebMediaKind.image,
            pageUrl: 'file:///tmp/page.html',
            pageTitle: 'Page',
          ),
        ],
      );
      expect(
        PtiloWebMediaWorkMapper.create(
          invalidPage,
          colorScheme: ColorScheme.fromSeed(seedColor: Colors.teal),
        ),
        isNull,
      );
    },
  );

  test('webpage media is not treated as Pixiv or animated Pixiv work', () {
    const artwork = PtiloArtworkItem(
      id: 'web_test',
      title: 'Page',
      translatedTitle: 'Page',
      artistId: 'webpage:example.test',
      artistName: 'example.test',
      translatedArtistName: 'example.test',
      width: 0,
      height: 0,
      pageCount: 1,
      bookmarkCount: 0,
      tags: [],
      topColor: Colors.teal,
      bottomColor: Colors.teal,
      artistStatus: ArtistStatusSnapshot(
        state: ArtistRelationshipState.neutral,
      ),
      sourceId: 'webpage',
      pageUrls: ['https://cdn.example.test/image.jpg'],
    );
    expect(artwork.numericId, 0);
    expect(artwork.mediaType, PtiloMediaLens.illust);
    expect(artwork.mediaHeaders, isEmpty);
  });
}
