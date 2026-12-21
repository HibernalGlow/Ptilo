import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/core/ptilo_workspace_models.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';

PtiloArtworkItem _item({
  required String previewUrl,
  String sampleUrl = '',
  List<String> pageUrls = const [],
}) => PtiloArtworkItem(
  id: '9001',
  title: 'Test',
  translatedTitle: 'Test',
  artistId: 'booru:danbooru:artist',
  artistName: 'artist',
  translatedArtistName: 'artist',
  width: 1200,
  height: 1600,
  pageCount: 1,
  bookmarkCount: 10,
  tags: const ['1girl'],
  topColor: const Color(0xFF222222),
  bottomColor: const Color(0xFF111111),
  artistStatus: const ArtistStatusSnapshot(
    state: ArtistRelationshipState.neutral,
  ),
  sourceId: 'danbooru',
  previewUrl: previewUrl,
  sampleUrl: sampleUrl,
  pageUrls: pageUrls,
);

void main() {
  test('cardThumbnailUrlFor defaults to fast previewUrl and opts into sampleUrl', () {
    final danbooru = _item(
      previewUrl: 'https://cdn.example.test/720x720/9001.webp',
      sampleUrl: 'https://cdn.example.test/sample/sample-9001.jpg',
      pageUrls: const ['https://cdn.example.test/original/9001.png'],
    );

    expect(danbooru.cardThumbnailUrl, 'https://cdn.example.test/720x720/9001.webp');
    expect(
      danbooru.cardThumbnailUrlFor(preferSample: false),
      'https://cdn.example.test/720x720/9001.webp',
    );
    expect(
      danbooru.cardThumbnailUrlFor(preferSample: true),
      'https://cdn.example.test/sample/sample-9001.jpg',
    );
    expect(
      danbooru.resolvedDetailMediaUrls,
      const ['https://cdn.example.test/sample/sample-9001.jpg'],
    );
  });

  test('legacy 180px bookmark does not pull full original unless preferSample is enabled', () {
    final legacyBookmark = _item(
      previewUrl: 'https://cdn.example.test/180x180/9001.jpg',
      sampleUrl: '',
      pageUrls: const ['https://cdn.example.test/original/9001.png'],
    );

    expect(
      legacyBookmark.cardThumbnailUrlFor(preferSample: false),
      'https://cdn.example.test/180x180/9001.jpg',
    );
    expect(
      legacyBookmark.cardThumbnailUrlFor(preferSample: true),
      'https://cdn.example.test/original/9001.png',
    );
  });

  test('PtiloCardInformation reads cards.preferSampleThumbnail with default false', () async {
    final store = PtiloSettingsStore();
    expect(PtiloCardInformation.fromStore(store).preferSampleThumbnail, isFalse);

    await store.setValue('cards.preferSampleThumbnail', true);
    expect(PtiloCardInformation.fromStore(store).preferSampleThumbnail, isTrue);
  });
}
